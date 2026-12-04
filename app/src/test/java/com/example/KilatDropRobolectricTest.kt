package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.TransferDatabase
import com.example.data.local.TransferDirection
import com.example.data.local.TransferRecordEntity
import com.example.data.local.TransferStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class KilatDropRobolectricTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `navigation tabs render and switch screens cleanly`() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_send_tab").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_receive_tab").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_history_tab").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_settings_tab").assertIsDisplayed()

        // Transfer hub sub-menus (Wi-Fi Direct & Mode Cloud / Kirim Online)
        composeTestRule.onNodeWithTag("transfer_subtab_p2p").assertIsDisplayed()
        composeTestRule.onNodeWithTag("switch_to_online_send_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("transfer_subtab_cloud").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("upload_to_cloud_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("cloud_screen_list")
            .performScrollToNode(hasTestTag("online_server_url_input"))
        composeTestRule.onNodeWithTag("online_server_url_input").assertExists()
        composeTestRule.onNodeWithTag("start_online_upload_button").assertExists()
        composeTestRule.onNodeWithTag("cloud_screen_list")
            .performScrollToNode(hasTestTag("start_http_share_button"))
        composeTestRule.onNodeWithTag("start_http_share_button").assertExists()
        composeTestRule.onNodeWithTag("cloud_screen_list")
            .performScrollToNode(hasTestTag("online_download_url_input"))
        composeTestRule.onNodeWithTag("online_download_url_input").assertExists()

        // Clean TopAppBar with only BOTsDrop title & centered bottom QR scanner trigger
        composeTestRule.onNodeWithText("BOTsDrop").assertIsDisplayed()
        composeTestRule.onNodeWithTag("topbar_scan_qr_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("quick_menu_button").assertDoesNotExist()

        composeTestRule.onNodeWithTag("floating_scan_qr_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("qr_scanner_dialog").assertExists()
        composeTestRule.onNodeWithTag("close_qr_scanner_button").performClick()
        composeTestRule.waitForIdle()

        // Terima hub sub-menus (Mode Terima & Perangkat)
        composeTestRule.onNodeWithTag("nav_receive_tab").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("receive_subtab_mode").assertIsDisplayed()
        composeTestRule.onNodeWithTag("receive_subtab_devices").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Manajemen Perangkat P2P").assertIsDisplayed()
        composeTestRule.onNodeWithTag("scan_qr_devices_button")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("qr_scanner_dialog").assertExists()
        composeTestRule.onNodeWithTag("close_qr_scanner_button").performClick()
        composeTestRule.waitForIdle()

        // Riwayat sub-menus (Log Transfer & Statistik 7 Hari)
        composeTestRule.onNodeWithTag("nav_history_tab").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("history_subtab_logs").assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_status_filter_all").assertExists()
        composeTestRule.onNodeWithTag("history_status_filter_pending").assertExists()
        composeTestRule.onNodeWithTag("history_status_filter_completed").assertExists()
        composeTestRule.onNodeWithTag("history_status_filter_failed").assertExists()
        composeTestRule.onNodeWithTag("history_subtab_stats").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("weekly_volume_trend_card").assertExists()

        // Pengaturan grouped menu (including moved QR, dark mode, and shortcuts)
        composeTestRule.onNodeWithTag("nav_settings_tab").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_scan_qr_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("manual_theme_toggle_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("shortcut_cloud_hub").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_scan_qr_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("qr_scanner_dialog").assertExists()
        composeTestRule.onNodeWithTag("close_qr_scanner_button").performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun `room database persists and queries transfer records with status lifecycle`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, TransferDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.transferDao()
            val pendingId = dao.insertRecord(
                TransferRecordEntity(
                    fileName = "laporan_proyek.pdf",
                    fileSizeBytes = 2_450_000L,
                    mimeType = "application/pdf",
                    direction = TransferDirection.SENT.name,
                    peerDeviceName = "Pixel 9 Pro"
                )
            )
            val failedId = dao.insertRecord(
                TransferRecordEntity(
                    fileName = "video_demo.mp4",
                    fileSizeBytes = 12_000_000L,
                    mimeType = "video/mp4",
                    direction = TransferDirection.RECEIVED.name,
                    peerDeviceName = "Galaxy S25",
                    status = TransferStatus.PENDING.name
                )
            )

            assertEquals(2, dao.getRecordsByStatus(TransferStatus.PENDING.name).first().size)

            dao.updateRecordOutcome(
                id = pendingId,
                status = TransferStatus.COMPLETED.name,
                sha256Hash = "abcdef1234567890",
                averageSpeedBytesPerSec = 42_000_000L,
                localUri = "content://downloads/laporan_proyek.pdf",
                timestamp = 5000L
            )
            dao.updateRecordStatus(failedId, TransferStatus.FAILED.name)

            val completedRecords = dao.queryRecords(
                direction = null,
                query = "",
                status = TransferStatus.COMPLETED.name
            ).first()
            assertEquals(1, completedRecords.size)
            assertEquals("laporan_proyek.pdf", completedRecords.first().fileName)

            val failedRecords = dao.getRecordsByStatus(TransferStatus.FAILED.name).first()
            assertEquals(1, failedRecords.size)
            assertEquals("video_demo.mp4", failedRecords.first().fileName)
        } finally {
            db.close()
        }
    }
}
