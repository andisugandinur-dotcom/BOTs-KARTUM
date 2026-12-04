package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.transfer.FormatUtils

/**
 * Komponen UI yang dapat digunakan kembali (reusable) untuk menampilkan
 * Circular Progress Indicator beserta teks persentase (%) selama proses
 * transfer berkas berlangsung (baik Wi-Fi Direct, Cloud/Online, maupun Shared Vault).
 */
@Composable
fun TransferCircularProgressIndicator(
    progress: Float,
    modifier: Modifier = Modifier,
    size: Dp = 84.dp,
    strokeWidth: Dp = 7.dp,
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    accentStart: Color = MaterialTheme.colorScheme.primary,
    accentEnd: Color = MaterialTheme.colorScheme.secondary,
    progressBrush: Brush? = null,
    showPercentageText: Boolean = true,
    percentageTextStyle: TextStyle? = null,
    subLabel: String? = null,
    subLabelStyle: TextStyle? = null,
    centerContent: (@Composable () -> Unit)? = null
) {
    val isIndeterminate = progress < 0f

    // Animasi progres halus
    val animatedProgress by animateFloatAsState(
        targetValue = if (isIndeterminate) 0f else progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing),
        label = "circular_transfer_progress"
    )

    // Indeterminate infinite rotation & sweep
    val infiniteTransition = rememberInfiniteTransition(label = "circular_indeterminate_transition")
    val indeterminateRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "indeterminate_rotation"
    )
    val indeterminateSweep by infiniteTransition.animateFloat(
        initialValue = 40f,
        targetValue = 280f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "indeterminate_sweep"
    )

    val percent = (animatedProgress * 100).toInt().coerceIn(0, 100)

    val defaultTextStyle = if (size >= 80.dp) {
        MaterialTheme.typography.titleMedium.copy(
            fontWeight = FontWeight.Bold,
            fontFeatureSettings = "tnum"
        )
    } else if (size >= 56.dp) {
        MaterialTheme.typography.labelLarge.copy(
            fontWeight = FontWeight.Bold,
            fontFeatureSettings = "tnum"
        )
    } else {
        MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            fontFeatureSettings = "tnum"
        )
    }

    val finalTextStyle = percentageTextStyle ?: defaultTextStyle
    val finalSubStyle = subLabelStyle ?: MaterialTheme.typography.labelSmall.copy(
        fontSize = if (size >= 80.dp) 11.sp else 9.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Box(
        modifier = modifier
            .size(size)
            .testTag("transfer_circular_progress_indicator")
            .semantics(mergeDescendants = true) {
                contentDescription = if (isIndeterminate) {
                    "Sedang memproses transfer..."
                } else {
                    "Progres transfer $percent%"
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .size(size)
                .testTag("transfer_circular_canvas")
        ) {
            val strokePx = strokeWidth.toPx()
            val diameter = size.toPx() - strokePx
            val topLeft = Offset(strokePx / 2f, strokePx / 2f)
            val arcSize = Size(diameter, diameter)

            // Track background ring
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Active progress arc
            val effectiveBrush = progressBrush ?: Brush.sweepGradient(
                colors = listOf(accentStart, accentEnd, accentStart),
                center = center
            )

            if (isIndeterminate) {
                drawArc(
                    brush = effectiveBrush,
                    startAngle = indeterminateRotation,
                    sweepAngle = indeterminateSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            } else {
                val sweep = 360f * animatedProgress
                if (sweep > 0f) {
                    drawArc(
                        brush = effectiveBrush,
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }
            }
        }

        // Center Content (Percentage Text & optional subLabel or custom composable)
        if (centerContent != null) {
            centerContent()
        } else if (showPercentageText) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (isIndeterminate) {
                    Text(
                        text = "...",
                        style = finalTextStyle,
                        color = accentStart,
                        textAlign = TextAlign.Center
                    )
                } else if (percent >= 100 && size >= 60.dp) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Transfer selesai 100%",
                        tint = accentEnd,
                        modifier = Modifier.size((size * 0.4f).coerceAtLeast(18.dp))
                    )
                } else {
                    Text(
                        text = "$percent%",
                        style = finalTextStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("transfer_percentage_text")
                    )
                }

                if (!subLabel.isNullOrBlank() && size >= 72.dp) {
                    Text(
                        text = subLabel,
                        style = finalSubStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

/**
 * Overload yang menerima byte yang telah ditransfer dan total byte secara langsung.
 */
@Composable
fun TransferCircularProgressIndicator(
    transferredBytes: Long,
    totalBytes: Long,
    modifier: Modifier = Modifier,
    size: Dp = 84.dp,
    strokeWidth: Dp = 7.dp,
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    accentStart: Color = MaterialTheme.colorScheme.primary,
    accentEnd: Color = MaterialTheme.colorScheme.secondary,
    progressBrush: Brush? = null,
    showPercentageText: Boolean = true,
    percentageTextStyle: TextStyle? = null,
    subLabel: String? = null,
    subLabelStyle: TextStyle? = null,
    centerContent: (@Composable () -> Unit)? = null
) {
    val progressFraction = if (totalBytes > 0L) {
        (transferredBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
    } else {
        -1f // indeterminate
    }

    TransferCircularProgressIndicator(
        progress = progressFraction,
        modifier = modifier,
        size = size,
        strokeWidth = strokeWidth,
        trackColor = trackColor,
        accentStart = accentStart,
        accentEnd = accentEnd,
        progressBrush = progressBrush,
        showPercentageText = showPercentageText,
        percentageTextStyle = percentageTextStyle,
        subLabel = subLabel,
        subLabelStyle = subLabelStyle,
        centerContent = centerContent
    )
}

/**
 * Overload yang menerima nilai persentase bilangan bulat (0..100).
 */
@Composable
fun TransferCircularProgressIndicator(
    progressPercent: Int,
    modifier: Modifier = Modifier,
    size: Dp = 84.dp,
    strokeWidth: Dp = 7.dp,
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    accentStart: Color = MaterialTheme.colorScheme.primary,
    accentEnd: Color = MaterialTheme.colorScheme.secondary,
    progressBrush: Brush? = null,
    showPercentageText: Boolean = true,
    percentageTextStyle: TextStyle? = null,
    subLabel: String? = null,
    subLabelStyle: TextStyle? = null,
    centerContent: (@Composable () -> Unit)? = null
) {
    val fraction = if (progressPercent < 0) -1f else (progressPercent / 100f).coerceIn(0f, 1f)
    TransferCircularProgressIndicator(
        progress = fraction,
        modifier = modifier,
        size = size,
        strokeWidth = strokeWidth,
        trackColor = trackColor,
        accentStart = accentStart,
        accentEnd = accentEnd,
        progressBrush = progressBrush,
        showPercentageText = showPercentageText,
        percentageTextStyle = percentageTextStyle,
        subLabel = subLabel,
        subLabelStyle = subLabelStyle,
        centerContent = centerContent
    )
}

/**
 * Varian lencana kompak (badge) yang ideal untuk disematkan di dalam daftar berkas
 * atau card yang berukuran kecil.
 */
@Composable
fun TransferCircularProgressBadge(
    progressPercent: Int,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    strokeWidth: Dp = 4.dp,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    TransferCircularProgressIndicator(
        progressPercent = progressPercent,
        size = size,
        strokeWidth = strokeWidth,
        accentStart = accentColor,
        accentEnd = accentColor,
        modifier = modifier.testTag("transfer_circular_badge")
    )
}

/**
 * Baris informasi transfer lengkap dengan Circular Progress Indicator di sisi samping,
 * nama berkas, volume data ditransfer, dan estimasi/laju transfer.
 */
@Composable
fun TransferCircularProgressRow(
    fileName: String,
    transferredBytes: Long,
    totalBytes: Long,
    speedBytesPerSec: Long = 0L,
    isSending: Boolean = true,
    modifier: Modifier = Modifier,
    indicatorSize: Dp = 68.dp,
    accentStart: Color = MaterialTheme.colorScheme.primary,
    accentEnd: Color = MaterialTheme.colorScheme.secondary
) {
    val speedText = if (speedBytesPerSec > 0L) FormatUtils.formatSpeed(speedBytesPerSec) else ""

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            TransferCircularProgressIndicator(
                transferredBytes = transferredBytes,
                totalBytes = totalBytes,
                size = indicatorSize,
                strokeWidth = 6.dp,
                accentStart = accentStart,
                accentEnd = accentEnd,
                subLabel = if (speedText.isNotBlank()) speedText else null
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (isSending) Icons.Rounded.FileUpload else Icons.Rounded.FileDownload,
                        contentDescription = if (isSending) "Mengirim" else "Menerima",
                        tint = accentStart,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (isSending) "Sedang Mengirim..." else "Sedang Menerima...",
                        style = MaterialTheme.typography.labelSmall,
                        color = accentStart,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Text(
                    text = fileName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${FormatUtils.formatBytes(transferredBytes)} / ${FormatUtils.formatBytes(totalBytes)}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (speedBytesPerSec > 0L) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Speed,
                                contentDescription = null,
                                tint = accentEnd,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = speedText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = accentEnd
                            )
                        }
                    }
                }
            }
        }
    }
}
