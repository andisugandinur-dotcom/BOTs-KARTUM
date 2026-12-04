package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp

@Composable
fun WifiRadarGraphic(
    isActive: Boolean,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "radar_transition")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "radar_pulse"
    )
    val sweepAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "radar_sweep"
    )

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = (size.minDimension / 2f) * 0.92f

            // Base concentric guide rings
            listOf(0.38f, 0.66f, 0.94f).forEach { factor ->
                drawCircle(
                    color = accentColor.copy(alpha = if (isActive) 0.18f else 0.09f),
                    radius = maxRadius * factor,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }

            if (isActive) {
                // Expanding pulse waves
                val wave1 = (pulse % 1f)
                val wave2 = ((pulse + 0.5f) % 1f)
                listOf(wave1, wave2).forEach { progress ->
                    drawCircle(
                        color = accentColor.copy(alpha = (1f - progress) * 0.45f),
                        radius = maxRadius * (0.28f + 0.72f * progress),
                        center = center,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }

                // Rotating radar sweep arc
                rotate(degrees = sweepAngle, pivot = center) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            0f to Color.Transparent,
                            0.72f to Color.Transparent,
                            1f to accentColor.copy(alpha = 0.42f)
                        ),
                        startAngle = 0f,
                        sweepAngle = 95f,
                        useCenter = true,
                        topLeft = Offset(center.x - maxRadius, center.y - maxRadius),
                        size = androidx.compose.ui.geometry.Size(maxRadius * 2f, maxRadius * 2f)
                    )
                    drawLine(
                        color = accentColor.copy(alpha = 0.75f),
                        start = center,
                        end = Offset(center.x + maxRadius, center.y),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .size(56.dp)
                .background(
                    color = accentColor.copy(alpha = if (isActive) 0.22f else 0.12f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.WifiTethering,
                contentDescription = "Radar Wi-Fi Direct",
                tint = accentColor,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}
