package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.transfer.FormatUtils

/**
 * Indikator kecepatan transfer real-time (KB/s, MB/s, GB/s) lengkap dengan
 * grafik mini (sparkline) riwayat sampel langsung, kecepatan puncak, volume data, dan ETA.
 */
@Composable
fun RealTimeTransferRateIndicator(
    speedBytesPerSec: Long,
    transferredBytes: Long,
    totalBytes: Long,
    etaSeconds: Long = 0L,
    peakSpeedBytesPerSec: Long = 0L,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    secondaryColor: Color = MaterialTheme.colorScheme.secondary,
    containerTestTag: String = "real_time_transfer_rate_indicator",
    speedTestTag: String = "transfer_speed_text",
    etaTestTag: String = "transfer_eta_text",
    sparklineTestTag: String = "transfer_rate_sparkline",
    modifier: Modifier = Modifier
) {
    val samples = remember { mutableStateListOf<Long>() }
    LaunchedEffect(speedBytesPerSec, transferredBytes) {
        if (samples.isEmpty() || speedBytesPerSec > 0L || transferredBytes > 0L) {
            samples.add(speedBytesPerSec.coerceAtLeast(0L))
            if (samples.size > 24) {
                samples.removeAt(0)
            }
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "live_rate_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "live_dot_alpha"
    )

    val formattedSpeed = FormatUtils.formatSpeed(speedBytesPerSec)
    val effectivePeak = maxOf(peakSpeedBytesPerSec, speedBytesPerSec)

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag(containerTestTag)
            .semantics(mergeDescendants = false) {
                contentDescription = "Kecepatan transfer saat ini $formattedSpeed"
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .alpha(if (speedBytesPerSec > 0L) pulseAlpha else 0.5f)
                                .background(secondaryColor)
                        )
                        Text(
                            text = "LAJU TRANSFER REAL-TIME",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = "Kecepatan transfer",
                            tint = accentColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = formattedSpeed,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = accentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag(speedTestTag)
                        )
                    }
                }

                TransferRateSparkline(
                    samples = samples,
                    lineColor = accentColor,
                    modifier = Modifier
                        .width(104.dp)
                        .height(38.dp)
                        .testTag(sparklineTestTag)
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${FormatUtils.formatBytes(transferredBytes)} / ${FormatUtils.formatBytes(totalBytes)}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (effectivePeak > 0L) {
                    Text(
                        text = "Puncak ${FormatUtils.formatSpeed(effectivePeak)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = "Estimasi sisa waktu",
                        tint = secondaryColor,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = FormatUtils.formatEta(etaSeconds),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = secondaryColor,
                        modifier = Modifier.testTag(etaTestTag)
                    )
                }
            }
        }
    }
}

@Composable
private fun TransferRateSparkline(
    samples: List<Long>,
    lineColor: Color,
    modifier: Modifier = Modifier
) {
    val baselineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val padY = 4.dp.toPx()
        val usableH = (h - padY * 2f).coerceAtLeast(1f)

        drawLine(
            color = baselineColor,
            start = Offset(0f, h - padY),
            end = Offset(w, h - padY),
            strokeWidth = 1.dp.toPx()
        )

        val pointsList = if (samples.isEmpty()) listOf(0L) else samples
        val maxVal = (pointsList.maxOrNull() ?: 0L).coerceAtLeast(1L).toFloat()
        val count = pointsList.size
        val stepX = if (count <= 1) w else w / (count - 1).toFloat()

        val coords = pointsList.mapIndexed { idx, value ->
            val x = if (count <= 1) w else idx * stepX
            val ratio = (value.toFloat() / maxVal).coerceIn(0f, 1f)
            val y = (h - padY) - (ratio * usableH)
            Offset(x, y)
        }

        if (coords.size >= 2) {
            val strokePath = Path().apply {
                moveTo(coords.first().x, coords.first().y)
                for (i in 1 until coords.size) {
                    lineTo(coords[i].x, coords[i].y)
                }
            }
            val fillPath = Path().apply {
                moveTo(coords.first().x, h - padY)
                coords.forEach { pt -> lineTo(pt.x, pt.y) }
                lineTo(coords.last().x, h - padY)
                close()
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent),
                    startY = 0f,
                    endY = h
                )
            )
            drawPath(
                path = strokePath,
                color = lineColor,
                style = Stroke(
                    width = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }

        val last = coords.last()
        drawCircle(
            color = lineColor.copy(alpha = 0.25f),
            radius = 5.dp.toPx(),
            center = last
        )
        drawCircle(
            color = lineColor,
            radius = 2.5.dp.toPx(),
            center = last
        )
    }
}
