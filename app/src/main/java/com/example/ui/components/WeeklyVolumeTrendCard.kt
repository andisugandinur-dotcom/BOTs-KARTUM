package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.transfer.DailyTransferVolume
import com.example.core.transfer.FormatUtils
import com.example.core.transfer.WeeklyTransferStatsCalculator
import com.example.core.transfer.WeeklyVolumeSummary

private enum class TrendChartMode(val label: String) {
    AREA_CURVE("Kurva"),
    GROUPED_BAR("Batang")
}

@Composable
fun WeeklyVolumeTrendCard(
    summary: WeeklyVolumeSummary,
    modifier: Modifier = Modifier
) {
    var chartMode by remember { mutableStateOf(TrendChartMode.AREA_CURVE) }
    var selectedDayIndex by remember(summary.days.size) {
        mutableIntStateOf((summary.days.size - 1).coerceAtLeast(0))
    }

    val revealProgress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "chart_reveal"
    )

    val sentColor = MaterialTheme.colorScheme.primary
    val receivedColor = MaterialTheme.colorScheme.secondary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val crosshairColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainer

    val selectedDay: DailyTransferVolume? = summary.days.getOrNull(selectedDayIndex)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("weekly_volume_trend_card"),
        shape = MaterialTheme.shapes.large,
        color = surfaceColor.copy(alpha = 0.82f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + chart mode toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.TrendingUp,
                        contentDescription = null,
                        tint = sentColor
                    )
                    Column {
                        Text(
                            text = "Tren Volume 7 Hari Terakhir",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Data terkirim vs diterima per hari",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = chartMode == TrendChartMode.AREA_CURVE,
                        onClick = { chartMode = TrendChartMode.AREA_CURVE },
                        label = { Text(TrendChartMode.AREA_CURVE.label) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.ShowChart,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("chart_mode_curve")
                    )
                    FilterChip(
                        selected = chartMode == TrendChartMode.GROUPED_BAR,
                        onClick = { chartMode = TrendChartMode.GROUPED_BAR },
                        label = { Text(TrendChartMode.GROUPED_BAR.label) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.BarChart,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("chart_mode_bar")
                    )
                }
            }

            // Legend + Weekly Totals
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SeriesSummaryPill(
                    label = "Terkirim (7h)",
                    value = FormatUtils.formatBytes(summary.totalSentBytes),
                    dotColor = sentColor,
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.weight(1f)
                )
                SeriesSummaryPill(
                    label = "Diterima (7h)",
                    value = FormatUtils.formatBytes(summary.totalReceivedBytes),
                    dotColor = receivedColor,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.weight(1f)
                )
            }

            // Interactive Native Chart Canvas + Y-axis labels
            val scaleMax = summary.maxDayBytes.coerceAtLeast(1024L)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Y-Axis Scale Column
                Column(
                    modifier = Modifier.height(156.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = if (summary.maxDayBytes == 0L) "1 MB" else WeeklyTransferStatsCalculator.formatCompactAxisBytes(scaleMax),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (summary.maxDayBytes == 0L) "512 KB" else WeeklyTransferStatsCalculator.formatCompactAxisBytes(scaleMax / 2L),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "0",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Box(modifier = Modifier.weight(1f)) {
                    val effectiveMax = if (summary.maxDayBytes == 0L) 1L else summary.maxDayBytes
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(156.dp)
                            .pointerInput(summary.days) {
                                detectTapGestures { offset ->
                                    if (summary.days.isNotEmpty() && size.width > 0) {
                                        val colWidth = size.width.toFloat() / summary.days.size
                                        val tapped = (offset.x / colWidth).toInt().coerceIn(0, summary.days.lastIndex)
                                        selectedDayIndex = tapped
                                    }
                                }
                            }
                            .testTag("weekly_volume_canvas")
                    ) {
                        val chartW = size.width
                        val chartH = size.height
                        val topPad = 10.dp.toPx()
                        val bottomPad = 10.dp.toPx()
                        val usableH = (chartH - topPad - bottomPad).coerceAtLeast(1f)

                        // Dashed horizontal grid lines (100%, 50%, 0%)
                        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                        listOf(0f, 0.5f, 1f).forEach { ratio ->
                            val y = topPad + usableH * ratio
                            drawLine(
                                color = gridColor.copy(alpha = 0.65f),
                                start = Offset(0f, y),
                                end = Offset(chartW, y),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = if (ratio == 1f) null else dashEffect
                            )
                        }

                        val count = summary.days.size
                        if (count == 0) return@Canvas
                        val slotWidth = chartW / count

                        // Active Day Crosshair
                        val activeX = slotWidth * selectedDayIndex + slotWidth / 2f
                        drawLine(
                            color = crosshairColor,
                            start = Offset(activeX, topPad),
                            end = Offset(activeX, topPad + usableH),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = dashEffect
                        )

                        if (chartMode == TrendChartMode.AREA_CURVE) {
                            fun buildPoints(selector: (DailyTransferVolume) -> Long): List<Offset> {
                                return summary.days.mapIndexed { idx, day ->
                                    val value = selector(day)
                                    val fraction = if (summary.maxDayBytes == 0L) {
                                        0f
                                    } else {
                                        (value.toDouble() / effectiveMax.toDouble()).toFloat().coerceIn(0f, 1f)
                                    } * revealProgress
                                    val x = slotWidth * idx + slotWidth / 2f
                                    val y = topPad + usableH * (1f - fraction)
                                    Offset(x, y)
                                }
                            }

                            val sentPoints = buildPoints { it.sentBytes }
                            val receivedPoints = buildPoints { it.receivedBytes }

                            drawSmoothAreaSeries(
                                points = receivedPoints,
                                baselineY = topPad + usableH,
                                strokeColor = receivedColor,
                                areaTopAlpha = 0.28f
                            )
                            drawSmoothAreaSeries(
                                points = sentPoints,
                                baselineY = topPad + usableH,
                                strokeColor = sentColor,
                                areaTopAlpha = 0.32f
                            )

                            // Selected day dot emphasis
                            listOf(
                                receivedPoints.getOrNull(selectedDayIndex) to receivedColor,
                                sentPoints.getOrNull(selectedDayIndex) to sentColor
                            ).forEach { (pt, color) ->
                                if (pt != null) {
                                    drawCircle(
                                        color = surfaceColor,
                                        radius = 6.dp.toPx(),
                                        center = pt
                                    )
                                    drawCircle(
                                        color = color,
                                        radius = 4.dp.toPx(),
                                        center = pt
                                    )
                                }
                            }
                        } else {
                            val barWidth = (slotWidth * 0.30f).coerceIn(7.dp.toPx(), 19.dp.toPx())
                            val pairGap = 3.dp.toPx()
                            val corner = CornerRadius(7.dp.toPx(), 7.dp.toPx())
                            summary.days.forEachIndexed { idx, day ->
                                val isDaySelected = idx == selectedDayIndex
                                val centerX = slotWidth * idx + slotWidth / 2f
                                val sentFrac = if (summary.maxDayBytes == 0L) 0f
                                else (day.sentBytes.toDouble() / effectiveMax.toDouble()).toFloat().coerceIn(0f, 1f) * revealProgress
                                val recFrac = if (summary.maxDayBytes == 0L) 0f
                                else (day.receivedBytes.toDouble() / effectiveMax.toDouble()).toFloat().coerceIn(0f, 1f) * revealProgress

                                val sentH = (usableH * sentFrac).coerceAtLeast(if (day.sentBytes > 0) 6.dp.toPx() else 0f)
                                val recH = (usableH * recFrac).coerceAtLeast(if (day.receivedBytes > 0) 6.dp.toPx() else 0f)

                                if (sentH > 0f) {
                                    val barTop = topPad + usableH - sentH
                                    drawRoundRect(
                                        brush = Brush.verticalGradient(
                                            colors = if (isDaySelected) {
                                                listOf(sentColor, sentColor.copy(alpha = 0.65f))
                                            } else {
                                                listOf(
                                                    sentColor.copy(alpha = 0.45f),
                                                    sentColor.copy(alpha = 0.18f)
                                                )
                                            },
                                            startY = barTop,
                                            endY = topPad + usableH
                                        ),
                                        topLeft = Offset(centerX - pairGap / 2f - barWidth, barTop),
                                        size = Size(barWidth, sentH),
                                        cornerRadius = corner
                                    )
                                }
                                if (recH > 0f) {
                                    val barTop = topPad + usableH - recH
                                    drawRoundRect(
                                        brush = Brush.verticalGradient(
                                            colors = if (isDaySelected) {
                                                listOf(receivedColor, receivedColor.copy(alpha = 0.65f))
                                            } else {
                                                listOf(
                                                    receivedColor.copy(alpha = 0.45f),
                                                    receivedColor.copy(alpha = 0.18f)
                                                )
                                            },
                                            startY = barTop,
                                            endY = topPad + usableH
                                        ),
                                        topLeft = Offset(centerX + pairGap / 2f, barTop),
                                        size = Size(barWidth, recH),
                                        cornerRadius = corner
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // X-Axis Interactive Day Labels
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 40.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                summary.days.forEachIndexed { idx, day ->
                    val isSelected = idx == selectedDayIndex
                    Text(
                        text = day.shortLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        ),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                        modifier = Modifier
                            .weight(1f)
                            .clip(MaterialTheme.shapes.extraSmall)
                            .clickable { selectedDayIndex = idx }
                            .padding(vertical = 4.dp)
                            .testTag("chart_day_label_$idx")
                    )
                }
            }

            // Selected Day Tooltip Detail Strip
            if (selectedDay != null) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = selectedDay.fullDateLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("selected_day_tooltip_date")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = "Kirim: ${FormatUtils.formatBytes(selectedDay.sentBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = sentColor
                            )
                            Text(
                                text = "Terima: ${FormatUtils.formatBytes(selectedDay.receivedBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = receivedColor
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSmoothAreaSeries(
    points: List<Offset>,
    baselineY: Float,
    strokeColor: Color,
    areaTopAlpha: Float
) {
    if (points.isEmpty()) return
    val linePath = Path().apply {
        moveTo(points[0].x, points[0].y)
        for (i in 0 until points.lastIndex) {
            val p0 = points[i]
            val p1 = points[i + 1]
            val midX = (p0.x + p1.x) / 2f
            cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
        }
    }

    val areaPath = Path().apply {
        addPath(linePath)
        lineTo(points.last().x, baselineY)
        lineTo(points.first().x, baselineY)
        close()
    }

    drawPath(
        path = areaPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                strokeColor.copy(alpha = areaTopAlpha),
                strokeColor.copy(alpha = 0.02f)
            ),
            startY = 0f,
            endY = baselineY
        )
    )

    drawPath(
        path = linePath,
        color = strokeColor,
        style = Stroke(
            width = 2.5.dp.toPx(),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    )

    points.forEach { pt ->
        drawCircle(
            color = strokeColor,
            radius = 3.dp.toPx(),
            center = pt
        )
    }
}

@Composable
private fun SeriesSummaryPill(
    label: String,
    value: String,
    dotColor: Color,
    containerColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
