package com.example.core.transfer

/**
 * Menghitung kecepatan transfer real-time (byte/detik) menggunakan jendela waktu geser
 * dan Exponential Moving Average (EWMA) agar indikator MB/s responsif dan stabil.
 */
class TransferRateTracker(
    private val sampleWindowMs: Long = 250L,
    private val smoothingAlpha: Double = 0.45,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val startMs: Long = clockMs()
    private var lastSampleMs: Long = startMs
    private var bytesInWindow: Long = 0L
    private var totalBytes: Long = 0L
    private var smoothedBytesPerSec: Double = 0.0

    var currentBytesPerSec: Long = 0L
        private set

    var peakBytesPerSec: Long = 0L
        private set

    fun recordBytes(bytes: Long): Long {
        if (bytes <= 0L) return currentBytesPerSec
        totalBytes += bytes
        bytesInWindow += bytes

        val now = clockMs()
        val elapsedWindow = now - lastSampleMs
        if (elapsedWindow >= sampleWindowMs) {
            val instantRate = (bytesInWindow.toDouble() * 1000.0) / elapsedWindow.coerceAtLeast(1L).toDouble()
            smoothedBytesPerSec = if (smoothedBytesPerSec <= 0.0) {
                instantRate
            } else {
                (smoothingAlpha * instantRate) + ((1.0 - smoothingAlpha) * smoothedBytesPerSec)
            }
            currentBytesPerSec = smoothedBytesPerSec.toLong().coerceAtLeast(0L)
            if (currentBytesPerSec > peakBytesPerSec) {
                peakBytesPerSec = currentBytesPerSec
            }
            lastSampleMs = now
            bytesInWindow = 0L
        } else if (currentBytesPerSec == 0L) {
            val totalElapsed = (now - startMs).coerceAtLeast(1L)
            if (totalElapsed >= 40L) {
                val bootstrapRate = (totalBytes * 1000L) / totalElapsed
                currentBytesPerSec = bootstrapRate
                if (bootstrapRate > peakBytesPerSec) {
                    peakBytesPerSec = bootstrapRate
                }
            }
        }
        return currentBytesPerSec
    }

    fun estimateEtaSeconds(remainingBytes: Long): Long {
        if (remainingBytes <= 0L || currentBytesPerSec <= 0L) return 0L
        return (remainingBytes / currentBytesPerSec).coerceAtLeast(0L)
    }

    fun averageBytesPerSec(): Long {
        val elapsed = (clockMs() - startMs).coerceAtLeast(1L)
        return (totalBytes * 1000L) / elapsed
    }
}
