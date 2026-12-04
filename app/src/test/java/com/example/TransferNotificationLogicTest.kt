package com.example

import com.example.core.transfer.TransferMode
import com.example.service.TransferNotificationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TransferNotificationLogicTest {

    @Test
    fun formatSuccessTitle_formatsSendingAndReceivingInIndonesian() {
        assertEquals(
            "Pengiriman Berhasil • Galaxy S24",
            TransferNotificationHelper.formatSuccessTitle(TransferMode.SENDING, "Galaxy S24")
        )
        assertEquals(
            "File Diterima • Pixel 9",
            TransferNotificationHelper.formatSuccessTitle(TransferMode.RECEIVING, "Pixel 9")
        )
    }

    @Test
    fun formatSuccessSummary_includesVerificationAndMetrics() {
        val verifiedSummary = TransferNotificationHelper.formatSuccessSummary(
            fileCount = 3,
            totalBytes = 10L * 1024L * 1024L,
            averageSpeedBytesPerSec = 5L * 1024L * 1024L,
            verifiedSha256 = true
        )
        assertTrue(verifiedSummary.contains("3 file"))
        assertTrue(verifiedSummary.contains("SHA-256 & AES-256-GCM terverifikasi"))

        val unverifiedSummary = TransferNotificationHelper.formatSuccessSummary(
            fileCount = 1,
            totalBytes = 2048L,
            averageSpeedBytesPerSec = 1024L,
            verifiedSha256 = false
        )
        assertTrue(unverifiedSummary.contains("1 file"))
        assertTrue(unverifiedSummary.contains("Selesai"))
    }

    @Test
    fun formatFailureTitle_distinguishesFailureAndCancellation() {
        assertEquals(
            "Pengiriman File Gagal",
            TransferNotificationHelper.formatFailureTitle(TransferMode.SENDING, wasCancelled = false)
        )
        assertEquals(
            "Pengiriman File Dibatalkan",
            TransferNotificationHelper.formatFailureTitle(TransferMode.SENDING, wasCancelled = true)
        )
        assertEquals(
            "Penerimaan File Gagal",
            TransferNotificationHelper.formatFailureTitle(TransferMode.RECEIVING, wasCancelled = false)
        )
        assertEquals(
            "Penerimaan File Dibatalkan",
            TransferNotificationHelper.formatFailureTitle(TransferMode.RECEIVING, wasCancelled = true)
        )
    }
}
