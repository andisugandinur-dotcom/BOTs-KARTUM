package com.example.ui.screens

import android.net.wifi.p2p.WifiP2pDevice
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VerifiedUser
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.network.DeviceIpInfo
import com.example.core.p2p.PeerDeviceUi
import com.example.core.p2p.QrPairingPayload
import com.example.core.p2p.WifiDirectState
import com.example.core.transfer.BatchQueueManager
import com.example.core.transfer.FormatUtils
import com.example.core.transfer.QueuedFile
import com.example.core.transfer.TransferPhase
import com.example.ui.components.BandwidthQuickCard
import com.example.ui.components.CompactDeviceIpBanner
import com.example.ui.components.FilePickerPanel
import com.example.ui.components.FilePreviewDialog
import com.example.ui.components.FileQueueItemCard
import com.example.ui.components.FrostedIconBadge
import com.example.ui.components.PermissionBanner
import com.example.ui.components.QrScannerDialog
import com.example.ui.components.QueueFilter
import com.example.ui.components.TransferProgressCard
import com.example.ui.components.WifiRadarGraphic
import com.example.ui.theme.LightPrimary
import com.example.ui.theme.LightSecondary
import com.example.ui.theme.TextPrimaryLight

@Composable
fun SendScreen(
    wifiState: WifiDirectState,
    transferPhase: TransferPhase,
    queuedFiles: List<QueuedFile>,
    selectedQueueKeys: Set<String> = emptySet(),
    hasP2pPermission: Boolean,
    pendingSendAfterConnect: Boolean,
    deviceAlias: String,
    onPermissionsUpdated: () -> Unit,
    onDiscoverPeers: () -> Unit,
    onStopDiscovery: () -> Unit,
    onFilesSelected: (List<android.net.Uri>) -> Unit,
    onToggleQueueFileSelection: (android.net.Uri) -> Unit = {},
    onSelectAllQueue: () -> Unit = {},
    onDeselectAllQueue: () -> Unit = {},
    onRemoveSelectedQueue: () -> Unit = {},
    onRemoveFile: (android.net.Uri) -> Unit,
    onClearQueue: () -> Unit,
    onConnectAndSend: (PeerDeviceUi) -> Unit,
    onConnectFromQr: (QrPairingPayload) -> Unit = {},
    onCancelConnection: () -> Unit,
    onSendToConnectedGroup: () -> Unit,
    onDisconnectGroup: () -> Unit,
    onCancelTransfer: () -> Unit,
    onResumeNow: () -> Unit = {},
    onDismissTransferResult: () -> Unit,
    onClearWifiError: () -> Unit,
    bandwidthLimitKbps: Int = 0,
    onUpdateBandwidthLimitKbps: (Int) -> Unit = {},
    onSwitchToOnlineMode: () -> Unit = {},
    onCompressSelectedToZip: () -> Unit = {},
    deviceIpInfo: DeviceIpInfo = DeviceIpInfo(),
    activeVaultUrl: String? = null,
    activeHttpShareUrl: String? = null,
    onRefreshDeviceIp: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onFilesSelected(uris)
    }

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) onFilesSelected(uris)
    }

    var queueFilter by remember { mutableStateOf(QueueFilter.ALL) }
    var showQrScanner by remember { mutableStateOf(false) }
    var previewingFile by remember { mutableStateOf<QueuedFile?>(null) }
    val batchSummary = remember(queuedFiles, selectedQueueKeys) {
        BatchQueueManager.computeSummary(queuedFiles, selectedQueueKeys)
    }
    val visibleQueuedFiles = remember(queuedFiles, queueFilter) {
        queuedFiles.filter { queueFilter.matches(it) }
    }

    if (showQrScanner) {
        QrScannerDialog(
            onQrScanned = { payload ->
                showQrScanner = false
                onConnectFromQr(payload)
            },
            onDismiss = { showQrScanner = false }
        )
    }

    previewingFile?.let { activeFile ->
        FilePreviewDialog(
            file = activeFile,
            onRemove = { onRemoveFile(activeFile.uri) },
            onDismiss = { previewingFile = null }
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
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header Radar Hero Card
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.80f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                    tonalElevation = 2.dp
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
                                    )
                                )
                            )
                            .padding(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            WifiRadarGraphic(
                                isActive = wifiState.isDiscovering || wifiState.isConnected,
                                accentColor = if (wifiState.isConnected) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(82.dp)
                            )

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (wifiState.isP2pEnabled) {
                                                    MaterialTheme.colorScheme.secondary
                                                } else {
                                                    MaterialTheme.colorScheme.error
                                                }
                                            )
                                    )
                                    Text(
                                        text = if (wifiState.isP2pEnabled) "Wi-Fi Direct Siap" else "Wi-Fi Direct Nonaktif",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (wifiState.isP2pEnabled) {
                                            MaterialTheme.colorScheme.secondary
                                        } else {
                                            MaterialTheme.colorScheme.error
                                        }
                                    )
                                }
                                Text(
                                    text = deviceAlias,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = wifiState.statusMessage,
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

            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudSync,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Kirim Jarak Jauh via Internet",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (queuedFiles.isEmpty()) {
                                    "Server HTTP/HTTPS atau tautan web."
                                } else {
                                    "Kirim ${queuedFiles.size} file antrean via internet."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = onSwitchToOnlineMode,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("switch_to_online_send_button")
                        ) {
                            Text("Mode Online")
                        }
                    }
                }
            }

            // Frosted 4-Tile Quick Action Row
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("send_quick_action_grid"),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FrostedQuickActionTile(
                        icon = Icons.Rounded.UploadFile,
                        label = "Pilih File",
                        isActive = queuedFiles.isNotEmpty(),
                        onClick = { documentPickerLauncher.launch(arrayOf("*/*")) },
                        tag = "quick_action_pick_file",
                        modifier = Modifier.weight(1f)
                    )
                    FrostedQuickActionTile(
                        icon = Icons.Rounded.QrCodeScanner,
                        label = "Scan QR",
                        isActive = false,
                        onClick = { showQrScanner = true },
                        tag = "quick_action_scan_qr",
                        modifier = Modifier.weight(1f)
                    )
                    FrostedQuickActionTile(
                        icon = if (wifiState.isDiscovering) Icons.Rounded.Stop else Icons.Rounded.Radar,
                        label = if (wifiState.isDiscovering) "Stop Scan" else "Pindai Peer",
                        isActive = wifiState.isDiscovering,
                        onClick = {
                            if (wifiState.isDiscovering) onStopDiscovery() else onDiscoverPeers()
                        },
                        tag = "quick_action_discover",
                        modifier = Modifier.weight(1f)
                    )
                    FrostedQuickActionTile(
                        icon = Icons.Rounded.CloudSync,
                        label = "Online",
                        isActive = false,
                        onClick = onSwitchToOnlineMode,
                        tag = "quick_action_online",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                CompactDeviceIpBanner(
                    ipInfo = deviceIpInfo,
                    deviceAlias = deviceAlias,
                    activeVaultUrl = activeVaultUrl,
                    activeHttpShareUrl = activeHttpShareUrl,
                    onRefreshIp = onRefreshDeviceIp
                )
            }

            // Permission Banner if missing
            if (!hasP2pPermission) {
                item {
                    PermissionBanner(onPermissionsUpdated = onPermissionsUpdated)
                }
            }

            // Wifi Error Notice
            if (wifiState.errorMessage != null) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.errorContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = wifiState.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onClearWifiError) {
                                Text("Tutup")
                            }
                        }
                    }
                }
            }

            // Active Transfer Progress / Result
            if (transferPhase !is TransferPhase.Idle) {
                item {
                    TransferProgressCard(
                        phase = transferPhase,
                        onCancel = onCancelTransfer,
                        onDismiss = onDismissTransferResult,
                        onResumeNow = onResumeNow
                    )
                }
            }

            // Step 1: Dedicated Compose File Picker & Batch Queue
            item {
                FilePickerPanel(
                    queuedFiles = queuedFiles,
                    selectedKeys = selectedQueueKeys,
                    selectedFilter = queueFilter,
                    onSelectFilter = { queueFilter = it },
                    onPickDocuments = {
                        documentPickerLauncher.launch(
                            arrayOf(
                                "application/pdf",
                                "text/*",
                                "application/msword",
                                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                "application/vnd.ms-excel",
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                "application/vnd.ms-powerpoint",
                                "application/vnd.openxmlformats-officedocument.presentationml.presentation"
                            )
                        )
                    },
                    onPickImages = {
                        mediaPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onPickVideos = {
                        mediaPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    },
                    onPickAllFiles = {
                        documentPickerLauncher.launch(arrayOf("*/*"))
                    },
                    onToggleSelectAll = {
                        if (batchSummary.allSelected) onDeselectAllQueue() else onSelectAllQueue()
                    },
                    onRemoveSelected = onRemoveSelectedQueue,
                    onCompressSelectedToZip = onCompressSelectedToZip,
                    onClearQueue = onClearQueue
                )
            }

            if (visibleQueuedFiles.isNotEmpty()) {
                items(visibleQueuedFiles, key = { it.uri.toString() }) { queuedFile ->
                    val isSelected = BatchQueueManager.keyOf(queuedFile) in selectedQueueKeys
                    FileQueueItemCard(
                        file = queuedFile,
                        isSelected = isSelected,
                        onToggleSelected = { onToggleQueueFileSelection(queuedFile.uri) },
                        onRemove = { onRemoveFile(queuedFile.uri) },
                        onPreview = { previewingFile = queuedFile }
                    )
                }
            }

            item {
                BandwidthQuickCard(
                    bandwidthLimitKbps = bandwidthLimitKbps,
                    onUpdateBandwidthLimitKbps = onUpdateBandwidthLimitKbps
                )
            }

            // Step 2: Nearby Devices & Connect/Send
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "2. Perangkat Wi-Fi Direct",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Pastikan penerima mengaktifkan tab Terima",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { showQrScanner = true },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("open_qr_scanner_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.QrCodeScanner,
                                    contentDescription = "Pindai kode QR penerima",
                                    modifier = Modifier.size(18.dp)
                                )
                                Text("QR", modifier = Modifier.padding(start = 6.dp))
                            }

                            if (wifiState.isDiscovering) {
                                OutlinedButton(
                                    onClick = onStopDiscovery,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("stop_discover_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Stop,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text("Hentikan", modifier = Modifier.padding(start = 4.dp))
                                }
                            } else {
                                Button(
                                    onClick = onDiscoverPeers,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("discover_peers_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Radar,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text("Pindai", modifier = Modifier.padding(start = 6.dp))
                                }
                            }
                        }
                    }

                    // Active Wi-Fi Direct Group Banner
                    AnimatedVisibility(visible = wifiState.isConnected) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.VerifiedUser,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (wifiState.connectedPeerNames.isNotEmpty()) {
                                                "Terhubung: ${wifiState.connectedPeerNames.joinToString(", ")}"
                                            } else {
                                                "Jalur Wi-Fi Direct Terhubung"
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = buildString {
                                                append("Host: ${wifiState.groupOwnerAddress ?: "192.168.49.1"}")
                                                wifiState.groupNetworkName?.let { append(" • $it") }
                                                append(" • AES-256-GCM")
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = onSendToConnectedGroup,
                                        enabled = batchSummary.selectedCount > 0 && transferPhase is TransferPhase.Idle,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.secondary,
                                            contentColor = MaterialTheme.colorScheme.onSecondary
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("send_now_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Send,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = if (batchSummary.selectedCount == 0) {
                                                "Pilih File Dulu"
                                            } else {
                                                "Kirim ${batchSummary.selectedCount} File (${FormatUtils.formatBytes(batchSummary.selectedBytes)})"
                                            },
                                            modifier = Modifier.padding(start = 6.dp),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = onDisconnectGroup,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("disconnect_p2p_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.LinkOff,
                                            contentDescription = "Putus koneksi",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (wifiState.peers.isEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Devices,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = if (wifiState.isDiscovering) {
                                    "Mencari perangkat di sekitar..."
                                } else {
                                    "Belum ada perangkat terdeteksi"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Tekan Pindai untuk mencari perangkat, atau pindai Kode QR pada tab Terima perangkat tujuan untuk koneksi instan.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = { showQrScanner = true },
                                modifier = Modifier
                                    .padding(top = 4.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("empty_state_qr_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.QrCodeScanner,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text("Pindai Kode QR", modifier = Modifier.padding(start = 8.dp))
                            }
                        }
                    }
                }
            } else {
                items(wifiState.peers, key = { it.deviceAddress }) { peer ->
                    val isInviting = peer.status == WifiP2pDevice.INVITED ||
                        wifiState.connectingPeerAddress == peer.deviceAddress
                    PeerDeviceCard(
                        peer = peer,
                        selectedFilesCount = batchSummary.selectedCount,
                        isInviting = isInviting,
                        isPendingSend = pendingSendAfterConnect,
                        onConnectOrSend = { onConnectAndSend(peer) },
                        onCancelConnection = onCancelConnection
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun PeerDeviceCard(
    peer: PeerDeviceUi,
    selectedFilesCount: Int,
    isInviting: Boolean,
    isPendingSend: Boolean,
    onConnectOrSend: () -> Unit,
    onCancelConnection: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (peer.status == WifiP2pDevice.CONNECTED) {
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FrostedIconBadge(
                icon = Icons.Rounded.Devices,
                tint = if (peer.status == WifiP2pDevice.CONNECTED) LightSecondary else LightPrimary,
                shape = CircleShape,
                containerSize = 44.dp,
                iconSize = 22.dp,
                isHighlighted = peer.status == WifiP2pDevice.CONNECTED,
                highlightBorderColor = LightSecondary
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = peer.deviceName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${peer.statusLabel} • ${peer.deviceAddress}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isInviting || isPendingSend) {
                OutlinedButton(
                    onClick = onCancelConnection,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("cancel_peer_${peer.deviceAddress}")
                ) {
                    Text("Batalkan")
                }
            } else {
                Button(
                    onClick = onConnectOrSend,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("connect_peer_${peer.deviceAddress}")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (selectedFilesCount > 0) "Kirim ($selectedFilesCount)" else "Hubungkan",
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FrostedQuickActionTile(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    val containerColor = if (isActive) {
        Color(0xFF0F172A).copy(alpha = 0.94f)
    } else {
        Color(0xFF090D16).copy(alpha = 0.88f)
    }
    val borderColor = if (isActive) {
        Color(0xFF3B82F6).copy(alpha = 0.8f)
    } else {
        Color.White.copy(alpha = 0.18f)
    }
    val contentColor = if (isActive) {
        Color(0xFF60A5FA)
    } else {
        Color.White.copy(alpha = 0.92f)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(1.2.dp, borderColor),
        shadowElevation = if (isActive) 4.dp else 1.dp,
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .testTag(tag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FrostedIconBadge(
                icon = icon,
                contentDescription = label,
                tint = Color.White,
                shape = CircleShape,
                containerSize = 38.dp,
                iconSize = 20.dp,
                isHighlighted = isActive,
                highlightBorderColor = Color(0xFF60A5FA)
            )
            Text(
                text = label,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                color = contentColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

