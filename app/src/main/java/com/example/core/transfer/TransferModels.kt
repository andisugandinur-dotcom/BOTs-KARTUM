package com.example.core.transfer

import android.net.Uri
import java.util.Locale

data class QueuedFile(
    val uri: Uri,
    val name: String,
    val sizeBytes: Long,
    val mimeType: String
)

enum class TransferMode {
    IDLE,
    SENDING,
    RECEIVING
}

sealed interface TransferPhase {
    data object Idle : TransferPhase
    data object WaitingForPeer : TransferPhase
    data object ConnectingSocket : TransferPhase
    data object Handshaking : TransferPhase
    data class AwaitingSasConfirmation(
        val sasCode: String,
        val keyFingerprint: String,
        val peerName: String,
        val fileCount: Int,
        val totalBytes: Long
    ) : TransferPhase

    data class Transferring(
        val mode: TransferMode,
        val peerName: String,
        val sasCode: String,
        val currentFileName: String,
        val currentFileIndex: Int,
        val totalFiles: Int,
        val currentFileBytes: Long,
        val currentFileTotalBytes: Long,
        val totalBytesTransferred: Long,
        val totalBatchBytes: Long,
        val speedBytesPerSec: Long,
        val etaSeconds: Long,
        val bandwidthLimitBytesPerSec: Long = 0L,
        val peakSpeedBytesPerSec: Long = 0L
    ) : TransferPhase

    data class Completed(
        val mode: TransferMode,
        val peerName: String,
        val fileCount: Int,
        val totalBytes: Long,
        val averageSpeedBytesPerSec: Long,
        val lastSavedUri: Uri?,
        val lastSavedFileName: String?,
        val verifiedSha256: Boolean
    ) : TransferPhase

    data class PausedWaitingReconnect(
        val sessionId: String,
        val mode: TransferMode,
        val peerName: String,
        val currentFileName: String,
        val currentFileIndex: Int,
        val totalFiles: Int,
        val totalBytesTransferred: Long,
        val totalBatchBytes: Long,
        val attempt: Int,
        val maxAttempts: Int,
        val reason: String
    ) : TransferPhase

    data class Failed(
        val message: String
    ) : TransferPhase
}

object FormatUtils {
    fun formatBytes(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format(Locale.US, "%.2f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "0 MB/s"
        val gbPerSec = bytesPerSec / (1024.0 * 1024.0 * 1024.0)
        if (gbPerSec >= 1.0) {
            return String.format(Locale.US, "%.2f GB/s", gbPerSec)
        }
        val mbPerSec = bytesPerSec / (1024.0 * 1024.0)
        if (mbPerSec >= 1.0) {
            return String.format(Locale.US, "%.1f MB/s", mbPerSec)
        }
        val kbPerSec = bytesPerSec / 1024.0
        return if (kbPerSec >= 1.0) {
            String.format(Locale.US, "%.0f KB/s", kbPerSec)
        } else {
            "$bytesPerSec B/s"
        }
    }

    fun formatEta(seconds: Long): String {
        if (seconds <= 0L) return "< 1 dtk"
        val mins = seconds / 60
        val secs = seconds % 60
        return if (mins > 0) "${mins}m ${secs}d" else "${secs} dtk"
    }

    fun progressFraction(transferred: Long, total: Long): Float {
        if (total <= 0L) return 0f
        return (transferred.toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f)
    }

    fun progressPercent(transferred: Long, total: Long): Int {
        return (progressFraction(transferred, total) * 100f).toInt().coerceIn(0, 100)
    }
}
