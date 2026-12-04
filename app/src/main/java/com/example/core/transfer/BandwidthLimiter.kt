package com.example.core.transfer

import kotlinx.coroutines.delay
import java.util.Locale

data class BandwidthPreset(
    val kbps: Int,
    val label: String
)

object BandwidthConfig {
    const val UNLIMITED_KBPS = 0
    const val MIN_SLIDER_KBPS = 256
    const val MAX_SLIDER_KBPS = 25_600 // 25 MB/s

    val PRESETS = listOf(
        BandwidthPreset(0, "Tanpa Batas"),
        BandwidthPreset(512, "512 KB/s"),
        BandwidthPreset(2048, "2 MB/s"),
        BandwidthPreset(5120, "5 MB/s"),
        BandwidthPreset(10240, "10 MB/s")
    )

    fun kbpsToBytesPerSec(kbps: Int): Long {
        if (kbps <= 0) return 0L
        return kbps.toLong() * 1024L
    }

    fun formatLimitLabel(kbps: Int): String {
        if (kbps <= 0) return "Tanpa Batas (Maksimal)"
        return if (kbps >= 1024) {
            val mb = kbps / 1024.0
            if (mb % 1.0 == 0.0) {
                "${mb.toInt()} MB/s"
            } else {
                String.format(Locale.US, "%.1f MB/s", mb)
            }
        } else {
            "$kbps KB/s"
        }
    }

    fun effectiveChunkSize(defaultChunkSize: Int, limitBytesPerSec: Long): Int {
        if (limitBytesPerSec <= 0L) return defaultChunkSize
        return (limitBytesPerSec / 4L).toInt().coerceIn(16 * 1024, defaultChunkSize)
    }

    fun computeRequiredDelayMs(
        bytesSentInWindow: Long,
        elapsedWindowMs: Long,
        limitBytesPerSec: Long
    ): Long {
        if (limitBytesPerSec <= 0L || bytesSentInWindow <= 0L) return 0L
        val targetElapsedMs = (bytesSentInWindow * 1000L) / limitBytesPerSec
        return (targetElapsedMs - elapsedWindowMs).coerceAtLeast(0L)
    }
}

class BandwidthLimiter(
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private var windowStartMs: Long = clockMs()
    private var bytesInWindow: Long = 0L
    private var lastLimitBytesPerSec: Long = 0L

    fun nextReadSize(defaultChunkSize: Int, limitBytesPerSec: Long): Int {
        return BandwidthConfig.effectiveChunkSize(defaultChunkSize, limitBytesPerSec)
    }

    suspend fun acquireAndPace(bytesTransferred: Int, limitBytesPerSec: Long) {
        if (limitBytesPerSec <= 0L) {
            lastLimitBytesPerSec = 0L
            bytesInWindow = 0L
            windowStartMs = clockMs()
            return
        }

        val now = clockMs()
        if (limitBytesPerSec != lastLimitBytesPerSec || now - windowStartMs >= 2_000L) {
            lastLimitBytesPerSec = limitBytesPerSec
            windowStartMs = now
            bytesInWindow = 0L
        }

        bytesInWindow += bytesTransferred
        val elapsedMs = (now - windowStartMs).coerceAtLeast(0L)
        val waitMs = BandwidthConfig.computeRequiredDelayMs(
            bytesSentInWindow = bytesInWindow,
            elapsedWindowMs = elapsedMs,
            limitBytesPerSec = limitBytesPerSec
        )
        if (waitMs > 0L) {
            delay(waitMs)
        }
    }
}
