package com.example.core.transfer

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ZipCompressionHelper {

    fun compressFilesToZip(
        context: Context,
        files: List<QueuedFile>,
        customArchiveName: String? = null
    ): QueuedFile? {
        if (files.isEmpty()) return null
        if (files.size == 1 && files.first().name.endsWith(".zip", ignoreCase = true)) {
            return files.first()
        }

        val cacheDir = File(context.cacheDir, "kilatdrop_zip").apply { mkdirs() }
        val timestamp = System.currentTimeMillis()
        val archiveBaseName = customArchiveName?.trim()?.takeIf { it.isNotBlank() }
            ?: if (files.size == 1) files.first().name.substringBeforeLast('.') else "batch_transfer_$timestamp"
        val zipFileName = if (archiveBaseName.endsWith(".zip", ignoreCase = true)) archiveBaseName else "$archiveBaseName.zip"
        val zipFile = File(cacheDir, zipFileName)

        runCatching {
            ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zos ->
                val usedNames = mutableSetOf<String>()
                files.forEach { file ->
                    val safeEntryName = ensureUniqueEntryName(file.name, usedNames)
                    zos.putNextEntry(ZipEntry(safeEntryName))
                    context.contentResolver.openInputStream(file.uri)?.use { input ->
                        BufferedInputStream(input, 32 * 1024).use { bis ->
                            val buffer = ByteArray(32 * 1024)
                            while (true) {
                                val read = bis.read(buffer)
                                if (read <= 0) break
                                zos.write(buffer, 0, read)
                            }
                        }
                    }
                    zos.closeEntry()
                }
            }
        }.onFailure {
            runCatching { zipFile.delete() }
            return null
        }

        if (!zipFile.exists() || zipFile.length() <= 0L) {
            return null
        }

        val zipUri = runCatching {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                zipFile
            )
        }.getOrElse {
            Uri.fromFile(zipFile)
        }

        return QueuedFile(
            uri = zipUri,
            name = zipFile.name,
            sizeBytes = zipFile.length(),
            mimeType = "application/zip"
        )
    }

    private fun ensureUniqueEntryName(originalName: String, usedNames: MutableSet<String>): String {
        val candidate = File(originalName).name.ifBlank { "file" }
        if (usedNames.add(candidate)) return candidate
        val dotIdx = candidate.lastIndexOf('.')
        val base = if (dotIdx > 0) candidate.substring(0, dotIdx) else candidate
        val ext = if (dotIdx > 0) candidate.substring(dotIdx) else ""
        var counter = 1
        var unique = "${base}_($counter)$ext"
        while (!usedNames.add(unique)) {
            counter++
            unique = "${base}_($counter)$ext"
        }
        return unique
    }
}
