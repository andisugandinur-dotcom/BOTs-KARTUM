package com.example.data.repository

import com.example.data.local.TransferRecordEntity
import com.example.data.local.TransferStatus
import com.example.ui.components.DocumentVisualType
import com.example.ui.components.FilePreviewResolver

enum class HistoryFileTypeFilter(val label: String) {
    ALL("Semua Tipe"),
    IMAGE("Gambar"),
    DOCUMENT("Dokumen"),
    VIDEO("Video"),
    AUDIO("Audio"),
    ARCHIVE("Arsip")
}

object TransferHistorySearchHelper {

    private val BROAD_TYPE_SYNONYMS = mapOf(
        "gambar" to HistoryFileTypeFilter.IMAGE,
        "foto" to HistoryFileTypeFilter.IMAGE,
        "image" to HistoryFileTypeFilter.IMAGE,
        "dokumen" to HistoryFileTypeFilter.DOCUMENT,
        "document" to HistoryFileTypeFilter.DOCUMENT,
        "video" to HistoryFileTypeFilter.VIDEO,
        "klip" to HistoryFileTypeFilter.VIDEO,
        "audio" to HistoryFileTypeFilter.AUDIO,
        "musik" to HistoryFileTypeFilter.AUDIO,
        "lagu" to HistoryFileTypeFilter.AUDIO,
        "arsip" to HistoryFileTypeFilter.ARCHIVE,
        "archive" to HistoryFileTypeFilter.ARCHIVE
    )

    fun escapeSqlLike(raw: String): String {
        return raw.trim()
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
    }

    fun resolveBroadTypeKeyword(rawQuery: String): HistoryFileTypeFilter? {
        return BROAD_TYPE_SYNONYMS[rawQuery.trim().lowercase()]
    }

    fun resolveStatusKeyword(rawQuery: String): TransferStatus? {
        return when (rawQuery.trim().lowercase()) {
            "pending", "tertunda", "menunggu" -> TransferStatus.PENDING
            "completed", "success", "berhasil", "selesai", "sukses" -> TransferStatus.COMPLETED
            "failed", "error", "gagal" -> TransferStatus.FAILED
            "cancelled", "canceled", "dibatalkan", "batal" -> TransferStatus.CANCELLED
            else -> null
        }
    }

    fun resolveMimeAliasForQuery(rawQuery: String): String {
        val lower = rawQuery.trim().lowercase()
        if (lower.isEmpty()) return ""
        return when (lower) {
            "gambar", "foto", "img" -> "image/"
            "video", "klip", "film" -> "video/"
            "audio", "musik", "lagu", "suara" -> "audio/"
            "arsip", "kompres" -> "zip"
            "dokumen", "document" -> "pdf"
            "word", "doc" -> "wordprocessingml"
            "excel", "xls", "spreadsheet" -> "spreadsheetml"
            "ppt", "powerpoint", "presentasi" -> "presentationml"
            else -> escapeSqlLike(lower)
        }
    }

    fun matchesFileTypeFilter(
        record: TransferRecordEntity,
        filter: HistoryFileTypeFilter
    ): Boolean {
        if (filter == HistoryFileTypeFilter.ALL) return true
        val spec = FilePreviewResolver.resolve(record.mimeType, record.fileName)
        return when (filter) {
            HistoryFileTypeFilter.ALL -> true
            HistoryFileTypeFilter.IMAGE -> spec.visualType == DocumentVisualType.IMAGE
            HistoryFileTypeFilter.VIDEO -> spec.visualType == DocumentVisualType.VIDEO
            HistoryFileTypeFilter.AUDIO -> spec.visualType == DocumentVisualType.AUDIO
            HistoryFileTypeFilter.ARCHIVE -> spec.visualType == DocumentVisualType.ARCHIVE
            HistoryFileTypeFilter.DOCUMENT -> spec.visualType in setOf(
                DocumentVisualType.PDF,
                DocumentVisualType.WORD,
                DocumentVisualType.SPREADSHEET,
                DocumentVisualType.PRESENTATION,
                DocumentVisualType.TEXT_CODE
            )
        }
    }

    fun matchesSearchAndType(
        record: TransferRecordEntity,
        rawQuery: String,
        typeFilter: HistoryFileTypeFilter
    ): Boolean {
        if (!matchesFileTypeFilter(record, typeFilter)) return false
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) return true

        val broadCategory = resolveBroadTypeKeyword(trimmed)
        if (broadCategory != null && matchesFileTypeFilter(record, broadCategory)) {
            return true
        }

        val alias = resolveMimeAliasForQuery(trimmed)
        val spec = FilePreviewResolver.resolve(record.mimeType, record.fileName)
        val statusLabel = TransferStatus.fromRaw(record.status).label
        return record.fileName.contains(trimmed, ignoreCase = true) ||
            record.mimeType.contains(trimmed, ignoreCase = true) ||
            record.peerDeviceName.contains(trimmed, ignoreCase = true) ||
            record.status.contains(trimmed, ignoreCase = true) ||
            statusLabel.contains(trimmed, ignoreCase = true) ||
            spec.typeLabel.contains(trimmed, ignoreCase = true) ||
            spec.badgeText.contains(trimmed, ignoreCase = true) ||
            (alias.isNotEmpty() && record.mimeType.contains(alias, ignoreCase = true))
    }
}
