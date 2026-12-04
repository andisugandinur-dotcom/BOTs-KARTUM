package com.example

import com.example.core.transfer.BandwidthConfig
import com.example.core.transfer.BandwidthLimiter
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BandwidthLimiterTest {

    @Test
    fun kbpsToBytesPerSec_convertsAndClampsZero() {
        assertEquals(0L, BandwidthConfig.kbpsToBytesPerSec(0))
        assertEquals(0L, BandwidthConfig.kbpsToBytesPerSec(-500))
        assertEquals(512L * 1024L, BandwidthConfig.kbpsToBytesPerSec(512))
        assertEquals(2048L * 1024L, BandwidthConfig.kbpsToBytesPerSec(2048))
    }

    @Test
    fun formatLimitLabel_formatsUnlimitedKilobytesAndMegabytes() {
        assertEquals("Tanpa Batas (Maksimal)", BandwidthConfig.formatLimitLabel(0))
        assertEquals("512 KB/s", BandwidthConfig.formatLimitLabel(512))
        assertEquals("2 MB/s", BandwidthConfig.formatLimitLabel(2048))
        assertEquals("1.5 MB/s", BandwidthConfig.formatLimitLabel(1536))
    }

    @Test
    fun effectiveChunkSize_scalesDownForLowLimitsAndCapsAtDefault() {
        val defaultChunk = 256 * 1024
        assertEquals(defaultChunk, BandwidthConfig.effectiveChunkSize(defaultChunk, 0L))
        assertEquals(128 * 1024, BandwidthConfig.effectiveChunkSize(defaultChunk, 512L * 1024L))
        assertEquals(16 * 1024, BandwidthConfig.effectiveChunkSize(defaultChunk, 32L * 1024L))
        assertEquals(defaultChunk, BandwidthConfig.effectiveChunkSize(defaultChunk, 20L * 1024L * 1024L))
    }

    @Test
    fun computeRequiredDelayMs_calculatesExactPacingDeficit() {
        val limit = 1_000_000L // 1 MB/s decimal
        assertEquals(500L, BandwidthConfig.computeRequiredDelayMs(500_000L, elapsedWindowMs = 0L, limitBytesPerSec = limit))
        assertEquals(300L, BandwidthConfig.computeRequiredDelayMs(500_000L, elapsedWindowMs = 200L, limitBytesPerSec = limit))
        assertEquals(0L, BandwidthConfig.computeRequiredDelayMs(500_000L, elapsedWindowMs = 600L, limitBytesPerSec = limit))
        assertEquals(0L, BandwidthConfig.computeRequiredDelayMs(500_000L, elapsedWindowMs = 0L, limitBytesPerSec = 0L))
    }

    @Test
    fun limiter_acquireAndPace_pacesWhenRateExceeded() = runTest {
        var fakeTime = 1_000L
        val limiter = BandwidthLimiter(clockMs = { fakeTime })

        val startVirtual = testScheduler.currentTime
        limiter.acquireAndPace(bytesTransferred = 512 * 1024, limitBytesPerSec = 1024L * 1024L)
        val elapsedVirtual = testScheduler.currentTime - startVirtual
        assertTrue(elapsedVirtual >= 490L)
    }
}
