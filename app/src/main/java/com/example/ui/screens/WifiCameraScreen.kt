package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.camera.CameraConnectionState
import com.example.core.camera.CameraMediaFile
import com.example.core.camera.CameraMediaFilter
import com.example.core.camera.CameraProtocolPreset
import com.example.core.camera.WifiCameraUiState
import com.example.ui.components.CameraMediaItemCard
import com.example.ui.components.DiscoveredCameraCard
import com.example.ui.components.FrostedIconBadge
import com.example.ui.components.LiveSnapshotPreviewCard
import com.example.ui.components.ManualCameraConnectCard
import com.example.ui.components.WifiCameraHeroCard
import com.example.ui.components.WifiCameraQrDialog
import com.example.ui.theme.LightPrimary

@Composable
fun WifiCameraScreen(
    cameraState: WifiCameraUiState,
    prefillUrl: String? = null,
    onConsumePrefillUrl: () -> Unit = {},
    onRefreshNetworkSummary: () -> Unit,
    onDiscoverCameras: () -> Unit,
    onConnectCamera: (rawUrl: String, preset: CameraProtocolPreset, username: String, password: String) -> Unit,
    onRefreshCameraFiles: () -> Unit,
    onRefreshPreview: () -> Unit,
    onCapturePhoto: (addToQueue: Boolean, onCaptured: (CameraMediaFile?) -> Unit) -> Unit,
    onDownloadFile: (CameraMediaFile, onComplete: (CameraMediaFile?) -> Unit) -> Unit,
    onAddFilesToQueue: (List<CameraMediaFile>, onComplete: (Int) -> Unit) -> Unit,
    onSaveFilesToVault: (List<CameraMediaFile>, onComplete: (Int) -> Unit) -> Unit,
    onPrepareShareFiles: (List<CameraMediaFile>, onReady: (List<Pair<Uri, String>>) -> Unit) -> Unit,
    onDisconnectCamera: () -> Unit,
    onDismissError: () -> Unit,
    onOpenWifiSettings: () -> Unit,
    onOpenQrScanner: () -> Unit,
    onShareUris: (List<Pair<Uri, String>>) -> Unit,
    onNavigateToP2pQueue: () -> Unit,
    onNavigateToCloudQueue: () -> Unit,
    onNavigateToVault: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var selectedPreset by rememberSaveable { mutableStateOf(CameraProtocolPreset.AUTO) }
    var urlInput by rememberSaveable { mutableStateOf("") }
    var usernameInput by rememberSaveable { mutableStateOf("") }
    var passwordInput by rememberSaveable { mutableStateOf("") }
    var showAuthFields by rememberSaveable { mutableStateOf(false) }
    var mediaFilter by rememberSaveable { mutableStateOf(CameraMediaFilter.ALL) }
    var selectedFileIds by rememberSaveable { mutableStateOf(setOf<String>()) }
    var showQrGeneratorDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        onRefreshNetworkSummary()
    }

    LaunchedEffect(prefillUrl) {
        val incoming = prefillUrl?.trim().orEmpty()
        if (incoming.isNotBlank()) {
            urlInput = incoming
            onConnectCamera(incoming, CameraProtocolPreset.AUTO, usernameInput.trim(), passwordInput)
            onConsumePrefillUrl()
        }
    }

    val connState = cameraState.connectionState
    val isConnecting = connState is CameraConnectionState.Connecting

    LaunchedEffect(connState) {
        if (connState !is CameraConnectionState.Connected) {
            selectedFileIds = emptySet()
        }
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
            item {
                WifiCameraHeroCard(
                    localIpv4 = cameraState.localIpv4,
                    gatewayIp = cameraState.gatewayIp,
                    activeWifiSsid = cameraState.activeWifiSsid,
                    wifiBindingMessage = cameraState.wifiBindingMessage,
                    isScanning = cameraState.isScanning,
                    scanStatusText = cameraState.scanStatusText,
                    discoveredCount = cameraState.discoveredCameras.size,
                    onDiscoverCameras = onDiscoverCameras,
                    onOpenWifiSettings = onOpenWifiSettings,
                    onOpenQrScanner = onOpenQrScanner,
                    onOpenQrGenerator = { showQrGeneratorDialog = true }
                )
            }

            if (connState is CameraConnectionState.Error) {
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
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = connState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onDismissError) {
                                Text("Tutup")
                            }
                        }
                    }
                }
            }

            if (connState !is CameraConnectionState.Connected) {
                if (cameraState.discoveredCameras.isNotEmpty()) {
                    item {
                        Text(
                            text = "Kamera Wi-Fi Terdeteksi",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    items(cameraState.discoveredCameras, key = { it.id }) { cam ->
                        DiscoveredCameraCard(
                            camera = cam,
                            isConnecting = isConnecting,
                            onConnect = {
                                urlInput = cam.snapshotUrl ?: cam.baseUrl
                                selectedPreset = cam.preset
                                onConnectCamera(cam.snapshotUrl ?: cam.baseUrl, cam.preset, usernameInput.trim(), passwordInput)
                            }
                        )
                    }
                }

                item {
                    ManualCameraConnectCard(
                        selectedPreset = selectedPreset,
                        urlInput = urlInput,
                        usernameInput = usernameInput,
                        passwordInput = passwordInput,
                        showAuthFields = showAuthFields,
                        gatewayIp = cameraState.gatewayIp,
                        isConnecting = isConnecting,
                        onSelectPreset = { preset ->
                            selectedPreset = preset
                            if (urlInput.isBlank() && preset.sampleHost.isNotBlank()) {
                                urlInput = "http://${preset.sampleHost}:${preset.defaultPort}"
                            }
                        },
                        onUrlChange = { urlInput = it },
                        onUsernameChange = { usernameInput = it },
                        onPasswordChange = { passwordInput = it },
                        onToggleAuthFields = { showAuthFields = !showAuthFields },
                        onConnectClick = {
                            onConnectCamera(urlInput, selectedPreset, usernameInput.trim(), passwordInput)
                        }
                    )
                }
            } else {
                // Connected Camera Workspace
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                        modifier = Modifier.testTag("connected_wifi_camera_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                FrostedIconBadge(
                                    icon = Icons.Rounded.PhotoCamera,
                                    contentDescription = connState.cameraName,
                                    tint = LightPrimary,
                                    shape = RoundedCornerShape(12.dp),
                                    containerSize = 42.dp,
                                    iconSize = 22.dp,
                                    isHighlighted = true
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Terhubung • ${connState.protocolLabel}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Text(
                                        text = connState.cameraName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = connState.baseUrl,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { showQrGeneratorDialog = true },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("show_connected_camera_qr_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.QrCode2,
                                        contentDescription = "Tampilkan QR koneksi kamera Wi-Fi",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = onRefreshCameraFiles,
                                    enabled = !connState.isLoadingFiles,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("refresh_camera_files_button")
                                ) {
                                    if (connState.isLoadingFiles) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Rounded.Refresh, contentDescription = "Muat ulang file kamera")
                                    }
                                }
                                IconButton(
                                    onClick = onDisconnectCamera,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("disconnect_wifi_camera_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.LinkOff,
                                        contentDescription = "Putuskan koneksi kamera",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }

                            connState.statusNotice?.let { notice ->
                                Text(
                                    text = notice,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                val isGoProShutterOnly = connState.preset == CameraProtocolPreset.GOPRO && connState.snapshotUrl == null
                if (connState.snapshotUrl != null || cameraState.lastSnapshotBytes != null || isGoProShutterOnly) {
                    item {
                        val lastUri = cameraState.lastSnapshotSavedUri
                        val lastName = cameraState.lastSnapshotFileName
                        LiveSnapshotPreviewCard(
                            snapshotBytes = cameraState.lastSnapshotBytes,
                            lastFileName = lastName,
                            isCapturing = connState.isCapturingSnapshot,
                            hasSnapshotEndpoint = connState.snapshotUrl != null,
                            isGoProShutterOnly = isGoProShutterOnly,
                            onRefreshPreview = onRefreshPreview,
                            onCaptureAndSave = {
                                onCapturePhoto(false) { captured ->
                                    val msg = if (captured != null) {
                                        "Foto ${captured.name} disimpan!"
                                    } else if (isGoProShutterOnly) {
                                        "Perintah shutter dikirim ke GoPro."
                                    } else {
                                        "Gagal mengambil snapshot dari kamera."
                                    }
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                            },
                            onShareCaptured = if (lastUri != null) {
                                { onShareUris(listOf(lastUri to "image/jpeg")) }
                            } else {
                                null
                            },
                            onQueueCaptured = if (lastUri != null) {
                                {
                                    val latestSnap = connState.files.firstOrNull { it.localSavedUri == lastUri }
                                    if (latestSnap != null) {
                                        onAddFilesToQueue(listOf(latestSnap)) { count ->
                                            if (count > 0) {
                                                Toast.makeText(context, "Foto masuk antrean transfer!", Toast.LENGTH_SHORT).show()
                                                onNavigateToP2pQueue()
                                            }
                                        }
                                    }
                                }
                            } else {
                                null
                            }
                        )
                    }
                }

                val filteredFiles = connState.files.filter { file ->
                    when (mediaFilter) {
                        CameraMediaFilter.ALL -> true
                        CameraMediaFilter.PHOTO -> file.isImage
                        CameraMediaFilter.VIDEO -> file.isVideo
                        CameraMediaFilter.OTHER -> !file.isImage && !file.isVideo
                    }
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CameraMediaFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = mediaFilter == filter,
                                onClick = { mediaFilter = filter },
                                label = { Text(filter.label) },
                                modifier = Modifier.testTag("camera_filter_${filter.name.lowercase()}")
                            )
                        }
                        if (filteredFiles.isNotEmpty()) {
                            val allSelected = filteredFiles.all { it.id in selectedFileIds }
                            TextButton(
                                onClick = {
                                    selectedFileIds = if (allSelected) emptySet() else filteredFiles.map { it.id }.toSet()
                                },
                                modifier = Modifier.testTag("camera_select_all_button")
                            ) {
                                Text(if (allSelected) "Batal Pilih" else "Pilih Semua (${filteredFiles.size})")
                            }
                        }
                    }
                }

                val selectedMedia = connState.files.filter { it.id in selectedFileIds }
                if (selectedMedia.isNotEmpty()) {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                            modifier = Modifier.testTag("camera_batch_share_bar")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "${selectedMedia.size} file kamera dipilih — Pilih tujuan berbagi:",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            Toast.makeText(context, "Menyiapkan ${selectedMedia.size} file...", Toast.LENGTH_SHORT).show()
                                            onPrepareShareFiles(selectedMedia) { pairs ->
                                                if (pairs.isNotEmpty()) onShareUris(pairs)
                                                else Toast.makeText(context, "Gagal menyiapkan file kamera.", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("camera_batch_system_share")
                                    ) {
                                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Text("Bagikan", modifier = Modifier.padding(start = 6.dp))
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            Toast.makeText(context, "Mengunduh ke Wadah...", Toast.LENGTH_SHORT).show()
                                            onSaveFilesToVault(selectedMedia) { savedCount ->
                                                if (savedCount > 0) {
                                                    Toast.makeText(context, "$savedCount file masuk Wadah & Portal Web!", Toast.LENGTH_SHORT).show()
                                                    onNavigateToVault()
                                                } else {
                                                    Toast.makeText(context, "Gagal menyimpan file ke Wadah.", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("camera_batch_save_vault")
                                    ) {
                                        Icon(Icons.Rounded.FolderCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Text("Wadah/Web", modifier = Modifier.padding(start = 6.dp))
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            onAddFilesToQueue(selectedMedia) { added ->
                                                if (added > 0) {
                                                    Toast.makeText(context, "$added file siap dikirim via Wi-Fi Direct", Toast.LENGTH_SHORT).show()
                                                    onNavigateToP2pQueue()
                                                } else {
                                                    Toast.makeText(context, "Gagal mengunduh file kamera.", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("camera_batch_send_p2p")
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Text("Wi-Fi Direct", modifier = Modifier.padding(start = 6.dp))
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            onAddFilesToQueue(selectedMedia) { added ->
                                                if (added > 0) {
                                                    Toast.makeText(context, "$added file siap diunggah ke Cloud / Web", Toast.LENGTH_SHORT).show()
                                                    onNavigateToCloudQueue()
                                                } else {
                                                    Toast.makeText(context, "Gagal mengunduh file kamera.", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("camera_batch_send_cloud")
                                    ) {
                                        Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Text("Cloud / Web", modifier = Modifier.padding(start = 6.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                if (filteredFiles.isEmpty()) {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = "Belum ada file media pada filter ini. Gunakan tombol Segarkan atau Ambil Foto untuk menangkap gambar langsung dari kamera.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(filteredFiles, key = { it.id }) { file ->
                        CameraMediaItemCard(
                            file = file,
                            authHeader = connState.authHeader,
                            isSelected = file.id in selectedFileIds,
                            downloadProgress = cameraState.downloadingFileIds[file.id],
                            onToggleSelect = {
                                selectedFileIds = if (file.id in selectedFileIds) {
                                    selectedFileIds - file.id
                                } else {
                                    selectedFileIds + file.id
                                }
                            },
                            onDownload = {
                                onDownloadFile(file) { result ->
                                    val msg = if (result != null) "${file.name} tersimpan ke Download/BOTsDrop" else "Gagal mengunduh ${file.name}"
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                            },
                            onShareSystem = {
                                onPrepareShareFiles(listOf(file)) { pairs ->
                                    if (pairs.isNotEmpty()) onShareUris(pairs)
                                    else Toast.makeText(context, "Gagal menyiapkan ${file.name}", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onAddToTransferQueue = {
                                onAddFilesToQueue(listOf(file)) { count ->
                                    if (count > 0) {
                                        Toast.makeText(context, "${file.name} ditambahkan ke antrean Transfer!", Toast.LENGTH_SHORT).show()
                                        onNavigateToP2pQueue()
                                    }
                                }
                            },
                            onSaveToVault = {
                                onSaveFilesToVault(listOf(file)) { count ->
                                    if (count > 0) {
                                        Toast.makeText(context, "${file.name} masuk Wadah & Portal Web!", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showQrGeneratorDialog) {
        val connected = connState as? CameraConnectionState.Connected
        val prefillUrl = connected?.let { it.snapshotUrl ?: it.baseUrl }
            ?: urlInput.ifBlank { cameraState.gatewayIp?.let { "http://$it" }.orEmpty() }
        val prefillName = connected?.cameraName.orEmpty()
        val prefillPreset = connected?.preset ?: selectedPreset
        WifiCameraQrDialog(
            initialCameraUrl = prefillUrl,
            initialCameraName = prefillName,
            initialPreset = prefillPreset,
            initialWifiSsid = cameraState.activeWifiSsid.orEmpty(),
            initialUsername = usernameInput,
            initialPassword = passwordInput,
            gatewayIp = cameraState.gatewayIp,
            onCopyPayload = { qrText ->
                clipboard.setText(AnnotatedString(qrText))
                Toast.makeText(context, "Kode QR koneksi kamera disalin", Toast.LENGTH_SHORT).show()
            },
            onShareInfo = { summary ->
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "QR Koneksi Kamera Wi-Fi BOTsDrop")
                    putExtra(Intent.EXTRA_TEXT, summary)
                }
                runCatching {
                    context.startActivity(Intent.createChooser(intent, "Bagikan Koneksi Kamera"))
                }.onFailure {
                    Toast.makeText(context, "Gagal membuka menu berbagi.", Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { showQrGeneratorDialog = false }
        )
    }
}
