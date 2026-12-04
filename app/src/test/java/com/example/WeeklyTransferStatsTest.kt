package com.example

import com.example.core.transfer.WeeklyTransferStatsCalculator
import com.example.data.local.TransferDirection
import com.example.data.local.TransferRecordEntity
import com.example.data.local.TransferStatus
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.TimeZone

class WeeklyTransferStatsTest {

    @Test
    fun computeLast7Days_bucketsSentAndReceivedCompletedTransfersAndIgnoresFailedOrOlder() {
        val utc = TimeZone.getTimeZone("UTC")
        // Fixed reference point: 2026-11-26 12:00:00 UTC
        val nowMillis = 1795694400_000L
        val oneDayMs = 86_400_000L

        val records = listOf(
            // Today: sent 2 MB + received 1 MB
            TransferRecordEntity(
                fileName = "today_sent.pdf",
                fileSizeBytes = 2_000_000L,
                mimeType = "application/pdf",
                direction = TransferDirection.SENT.name,
                peerDeviceName = "Pixel",
                status = TransferStatus.COMPLETED.name,
                sha256Hash = "abc",
                averageSpeedBytesPerSec = 10_000_000L,
                timestamp = nowMillis
            ),
            TransferRecordEntity(
                fileName = "today_recv.jpg",
                fileSizeBytes = 1_000_000L,
                mimeType = "image/jpeg",
                direction = TransferDirection.RECEIVED.name,
                peerDeviceName = "Pixel",
                status = TransferStatus.COMPLETED.name,
                sha256Hash = "def",
                averageSpeedBytesPerSec = 10_000_000L,
                timestamp = nowMillis - 3_600_000L
            ),
            // 2 days ago: sent 5 MB
            TransferRecordEntity(
                fileName = "two_days_ago.zip",
                fileSizeBytes = 5_000_000L,
                mimeType = "application/zip",
                direction = TransferDirection.SENT.name,
                peerDeviceName = "Galaxy",
                status = TransferStatus.COMPLETED.name,
                sha256Hash = "ghi",
                averageSpeedBytesPerSec = 10_000_000L,
                timestamp = nowMillis - 2 * oneDayMs
            ),
            // Failed transfer today -> must NOT be counted
            TransferRecordEntity(
                fileName = "failed.mp4",
                fileSizeBytes = 50_000_000L,
                mimeType = "video/mp4",
                direction = TransferDirection.SENT.name,
                peerDeviceName = "Galaxy",
                status = TransferStatus.FAILED.name,
                sha256Hash = "-",
                averageSpeedBytesPerSec = 0L,
                timestamp = nowMillis
            ),
            // 10 days ago -> outside 7-day window
            TransferRecordEntity(
                fileName = "old.pdf",
                fileSizeBytes = 9_000_000L,
                mimeType = "application/pdf",
                direction = TransferDirection.RECEIVED.name,
                peerDeviceName = "Galaxy",
                status = TransferStatus.COMPLETED.name,
                sha256Hash = "old",
                averageSpeedBytesPerSec = 10_000_000L,
                timestamp = nowMillis - 10 * oneDayMs
            )
        )

        val summary = WeeklyTransferStatsCalculator.computeLast7Days(
            records = records,
            nowMillis = nowMillis,
            timeZone = utc
        )

        assertEquals(7, summary.days.size)
        assertEquals(7_000_000L, summary.totalSentBytes)
        assertEquals(1_000_000L, summary.totalReceivedBytes)
        assertEquals(5_000_000L, summary.maxDayBytes)

        // Day 6 is Today
        assertEquals("Hari Ini", summary.days[6].shortLabel)
        assertEquals(2_000_000L, summary.days[6].sentBytes)
        assertEquals(1_000_000L, summary.days[6].receivedBytes)

        // Day 4 is 2 days ago
        assertEquals(5_000_000L, summary.days[4].sentBytes)
        assertEquals(0L, summary.days[4].receivedBytes)
    }

    @Test
    fun formatCompactAxisBytes_formatsKbMbGbClearly() {
        assertEquals("0", WeeklyTransferStatsCalculator.formatCompactAxisBytes(0L))
        assertEquals("512 KB", WeeklyTransferStatsCalculator.formatCompactAxisBytes(512 * 1024L))
        assertEquals("2.5 MB", WeeklyTransferStatsCalculator.formatCompactAxisBytes((2.5 * 1024 * 1024).toLong()))
        assertEquals("1.5 GB", WeeklyTransferStatsCalculator.formatCompactAxisBytes((1.5 * 1024 * 1024 * 1024).toLong()))
    }
}
