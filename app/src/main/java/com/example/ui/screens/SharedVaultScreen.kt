package com.example.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DevicesOther
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import com.example.core.vault.VaultFolderCategories
import com.example.core.vault.VaultFolderGroup
import com.example.ui.components.FrostedIconBadge
import com.example.ui.components.TransferCircularProgressBadge
import com.example.ui.components.TransferCircularProgressIndicator
import com.example.ui.theme.LightPrimary
import com.example.ui.theme.LightSecondary
import com.example.ui.theme.LightTertiary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.core.transfer.FormatUtils
import com.example.core.vault.RemoteVaultFile
import com.example.core.vault.RemoteVaultState
import com.example.core.vault.SharedVaultState
import com.example.core.vault.VaultFileItem
import com.example.core.vault.VaultStorageType
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.io.File

private enum class VaultTab(val label: String) {
    INTERNAL_STORAGE("Internal"),
    EXTERNAL_STORAGE("Eksternal"),
    EXPLORE_OTHERS("HP Lain")
}

private enum class VaultFilter(val label: String) {
    ALL("Semua"),
    IMAGES("Foto"),
    VIDEOS("Video"),
    AUDIO("Audio"),
    DOCUMENTS("Dokumen")
}

@Composable
fun SharedVaultScreen(
    vaultState: SharedVaultState,
    remoteVaultState: RemoteVaultState,
    deviceAlias: String,
    onUploadFiles: (List<Uri>) -> Unit,
    onDeleteFile: (String) -> Unit,
    onClearVault: () -> Unit,
    onStartHosting: () -> Unit,
    onStopHosting: () -> Unit,
    onDismissError: () -> Unit,
    onConnectRemote: (String) -> Unit,
    onDisconnectRemote: () -> Unit,
    onDownloadRemoteFile: (RemoteVaultFile, onProgress: ((Int, Long) -> Unit)?, onComplete: ((Boolean) -> Unit)?) -> Unit,
    onOpenLocalFile: (Uri, String?) -> Unit,
    onRequestScanQr: () -> Unit,
    onMoveFileToFolder: ((fileId: String, newFolder: String) -> Unit)? = null,
    onCreateCustomFolder: ((folderName: String) -> Unit)? = null,
    onDeleteCustomFolder: ((folderName: String, deleteFiles: Boolean) -> Unit)? = null,
    onSetActiveFolderFilter: ((folderName: String?) -> Unit)? = null,
    onUploadFilesToFolder: ((uris: List<Uri>, targetFolder: String?) -> Unit)? = null,
    onUploadExternalFilesToFolder: ((uris: List<Uri>, targetFolder: String?) -> Unit)? = null,
    onDeleteExternalFile: ((String) -> Unit)? = null,
    onClearExternalVault: (() -> Unit)? = null,
    onMountExternalFolder: ((Uri) -> Unit)? = null,
    onUnmountExternalFolder: (() -> Unit)? = null,
    onRefreshStorage: (() -> Unit)? = null,
    onMoveExternalFileToFolder: ((fileId: String, newFolder: String) -> Unit)? = null,
    onCreateExternalCustomFolder: ((folderName: String) -> Unit)? = null,
    onDeleteExternalCustomFolder: ((folderName: String, deleteFiles: Boolean) -> Unit)? = null,
    onSetActiveExternalFolderFilter: ((folderName: String?) -> Unit)? = null,
    onCopyFileToOtherStorage: ((fileId: String, targetStorage: VaultStorageType, onComplete: ((Boolean) -> Unit)?) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var selectedTab by rememberSaveable { mutableStateOf(VaultTab.INTERNAL_STORAGE) }
    var selectedFilter by rememberSaveable { mutableStateOf(VaultFilter.ALL) }
    var previewTargetItem by remember { mutableStateOf<Any?>(null) } // VaultFileItem or RemoteVaultFile
    var showClearDialog by remember { mutableStateOf(false) }
    var showClearExternalDialog by remember { mutableStateOf(false) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var showCreateExternalFolderDialog by remember { mutableStateOf(false) }
    var fileToMove by remember { mutableStateOf<VaultFileItem?>(null) }
    var customFolderToDelete by remember { mutableStateOf<Pair<String, Boolean>?>(null) } // folderName to isExternal
    var remoteActiveCategoryFilter by rememberSaveable { mutableStateOf<String?>(null) }

    val activeFolder = vaultState.activeFolderFilter
    val filesInFolder = remember(vaultState.files, activeFolder) {
        if (activeFolder.isNullOrBlank()) {
            vaultState.files
        } else {
            vaultState.files.filter { it.folderCategory.equals(activeFolder, ignoreCase = true) }
        }
    }

    val filteredFiles = remember(filesInFolder, selectedFilter) {
        when (selectedFilter) {
            VaultFilter.ALL -> filesInFolder
            VaultFilter.IMAGES -> filesInFolder.filter { it.isImage }
            VaultFilter.VIDEOS -> filesInFolder.filter { it.isVideo }
            VaultFilter.AUDIO -> filesInFolder.filter { it.isAudio }
            VaultFilter.DOCUMENTS -> filesInFolder.filter { it.isDocument }
        }
    }

    val activeExternalFolder = vaultState.activeExternalFolderFilter
    val externalFilesInFolder = remember(vaultState.externalFiles, activeExternalFolder) {
        if (activeExternalFolder.isNullOrBlank()) {
            vaultState.externalFiles
        } else {
            vaultState.externalFiles.filter { it.folderCategory.equals(activeExternalFolder, ignoreCase = true) }
        }
    }

    val filteredExternalFiles = remember(externalFilesInFolder, selectedFilter) {
        when (selectedFilter) {
            VaultFilter.ALL -> externalFilesInFolder
            VaultFilter.IMAGES -> externalFilesInFolder.filter { it.isImage }
            VaultFilter.VIDEOS -> externalFilesInFolder.filter { it.isVideo }
            VaultFilter.AUDIO -> externalFilesInFolder.filter { it.isAudio }
            VaultFilter.DOCUMENTS -> externalFilesInFolder.filter { it.isDocument }
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            if (onUploadFilesToFolder != null) {
                onUploadFilesToFolder(uris, activeFolder)
            } else {
                onUploadFiles(uris)
            }
            val targetMsg = if (!activeFolder.isNullOrBlank()) " ke folder '$activeFolder'" else ""
            Toast.makeText(
                context,
                "${uris.size} file berhasil diunggah$targetMsg ke Penyimpanan Internal",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val externalFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onUploadExternalFilesToFolder?.invoke(uris, activeExternalFolder)
            val targetMsg = if (!activeExternalFolder.isNullOrBlank()) " ke folder '$activeExternalFolder'" else ""
            Toast.makeText(
                context,
                "${uris.size} file berhasil diunggah$targetMsg ke Penyimpanan Eksternal",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val externalTreePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            onMountExternalFolder?.invoke(treeUri)
            Toast.makeText(
                context,
                "Folder Penyimpanan Eksternal berhasil dihubungkan",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun copyToClipboard(text: String, label: String = "Tautan disalin") {
        clipboard.setText(AnnotatedString(text))
        Toast.makeText(context, label, Toast.LENGTH_SHORT).show()
    }

    fun shareLink(url: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, url)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Bagikan tautan file"))
        }.onFailure {
            Toast.makeText(context, "Tidak dapat membuka menu berbagi", Toast.LENGTH_SHORT).show()
        }
    }

    fun openInBrowser(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(context, "Tidak ada browser untuk membuka tautan", Toast.LENGTH_SHORT).show()
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .testTag("shared_vault_screen_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Segmented Header
            item {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    VaultTab.entries.forEachIndexed { index, tab ->
                        val icon = when (tab) {
                            VaultTab.INTERNAL_STORAGE -> Icons.Rounded.Memory
                            VaultTab.EXTERNAL_STORAGE -> Icons.Rounded.SdStorage
                            VaultTab.EXPLORE_OTHERS -> Icons.Rounded.DevicesOther
                        }
                        SegmentedButton(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = VaultTab.entries.size
                            ),
                            icon = {
                                SegmentedButtonDefaults.Icon(active = selectedTab == tab) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("vault_tab_${tab.name.lowercase()}")
                        ) {
                            Text(
                                text = tab.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (selectedTab == VaultTab.INTERNAL_STORAGE) {
                // Storage Overview Card (Penyimpanan Internal)
                item {
                    VaultStorageOverviewCard(
                        vaultState = vaultState,
                        deviceAlias = deviceAlias,
                        onPickFiles = { filePickerLauncher.launch(arrayOf("*/*")) },
                        onClearVault = { showClearDialog = true }
                    )
                }

                // Kategori Folder Card (Organize Shared Files by Folder Categories)
                item {
                    VaultFolderCategoriesOverviewCard(
                        title = "Kategori Folder Penyimpanan Internal",
                        isExternal = false,
                        folderGroups = vaultState.folderGroups,
                        activeFolder = activeFolder,
                        onSelectFolder = { onSetActiveFolderFilter?.invoke(it) },
                        onCreateFolder = { showCreateFolderDialog = true },
                        onDeleteFolder = { customFolderToDelete = it to false }
                    )
                }

                // Active Folder Filter Indicator Banner
                if (!activeFolder.isNullOrBlank()) {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth().testTag("active_folder_banner")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Folder,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "Folder: $activeFolder",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Text(
                                            text = "${filteredFiles.size} berkas dalam kategori ini",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                        )
                                    }
                                }

                                TextButton(
                                    onClick = { onSetActiveFolderFilter?.invoke(null) },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("clear_folder_filter_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text("Semua Folder", modifier = Modifier.padding(start = 4.dp))
                                }
                            }
                        }
                    }
                }

                // Hosting / Direct Web Share Card
                item {
                    VaultHostingControlCard(
                        vaultState = vaultState,
                        deviceAlias = deviceAlias,
                        onStartHosting = onStartHosting,
                        onStopHosting = onStopHosting,
                        onCopyUrl = { copyToClipboard(it) },
                        onShareUrl = { shareLink(it) },
                        onOpenBrowser = { openInBrowser(it) },
                        onDismissError = onDismissError
                    )
                }

                // Filter Row
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(VaultFilter.entries) { filter ->
                            val filterIcon = when (filter) {
                                VaultFilter.ALL -> Icons.Rounded.GridView
                                VaultFilter.IMAGES -> Icons.Rounded.PhotoLibrary
                                VaultFilter.VIDEOS -> Icons.Rounded.VideoLibrary
                                VaultFilter.AUDIO -> Icons.Rounded.LibraryMusic
                                VaultFilter.DOCUMENTS -> Icons.Rounded.Article
                            }
                            FilterChip(
                                selected = selectedFilter == filter,
                                onClick = { selectedFilter = filter },
                                leadingIcon = {
                                    Icon(
                                        imageVector = filterIcon,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(filter.label) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            )
                        }
                    }
                }

                if (filteredFiles.isEmpty()) {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FolderShared,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                    modifier = Modifier.size(48.dp)
                                )
                                Text(
                                    text = if (!activeFolder.isNullOrBlank()) "Belum Ada File di Folder '$activeFolder'" else "Belum Ada File di Penyimpanan Internal",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (!activeFolder.isNullOrBlank()) "Unggah berkas baru langsung ke dalam folder ini." else "Pilih file dari ponsel Anda untuk disimpan di Penyimpanan Internal agar mudah dikelola dan dibagikan.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Button(
                                    onClick = { filePickerLauncher.launch(arrayOf("*/*")) },
                                    modifier = Modifier
                                        .padding(top = 8.dp)
                                        .minimumInteractiveComponentSize()
                                        .testTag("upload_vault_empty_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.UploadFile,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (!activeFolder.isNullOrBlank()) "Unggah ke Folder '$activeFolder'" else "Unggah ke Internal",
                                        modifier = Modifier.padding(start = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    items(filteredFiles, key = { it.id }) { file ->
                        LocalVaultFileCard(
                            file = file,
                            onPreview = { previewTargetItem = file },
                            onOpenSystem = {
                                val uri = if (file.isSafDocument && !file.contentUriString.isNullOrBlank()) {
                                    Uri.parse(file.contentUriString)
                                } else {
                                    Uri.fromFile(File(file.localFilePath))
                                }
                                onOpenLocalFile(uri, file.mimeType)
                            },
                            onDelete = { onDeleteFile(file.id) },
                            onMoveFolder = { fileToMove = file },
                            onCopyToOtherStorage = if (onCopyFileToOtherStorage != null) {
                                {
                                    onCopyFileToOtherStorage(file.id, VaultStorageType.EXTERNAL) { ok ->
                                        val msg = if (ok) {
                                            "'${file.name}' disalin ke Penyimpanan Eksternal"
                                        } else {
                                            "Gagal menyalin '${file.name}'"
                                        }
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    }
                                }
                            } else null
                        )
                    }
                }
            } else if (selectedTab == VaultTab.EXTERNAL_STORAGE) {
                // External Storage Overview Card
                item {
                    ExternalStorageOverviewCard(
                        vaultState = vaultState,
                        deviceAlias = deviceAlias,
                        onPickFiles = { externalFilePickerLauncher.launch(arrayOf("*/*")) },
                        onMountFolder = { externalTreePickerLauncher.launch(null) },
                        onUnmountFolder = { onUnmountExternalFolder?.invoke() },
                        onRefreshStorage = { onRefreshStorage?.invoke() },
                        onClearAppExternal = { showClearExternalDialog = true }
                    )
                }

                // External Folder Categories Card
                item {
                    VaultFolderCategoriesOverviewCard(
                        title = "Kategori Folder Penyimpanan Eksternal",
                        isExternal = true,
                        folderGroups = vaultState.externalFolderGroups,
                        activeFolder = activeExternalFolder,
                        onSelectFolder = { onSetActiveExternalFolderFilter?.invoke(it) },
                        onCreateFolder = { showCreateExternalFolderDialog = true },
                        onDeleteFolder = { customFolderToDelete = it to true }
                    )
                }

                // Active External Folder Filter Banner
                if (!activeExternalFolder.isNullOrBlank()) {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth().testTag("active_external_folder_banner")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Folder,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "Folder Eksternal: $activeExternalFolder",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        Text(
                                            text = "${filteredExternalFiles.size} berkas dalam kategori ini",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                                        )
                                    }
                                }

                                TextButton(
                                    onClick = { onSetActiveExternalFolderFilter?.invoke(null) },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("clear_external_folder_filter_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text("Semua Folder", modifier = Modifier.padding(start = 4.dp))
                                }
                            }
                        }
                    }
                }

                // Hosting / Direct Web Share Card (shares both Internal & External files)
                item {
                    VaultHostingControlCard(
                        vaultState = vaultState,
                        deviceAlias = deviceAlias,
                        onStartHosting = onStartHosting,
                        onStopHosting = onStopHosting,
                        onCopyUrl = { copyToClipboard(it) },
                        onShareUrl = { shareLink(it) },
                        onOpenBrowser = { openInBrowser(it) },
                        onDismissError = onDismissError
                    )
                }

                // Filter Row
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(VaultFilter.entries) { filter ->
                            val filterIcon = when (filter) {
                                VaultFilter.ALL -> Icons.Rounded.GridView
                                VaultFilter.IMAGES -> Icons.Rounded.PhotoLibrary
                                VaultFilter.VIDEOS -> Icons.Rounded.VideoLibrary
                                VaultFilter.AUDIO -> Icons.Rounded.LibraryMusic
                                VaultFilter.DOCUMENTS -> Icons.Rounded.Article
                            }
                            FilterChip(
                                selected = selectedFilter == filter,
                                onClick = { selectedFilter = filter },
                                leadingIcon = {
                                    Icon(
                                        imageVector = filterIcon,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(filter.label) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            )
                        }
                    }
                }

                if (filteredExternalFiles.isEmpty()) {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SdCard,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary.copy(alpha = 0.75f),
                                    modifier = Modifier.size(48.dp)
                                )
                                Text(
                                    text = if (!activeExternalFolder.isNullOrBlank()) "Belum Ada File di Folder '$activeExternalFolder'" else "Belum Ada File di Penyimpanan Eksternal",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "Pilih folder eksternal / kartu SD / USB OTG atau unggah file ke Penyimpanan Eksternal agar dapat dikelola dan dibagikan.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Row(
                                    modifier = Modifier.padding(top = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { externalTreePickerLauncher.launch(null) },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("mount_external_folder_empty_button")
                                    ) {
                                        Icon(Icons.Rounded.FolderOpen, null, modifier = Modifier.size(18.dp))
                                        Text("Pilih Folder SD", modifier = Modifier.padding(start = 6.dp))
                                    }
                                    Button(
                                        onClick = { externalFilePickerLauncher.launch(arrayOf("*/*")) },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("upload_external_empty_button")
                                    ) {
                                        Icon(Icons.Rounded.UploadFile, null, modifier = Modifier.size(18.dp))
                                        Text("Unggah File", modifier = Modifier.padding(start = 6.dp))
                                    }
                                }
                            }
                        }
                    }
                } else {
                    items(filteredExternalFiles, key = { it.id }) { file ->
                        LocalVaultFileCard(
                            file = file,
                            onPreview = { previewTargetItem = file },
                            onOpenSystem = {
                                val uri = if (file.isSafDocument && !file.contentUriString.isNullOrBlank()) {
                                    Uri.parse(file.contentUriString)
                                } else {
                                    Uri.fromFile(File(file.localFilePath))
                                }
                                onOpenLocalFile(uri, file.mimeType)
                            },
                            onDelete = { onDeleteExternalFile?.invoke(file.id) },
                            onMoveFolder = { fileToMove = file },
                            onCopyToOtherStorage = if (onCopyFileToOtherStorage != null) {
                                {
                                    onCopyFileToOtherStorage(file.id, VaultStorageType.INTERNAL) { ok ->
                                        val msg = if (ok) {
                                            "'${file.name}' disalin ke Penyimpanan Internal"
                                        } else {
                                            "Gagal menyalin '${file.name}'"
                                        }
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    }
                                }
                            } else null
                        )
                    }
                }
            } else {
                // Tab 2: Remote Peer Explorer
                item {
                    RemotePeerConnectCard(
                        remoteState = remoteVaultState,
                        onConnect = onConnectRemote,
                        onDisconnect = onDisconnectRemote,
                        onScanQr = onRequestScanQr
                    )
                }

                when (val state = remoteVaultState) {
                    is RemoteVaultState.Idle -> {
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
                                        imageVector = Icons.Rounded.Wifi,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Text(
                                        text = "Hubungkan ke Ponsel Pengguna Lain",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Masukkan alamat IP perangkat lain atau pindai kode QR untuk melihat file yang dibagikan secara langsung.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }

                    is RemoteVaultState.Connecting -> {
                        item {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainer
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(20.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                    Column {
                                        Text(
                                            text = "Menghubungkan ke ${state.targetUrl}...",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Memuat daftar file dari memori ponsel lawan...",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    is RemoteVaultState.Error -> {
                        item {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.errorContainer
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                    Text(
                                        text = state.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    is RemoteVaultState.Connected -> {
                        item {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(
                                            text = "Ponsel: ${state.hostDeviceName}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Text(
                                            text = "${state.files.size} file dapat dilihat langsung",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onConnectRemote(state.hostBaseUrl) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = "Muat ulang",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }

                        val remoteGroups = state.folderGroups
                        if (remoteGroups.size > 1) {
                            item {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("remote_vault_folder_filter_row")
                                ) {
                                    item {
                                        FilterChip(
                                            selected = remoteActiveCategoryFilter == null,
                                            onClick = { remoteActiveCategoryFilter = null },
                                            label = { Text("Semua (${state.files.size})") },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        )
                                    }
                                    items(remoteGroups) { rGroup ->
                                        FilterChip(
                                            selected = remoteActiveCategoryFilter == rGroup.folderName,
                                            onClick = {
                                                remoteActiveCategoryFilter = if (remoteActiveCategoryFilter == rGroup.folderName) null else rGroup.folderName
                                            },
                                            label = { Text("${rGroup.folderName} (${rGroup.fileCount})") },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        )
                                    }
                                }
                            }
                        }

                        val displayedRemoteFiles = if (remoteActiveCategoryFilter.isNullOrBlank()) {
                            state.files
                        } else {
                            state.files.filter { it.folderCategory.equals(remoteActiveCategoryFilter, ignoreCase = true) }
                        }

                        if (displayedRemoteFiles.isEmpty()) {
                            item {
                                Text(
                                    text = if (remoteActiveCategoryFilter != null) "Tidak ada file di folder '${remoteActiveCategoryFilter}'." else "Tidak ada file yang dibagikan pada ponsel ini.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        } else {
                            items(displayedRemoteFiles, key = { it.id }) { rFile ->
                                RemoteVaultFileCard(
                                    file = rFile,
                                    onPreview = { previewTargetItem = rFile },
                                    onDownload = {
                                        onDownloadRemoteFile(
                                            rFile,
                                            null,
                                            { success ->
                                                val msg = if (success) "File berhasil disimpan ke HP Anda" else "Gagal mengunduh file"
                                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            }
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Direct Media Viewer Modal
    if (previewTargetItem != null) {
        VaultMediaViewerDialog(
            item = previewTargetItem!!,
            onDismiss = { previewTargetItem = null },
            onOpenInBrowser = { url -> openInBrowser(url) }
        )
    }

    // Clear Internal Vault Confirmation Dialog
    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Kosongkan Penyimpanan Internal?") },
            text = {
                Text("Semua file yang diunggah ke Penyimpanan Internal aplikasi ini akan dihapus.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearVault()
                        showClearDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Hapus Semua")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    // Clear External App Vault Confirmation Dialog
    if (showClearExternalDialog) {
        AlertDialog(
            onDismissRequest = { showClearExternalDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Kosongkan Penyimpanan Eksternal?") },
            text = {
                Text("Semua file yang diunggah ke ruang Eksternal aplikasi akan dihapus. Folder SD Card / USB terhubung (SAF) tidak akan dihapus otomatis.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearExternalVault?.invoke()
                        showClearExternalDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Hapus Semua")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearExternalDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    // Create Custom Folder Dialog (Internal)
    if (showCreateFolderDialog) {
        CreateCustomFolderDialog(
            storageLabel = "Penyimpanan Internal",
            onDismiss = { showCreateFolderDialog = false },
            onConfirm = { name ->
                onCreateCustomFolder?.invoke(name)
                showCreateFolderDialog = false
                Toast.makeText(context, "Folder '$name' berhasil dibuat", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // Create Custom Folder Dialog (External)
    if (showCreateExternalFolderDialog) {
        CreateCustomFolderDialog(
            storageLabel = "Penyimpanan Eksternal",
            onDismiss = { showCreateExternalFolderDialog = false },
            onConfirm = { name ->
                onCreateExternalCustomFolder?.invoke(name)
                showCreateExternalFolderDialog = false
                Toast.makeText(context, "Folder eksternal '$name' berhasil dibuat", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // Move File to Folder Dialog
    if (fileToMove != null) {
        val target = fileToMove!!
        val isExternalTarget = target.storageType == VaultStorageType.EXTERNAL
        val allFolders = remember(vaultState.customFolders, vaultState.externalCustomFolders, isExternalTarget) {
            val customList = if (isExternalTarget) vaultState.externalCustomFolders else vaultState.customFolders
            (VaultFolderCategories.DEFAULT_CATEGORIES + customList).distinct()
        }
        MoveFolderDialog(
            file = target,
            availableFolders = allFolders,
            onDismiss = { fileToMove = null },
            onConfirmMove = { newFolder ->
                if (isExternalTarget) {
                    onMoveExternalFileToFolder?.invoke(target.id, newFolder)
                } else {
                    onMoveFileToFolder?.invoke(target.id, newFolder)
                }
                fileToMove = null
                Toast.makeText(context, "Berkas dipindahkan ke folder '$newFolder'", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // Delete Custom Folder Dialog
    if (customFolderToDelete != null) {
        val (targetFolder, isExternal) = customFolderToDelete!!
        DeleteCustomFolderDialog(
            folderName = targetFolder,
            onDismiss = { customFolderToDelete = null },
            onConfirmDelete = { deleteFiles ->
                if (isExternal) {
                    onDeleteExternalCustomFolder?.invoke(targetFolder, deleteFiles)
                } else {
                    onDeleteCustomFolder?.invoke(targetFolder, deleteFiles)
                }
                customFolderToDelete = null
                Toast.makeText(context, "Folder '$targetFolder' dihapus", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
private fun categoryIconForType(iconType: String) = when (iconType) {
    "PHOTOS" -> Icons.Rounded.PhotoLibrary
    "VIDEOS" -> Icons.Rounded.VideoLibrary
    "AUDIO" -> Icons.Rounded.LibraryMusic
    "DOCUMENTS" -> Icons.Rounded.Article
    "ARCHIVES" -> Icons.Rounded.Inventory2
    else -> Icons.Rounded.FolderSpecial
}

@Composable
private fun categoryAccentColor(iconType: String, isExternal: Boolean): Color = when (iconType) {
    "PHOTOS" -> MaterialTheme.colorScheme.primary
    "VIDEOS" -> MaterialTheme.colorScheme.tertiary
    "AUDIO" -> MaterialTheme.colorScheme.secondary
    "DOCUMENTS" -> if (isExternal) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
    "ARCHIVES" -> MaterialTheme.colorScheme.tertiary
    else -> if (isExternal) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
}

private fun categoryIconOnWhiteTint(iconType: String, isExternal: Boolean): Color = when (iconType) {
    "PHOTOS" -> LightPrimary
    "VIDEOS" -> LightTertiary
    "AUDIO" -> LightSecondary
    "DOCUMENTS" -> if (isExternal) LightSecondary else LightPrimary
    "ARCHIVES" -> LightTertiary
    else -> if (isExternal) LightSecondary else LightPrimary
}

@Composable
private fun VaultFolderCategoriesOverviewCard(
    title: String,
    isExternal: Boolean = false,
    folderGroups: List<VaultFolderGroup>,
    activeFolder: String?,
    onSelectFolder: (String?) -> Unit,
    onCreateFolder: () -> Unit,
    onDeleteFolder: (String) -> Unit
) {
    val accentColor = if (isExternal) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
    val accentContainer = if (isExternal) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer
    val onAccentContainer = if (isExternal) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onPrimaryContainer
    val totalFilesCount = remember(folderGroups) { folderGroups.sumOf { it.fileCount } }
    val totalFolderBytes = remember(folderGroups) { folderGroups.sumOf { it.totalSizeBytes } }
    val rows = remember(folderGroups) { folderGroups.chunked(2) }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f)),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vault_folder_categories_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            accentContainer.copy(alpha = 0.22f),
                            MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    )
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header with Squircle Badge + Action Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    FrostedIconBadge(
                        icon = if (isExternal) Icons.Rounded.SdStorage else Icons.Rounded.FolderCopy,
                        tint = if (isExternal) LightSecondary else LightPrimary,
                        shape = RoundedCornerShape(12.dp),
                        containerSize = 42.dp,
                        iconSize = 22.dp
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${folderGroups.size} Kategori • $totalFilesCount Berkas (${FormatUtils.formatBytes(totalFolderBytes)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                FilledTonalButton(
                    onClick = onCreateFolder,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("create_custom_folder_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CreateNewFolder,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "+ Baru",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }
            }

            // Quick "Semua Folder" Reset Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val allSelected = activeFolder.isNullOrBlank()
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (allSelected) accentColor else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (allSelected) accentColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier
                        .clickable { onSelectFolder(null) }
                        .testTag("folder_category_all_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GridView,
                            contentDescription = null,
                            tint = if (allSelected) {
                                if (isExternal) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onPrimary
                            } else {
                                accentColor
                            },
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Semua Folder ($totalFilesCount)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (allSelected) {
                                if (isExternal) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = accentContainer.copy(alpha = 0.45f)
                ) {
                    Text(
                        text = if (isExternal) "Eksternal / SD" else "Memori Internal",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = onAccentContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }

            // 2-Column Balanced Folder Grid
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rows.forEach { rowGroups ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowGroups.forEach { group ->
                            val isSelected = activeFolder.equals(group.folderName, ignoreCase = true)
                            val isCustom = !VaultFolderCategories.DEFAULT_CATEGORIES.contains(group.folderName)
                            val cardAccent = categoryAccentColor(group.iconType, isExternal)
                            val proportion = if (totalFilesCount > 0) {
                                (group.fileCount.toFloat() / totalFilesCount.toFloat()).coerceIn(0f, 1f)
                            } else {
                                0f
                            }

                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) {
                                    cardAccent.copy(alpha = 0.14f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f)
                                },
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) {
                                        cardAccent
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                    }
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        if (isSelected) {
                                            onSelectFolder(null)
                                        } else {
                                            onSelectFolder(group.folderName)
                                        }
                                    }
                                    .testTag("folder_category_card_${group.folderName}")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        FrostedIconBadge(
                                            icon = categoryIconForType(group.iconType),
                                            tint = categoryIconOnWhiteTint(group.iconType, isExternal),
                                            shape = RoundedCornerShape(10.dp),
                                            containerSize = 36.dp,
                                            iconSize = 19.dp,
                                            isHighlighted = isSelected,
                                            highlightBorderColor = cardAccent
                                        )

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            if (isSelected) {
                                                Icon(
                                                    imageVector = Icons.Rounded.CheckCircle,
                                                    contentDescription = "Folder dipilih",
                                                    tint = cardAccent,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            } else {
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = MaterialTheme.colorScheme.surfaceContainerHighest
                                                ) {
                                                    Text(
                                                        text = "${group.fileCount}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (group.fileCount > 0) cardAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }

                                            if (isCustom) {
                                                IconButton(
                                                    onClick = { onDeleteFolder(group.folderName) },
                                                    modifier = Modifier.size(26.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.DeleteOutline,
                                                        contentDescription = "Hapus folder ${group.folderName}",
                                                        tint = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = group.folderName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${group.fileCount} berkas • ${FormatUtils.formatBytes(group.totalSizeBytes)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    // Micro share-of-storage indicator bar
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                                    ) {
                                        if (proportion > 0f) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(fraction = proportion.coerceAtLeast(0.08f))
                                                    .height(4.dp)
                                                    .clip(CircleShape)
                                                    .background(cardAccent)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (rowGroups.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateCustomFolderDialog(
    storageLabel: String = "Penyimpanan Internal",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var folderNameInput by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.CreateNewFolder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Buat Folder Baru") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Buat kategori folder kustom di $storageLabel untuk mengelompokkan berkas Anda.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = folderNameInput,
                    onValueChange = { folderNameInput = it },
                    label = { Text("Nama Folder") },
                    placeholder = { Text("Contoh: Arsip Kerja, Proyek...") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_folder_name_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (folderNameInput.isNotBlank()) {
                        onConfirm(folderNameInput.trim())
                    }
                },
                enabled = folderNameInput.isNotBlank(),
                modifier = Modifier.testTag("confirm_create_folder_button")
            ) {
                Text("Buat Folder")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
private fun MoveFolderDialog(
    file: VaultFileItem,
    availableFolders: List<String>,
    onDismiss: () -> Unit,
    onConfirmMove: (String) -> Unit
) {
    var selectedFolder by remember { mutableStateOf(file.folderCategory) }
    var newFolderInput by remember { mutableStateOf("") }
    var isCreatingNew by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.DriveFileMove,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Pindah Folder") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Pindahkan '${file.name}' ke kategori folder:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(availableFolders) { folder ->
                        val isSelected = selectedFolder.equals(folder, ignoreCase = true) && !isCreatingNew
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                            border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedFolder = folder
                                    isCreatingNew = false
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Folder,
                                    contentDescription = null,
                                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = folder,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (!isCreatingNew) {
                    OutlinedButton(
                        onClick = { isCreatingNew = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.CreateNewFolder, null, modifier = Modifier.size(16.dp))
                        Text("+ Buat Folder Baru", modifier = Modifier.padding(start = 6.dp))
                    }
                } else {
                    OutlinedTextField(
                        value = newFolderInput,
                        onValueChange = { newFolderInput = it },
                        label = { Text("Nama Folder Baru") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val target = if (isCreatingNew) newFolderInput.trim() else selectedFolder.trim()
                    if (target.isNotBlank()) {
                        onConfirmMove(target)
                    }
                },
                enabled = if (isCreatingNew) newFolderInput.isNotBlank() else selectedFolder.isNotBlank()
            ) {
                Text("Pindahkan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
private fun DeleteCustomFolderDialog(
    folderName: String,
    onDismiss: () -> Unit,
    onConfirmDelete: (deleteFiles: Boolean) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = { Text("Hapus Folder '$folderName'?") },
        text = {
            Text("Folder kustom ini akan dihapus. Berkas di dalamnya akan dipindahkan secara aman ke kategori '${VaultFolderCategories.FOLDER_OTHERS}'.")
        },
        confirmButton = {
            Button(
                onClick = { onConfirmDelete(false) },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text("Hapus Folder")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
private fun VaultStorageOverviewCard(
    vaultState: SharedVaultState,
    deviceAlias: String,
    onPickFiles: () -> Unit,
    onClearVault: () -> Unit
) {
    val totalBytes = vaultState.storageInfo.totalVaultBytes
    val freeBytes = vaultState.storageInfo.freeSpaceBytes
    val fileCount = vaultState.files.size

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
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
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FrostedIconBadge(
                            icon = Icons.Rounded.Memory,
                            tint = LightPrimary,
                            shape = RoundedCornerShape(14.dp),
                            containerSize = 44.dp,
                            iconSize = 22.dp
                        )
                        Column {
                            Text(
                                text = "Penyimpanan Internal",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "File tersimpan di penyimpanan internal $deviceAlias",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "$fileCount File",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                // Storage stats row + progress bar
                val capacityTotal = (totalBytes + freeBytes).coerceAtLeast(1L)
                val usedFraction = (totalBytes.toFloat() / capacityTotal.toFloat()).coerceIn(0f, 1f)
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Terpakai (Internal):",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = FormatUtils.formatBytes(totalBytes),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { if (totalBytes > 0L) usedFraction.coerceAtLeast(0.03f) else 0f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Sisa Ruang Internal:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = FormatUtils.formatBytes(freeBytes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onPickFiles,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("upload_to_vault_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.UploadFile,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text("+ Unggah ke Internal", modifier = Modifier.padding(start = 6.dp))
                    }

                    if (fileCount > 0) {
                        OutlinedButton(
                            onClick = onClearVault,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("clear_vault_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = "Kosongkan",
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(start = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExternalStorageOverviewCard(
    vaultState: SharedVaultState,
    deviceAlias: String,
    onPickFiles: () -> Unit,
    onMountFolder: () -> Unit,
    onUnmountFolder: () -> Unit,
    onRefreshStorage: () -> Unit,
    onClearAppExternal: () -> Unit
) {
    val extInfo = vaultState.externalStorageInfo
    val appManagedCount = vaultState.externalFiles.count { !it.isSafDocument }
    val hasMountedSaf = !extInfo.mountedFolderUri.isNullOrBlank()

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                            MaterialTheme.colorScheme.surface
                        )
                    )
                )
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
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
                            icon = Icons.Rounded.SdStorage,
                            tint = LightSecondary,
                            shape = RoundedCornerShape(14.dp),
                            containerSize = 44.dp,
                            iconSize = 22.dp
                        )
                        Column {
                            Text(
                                text = "Penyimpanan Eksternal",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "SD Card, folder eksternal (SAF) & USB • $deviceAlias",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "${extInfo.fileCount} File",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                // External Storage Stats + progress bar
                val extCapacityTotal = (extInfo.totalVaultBytes + extInfo.freeSpaceBytes).coerceAtLeast(1L)
                val extUsedFraction = (extInfo.totalVaultBytes.toFloat() / extCapacityTotal.toFloat()).coerceIn(0f, 1f)
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Terpakai (Eksternal):",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = FormatUtils.formatBytes(extInfo.totalVaultBytes),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { if (extInfo.totalVaultBytes > 0L) extUsedFraction.coerceAtLeast(0.03f) else 0f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            color = MaterialTheme.colorScheme.secondary,
                            trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Sisa Ruang Eksternal:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = FormatUtils.formatBytes(extInfo.freeSpaceBytes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (extInfo.hasRemovableSdCard) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Kartu SD Terdeteksi:",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Text(
                                    text = "Sisa ${FormatUtils.formatBytes(extInfo.sdCardFreeBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                }

                // Mounted SAF Folder Status / Picker
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (hasMountedSaf) {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    border = BorderStroke(
                        1.dp,
                        if (hasMountedSaf) MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (hasMountedSaf) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FolderOpen,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "Folder Eksternal Terhubung",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        Text(
                                            text = extInfo.mountedFolderName ?: "Folder Eksternal",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = onRefreshStorage,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "Muat ulang folder eksternal",
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onMountFolder,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("change_external_folder_button")
                                ) {
                                    Icon(Icons.Rounded.FolderOpen, null, modifier = Modifier.size(16.dp))
                                    Text("Ganti Folder", modifier = Modifier.padding(start = 6.dp))
                                }
                                OutlinedButton(
                                    onClick = onUnmountFolder,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("unmount_external_folder_button")
                                ) {
                                    Icon(Icons.Rounded.LinkOff, null, modifier = Modifier.size(16.dp))
                                    Text("Lepas Folder", modifier = Modifier.padding(start = 6.dp))
                                }
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Hubungkan folder SD Card, USB OTG, atau folder eksternal lain via pemilih sistem.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(
                                onClick = onMountFolder,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("mount_external_folder_button")
                            ) {
                                Icon(Icons.Rounded.FolderOpen, null, modifier = Modifier.size(18.dp))
                                Text("Pilih Folder Eksternal / SD Card", modifier = Modifier.padding(start = 6.dp))
                            }
                        }
                    }
                }

                // Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onPickFiles,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("upload_to_external_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.UploadFile,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text("+ Unggah ke Eksternal", modifier = Modifier.padding(start = 6.dp))
                    }

                    if (appManagedCount > 0) {
                        OutlinedButton(
                            onClick = onClearAppExternal,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("clear_external_vault_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = "Kosongkan",
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(start = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultHostingControlCard(
    vaultState: SharedVaultState,
    deviceAlias: String,
    onStartHosting: () -> Unit,
    onStopHosting: () -> Unit,
    onCopyUrl: (String) -> Unit,
    onShareUrl: (String) -> Unit,
    onOpenBrowser: (String) -> Unit,
    onDismissError: () -> Unit
) {
    val isHosting = vaultState.isHosting
    val hasFiles = vaultState.allHostFiles.isNotEmpty()

    val qrBitmap = remember(vaultState.hostUrl, isHosting) {
        if (isHosting && vaultState.hostUrl.isNotBlank()) {
            generateQrImageBitmap(vaultState.hostUrl, 360)
        } else null
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (isHosting) MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (isHosting) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest
                ) {
                    Box(modifier = Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.FolderShared,
                            contentDescription = null,
                            tint = if (isHosting) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Berbagi Langsung ke Pengguna Lain",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val breakdown = "${vaultState.files.size} Internal • ${vaultState.externalFiles.size} Eksternal"
                    Text(
                        text = if (isHosting) "Server aktif! ($breakdown)" else "Bagikan file Internal & Eksternal ($breakdown).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (vaultState.errorMessage != null) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = vaultState.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onDismissError,
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(imageVector = Icons.Rounded.Close, contentDescription = "Tutup")
                        }
                    }
                }
            }

            var showSyncHelpDialog by remember { mutableStateOf(false) }
            if (showSyncHelpDialog) {
                VaultSyncHelpDialog(onDismiss = { showSyncHelpDialog = false })
            }

            OutlinedButton(
                onClick = { showSyncHelpDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("vault_sync_help_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Article,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Text("Panduan & Cara Sync ke Web (QR Code)", modifier = Modifier.padding(start = 6.dp))
            }

            if (isHosting) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Tautan Akses Langsung:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = vaultState.hostUrl,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("vault_host_url")
                        )

                        // QR Code
                        if (qrBitmap != null) {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = Color.White,
                                shadowElevation = 2.dp,
                                modifier = Modifier.padding(vertical = 4.dp)
                            ) {
                                Image(
                                    bitmap = qrBitmap,
                                    contentDescription = "QR Code Akses Penyimpanan Perangkat",
                                    modifier = Modifier
                                        .size(160.dp)
                                        .padding(8.dp)
                                )
                            }
                            Text(
                                text = "Pengguna lain dapat memindai QR ini dengan kamera HP",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }

                        // Telemetry Badge
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Dilihat: ${vaultState.activeClientViews}x",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(text = "•", color = MaterialTheme.colorScheme.outline)
                            Text(
                                text = "Unduhan: ${vaultState.totalDownloadsCount}x",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onCopyUrl(vaultState.hostUrl) },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
                                Text("Salin", modifier = Modifier.padding(start = 4.dp))
                            }
                            OutlinedButton(
                                onClick = { onShareUrl(vaultState.hostUrl) },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                                Text("Bagi", modifier = Modifier.padding(start = 4.dp))
                            }
                            OutlinedButton(
                                onClick = { onOpenBrowser(vaultState.hostUrl) },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.OpenInBrowser, null, modifier = Modifier.size(16.dp))
                                Text("Buka", modifier = Modifier.padding(start = 4.dp))
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = onStopHosting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("stop_hosting_vault_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Stop,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text("Hentikan Berbagi", modifier = Modifier.padding(start = 6.dp))
                }
            } else {
                Button(
                    onClick = onStartHosting,
                    enabled = hasFiles,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("start_hosting_vault_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Wifi,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (hasFiles) "Aktifkan Berbagi ke Pengguna Lain" else "Unggah File untuk Mengaktifkan Berbagi",
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LocalVaultFileCard(
    file: VaultFileItem,
    onPreview: () -> Unit,
    onOpenSystem: () -> Unit,
    onDelete: () -> Unit,
    onMoveFolder: () -> Unit,
    onCopyToOtherStorage: (() -> Unit)? = null
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Media thumbnail or type icon
                if (file.isImage) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = Color.White.copy(alpha = 0.86f),
                        modifier = Modifier.size(48.dp)
                    ) {
                        AsyncImage(
                            model = if (file.isSafDocument && !file.contentUriString.isNullOrBlank()) {
                                Uri.parse(file.contentUriString)
                            } else {
                                File(file.localFilePath)
                            },
                            contentDescription = file.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else {
                    FrostedIconBadge(
                        icon = when {
                            file.isVideo -> Icons.Rounded.VideoFile
                            file.isAudio -> Icons.Rounded.AudioFile
                            file.isDocument -> Icons.Rounded.Description
                            else -> Icons.Rounded.FolderShared
                        },
                        tint = LightPrimary,
                        shape = MaterialTheme.shapes.small,
                        containerSize = 48.dp,
                        iconSize = 24.dp
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = file.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${FormatUtils.formatBytes(file.sizeBytes)} • ${file.mimeType.substringAfter('/')}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = file.folderCategory,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (file.storageType == VaultStorageType.EXTERNAL) {
                            Surface(
                                shape = MaterialTheme.shapes.extraSmall,
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                            ) {
                                Text(
                                    text = if (file.isSafDocument) "Folder SAF" else "Eksternal",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onCopyToOtherStorage != null) {
                        val copyDesc = if (file.storageType == VaultStorageType.INTERNAL) {
                            "Salin ke Penyimpanan Eksternal"
                        } else {
                            "Salin ke Penyimpanan Internal"
                        }
                        IconButton(
                            onClick = onCopyToOtherStorage,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("copy_vault_storage_${file.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapHoriz,
                                contentDescription = copyDesc,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }

                    IconButton(
                        onClick = onMoveFolder,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("move_vault_file_${file.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DriveFileMove,
                            contentDescription = "Pindah folder",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Hapus file",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // Quick actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onPreview,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Visibility,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Text("Lihat Langsung", modifier = Modifier.padding(start = 6.dp))
                }

                OutlinedButton(
                    onClick = onOpenSystem,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInBrowser,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Text("Buka Eksternal", modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}

@Composable
private fun RemotePeerConnectCard(
    remoteState: RemoteVaultState,
    onConnect: (String) -> Unit,
    onDisconnect: () -> Unit,
    onScanQr: () -> Unit
) {
    var targetUrlInput by rememberSaveable { mutableStateOf("") }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.FolderShared,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Jelajahi File di HP Lawan",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Hubungkan ke ponsel pengguna lain untuk melihat file langsung.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (remoteState is RemoteVaultState.Connected) {
                OutlinedButton(
                    onClick = onDisconnect,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Text("Putuskan Hubungan (${remoteState.hostDeviceName})", modifier = Modifier.padding(start = 6.dp))
                }
            } else {
                OutlinedTextField(
                    value = targetUrlInput,
                    onValueChange = { targetUrlInput = it },
                    label = { Text("URL / IP Ponsel Lawan") },
                    placeholder = { Text("http://192.168.49.1:8080") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("remote_vault_url_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onConnect(targetUrlInput) },
                        enabled = targetUrlInput.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("connect_remote_vault_button")
                    ) {
                        Text("Hubungkan")
                    }

                    OutlinedButton(
                        onClick = onScanQr,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("scan_remote_qr_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCode2,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text("Pindai QR", modifier = Modifier.padding(start = 6.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun RemoteVaultFileCard(
    file: RemoteVaultFile,
    onPreview: () -> Unit,
    onDownload: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (file.isImage) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = Color.White.copy(alpha = 0.86f),
                        modifier = Modifier.size(48.dp)
                    ) {
                        AsyncImage(
                            model = file.previewUrl,
                            contentDescription = file.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else {
                    FrostedIconBadge(
                        icon = when {
                            file.isVideo -> Icons.Rounded.VideoFile
                            file.isAudio -> Icons.Rounded.AudioFile
                            file.isDocument -> Icons.Rounded.Description
                            else -> Icons.Rounded.FolderShared
                        },
                        tint = LightPrimary,
                        shape = MaterialTheme.shapes.small,
                        containerSize = 48.dp,
                        iconSize = 24.dp
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = file.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${FormatUtils.formatBytes(file.sizeBytes)} • ${file.mimeType.substringAfter('/')}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = file.folderCategory,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (file.storageLabel.isNotBlank()) {
                            Surface(
                                shape = MaterialTheme.shapes.extraSmall,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            ) {
                                Text(
                                    text = if (file.storageLabel.contains("Eksternal", true)) "Eksternal" else "Internal",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onPreview,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Visibility,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Text("Lihat Langsung", modifier = Modifier.padding(start = 6.dp))
                }

                OutlinedButton(
                    onClick = onDownload,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Text("Unduh ke HP", modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}

@Composable
private fun VaultMediaViewerDialog(
    item: Any,
    onDismiss: () -> Unit,
    onOpenInBrowser: (String) -> Unit
) {
    val name = when (item) {
        is VaultFileItem -> item.name
        is RemoteVaultFile -> item.name
        else -> "File Preview"
    }

    val isImage = when (item) {
        is VaultFileItem -> item.isImage
        is RemoteVaultFile -> item.isImage
        else -> false
    }

    val modelSource = when (item) {
        is VaultFileItem -> if (item.isSafDocument && !item.contentUriString.isNullOrBlank()) {
            Uri.parse(item.contentUriString)
        } else {
            File(item.localFilePath)
        }
        is RemoteVaultFile -> item.rawUrl
        else -> null
    }

    val webUrl = when (item) {
        is RemoteVaultFile -> item.rawUrl
        else -> null
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Black.copy(alpha = 0.94f)
        ) {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Row {
                        if (webUrl != null) {
                            IconButton(onClick = { onOpenInBrowser(webUrl) }) {
                                Icon(
                                    imageVector = Icons.Rounded.OpenInBrowser,
                                    contentDescription = "Buka di browser",
                                    tint = Color.White
                                )
                            }
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Tutup",
                                tint = Color.White
                            )
                        }
                    }
                }

                // Media Content
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    if (isImage && modelSource != null) {
                        AsyncImage(
                            model = modelSource,
                            contentDescription = name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp)
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Description,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.8f),
                                modifier = Modifier.size(64.dp)
                            )
                            Text(
                                text = "Pratinjau langsung tersedia di browser atau aplikasi pemutar media perangkat.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.8f),
                                textAlign = TextAlign.Center
                            )
                            if (webUrl != null) {
                                Button(
                                    onClick = { onOpenInBrowser(webUrl) },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                                ) {
                                    Icon(Icons.Rounded.PlayCircle, null, modifier = Modifier.size(18.dp))
                                    Text("Buka / Putar di Browser", modifier = Modifier.padding(start = 6.dp))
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
private fun VaultSyncHelpDialog(
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.QrCode2,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text("Panduan Sync Web via QR Code")
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                Text(
                    text = "Ikuti langkah mudah berikut untuk menghubungkan perangkat lain atau komputer ke penyimpanan ponsel Anda:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                VaultSyncStepRow(
                    stepNumber = "1",
                    title = "Aktifkan Berbagi",
                    description = "Pastikan ponsel Anda terhubung ke Wi-Fi / Hotspot yang sama, lalu tekan tombol 'Mulai Berbagi (Server Web)' di bawah."
                )
                VaultSyncStepRow(
                    stepNumber = "2",
                    title = "Pindai atau Buka Tautan",
                    description = "Gunakan kamera HP lain atau aplikasi pemindai QR untuk memindai kode QR yang muncul, atau salin dan buka tautan web (http://...) di browser."
                )
                VaultSyncStepRow(
                    stepNumber = "3",
                    title = "Akses Web Terhubung",
                    description = "Antarmuka web lengkap BOTsDrop akan terbuka secara instan di browser. Anda dapat menjelajahi kategori folder, memutar video, dan mengunduh berkas langsung."
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("close_sync_help_dialog")
            ) {
                Text("Mengerti")
            }
        }
    )
}

@Composable
private fun VaultSyncStepRow(
    stepNumber: String,
    title: String,
    description: String
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(24.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = stepNumber,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun generateQrImageBitmap(content: String, sizePx: Int): ImageBitmap? {
    return runCatching {
        val hints = mapOf(
            EncodeHintType.MARGIN to 1,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val width = matrix.width
        val height = matrix.height
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val offset = y * width
            for (x in 0 until width) {
                pixels[offset + x] = if (matrix.get(x, y)) 0xFF0A0F1A.toInt() else 0xFFFFFFFF.toInt()
            }
        }
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }.asImageBitmap()
    }.getOrNull()
}
