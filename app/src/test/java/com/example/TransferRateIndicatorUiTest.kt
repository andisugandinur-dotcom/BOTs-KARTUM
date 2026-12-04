package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.core.transfer.OnlineTransferMode
import com.example.core.transfer.OnlineTransferPhase
import com.example.core.transfer.TransferMode
import com.example.core.transfer.TransferPhase
import com.example.ui.components.OnlineTransferStatusCard
import com.example.ui.components.TransferProgressCard
import com.example.ui.theme.KilatDropTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TransferRateIndicatorUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `wifi direct active transfer card displays real-time transfer rate sparkline and peak`() {
        val currentBytesPerSec = (12.5 * 1024.0 * 1024.0).toLong()
        val peakBytesPerSec = 15L * 1024L * 1024L
        val phase = TransferPhase.Transferring(
            mode = TransferMode.SENDING,
            peerName = "Pixel 9 Pro",
            sasCode = "482-910",
            currentFileName = "video_4k.mp4",
            currentFileIndex = 1,
            totalFiles = 2,
            currentFileBytes = 25L * 1024L * 1024L,
            currentFileTotalBytes = 50L * 1024L * 1024L,
            totalBytesTransferred = 25L * 1024L * 1024L,
            totalBatchBytes = 100L * 1024L * 1024L,
            speedBytesPerSec = currentBytesPerSec,
            etaSeconds = 6L,
            peakSpeedBytesPerSec = peakBytesPerSec
        )

        composeRule.setContent {
            KilatDropTheme {
                TransferProgressCard(
                    phase = phase,
                    onCancel = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("real_time_transfer_rate_indicator").assertIsDisplayed()
        composeRule.onNodeWithTag("transfer_speed_text").assertTextEquals("12.5 MB/s")
        composeRule.onNodeWithTag("transfer_rate_sparkline").assertIsDisplayed()
        composeRule.onNodeWithTag("transfer_eta_text").assertTextEquals("6 dtk")
        composeRule.onNodeWithText("Puncak 15.0 MB/s").assertIsDisplayed()
    }

    @Test
    fun `online transfer status card displays real-time transfer rate indicator during upload`() {
        val speedBytesPerSec = (3.5 * 1024.0 * 1024.0).toLong()
        val phase = OnlineTransferPhase.Transferring(
            mode = OnlineTransferMode.UPLOAD,
            currentFileName = "arsip_proyek.zip",
            currentFileIndex = 1,
            totalFiles = 1,
            bytesTransferred = 7L * 1024L * 1024L,
            totalBytes = 14L * 1024L * 1024L,
            speedBytesPerSec = speedBytesPerSec,
            targetLabel = "upload.example.com",
            etaSeconds = 2L,
            peakSpeedBytesPerSec = 4L * 1024L * 1024L
        )

        composeRule.setContent {
            KilatDropTheme {
                OnlineTransferStatusCard(
                    phase = phase,
                    onCancel = {},
                    onDismiss = {},
                    onCopyUrl = {},
                    onOpenSavedFile = { _, _ -> }
                )
            }
        }

        composeRule.onNodeWithTag("online_real_time_transfer_rate_indicator").assertIsDisplayed()
        composeRule.onNodeWithTag("online_transfer_speed_text").assertTextEquals("3.5 MB/s")
        composeRule.onNodeWithTag("online_transfer_rate_sparkline").assertIsDisplayed()
        composeRule.onNodeWithTag("online_transfer_eta_text").assertTextEquals("2 dtk")
        composeRule.onNodeWithText("Puncak 4.0 MB/s").assertIsDisplayed()
    }
}
