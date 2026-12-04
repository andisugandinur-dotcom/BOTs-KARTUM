package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.ROUTE_HISTORY
import com.example.core.transfer.FormatUtils
import com.example.core.transfer.TransferMode

object TransferNotificationHelper {

    const val PROGRESS_CHANNEL_ID = "kilatdrop_transfer_channel"
    const val RESULT_CHANNEL_ID = "kilatdrop_result_channel"
    const val PROGRESS_NOTIFICATION_ID = 4102
    const val EXTRA_TARGET_ROUTE = "extra_target_route"

    private const val BASE_RESULT_NOTIFICATION_ID = 4200

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        if (manager.getNotificationChannel(PROGRESS_CHANNEL_ID) == null) {
            val progressChannel = NotificationChannel(
                PROGRESS_CHANNEL_ID,
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            manager.createNotificationChannel(progressChannel)
        }

        if (manager.getNotificationChannel(RESULT_CHANNEL_ID) == null) {
            val resultChannel = NotificationChannel(
                RESULT_CHANNEL_ID,
                context.getString(R.string.notification_result_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notification_result_channel_desc)
                enableVibration(true)
            }
            manager.createNotificationChannel(resultChannel)
        }
    }

    fun buildProgressNotification(
        context: Context,
        title: String,
        body: String,
        progressPercent: Int,
        cancelPendingIntent: PendingIntent
    ): Notification {
        ensureChannels(context)
        val openAppIntent = PendingIntent.getActivity(
            context,
            100,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val indeterminate = progressPercent !in 0..100
        return NotificationCompat.Builder(context, PROGRESS_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progressPercent.coerceIn(0, 100), indeterminate)
            .setContentIntent(openAppIntent)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Batalkan",
                cancelPendingIntent
            )
            .build()
    }

    fun notifyTransferSuccess(
        context: Context,
        mode: TransferMode,
        peerName: String,
        fileCount: Int,
        totalBytes: Long,
        averageSpeedBytesPerSec: Long,
        verifiedSha256: Boolean,
        lastSavedUri: Uri? = null,
        lastSavedMimeType: String? = null
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val title = formatSuccessTitle(mode, peerName)
        val summary = formatSuccessSummary(
            fileCount = fileCount,
            totalBytes = totalBytes,
            averageSpeedBytesPerSec = averageSpeedBytesPerSec,
            verifiedSha256 = verifiedSha256
        )

        val openHistoryIntent = PendingIntent.getActivity(
            context,
            201,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_TARGET_ROUTE, ROUTE_HISTORY)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, RESULT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(summary))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openHistoryIntent)

        if (mode == TransferMode.RECEIVING && lastSavedUri != null) {
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(lastSavedUri, lastSavedMimeType ?: "*/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val openFilePending = PendingIntent.getActivity(
                context,
                202,
                Intent.createChooser(viewIntent, "Buka file"),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                android.R.drawable.ic_menu_view,
                "Buka File",
                openFilePending
            )
        }

        val notificationId = BASE_RESULT_NOTIFICATION_ID + ((System.currentTimeMillis() % 500).toInt())
        manager.notify(notificationId, builder.build())
    }

    fun notifyTransferFailure(
        context: Context,
        mode: TransferMode,
        reason: String,
        wasCancelled: Boolean
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val title = formatFailureTitle(mode, wasCancelled)
        val openHistoryIntent = PendingIntent.getActivity(
            context,
            203,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_TARGET_ROUTE, ROUTE_HISTORY)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, RESULT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(title)
            .setContentText(reason)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reason))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openHistoryIntent)
            .build()

        val notificationId = BASE_RESULT_NOTIFICATION_ID + ((System.currentTimeMillis() % 500).toInt())
        manager.notify(notificationId, notification)
    }

    fun formatSuccessTitle(mode: TransferMode, peerName: String): String {
        val action = if (mode == TransferMode.SENDING) "Pengiriman Berhasil" else "File Diterima"
        return "$action • $peerName"
    }

    fun formatSuccessSummary(
        fileCount: Int,
        totalBytes: Long,
        averageSpeedBytesPerSec: Long,
        verifiedSha256: Boolean
    ): String {
        val verifyLabel = if (verifiedSha256) "SHA-256 & AES-256-GCM terverifikasi" else "Selesai"
        return "$fileCount file (${FormatUtils.formatBytes(totalBytes)}) • ${FormatUtils.formatSpeed(averageSpeedBytesPerSec)} • $verifyLabel"
    }

    fun formatFailureTitle(mode: TransferMode, wasCancelled: Boolean): String {
        val action = if (mode == TransferMode.SENDING) "Pengiriman" else "Penerimaan"
        return if (wasCancelled) "$action File Dibatalkan" else "$action File Gagal"
    }
}
