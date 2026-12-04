package com.example.core.transfer

import com.example.data.local.TransferDirection
import com.example.data.local.TransferRecordEntity
import com.example.data.local.TransferStatus
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class DailyTransferVolume(
    val dayStartMillis: Long,
    val shortLabel: String,
    val fullDateLabel: String,
    val sentBytes: Long,
    val receivedBytes: Long
) {
    val totalBytes: Long
        get() = sentBytes + receivedBytes
}

data class WeeklyVolumeSummary(
    val days: List<DailyTransferVolume>,
    val totalSentBytes: Long,
    val totalReceivedBytes: Long,
    val maxDayBytes: Long
)

object WeeklyTransferStatsCalculator {
    private val INDONESIAN_LOCALE = Locale.forLanguageTag("id-ID")

    fun computeLast7Days(
        records: List<TransferRecordEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): WeeklyVolumeSummary {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayStart = cal.timeInMillis

        val dayStarts = LongArray(7) { offsetIndex ->
            val dayCal = Calendar.getInstance(timeZone).apply {
                timeInMillis = todayStart
                add(Calendar.DAY_OF_YEAR, offsetIndex - 6)
            }
            dayCal.timeInMillis
        }

        val sentPerDay = LongArray(7)
        val receivedPerDay = LongArray(7)
        val tomorrowStart = Calendar.getInstance(timeZone).apply {
            timeInMillis = todayStart
            add(Calendar.DAY_OF_YEAR, 1)
        }.timeInMillis

        records.forEach { record ->
            if (record.status != TransferStatus.COMPLETED.name) return@forEach
            val ts = record.timestamp
            if (ts < dayStarts[0] || ts >= tomorrowStart) return@forEach

            var bucketIdx = 6
            for (i in 0 until 6) {
                if (ts >= dayStarts[i] && ts < dayStarts[i + 1]) {
                    bucketIdx = i
                    break
                }
            }
            val size = record.fileSizeBytes.coerceAtLeast(0L)
            when (record.direction) {
                TransferDirection.SENT.name -> sentPerDay[bucketIdx] += size
                TransferDirection.RECEIVED.name -> receivedPerDay[bucketIdx] += size
            }
        }

        val shortFormatter = SimpleDateFormat("EEE", INDONESIAN_LOCALE).apply {
            this.timeZone = timeZone
        }
        val fullFormatter = SimpleDateFormat("EEE, dd MMM", INDONESIAN_LOCALE).apply {
            this.timeZone = timeZone
        }

        val days = List(7) { idx ->
            val dayMillis = dayStarts[idx]
            val shortLabel = if (idx == 6) {
                "Hari Ini"
            } else {
                shortFormatter.format(Date(dayMillis)).replace(".", "").take(3)
            }
            DailyTransferVolume(
                dayStartMillis = dayMillis,
                shortLabel = shortLabel,
                fullDateLabel = fullFormatter.format(Date(dayMillis)),
                sentBytes = sentPerDay[idx],
                receivedBytes = receivedPerDay[idx]
            )
        }

        val totalSent = days.sumOf { it.sentBytes }
        val totalReceived = days.sumOf { it.receivedBytes }
        val maxDayBytes = days.maxOfOrNull { maxOf(it.sentBytes, it.receivedBytes) } ?: 0L

        return WeeklyVolumeSummary(
            days = days,
            totalSentBytes = totalSent,
            totalReceivedBytes = totalReceived,
            maxDayBytes = maxDayBytes
        )
    }

    fun formatCompactAxisBytes(bytes: Long): String {
        if (bytes <= 0L) return "0"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) {
            return if (mb >= 10.0) {
                String.format(Locale.US, "%.0f MB", mb)
            } else {
                String.format(Locale.US, "%.1f MB", mb)
            }
        }
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.1f GB", gb)
    }
}
