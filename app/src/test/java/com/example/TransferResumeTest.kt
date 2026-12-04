package com.example

import com.example.core.crypto.SecureTransferProtocol
import com.example.core.transfer.ManifestEntry
import com.example.core.transfer.ResumeProtocolHelper
import com.example.core.transfer.ResumeStagingStore
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.EOFException
import java.io.IOException
import java.net.SocketException
import java.nio.file.Files
import java.security.MessageDigest

class TransferResumeTest {

    @Test
    fun manifest_roundtrip_preservesSessionIdAndSanitizesNames() {
        val sessionId = "sess-1234-abcd"
        val entries = listOf(
            ManifestEntry("../secret/video.mp4", 10_485_760L, "video/mp4"),
            ManifestEntry("dokumen.pdf", 204_800L, "application/pdf")
        )

        val encoded = ResumeProtocolHelper.encodeManifest(sessionId, entries)
        val decoded = ResumeProtocolHelper.decodeManifest(encoded)

        assertEquals(sessionId, decoded.sessionId)
        assertEquals(2, decoded.entries.size)
        assertEquals("video.mp4", decoded.entries[0].name)
        assertEquals(10_485_760L, decoded.entries[0].sizeBytes)
        assertEquals("dokumen.pdf", decoded.entries[1].name)
    }

    @Test
    fun approvalAndOffsets_roundtrip_preservesCompletedAndPartialOffsets() {
        val offsets = longArrayOf(
            ResumeProtocolHelper.OFFSET_ALREADY_COMPLETED,
            524_288L,
            0L
        )
        val encoded = ResumeProtocolHelper.encodeApprovalAndOffsets(
            approved = true,
            offsets = offsets
        )
        val decoded = ResumeProtocolHelper.decodeApprovalAndOffsets(encoded, expectedFileCount = 3)

        assertTrue(decoded.approved)
        assertArrayEquals(offsets, decoded.offsets)
    }

    @Test
    fun computeInitialResumedBytes_sumsCompletedAndPartialFiles() {
        val sizes = listOf(1_000_000L, 2_000_000L, 500_000L)
        val offsets = longArrayOf(
            ResumeProtocolHelper.OFFSET_ALREADY_COMPLETED,
            750_000L,
            0L
        )
        val total = ResumeProtocolHelper.computeInitialResumedBytes(sizes, offsets)
        assertEquals(1_750_000L, total)
    }

    @Test
    fun hashPrefixAndAdvance_producesIdenticalSha256AcrossSplitResume() {
        val payload = ByteArray(150_000) { idx -> ((idx * 31) and 0xFF).toByte() }
        val expectedDigest = MessageDigest.getInstance("SHA-256").apply {
            update(payload)
        }
        val expectedHex = SecureTransferProtocol.sha256Hex(expectedDigest)

        val splitOffset = 65_537L
        val resumedDigest = MessageDigest.getInstance("SHA-256")
        ByteArrayInputStream(payload).use { stream ->
            ResumeProtocolHelper.hashPrefixAndAdvance(stream, splitOffset, resumedDigest)
            val tail = stream.readBytes()
            resumedDigest.update(tail)
        }
        val resumedHex = SecureTransferProtocol.sha256Hex(resumedDigest)

        assertEquals(expectedHex, resumedHex)
    }

    @Test(expected = EOFException::class)
    fun hashPrefixAndAdvance_throwsWhenStreamShorterThanOffset() {
        val payload = ByteArray(100)
        val digest = MessageDigest.getInstance("SHA-256")
        ByteArrayInputStream(payload).use { stream ->
            ResumeProtocolHelper.hashPrefixAndAdvance(stream, 200L, digest)
        }
    }

    @Test
    fun shouldAttemptAutoResume_respectsPolicyFlagsAndExceptionType() {
        assertTrue(
            ResumeProtocolHelper.shouldAttemptAutoResume(
                cancelled = false,
                handshakeReached = true,
                autoResumeEnabled = true,
                currentAttempt = 0,
                error = SocketException("Connection reset")
            )
        )
        // Retries allowed after attempt > 0 even if socket drops before handshake
        assertTrue(
            ResumeProtocolHelper.shouldAttemptAutoResume(
                cancelled = false,
                handshakeReached = false,
                autoResumeEnabled = true,
                currentAttempt = 1,
                error = IOException("Timeout")
            )
        )
        // Never resume when cancelled or disabled or max attempts reached
        assertFalse(
            ResumeProtocolHelper.shouldAttemptAutoResume(
                cancelled = true,
                handshakeReached = true,
                autoResumeEnabled = true,
                currentAttempt = 0,
                error = SocketException("Broken pipe")
            )
        )
        assertFalse(
            ResumeProtocolHelper.shouldAttemptAutoResume(
                cancelled = false,
                handshakeReached = true,
                autoResumeEnabled = false,
                currentAttempt = 0,
                error = SocketException("Broken pipe")
            )
        )
        assertFalse(
            ResumeProtocolHelper.shouldAttemptAutoResume(
                cancelled = false,
                handshakeReached = true,
                autoResumeEnabled = true,
                currentAttempt = ResumeProtocolHelper.MAX_AUTO_RESUME_ATTEMPTS,
                error = SocketException("Broken pipe")
            )
        )
        // Non-IO protocol/rejection errors must not auto-resume
        assertFalse(
            ResumeProtocolHelper.shouldAttemptAutoResume(
                cancelled = false,
                handshakeReached = true,
                autoResumeEnabled = true,
                currentAttempt = 0,
                error = IllegalStateException("Transfer ditolak")
            )
        )
    }

    @Test
    fun stagingStore_tracksPartialAndCompletedFilesAndCleansUp() {
        val tempRoot = Files.createTempDirectory("kilatdrop_resume_test").toFile()
        try {
            val store = ResumeStagingStore(tempRoot)
            val sessionId = "sess-staging-1"
            val entries = listOf(
                ManifestEntry("first.bin", 1000L, "application/octet-stream"),
                ManifestEntry("second.bin", 2000L, "application/octet-stream"),
                ManifestEntry("third.bin", 500L, "application/octet-stream")
            )

            // File 0 completed, file 1 partial (400 bytes), file 2 untouched
            store.partFile(sessionId, 0).writeBytes(ByteArray(1000))
            store.markFileCompleted(sessionId, 0)
            store.partFile(sessionId, 1).writeBytes(ByteArray(400) { 7 })

            val offsets = store.computeOffsetsForSession(sessionId, entries)
            assertArrayEquals(
                longArrayOf(ResumeProtocolHelper.OFFSET_ALREADY_COMPLETED, 400L, 0L),
                offsets
            )

            val seeded = MessageDigest.getInstance("SHA-256")
            store.seedDigestFromFilePrefix(store.partFile(sessionId, 1), 400L, seeded)
            val direct = MessageDigest.getInstance("SHA-256").apply {
                update(ByteArray(400) { 7 })
            }
            assertEquals(
                SecureTransferProtocol.sha256Hex(direct),
                SecureTransferProtocol.sha256Hex(seeded)
            )

            store.clearSession(sessionId)
            val freshOffsets = store.computeOffsetsForSession(sessionId, entries)
            assertArrayEquals(longArrayOf(0L, 0L, 0L), freshOffsets)
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
