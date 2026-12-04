package com.example

import com.example.core.transfer.FormatUtils
import com.example.core.transfer.TransferRateTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TransferProgressMathTest {

    @Test
    fun `progressFraction handles zero partial complete and overflow safely`() {
        assertEquals(0f, FormatUtils.progressFraction(0L, 0L), 0.0001f)
        assertEquals(0.5f, FormatUtils.progressFraction(512L, 1024L), 0.0001f)
        assertEquals(1f, FormatUtils.progressFraction(2048L, 1024L), 0.0001f)
    }

    @Test
    fun `progressPercent computes accurate integer percentage`() {
        assertEquals(0, FormatUtils.progressPercent(0L, 1000L))
        assertEquals(45, FormatUtils.progressPercent(450L, 1000L))
        assertEquals(100, FormatUtils.progressPercent(1000L, 1000L))
    }

    @Test
    fun `formatSpeed and formatEta format Indonesian telemetry strings`() {
        assertEquals("0 MB/s", FormatUtils.formatSpeed(0L))
        assertEquals("512 B/s", FormatUtils.formatSpeed(512L))
        assertEquals("500 KB/s", FormatUtils.formatSpeed(512_000L))
        assertEquals("10.0 MB/s", FormatUtils.formatSpeed(10L * 1024L * 1024L))
        assertEquals("1.50 GB/s", FormatUtils.formatSpeed((1.5 * 1024.0 * 1024.0 * 1024.0).toLong()))
        assertEquals("< 1 dtk", FormatUtils.formatEta(0L))
        assertEquals("1m 15d", FormatUtils.formatEta(75L))
    }

    @Test
    fun `transferRateTracker computes bootstrap, smoothed EWMA rate, peak, and ETA`() {
        var fakeNow = 1_000L
        val tracker = TransferRateTracker(
            sampleWindowMs = 250L,
            smoothingAlpha = 0.5,
            clockMs = { fakeNow }
        )

        // Bootstrap at +100ms before full 250ms window completes: 500 KB in 0.1s -> 5 MB/s
        fakeNow = 1_100L
        val bootstrapRate = tracker.recordBytes(500_000L)
        assertEquals(5_000_000L, bootstrapRate)

        // First full window at +250ms: +1,500,000 bytes (2,000,000 bytes total in 250ms -> 8,000,000 B/s)
        fakeNow = 1_250L
        val firstWindowRate = tracker.recordBytes(1_500_000L)
        assertEquals(8_000_000L, firstWindowRate)
        assertEquals(8_000_000L, tracker.peakBytesPerSec)

        // Second window at +500ms: +1,000,000 bytes in 250ms -> instant 4,000,000 B/s
        // EWMA with alpha=0.5 -> 0.5*4M + 0.5*8M = 6,000,000 B/s
        fakeNow = 1_500L
        val secondWindowRate = tracker.recordBytes(1_000_000L)
        assertEquals(6_000_000L, secondWindowRate)
        assertEquals(8_000_000L, tracker.peakBytesPerSec)
        assertEquals(5L, tracker.estimateEtaSeconds(30_000_000L))
        assertTrue(tracker.averageBytesPerSec() > 0L)
    }
}
