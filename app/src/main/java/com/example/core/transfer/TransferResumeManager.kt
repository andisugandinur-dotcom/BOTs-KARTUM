package com.example.core.transfer

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID

data class ManifestEntry(
    val name: String,
    val sizeBytes: Long,
    val mimeType: String
)

data class ResumableManifest(
    val sessionId: String,
    val entries: List<ManifestEntry>
)

data class ResumeApprovalResponse(
    val approved: Boolean,
    val offsets: LongArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ResumeApprovalResponse) return false
        return approved == other.approved && offsets.contentEquals(other.offsets)
    }

    override fun hashCode(): Int {
        var result = approved.hashCode()
        result = 31 * result + offsets.contentHashCode()
        return result
    }
}

object ResumeProtocolHelper {
    const val MAX_AUTO_RESUME_ATTEMPTS = 5
    const val OFFSET_ALREADY_COMPLETED = -1L
    private const val MANIFEST_VERSION_TAG = 0x524D5631 // "RMV1"

    fun newSessionId(): String = UUID.randomUUID().toString()

    fun sanitizeFileName(raw: String): String {
        val clean = raw.substringAfterLast('/').substringAfterLast('\\').trim()
        return clean.ifBlank { "file_diterima_${System.currentTimeMillis()}" }
    }

    fun encodeManifest(sessionId: String, entries: List<ManifestEntry>): ByteArray {
        val baos = ByteArrayOutputStream()
        DataOutputStream(baos).use { out ->
            out.writeInt(MANIFEST_VERSION_TAG)
            out.writeUTF(sessionId)
            out.writeInt(entries.size)
            entries.forEach { entry ->
                out.writeUTF(entry.name)
                out.writeLong(entry.sizeBytes)
                out.writeUTF(entry.mimeType)
            }
        }
        return baos.toByteArray()
    }

    fun decodeManifest(
        bytes: ByteArray,
        sanitizeName: (String) -> String = ::sanitizeFileName
    ): ResumableManifest {
        DataInputStream(ByteArrayInputStream(bytes)).use { input ->
            val firstInt = input.readInt()
            return if (firstInt == MANIFEST_VERSION_TAG) {
                val sessionId = input.readUTF().ifBlank { newSessionId() }
                val count = input.readInt().coerceIn(1, 500)
                val entries = List(count) {
                    ManifestEntry(
                        name = sanitizeName(input.readUTF()),
                        sizeBytes = input.readLong().coerceAtLeast(0L),
                        mimeType = input.readUTF().ifBlank { "application/octet-stream" }
                    )
                }
                ResumableManifest(sessionId = sessionId, entries = entries)
            } else {
                // Fallback untuk format manifest lama tanpa sessionId
                val count = firstInt.coerceIn(1, 500)
                val entries = List(count) {
                    ManifestEntry(
                        name = sanitizeName(input.readUTF()),
                        sizeBytes = input.readLong().coerceAtLeast(0L),
                        mimeType = input.readUTF().ifBlank { "application/octet-stream" }
                    )
                }
                ResumableManifest(sessionId = newSessionId(), entries = entries)
            }
        }
    }

    fun encodeApprovalAndOffsets(approved: Boolean, offsets: LongArray): ByteArray {
        val baos = ByteArrayOutputStream()
        DataOutputStream(baos).use { out ->
            out.writeByte(if (approved) 1 else 0)
            out.writeInt(offsets.size)
            offsets.forEach { offset ->
                out.writeLong(offset)
            }
        }
        return baos.toByteArray()
    }

    fun decodeApprovalAndOffsets(bytes: ByteArray, expectedFileCount: Int): ResumeApprovalResponse {
        if (bytes.isEmpty()) {
            return ResumeApprovalResponse(approved = false, offsets = LongArray(expectedFileCount))
        }
        if (bytes.size == 1) {
            return ResumeApprovalResponse(
                approved = bytes[0].toInt() == 1,
                offsets = LongArray(expectedFileCount)
            )
        }
        return DataInputStream(ByteArrayInputStream(bytes)).use { input ->
            val approved = input.readByte().toInt() == 1
            val count = input.readInt().coerceIn(0, 500)
            val decoded = LongArray(expectedFileCount) { 0L }
            for (i in 0 until count) {
                val value = input.readLong()
                if (i < expectedFileCount) {
                    decoded[i] = if (value == OFFSET_ALREADY_COMPLETED) {
                        OFFSET_ALREADY_COMPLETED
                    } else {
                        value.coerceAtLeast(0L)
                    }
                }
            }
            ResumeApprovalResponse(approved = approved, offsets = decoded)
        }
    }

    fun computeResumeFileOffset(
        existingPartBytes: Long,
        expectedFileSize: Long,
        alreadyCompleted: Boolean
    ): Long {
        if (alreadyCompleted) return OFFSET_ALREADY_COMPLETED
        if (expectedFileSize <= 0L) return 0L
        return existingPartBytes.coerceIn(0L, expectedFileSize)
    }

    fun computeInitialResumedBytes(
        fileSizes: List<Long>,
        offsets: LongArray
    ): Long {
        var total = 0L
        fileSizes.forEachIndexed { index, size ->
            val safeSize = size.coerceAtLeast(0L)
            val offset = offsets.getOrElse(index) { 0L }
            total += if (offset == OFFSET_ALREADY_COMPLETED) {
                safeSize
            } else {
                offset.coerceIn(0L, safeSize)
            }
        }
        return total
    }

    fun hashPrefixAndAdvance(
        input: InputStream,
        bytesToAdvance: Long,
        digest: MessageDigest,
        bufferSize: Int = 64 * 1024
    ) {
        if (bytesToAdvance <= 0L) return
        val scratch = ByteArray(bufferSize)
        var remaining = bytesToAdvance
        while (remaining > 0L) {
            val toRead = minOf(remaining, scratch.size.toLong()).toInt()
            val read = input.read(scratch, 0, toRead)
            if (read <= 0) {
                throw EOFException("Ukuran file berubah sebelum mencapai offset resume ($bytesToAdvance byte).")
            }
            digest.update(scratch, 0, read)
            remaining -= read
        }
    }

    fun shouldAttemptAutoResume(
        cancelled: Boolean,
        handshakeReached: Boolean,
        autoResumeEnabled: Boolean,
        currentAttempt: Int,
        maxAttempts: Int = MAX_AUTO_RESUME_ATTEMPTS,
        error: Throwable? = null
    ): Boolean {
        if (cancelled || !autoResumeEnabled) return false
        if (currentAttempt >= maxAttempts) return false
        if (!handshakeReached && currentAttempt == 0) return false
        if (error != null && !isRetryableDisconnect(error)) return false
        return true
    }

    fun isRetryableDisconnect(error: Throwable): Boolean {
        var current: Throwable? = error
        while (current != null) {
            if (current is IOException) return true
            current = current.cause
        }
        return false
    }
}

class ResumeStagingStore(private val baseDir: File) {

    private val rootDir: File
        get() = File(baseDir, "kilatdrop_resume")

    fun sessionDir(sessionId: String): File {
        val safeId = sessionId.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "default" }
        return File(rootDir, safeId).apply { mkdirs() }
    }

    fun partFile(sessionId: String, fileIndex: Int): File {
        return File(sessionDir(sessionId), "file_$fileIndex.part")
    }

    fun doneMarkerFile(sessionId: String, fileIndex: Int): File {
        return File(sessionDir(sessionId), "file_$fileIndex.done")
    }

    fun isFileCompleted(sessionId: String, fileIndex: Int): Boolean {
        return doneMarkerFile(sessionId, fileIndex).exists()
    }

    fun computeOffsetsForSession(sessionId: String, entries: List<ManifestEntry>): LongArray {
        return LongArray(entries.size) { index ->
            val part = partFile(sessionId, index)
            ResumeProtocolHelper.computeResumeFileOffset(
                existingPartBytes = if (part.exists()) part.length() else 0L,
                expectedFileSize = entries[index].sizeBytes,
                alreadyCompleted = isFileCompleted(sessionId, index)
            )
        }
    }

    fun seedDigestFromFilePrefix(file: File, byteCount: Long, digest: MessageDigest) {
        if (byteCount <= 0L || !file.exists()) return
        FileInputStream(file).use { input ->
            ResumeProtocolHelper.hashPrefixAndAdvance(input, byteCount, digest)
        }
    }

    fun markFileCompleted(sessionId: String, fileIndex: Int) {
        runCatching {
            doneMarkerFile(sessionId, fileIndex).writeText("ok")
            partFile(sessionId, fileIndex).delete()
        }
    }

    fun clearFilePart(sessionId: String, fileIndex: Int) {
        runCatching {
            partFile(sessionId, fileIndex).delete()
        }
    }

    fun clearSession(sessionId: String) {
        val safeId = sessionId.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "default" }
        runCatching {
            File(rootDir, safeId).deleteRecursively()
        }
    }

    fun clearAllSessions() {
        runCatching {
            rootDir.deleteRecursively()
        }
    }
}
