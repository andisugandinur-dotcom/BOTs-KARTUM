package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.core.transfer.FormatUtils
import com.example.core.transfer.TransferMode
import com.example.core.transfer.TransferPhase

/**
 * Komponen progress bar real-time dengan animasi pegas halus, efek kilau aktif,
 * persentase langsung, kecepatan (MB/s), dan estimasi waktu selesai (ETA).
 */
@Composable
fun RealTimeTransferProgressBar(
    transferredBytes: Long,
    totalBytes: Long,
    label: String,
    accentStart: Color = MaterialTheme.colorScheme.primary,
    accentEnd: Color = MaterialTheme.colorScheme.secondary,
    barHeight: Dp = 12.dp,
    modifier: Modifier = Modifier
) {
    val targetFraction = FormatUtils.progressFraction(transferredBytes, totalBytes)
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "transfer_progress_fraction"
    )
    val percent = FormatUtils.progressPercent(transferredBytes, totalBytes)

    val shimmerTransition = rememberInfiniteTransition(label = "progress_shimmer")
    val shimmerOffset by shimmerTransition.animateFloat(
        initialValue = -0.3f,
        targetValue = 1.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_x"
    )

    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val highlightColor = Color.White.copy(alpha = 0.28f)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "$percent%",
                style = MaterialTheme.typography.labelMedium,
                color = accentStart,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .testTag("transfer_percentage_text")
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight)
                .clip(RoundedCornerShape(999.dp))
        ) {
            val corner = CornerRadius(size.height / 2f, size.height / 2f)
            drawRoundRect(
                color = trackColor,
                size = size,
                cornerRadius = corner
            )

            val fillWidth = (size.width * animatedFraction).coerceIn(0f, size.width)
            if (fillWidth > 0f) {
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(accentStart, accentEnd),
                        startX = 0f,
                        endX = fillWidth.coerceAtLeast(1f)
                    ),
                    size = Size(fillWidth, size.height),
                    cornerRadius = corner
                )

                // Shimmer sweep inside active progress bar
                val shimmerCenter = fillWidth * shimmerOffset
                val shimmerSpan = (fillWidth * 0.35f).coerceAtLeast(24.dp.toPx())
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, highlightColor, Color.Transparent),
                        startX = shimmerCenter - shimmerSpan,
                        endX = shimmerCenter + shimmerSpan
                    ),
                    topLeft = Offset.Zero,
                    size = Size(fillWidth, size.height),
                    cornerRadius = corner
                )
            }
        }
    }
}

@Composable
fun TransferProgressCard(
    phase: TransferPhase,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onResumeNow: (() -> Unit)? = null,
    onOpenSavedFile: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (phase is TransferPhase.Idle) return

    when (phase) {
        is TransferPhase.WaitingForPeer,
        is TransferPhase.ConnectingSocket,
        is TransferPhase.Handshaking -> {
            val title = when (phase) {
                is TransferPhase.WaitingForPeer -> "Menunggu Koneksi Pengirim..."
                is TransferPhase.ConnectingSocket -> "Membuka Jalur Soket Wi-Fi Direct..."
                is TransferPhase.Handshaking -> "Negosiasi Kunci ECDH P-256..."
            }
            val subtitle = when (phase) {
                is TransferPhase.WaitingForPeer -> "Perangkat siap menerima transfer terenkripsi AES-256-GCM."
                is TransferPhase.ConnectingSocket -> "Menghubungkan jalur TCP langsung berkecepatan tinggi."
                is TransferPhase.Handshaking -> "Menghasilkan kunci sesi sementara dan kode verifikasi SAS."
            }
            Surface(
                modifier = modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "Keamanan ECDH",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(MaterialTheme.shapes.small)
                    )
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .align(Alignment.End)
                            .minimumInteractiveComponentSize()
                            .testTag("cancel_transfer_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Cancel,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text("Batalkan", modifier = Modifier.padding(start = 6.dp))
                    }
                }
            }
        }

        is TransferPhase.Transferring -> {
            val directionLabel = if (phase.mode == TransferMode.SENDING) "Mengirim ke" else "Menerima dari"

            Surface(
                modifier = modifier
                    .fillMaxWidth()
                    .testTag("transfer_progress_card"),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TransferCircularProgressIndicator(
                            transferredBytes = phase.currentFileBytes,
                            totalBytes = phase.currentFileTotalBytes,
                            size = 72.dp,
                            strokeWidth = 6.dp,
                            accentStart = MaterialTheme.colorScheme.primary,
                            accentEnd = MaterialTheme.colorScheme.secondary,
                            subLabel = if (phase.totalFiles > 1) "${phase.currentFileIndex}/${phase.totalFiles}" else null
                        )

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "$directionLabel ${phase.peerName}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.VerifiedUser,
                                            contentDescription = "Kode SAS",
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = "PIN ${phase.sasCode}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "Berkas ${phase.currentFileIndex} dari ${phase.totalFiles}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${FormatUtils.formatBytes(phase.currentFileBytes)} / ${FormatUtils.formatBytes(phase.currentFileTotalBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    // Progress bar berkas yang sedang dikirim/diterima
                    RealTimeTransferProgressBar(
                        transferredBytes = phase.currentFileBytes,
                        totalBytes = phase.currentFileTotalBytes,
                        label = phase.currentFileName,
                        barHeight = 12.dp,
                        modifier = Modifier.testTag("current_file_progress_bar")
                    )

                    // Progress bar total batch jika lebih dari 1 berkas
                    if (phase.totalFiles > 1) {
                        RealTimeTransferProgressBar(
                            transferredBytes = phase.totalBytesTransferred,
                            totalBytes = phase.totalBatchBytes,
                            label = "Total Keseluruhan (${phase.totalFiles} berkas)",
                            accentStart = MaterialTheme.colorScheme.secondary,
                            accentEnd = MaterialTheme.colorScheme.primary,
                            barHeight = 8.dp,
                            modifier = Modifier.testTag("batch_progress_bar")
                        )
                    }

                    // Indikator Laju Transfer Real-Time (MB/s, Sparkline, Puncak, Volume, ETA)
                    RealTimeTransferRateIndicator(
                        speedBytesPerSec = phase.speedBytesPerSec,
                        transferredBytes = phase.totalBytesTransferred,
                        totalBytes = phase.totalBatchBytes,
                        etaSeconds = phase.etaSeconds,
                        peakSpeedBytesPerSec = phase.peakSpeedBytesPerSec,
                        accentColor = MaterialTheme.colorScheme.primary,
                        secondaryColor = MaterialTheme.colorScheme.secondary,
                        containerTestTag = "real_time_transfer_rate_indicator",
                        speedTestTag = "transfer_speed_text",
                        etaTestTag = "transfer_eta_text",
                        sparklineTestTag = "transfer_rate_sparkline"
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Enkripsi AES-256-GCM aktif",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            if (phase.bandwidthLimitBytesPerSec > 0L) {
                                Text(
                                    text = "Pembatas kecepatan: ${FormatUtils.formatSpeed(phase.bandwidthLimitBytesPerSec)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.testTag("active_throttle_badge")
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onCancel,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("cancel_transfer_button")
                        ) {
                            Text("Batalkan")
                        }
                    }
                }
            }
        }

        is TransferPhase.Completed -> {
            Surface(
                modifier = modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.secondaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Transfer selesai",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(28.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (phase.mode == TransferMode.SENDING) {
                                    "Pengiriman Selesai & Terverifikasi"
                                } else {
                                    "File Diterima dengan Aman"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${phase.fileCount} file (${FormatUtils.formatBytes(phase.totalBytes)}) • Rata-rata ${FormatUtils.formatSpeed(phase.averageSpeedBytesPerSec)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (phase.verifiedSha256) {
                                    "Integritas SHA-256 & AES-256-GCM cocok 100%"
                                } else {
                                    "Transfer selesai"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (phase.lastSavedUri != null && onOpenSavedFile != null) {
                            Button(
                                onClick = onOpenSavedFile,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier
                                    .padding(end = 8.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("open_saved_file_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text("Buka File", modifier = Modifier.padding(start = 6.dp))
                            }
                        }
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("dismiss_result_button")
                        ) {
                            Text("Selesai")
                        }
                    }
                }
            }
        }

        is TransferPhase.Failed -> {
            Surface(
                modifier = modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.errorContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = "Galat transfer",
                        tint = MaterialTheme.colorScheme.error
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Transfer Dihentikan",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = phase.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("dismiss_error_button")
                        ) {
                            Text("Tutup")
                        }
                    }
                }
            }
        }

        is TransferPhase.PausedWaitingReconnect -> {
            val actionLabel = if (phase.mode == TransferMode.SENDING) {
                "Pengiriman Terjeda • Auto-Resume"
            } else {
                "Penerimaan Terjeda • Auto-Resume"
            }
            Surface(
                modifier = modifier
                    .fillMaxWidth()
                    .testTag("paused_reconnect_card"),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.tertiaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = "Menyambung ulang otomatis",
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = actionLabel,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${phase.peerName} • Percobaan ${phase.attempt}/${phase.maxAttempts}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("resume_attempt_text")
                            )
                        }
                    }

                    RealTimeTransferProgressBar(
                        transferredBytes = phase.totalBytesTransferred,
                        totalBytes = phase.totalBatchBytes.coerceAtLeast(1L),
                        label = "${phase.currentFileName} (${phase.currentFileIndex}/${phase.totalFiles}) — ${FormatUtils.formatBytes(phase.totalBytesTransferred)} tersimpan",
                        accentStart = MaterialTheme.colorScheme.tertiary,
                        accentEnd = MaterialTheme.colorScheme.primary,
                        barHeight = 10.dp,
                        modifier = Modifier.testTag("paused_progress_bar")
                    )

                    Text(
                        text = phase.reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    LinearProgressIndicator(
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(MaterialTheme.shapes.small)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onCancel,
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("cancel_resume_button")
                        ) {
                            Text("Batalkan")
                        }
                        if (onResumeNow != null) {
                            Button(
                                onClick = onResumeNow,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.tertiary,
                                    contentColor = MaterialTheme.colorScheme.onTertiary
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("resume_now_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text("Lanjutkan Sekarang", modifier = Modifier.padding(start = 6.dp))
                            }
                        }
                    }
                }
            }
        }

        is TransferPhase.AwaitingSasConfirmation -> Unit
    }
}
