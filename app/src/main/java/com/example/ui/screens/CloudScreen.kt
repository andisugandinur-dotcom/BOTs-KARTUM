package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.transfer.FormatUtils
import com.example.core.transfer.HttpShareServerState
import com.example.core.transfer.HttpUploadMethod
import com.example.core.transfer.OnlineTransferPhase
import com.example.core.transfer.QueuedFile
import com.example.data.local.CloudFileEntity
import com.example.data.local.CloudSessionEntity
import com.example.data.local.CloudSyncStatus
import com.example.ui.components.FilePreviewThumbnail
import com.example.ui.components.FrostedIconBadge
import com.example.ui.components.HttpDirectShareCard
import com.example.ui.components.OnlineServerUploadCard
import com.example.ui.components.OnlineTransferStatusCard
import com.example.ui.components.OnlineUrlDownloadCard
import com.example.ui.theme.LightPrimary
import com.example.ui.theme.LightSecondary

@Composable
fun CloudScreen(
    cloudFiles: List<CloudFileEntity>,
    cloudSessions: List<CloudSessionEntity>,
    queuedFiles: List<QueuedFile> = emptyList(),
    savedServerUrl: String = "",
    onlineTransferPhase: OnlineTransferPhase = OnlineTransferPhase.Idle,
    httpShareState: HttpShareServerState = HttpShareServerState(),
    onFilesPickedForOnline: (List<Uri>) -> Unit = {},
    onClearOnlineQueue: () -> Unit = {},
    onSendFilesOnline: (serverUrl: String, method: HttpUploadMethod, bearerToken: String) -> Unit = { _, _, _ -> },
    onDownloadOnlineFile: (url: String, customFileName: String?) -> Unit = { _, _ -> },
    onStartHttpShareLink: () -> Unit = {},
    onStopHttpShareLink: () -> Unit = {},
    onCancelOnlineTransfer: () -> Unit = {},
    onDismissOnlineResult: () -> Unit = {},
    onOpenSavedFile: (Uri, String?) -> Unit = { _, _ -> },
    onStartDownload: (Long) -> Unit,
    onCreateSession: (String, String) -> Unit,
    onDeleteFile: (Long) -> Unit,
    onDeleteSession: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var showCreateSessionDialog by remember { mutableStateOf(false) }
    var serverUrlInput by rememberSaveable { mutableStateOf(savedServerUrl) }
    var bearerTokenInput by rememberSaveable { mutableStateOf("") }
    var uploadMethod by rememberSaveable { mutableStateOf(HttpUploadMethod.POST_MULTIPART) }
    var downloadUrlInput by rememberSaveable { mutableStateOf("") }
    var customDownloadNameInput by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(savedServerUrl) {
        if (serverUrlInput.isBlank() && savedServerUrl.isNotBlank()) {
            serverUrlInput = savedServerUrl
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onFilesPickedForOnline(uris)
            Toast.makeText(context, "${uris.size} file ditambahkan ke antrean kirim online", Toast.LENGTH_SHORT).show()
        }
    }

    if (showCreateSessionDialog) {
        var roomName by remember { mutableStateOf("Sesi Online ${System.currentTimeMillis().toString().takeLast(4)}") }
        AlertDialog(
            onDismissRequest = { showCreateSessionDialog = false },
            title = { Text("Buat Sesi Kirim Online") },
            text = {
                OutlinedTextField(
                    value = roomName,
                    onValueChange = { roomName = it },
                    label = { Text("Nama Sesi / Ruang") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateSession(roomName, "Perangkat Ini")
                        showCreateSessionDialog = false
                    }
                ) {
                    Text("Buat Sesi")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateSessionDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    fun copyText(text: String, message: String) {
        clipboard.setText(AnnotatedString(text))
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    fun shareTextLink(url: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, url)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Bagikan tautan unduhan"))
        }.onFailure {
            Toast.makeText(context, "Tidak dapat membuka menu berbagi.", Toast.LENGTH_SHORT).show()
        }
    }

    val activeSyncFiles = cloudFiles.filter {
        it.syncStatus == CloudSyncStatus.UPLOADING.name || it.syncStatus == CloudSyncStatus.DOWNLOADING.name
    }
    val isOnlineBusy = onlineTransferPhase is OnlineTransferPhase.Transferring

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .testTag("cloud_screen_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Dashboard Header
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                        MaterialTheme.colorScheme.surface
                                    )
                                )
                            )
                            .padding(20.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                                        icon = Icons.Rounded.CloudSync,
                                        tint = LightPrimary,
                                        shape = RoundedCornerShape(14.dp),
                                        containerSize = 44.dp,
                                        iconSize = 22.dp
                                    )
                                    Column {
                                        Text(
                                            text = "BOTsDrop Kirim Online",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "HTTP/HTTPS & Tautan Web • Tanpa Firebase",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.secondary)
                                        )
                                        Text(
                                            text = if (httpShareState.isRunning) "Hosting" else "Internet",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { filePickerLauncher.launch(arrayOf("*/*")) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("upload_to_cloud_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CloudUpload,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text("Pilih File Online", modifier = Modifier.padding(start = 6.dp))
                                }

                                OutlinedButton(
                                    onClick = { showCreateSessionDialog = true },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("create_cloud_session_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Group,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text("Sesi Baru", modifier = Modifier.padding(start = 6.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Live Online Transfer Progress / Result
            item {
                OnlineTransferStatusCard(
                    phase = onlineTransferPhase,
                    onCancel = onCancelOnlineTransfer,
                    onDismiss = onDismissOnlineResult,
                    onCopyUrl = { copyText(it, "Tautan hasil disalin") },
                    onOpenSavedFile = onOpenSavedFile
                )
            }

            // Card 1: Send via Internet Server (HTTP/HTTPS)
            item {
                OnlineServerUploadCard(
                    queuedFiles = queuedFiles,
                    serverUrl = serverUrlInput,
                    bearerToken = bearerTokenInput,
                    uploadMethod = uploadMethod,
                    isTransferring = isOnlineBusy,
                    onServerUrlChange = { serverUrlInput = it },
                    onBearerTokenChange = { bearerTokenInput = it },
                    onMethodChange = { uploadMethod = it },
                    onPickFiles = { filePickerLauncher.launch(arrayOf("*/*")) },
                    onClearQueue = onClearOnlineQueue,
                    onStartUpload = {
                        onSendFilesOnline(serverUrlInput, uploadMethod, bearerTokenInput)
                    }
                )
            }

            // Card 2: Direct Web Share Link Server
            item {
                HttpDirectShareCard(
                    shareState = httpShareState,
                    hasQueuedFiles = queuedFiles.isNotEmpty(),
                    onStartShare = onStartHttpShareLink,
                    onStopShare = onStopHttpShareLink,
                    onCopyUrl = { copyText(it, "Tautan web disalin") },
                    onShareUrl = { shareTextLink(it) }
                )
            }

            // Card 3: Download from Internet URL
            item {
                OnlineUrlDownloadCard(
                    downloadUrl = downloadUrlInput,
                    customFileName = customDownloadNameInput,
                    isTransferring = isOnlineBusy,
                    onDownloadUrlChange = { downloadUrlInput = it },
                    onCustomFileNameChange = { customDownloadNameInput = it },
                    onStartDownload = {
                        onDownloadOnlineFile(downloadUrlInput, customDownloadNameInput.ifBlank { null })
                    }
                )
            }

            // Real-time Sync Status Indicator Card
            item {
                AnimatedVisibility(visible = activeSyncFiles.isNotEmpty()) {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Sync,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary
                                )
                                Text(
                                    text = "Sinkronisasi Aktif (${activeSyncFiles.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            activeSyncFiles.forEach { file ->
                                val isUploading = file.syncStatus == CloudSyncStatus.UPLOADING.name
                                val progress = if (isUploading) file.uploadProgress else file.downloadProgress
                                val percent = (progress * 100f).toInt()
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${if (isUploading) "Mengunggah" else "Mengunduh"} ${file.fileName}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = "$percent%",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.tertiary
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { progress },
                                        color = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(MaterialTheme.shapes.small)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Active Sessions
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Sesi Transfer Online (${cloudSessions.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (cloudSessions.isEmpty()) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = "Belum ada sesi online aktif. Buat tautan web langsung atau catat sesi baru.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    } else {
                        cloudSessions.forEach { session ->
                            CloudSessionCard(
                                session = session,
                                onDelete = { onDeleteSession(session.id) }
                            )
                        }
                    }
                }
            }

            // Online Uploaded Files List
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Daftar Tautan & Unggahan Online (${cloudFiles.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (cloudFiles.isEmpty()) {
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
                                    imageVector = Icons.Rounded.CloudUpload,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = "Belum Ada File Terkirim Online",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "File yang dikirim ke server HTTP/HTTPS akan muncul di sini beserta tautan hasilnya.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        cloudFiles.forEach { cloudFile ->
                            CloudFileCard(
                                cloudFile = cloudFile,
                                onDownload = { onStartDownload(cloudFile.id) },
                                onCopyLink = { copyText(cloudFile.shareLink, "Tautan disalin") },
                                onDelete = { onDeleteFile(cloudFile.id) }
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun CloudSessionCard(
    session: CloudSessionEntity,
    onDelete: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FrostedIconBadge(
                icon = Icons.Rounded.Group,
                tint = LightSecondary,
                shape = MaterialTheme.shapes.small,
                containerSize = 40.dp,
                iconSize = 20.dp
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = session.sessionName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${session.peerName} • ${session.fileCount} file (${FormatUtils.formatBytes(session.totalBytes)})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Hapus sesi",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CloudFileCard(
    cloudFile: CloudFileEntity,
    onDownload: () -> Unit,
    onCopyLink: () -> Unit,
    onDelete: () -> Unit
) {
    val isSynced = cloudFile.syncStatus == CloudSyncStatus.SYNCED.name
    val isUploading = cloudFile.syncStatus == CloudSyncStatus.UPLOADING.name
    val isDownloading = cloudFile.syncStatus == CloudSyncStatus.DOWNLOADING.name
    val isError = cloudFile.syncStatus == CloudSyncStatus.ERROR.name

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilePreviewThumbnail(
                    uri = if (cloudFile.localUri != null) Uri.parse(cloudFile.localUri) else Uri.EMPTY,
                    fileName = cloudFile.fileName,
                    mimeType = cloudFile.mimeType,
                    size = 48.dp
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = cloudFile.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${FormatUtils.formatBytes(cloudFile.fileSizeBytes)} • ${cloudFile.mimeType.substringAfter('/').uppercase()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    shape = MaterialTheme.shapes.extraSmall,
                    color = when {
                        isSynced -> MaterialTheme.colorScheme.secondaryContainer
                        isUploading || isDownloading -> MaterialTheme.colorScheme.tertiaryContainer
                        isError -> MaterialTheme.colorScheme.errorContainer
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = when {
                                isSynced -> Icons.Rounded.CloudDone
                                isUploading -> Icons.Rounded.CloudUpload
                                isDownloading -> Icons.Rounded.CloudDownload
                                isError -> Icons.Rounded.ErrorOutline
                                else -> Icons.Rounded.CloudSync
                            },
                            contentDescription = null,
                            tint = when {
                                isSynced -> MaterialTheme.colorScheme.secondary
                                isError -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.tertiary
                            },
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = when {
                                isSynced -> "Terkirim"
                                isUploading -> "Mengunggah..."
                                isDownloading -> "Mengunduh..."
                                isError -> "Gagal"
                                else -> "Tertunda"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                isSynced -> MaterialTheme.colorScheme.onSecondaryContainer
                                isError -> MaterialTheme.colorScheme.onErrorContainer
                                else -> MaterialTheme.colorScheme.onTertiaryContainer
                            }
                        )
                    }
                }
            }

            if (isUploading || isDownloading) {
                val prog = if (isUploading) cloudFile.uploadProgress else cloudFile.downloadProgress
                LinearProgressIndicator(
                    progress = { prog },
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(MaterialTheme.shapes.small)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = cloudFile.shareLink.ifBlank { "Tanpa tautan" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (cloudFile.shareLink.isNotBlank()) {
                        IconButton(
                            onClick = onCopyLink,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Salin tautan",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (isSynced && cloudFile.shareLink.isNotBlank()) {
                        IconButton(
                            onClick = onDownload,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudDownload,
                                contentDescription = "Unduh file",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Hapus file cloud",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
