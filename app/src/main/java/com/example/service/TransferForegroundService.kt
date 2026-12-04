package com.example.service

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import com.example.KilatDropApplication

class TransferForegroundService : Service() {

    companion object {
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_BODY = "extra_body"
        private const val EXTRA_PROGRESS = "extra_progress"
        private const val ACTION_STOP = "com.example.action.STOP_TRANSFER_SERVICE"
        private const val ACTION_CANCEL_TRANSFER = "com.example.action.CANCEL_TRANSFER_FROM_NOTIF"

        fun startOrUpdate(
            context: Context,
            title: String,
            body: String,
            progressPercent: Int = -1
        ) {
            val intent = Intent(context, TransferForegroundService::class.java).apply {
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_BODY, body)
                putExtra(EXTRA_PROGRESS, progressPercent)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, TransferForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.stopService(intent) }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_CANCEL_TRANSFER -> {
                (application as? KilatDropApplication)?.transferEngine?.cancelActiveTransfer()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }

        val title = intent?.getStringExtra(EXTRA_TITLE) ?: "BOTsDrop Aktif"
        val body = intent?.getStringExtra(EXTRA_BODY) ?: "Transfer Wi-Fi Direct terenkripsi berjalan"
        val progressPercent = intent?.getIntExtra(EXTRA_PROGRESS, -1) ?: -1

        val cancelIntent = Intent(this, TransferForegroundService::class.java).apply {
            action = ACTION_CANCEL_TRANSFER
        }
        val cancelPendingIntent = PendingIntent.getService(
            this,
            301,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = TransferNotificationHelper.buildProgressNotification(
            context = this,
            title = title,
            body = body,
            progressPercent = progressPercent,
            cancelPendingIntent = cancelPendingIntent
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                TransferNotificationHelper.PROGRESS_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(TransferNotificationHelper.PROGRESS_NOTIFICATION_ID, notification)
        }
        return START_NOT_STICKY
    }
}
