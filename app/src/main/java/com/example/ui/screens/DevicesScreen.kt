package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.DevicesOther
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.network.BotsDropDeviceTelemetry
import com.example.core.network.DeviceIpInfo
import com.example.core.network.LiveFleetSnapshot
import com.example.core.p2p.ConnectedDeviceUi
import com.example.core.p2p.DeviceConnectionHelper
import com.example.core.p2p.PeerDeviceUi
import com.example.core.p2p.WifiDirectState
import com.example.data.preferences.UserSettings
import com.example.ui.components.DeviceIpCard
import com.example.ui.components.DeviceTelemetryCard
import com.example.ui.components.FrostedIconBadge
import com.example.ui.components.PermissionBanner
import com.example.ui.theme.LightPrimary
import com.example.ui.theme.LightSecondary

@Composable
fun DevicesScreen(
    wifiState: WifiDirectState,
    hasP2pPermission: Boolean,
    deviceAlias: String,
    onPermissionsUpdated: () -> Unit,
    onRefreshDevices: () -> Unit,
    onDisconnectGroup: () -> Unit,
    onCancelPendingConnection: () -> Unit,
    onNavigateToSend: () -> Unit,
    onNavigateToReceive: () -> Unit,
    onOpenQrScanner: () -> Unit = {},
    deviceIpInfo: DeviceIpInfo = DeviceIpInfo(),
    activeVaultUrl: String? = null,
    activeHttpShareUrl: String? = null,
    onRefreshDeviceIp: () -> Unit = {},
    localTelemetry: BotsDropDeviceTelemetry? = null,
    fleetSnapshot: LiveFleetSnapshot = LiveFleetSnapshot(),
    settings: UserSettings = UserSettings(),
    isServerHosting: Boolean = false,
    isTelemetrySyncBusy: Boolean = false,
    onRefreshTelemetry: () -> Unit = {},
    onStartMonitorServer: () -> Unit = {},
    onStopMonitorServer: () -> Unit = {},
    onUpdateTelemetryUserName: (String) -> Unit = {},
    onToggleTelemetryShareEnabled: (Boolean) -> Unit = {},
    onToggleTelemetryLocationEnabled: (Boolean) -> Unit = {},
    onUpdateTelemetryRelayUrl: (String) -> Unit = {},
    onSyncTelemetryWithRelay: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var pendingDisconnectTargetName by remember { mutableStateOf<String?>(null) }

    val pendingPeers = remember(wifiState.peers, wifiState.connectingPeerAddress) {
        DeviceConnectionHelper.pendingPeers(wifiState.peers, wifiState.connectingPeerAddress)
    }

    if (pendingDisconnectTargetName != null) {
        AlertDialog(
            onDismissRequest = { pendingDisconnectTargetName = null },
            title = { Text("Putuskan Koneksi Wi-Fi Direct?") },
            text = {
                Text(
                    "Koneksi dengan ${pendingDisconnectTargetName} dan grup Wi-Fi Direct aktif akan diputus. Transfer yang sedang berjalan juga akan dihentikan."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDisconnectTargetName = null
                        onDisconnectGroup()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_disconnect_button")
                ) {
                    Text("Putuskan")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDisconnectTargetName = null }) {
                    Text("Batal")
                }
            }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!hasP2pPermission) {
                item {
                    PermissionBanner(onPermissionsUpdated = onPermissionsUpdated)
                }
            }

            // Local Group / Connection Status Card
            item {
                val hasActiveGroupOrConnection = wifiState.isConnected || wifiState.isGroupActive
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        if (hasActiveGroupOrConnection) {
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                FrostedIconBadge(
                                    icon = Icons.Rounded.Hub,
                                    tint = if (hasActiveGroupOrConnection) LightSecondary else LightPrimary,
                                    shape = RoundedCornerShape(14.dp),
                                    containerSize = 42.dp,
                                    iconSize = 22.dp,
                                    isHighlighted = hasActiveGroupOrConnection,
                                    highlightBorderColor = LightSecondary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Manajemen Perangkat P2P",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "$deviceAlias • ${
                                            when {
                                                wifiState.isConnected && wifiState.isGroupOwner -> "Host Grup Aktif"
                                                wifiState.isConnected -> "Terhubung sebagai Klien"
                                                wifiState.isGroupActive -> "Grup Penerima Siaga"
                                                else -> "Tidak ada sesi P2P aktif"
                                            }
                                        }",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (hasActiveGroupOrConnection) {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "Grup: ${wifiState.groupNetworkName ?: "Menunggu SSID..."}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "IP Host: ${wifiState.groupOwnerAddress ?: "192.168.49.1"} • Perangkat terhubung: ${wifiState.connectedDevices.size}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onRefreshDevices,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("refresh_devices_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text("Perbarui Status", modifier = Modifier.padding(start = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }

                            Button(
                                onClick = onOpenQrScanner,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("scan_qr_devices_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.QrCodeScanner,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text("Pindai QR", modifier = Modifier.padding(start = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        if (hasActiveGroupOrConnection) {
                            Button(
                                onClick = {
                                    pendingDisconnectTargetName = "seluruh grup Wi-Fi Direct"
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("disconnect_all_devices_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LinkOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text("Putuskan Semua Koneksi", modifier = Modifier.padding(start = 6.dp))
                            }
                        }
                    }
                }
            }

            // Device IP Card
            item {
                DeviceIpCard(
                    ipInfo = deviceIpInfo,
                    deviceAlias = deviceAlias,
                    activeVaultUrl = activeVaultUrl,
                    activeHttpShareUrl = activeHttpShareUrl,
                    onRefreshIp = onRefreshDeviceIp
                )
            }

            // Live Web Monitor & Telemetry Card
            item {
                DeviceTelemetryCard(
                    localTelemetry = localTelemetry,
                    fleetSnapshot = fleetSnapshot,
                    settings = settings,
                    isServerHosting = isServerHosting,
                    hostUrl = activeVaultUrl.orEmpty(),
                    isSyncBusy = isTelemetrySyncBusy,
                    onRefreshTelemetry = onRefreshTelemetry,
                    onStartMonitorServer = onStartMonitorServer,
                    onStopMonitorServer = onStopMonitorServer,
                    onUpdateUserName = onUpdateTelemetryUserName,
                    onToggleShareEnabled = onToggleTelemetryShareEnabled,
                    onToggleLocationEnabled = onToggleTelemetryLocationEnabled,
                    onUpdateRelayUrl = onUpdateTelemetryRelayUrl,
                    onSyncWithRelay = onSyncTelemetryWithRelay
                )
            }

            // Pending / Invited Connections Section
            if (pendingPeers.isNotEmpty() || wifiState.connectingPeerAddress != null) {
                item {
                    Text(
                        text = "Menunggu Persetujuan Koneksi",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                if (pendingPeers.isNotEmpty()) {
                    items(pendingPeers, key = { "pending_${it.deviceAddress}" }) { peer ->
                        PendingPeerCard(
                            peer = peer,
                            onCancel = onCancelPendingConnection
                        )
                    }
                } else {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Devices,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Menghubungkan ke ${wifiState.connectingPeerAddress}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Menunggu perangkat lawan menerima koneksi Wi-Fi Direct.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedButton(
                                    onClick = onCancelPendingConnection,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("cancel_pending_connection_button")
                                ) {
                                    Text("Batalkan")
                                }
                            }
                        }
                    }
                }
            }

            // Connected Devices Section
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Perangkat Terhubung (${wifiState.connectedDevices.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            if (wifiState.connectedDevices.isNotEmpty()) {
                items(
                    items = wifiState.connectedDevices,
                    key = { "${it.deviceAddress}_${it.deviceName}" }
                ) { device ->
                    ConnectedDeviceCard(
                        device = device,
                        onDisconnectClick = {
                            pendingDisconnectTargetName = device.deviceName
                        }
                    )
                }
            } else if (wifiState.isConnected) {
                item {
                    ConnectedDeviceCard(
                        device = ConnectedDeviceUi(
                            deviceName = wifiState.connectedPeerNames.firstOrNull() ?: "Perangkat Lawan",
                            deviceAddress = wifiState.groupOwnerAddress ?: "Wi-Fi Direct",
                            primaryDeviceType = "Android",
                            isGroupOwner = !wifiState.isGroupOwner
                        ),
                        onDisconnectClick = {
                            pendingDisconnectTargetName = wifiState.connectedPeerNames.firstOrNull() ?: "perangkat lawan"
                        }
                    )
                }
            } else {
                item {
                    EmptyConnectedDevicesCard(
                        isGroupActive = wifiState.isGroupActive,
                        onNavigateToSend = onNavigateToSend,
                        onNavigateToReceive = onNavigateToReceive
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun ConnectedDeviceCard(
    device: ConnectedDeviceUi,
    onDisconnectClick: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
        modifier = Modifier.testTag("connected_device_card_${device.deviceAddress}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FrostedIconBadge(
                    icon = Icons.Rounded.Smartphone,
                    tint = LightSecondary,
                    shape = CircleShape,
                    containerSize = 46.dp,
                    iconSize = 22.dp,
                    isHighlighted = true,
                    highlightBorderColor = LightSecondary
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = device.deviceName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(if (device.isGroupOwner) "Host Grup (GO)" else "Perangkat Klien")
                            if (device.deviceAddress.isNotBlank()) {
                                append(" • ${device.deviceAddress}")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.secondary)
                        )
                        Text(
                            text = "Terhubung",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Jalur P2P langsung siap transfer",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedButton(
                    onClick = onDisconnectClick,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("disconnect_device_button_${device.deviceAddress}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LinkOff,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Text("Putuskan", modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}

@Composable
private fun PendingPeerCard(
    peer: PeerDeviceUi,
    onCancel: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Devices,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = peer.deviceName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${peer.statusLabel} • ${peer.deviceAddress}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("cancel_pending_connection_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Cancel,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Text("Batalkan", modifier = Modifier.padding(start = 4.dp))
            }
        }
    }
}

@Composable
private fun EmptyConnectedDevicesCard(
    isGroupActive: Boolean,
    onNavigateToSend: () -> Unit,
    onNavigateToReceive: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.DevicesOther,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(44.dp)
            )
            Text(
                text = if (isGroupActive) {
                    "Menunggu Perangkat Bergabung"
                } else {
                    "Belum Ada Perangkat Terhubung"
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (isGroupActive) {
                    "Grup Wi-Fi Direct aktif. Perangkat lain dapat memindai atau memotret kode QR di tab Terima."
                } else {
                    "Hubungkan perangkat melalui pemindaian Wi-Fi Direct atau QR di tab Kirim, atau aktifkan Mode Terima."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onNavigateToSend,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("go_to_send_from_devices_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Text("Tab Kirim", modifier = Modifier.padding(start = 6.dp))
                }
                Button(
                    onClick = onNavigateToReceive,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("go_to_receive_from_devices_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Text("Mode Terima", modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}
