package com.example.ui.components

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.network.BotsDropDeviceTelemetry
import com.example.core.network.LiveFleetSnapshot
import com.example.data.preferences.UserSettings
import com.example.ui.theme.LightPrimary
import com.example.ui.theme.LightSecondary

@Composable
fun DeviceTelemetryCard(
    localTelemetry: BotsDropDeviceTelemetry?,
    fleetSnapshot: LiveFleetSnapshot,
    settings: UserSettings,
    isServerHosting: Boolean,
    hostUrl: String,
    isSyncBusy: Boolean,
    onRefreshTelemetry: () -> Unit,
    onStartMonitorServer: () -> Unit,
    onStopMonitorServer: () -> Unit,
    onUpdateUserName: (String) -> Unit,
    onToggleShareEnabled: (Boolean) -> Unit,
    onToggleLocationEnabled: (Boolean) -> Unit,
    onUpdateRelayUrl: (String) -> Unit,
    onSyncWithRelay: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var showAdvanced by rememberSaveable { mutableStateOf(false) }
    var userNameDraft by remember(settings.telemetryUserName) { mutableStateOf(settings.telemetryUserName) }
    var relayUrlDraft by remember(settings.telemetryRelayUrl) { mutableStateOf(settings.telemetryRelayUrl) }

    val monitorEndpointUrl = remember(isServerHosting, hostUrl, localTelemetry) {
        val base = when {
            isServerHosting && hostUrl.isNotBlank() -> hostUrl.removeSuffix("/")
            !localTelemetry?.vaultUrl.isNullOrBlank() -> localTelemetry!!.vaultUrl.removeSuffix("/")
            !localTelemetry?.localIpv4.isNullOrBlank() -> "http://${localTelemetry!!.localIpv4}:8080"
            else -> ""
        }
        if (base.isNotBlank()) "$base/api/devices/live" else ""
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = 1.dp,
            color = if (isServerHosting) {
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
            } else {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("device_telemetry_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FrostedIconBadge(
                        icon = Icons.Rounded.CellTower,
                        tint = if (isServerHosting) LightSecondary else LightPrimary,
                        shape = RoundedCornerShape(12.dp),
                        containerSize = 42.dp,
                        iconSize = 22.dp,
                        isHighlighted = isServerHosting,
                        highlightBorderColor = LightSecondary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Monitor Live Web (IP & Lokasi)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isServerHosting) {
                                "Aktif Otomatis Tanpa Izin • ${fleetSnapshot.totalDevices} perangkat, ${fleetSnapshot.totalUsers} pengguna"
                            } else {
                                "Monitor web dijeda • Tekan Aktifkan agar IP & pengguna terbaca di Web"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isServerHosting) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = onRefreshTelemetry,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("telemetry_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Perbarui telemetri IP dan lokasi",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Live Summary Metrics Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TelemetryMetricChip(
                    icon = Icons.Rounded.Groups,
                    label = "Pengguna",
                    value = "${fleetSnapshot.totalUsers}",
                    modifier = Modifier.weight(1f)
                )
                TelemetryMetricChip(
                    icon = Icons.Rounded.Public,
                    label = "Perangkat",
                    value = "${fleetSnapshot.onlineDevices}/${fleetSnapshot.totalDevices}",
                    modifier = Modifier.weight(1f)
                )
                TelemetryMetricChip(
                    icon = Icons.Rounded.LocationOn,
                    label = "Lokasi",
                    value = "${fleetSnapshot.locationsCount} wilayah",
                    modifier = Modifier.weight(1f)
                )
            }

            // Local IP & Location Info Box
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "IP HP Lokal: ${localTelemetry?.localIpv4?.ifBlank { "Tidak terhubung" } ?: "Memindai..."}",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (!localTelemetry?.wifiDirectIp.isNullOrBlank()) {
                        Text(
                            text = "IP Wi-Fi Direct: ${localTelemetry?.wifiDirectIp}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    if (!localTelemetry?.publicIp.isNullOrBlank()) {
                        Text(
                            text = "IP Publik: ${localTelemetry?.publicIp} (${localTelemetry?.networkType})",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Text(
                        text = "Lokasi: ${localTelemetry?.formattedLocation ?: "Memuat lokasi..."}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = buildString {
                            append("Sumber: ${localTelemetry?.locationSource ?: "Jaringan Otomatis (Tanpa Izin)"}")
                            val lat = localTelemetry?.latitude
                            val lon = localTelemetry?.longitude
                            if (lat != null && lon != null) {
                                append(" (%.4f, %.4f)".format(lat, lon))
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Automatic Zero-Permission Status Badge
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier.testTag("telemetry_zero_permission_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Public,
                        contentDescription = "Telemetri IP otomatis tanpa izin",
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = "IP & jumlah pengguna terdeteksi otomatis tanpa permintaan izin tambahan (HTTP Port 8080 + Penemuan LAN UDP 8889).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Server Monitor Start/Stop + Copy URL for Website
            if (isServerHosting && monitorEndpointUrl.isNotBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Endpoint Monitor Website Aktif:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = hostUrl,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.secondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(hostUrl))
                                Toast.makeText(context, "URL node disalin: $hostUrl", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("copy_monitor_url_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Salin URL Server Monitor",
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!isServerHosting) {
                    Button(
                        onClick = onStartMonitorServer,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("start_telemetry_server_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CellTower,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text("Aktifkan Server Monitor", modifier = Modifier.padding(start = 6.dp))
                    }
                } else {
                    OutlinedButton(
                        onClick = onStopMonitorServer,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("stop_telemetry_server_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.StopCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text("Matikan Server Monitor", modifier = Modifier.padding(start = 6.dp))
                    }
                }
            }

            // Expandable User Identity, Privacy Toggles, Relay Sync & Peer List
            OutlinedButton(
                onClick = { showAdvanced = !showAdvanced },
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("toggle_telemetry_advanced_button")
            ) {
                Icon(
                    imageVector = if (showAdvanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (showAdvanced) {
                        "Tutup Pengaturan Pengguna & Relay"
                    } else {
                        "Pengaturan Pengguna, Privasi & Relay (${fleetSnapshot.totalDevices} Perangkat)"
                    },
                    modifier = Modifier.padding(start = 6.dp)
                )
            }

            AnimatedVisibility(visible = showAdvanced) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    OutlinedTextField(
                        value = userNameDraft,
                        onValueChange = { if (it.length <= 40) userNameDraft = it },
                        label = { Text("Nama Pengguna Pemilik HP") },
                        placeholder = { Text("Misal: Budi Santoso") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null
                            )
                        },
                        trailingIcon = {
                            if (userNameDraft.trim() != settings.telemetryUserName.trim()) {
                                IconButton(
                                    onClick = {
                                        onUpdateUserName(userNameDraft)
                                        Toast.makeText(context, "Nama pengguna disimpan", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.testTag("save_telemetry_username_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CloudSync,
                                        contentDescription = "Simpan nama pengguna",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("telemetry_username_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Bagikan Status IP ke Monitor Website",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Izinkan endpoint /api/device/telemetry menjawab website",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.telemetryShareEnabled,
                            onCheckedChange = onToggleShareEnabled,
                            modifier = Modifier.testTag("toggle_telemetry_share_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Sertakan Lokasi Kota & Wilayah",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Kirim data kota/negara tanpa titik presisi ke daftar lokasi web",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.telemetryLocationEnabled,
                            onCheckedChange = onToggleLocationEnabled,
                            modifier = Modifier.testTag("toggle_telemetry_location_switch")
                        )
                    }

                    OutlinedTextField(
                        value = relayUrlDraft,
                        onValueChange = { relayUrlDraft = it },
                        label = { Text("URL Hub / Server Relay (Opsional)") },
                        placeholder = { Text("http://192.168.1.10:8080 atau URL relay") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("telemetry_relay_url_input")
                    )

                    Button(
                        onClick = {
                            onUpdateRelayUrl(relayUrlDraft)
                            onSyncWithRelay(relayUrlDraft)
                        },
                        enabled = !isSyncBusy && relayUrlDraft.trim().isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("sync_telemetry_relay_button")
                    ) {
                        if (isSyncBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.CloudSync,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text("Kirim Heartbeat & Sinkron Armada", modifier = Modifier.padding(start = 6.dp))
                    }

                    if (fleetSnapshot.devices.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = "Daftar Perangkat BOTsDrop Terdeteksi (${fleetSnapshot.devices.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        fleetSnapshot.devices.forEach { dev ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (dev.online) {
                                                    MaterialTheme.colorScheme.secondary
                                                } else {
                                                    MaterialTheme.colorScheme.outline
                                                }
                                            )
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = buildString {
                                                append(dev.deviceAlias.ifBlank { dev.deviceId })
                                                if (dev.isLocalDevice) append(" (Perangkat Ini)")
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${dev.effectiveUserLabel} • IP: ${dev.localIpv4.ifBlank { dev.publicIp.ifBlank { "-" } }} • ${dev.formattedLocation}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryMetricChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
