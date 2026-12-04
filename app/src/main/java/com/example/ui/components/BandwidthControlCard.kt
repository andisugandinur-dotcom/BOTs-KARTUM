package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.transfer.BandwidthConfig
import kotlin.math.roundToInt

@Composable
fun BandwidthControlCard(
    bandwidthLimitKbps: Int,
    onUpdateBandwidthLimitKbps: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val isThrottled = bandwidthLimitKbps > 0
    val effectiveKbps = if (isThrottled) {
        bandwidthLimitKbps.coerceIn(BandwidthConfig.MIN_SLIDER_KBPS, BandwidthConfig.MAX_SLIDER_KBPS)
    } else {
        2048
    }
    var sliderValue by remember(effectiveKbps) { mutableFloatStateOf(effectiveKbps.toFloat()) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (isThrottled) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Speed,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Pembatasan Kecepatan (Throttling)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isThrottled) {
                            "Batas aktif: ${BandwidthConfig.formatLimitLabel(bandwidthLimitKbps)} — menjaga stabilitas jaringan Wi-Fi."
                        } else {
                            "Tanpa batas — menggunakan kecepatan penuh Wi-Fi Direct."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = isThrottled,
                    onCheckedChange = { enabled ->
                        if (enabled) {
                            onUpdateBandwidthLimitKbps(2048)
                        } else {
                            onUpdateBandwidthLimitKbps(BandwidthConfig.UNLIMITED_KBPS)
                        }
                    },
                    modifier = Modifier.testTag("bandwidth_limit_switch")
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BandwidthConfig.PRESETS.forEach { preset ->
                    FilterChip(
                        selected = bandwidthLimitKbps == preset.kbps,
                        onClick = { onUpdateBandwidthLimitKbps(preset.kbps) },
                        label = { Text(preset.label) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("bandwidth_preset_${preset.kbps}")
                    )
                }
            }

            AnimatedVisibility(visible = isThrottled) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Atur batas manual",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = BandwidthConfig.formatLimitLabel(sliderValue.roundToInt()),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Slider(
                        value = sliderValue,
                        onValueChange = { sliderValue = it },
                        onValueChangeFinished = {
                            val snapped = ((sliderValue / 256f).roundToInt() * 256)
                                .coerceIn(BandwidthConfig.MIN_SLIDER_KBPS, BandwidthConfig.MAX_SLIDER_KBPS)
                            sliderValue = snapped.toFloat()
                            onUpdateBandwidthLimitKbps(snapped)
                        },
                        valueRange = BandwidthConfig.MIN_SLIDER_KBPS.toFloat()..BandwidthConfig.MAX_SLIDER_KBPS.toFloat(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bandwidth_slider")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "256 KB/s",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "25 MB/s",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BandwidthQuickCard(
    bandwidthLimitKbps: Int,
    onUpdateBandwidthLimitKbps: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (bandwidthLimitKbps > 0) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Batas Kecepatan Transfer",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (bandwidthLimitKbps > 0) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    }
                ) {
                    Text(
                        text = BandwidthConfig.formatLimitLabel(bandwidthLimitKbps),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (bandwidthLimitKbps > 0) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        },
                        modifier = Modifier
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("quick_bandwidth_label")
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BandwidthConfig.PRESETS.forEach { preset ->
                    FilterChip(
                        selected = bandwidthLimitKbps == preset.kbps,
                        onClick = { onUpdateBandwidthLimitKbps(preset.kbps) },
                        label = { Text(preset.label) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("quick_bandwidth_preset_${preset.kbps}")
                    )
                }
            }
        }
    }
}
