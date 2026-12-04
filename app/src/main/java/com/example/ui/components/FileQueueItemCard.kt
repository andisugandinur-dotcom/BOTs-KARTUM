package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.transfer.BatchQueueManager
import com.example.core.transfer.FormatUtils
import com.example.core.transfer.QueuedFile

enum class FileCategory(val label: String) {
    DOCUMENT("Dokumen"),
    IMAGE("Gambar"),
    VIDEO("Video"),
    AUDIO("Audio"),
    ARCHIVE("Arsip"),
    OTHER("Lainnya");

    companion object {
        fun fromMimeType(mimeType: String, fileName: String = ""): FileCategory {
            val previewSpec = FilePreviewResolver.resolve(mimeType, fileName)
            return when (previewSpec.visualType) {
                DocumentVisualType.IMAGE -> IMAGE
                DocumentVisualType.VIDEO -> VIDEO
                DocumentVisualType.AUDIO -> AUDIO
                DocumentVisualType.ARCHIVE -> ARCHIVE
                DocumentVisualType.PDF,
                DocumentVisualType.WORD,
                DocumentVisualType.SPREADSHEET,
                DocumentVisualType.PRESENTATION,
                DocumentVisualType.TEXT_CODE -> DOCUMENT
                DocumentVisualType.APK,
                DocumentVisualType.GENERIC -> OTHER
            }
        }
    }
}

enum class QueueFilter(val label: String) {
    ALL("Semua"),
    DOCUMENT("Dokumen"),
    IMAGE("Gambar"),
    VIDEO("Video");

    fun matches(file: QueuedFile): Boolean = matchesMetadata(file.mimeType, file.name)

    fun matchesMetadata(mimeType: String, fileName: String): Boolean {
        val cat = FileCategory.fromMimeType(mimeType, fileName)
        return when (this) {
            ALL -> true
            DOCUMENT -> cat == FileCategory.DOCUMENT || cat == FileCategory.ARCHIVE || cat == FileCategory.OTHER
            IMAGE -> cat == FileCategory.IMAGE
            VIDEO -> cat == FileCategory.VIDEO
        }
    }
}

fun iconForMimeType(mimeType: String): ImageVector {
    val lower = mimeType.lowercase()
    return when {
        lower.startsWith("image/") -> Icons.Rounded.Image
        lower.startsWith("video/") -> Icons.Rounded.Movie
        lower.startsWith("audio/") -> Icons.Rounded.AudioFile
        lower == "application/pdf" -> Icons.Rounded.PictureAsPdf
        lower.contains("zip") || lower.contains("archive") || lower.contains("compressed") -> Icons.Rounded.FolderZip
        else -> Icons.Rounded.Description
    }
}

@Composable
fun FilePickerPanel(
    queuedFiles: List<QueuedFile>,
    selectedKeys: Set<String> = emptySet(),
    selectedFilter: QueueFilter,
    onSelectFilter: (QueueFilter) -> Unit,
    onPickDocuments: () -> Unit,
    onPickImages: () -> Unit,
    onPickVideos: () -> Unit,
    onPickAllFiles: () -> Unit,
    onToggleSelectAll: () -> Unit = {},
    onRemoveSelected: () -> Unit = {},
    onCompressSelectedToZip: () -> Unit = {},
    onClearQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val summary = BatchQueueManager.computeSummary(queuedFiles, selectedKeys)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "1. Pilih File untuk Dikirim",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = if (queuedFiles.isEmpty()) {
                        "Pilih satu atau banyak dokumen, foto, video sekaligus"
                    } else {
                        "${summary.selectedCount}/${summary.totalCount} file dipilih (${FormatUtils.formatBytes(summary.selectedBytes)}) • 1 antrean"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("batch_queue_summary_text")
                )
            }
            if (queuedFiles.isNotEmpty()) {
                TextButton(
                    onClick = onClearQueue,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("clear_queue_button")
                ) {
                    Text("Bersihkan")
                }
            }
        }

        // Responsive Category Picker Grid (2x2 on phone, 4-in-row on wide screens)
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isWide = maxWidth >= 500.dp
            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PickerCategoryTile(
                        title = "Dokumen",
                        subtitle = "PDF, Office, ZIP",
                        icon = Icons.Rounded.Description,
                        accentColor = MaterialTheme.colorScheme.primary,
                        onClick = onPickDocuments,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("picker_documents_button")
                    )
                    PickerCategoryTile(
                        title = "Gambar",
                        subtitle = "Foto & Galeri",
                        icon = Icons.Rounded.Image,
                        accentColor = MaterialTheme.colorScheme.secondary,
                        onClick = onPickImages,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("picker_images_button")
                    )
                    PickerCategoryTile(
                        title = "Video",
                        subtitle = "Klip & Rekaman",
                        icon = Icons.Rounded.Movie,
                        accentColor = MaterialTheme.colorScheme.tertiary,
                        onClick = onPickVideos,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("picker_videos_button")
                    )
                    PickerCategoryTile(
                        title = "Semua File",
                        subtitle = "Jelajahi Berkas",
                        icon = Icons.Rounded.FolderOpen,
                        accentColor = MaterialTheme.colorScheme.primary,
                        onClick = onPickAllFiles,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("picker_all_files_button")
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PickerCategoryTile(
                            title = "Dokumen",
                            subtitle = "PDF, Office, TXT",
                            icon = Icons.Rounded.Description,
                            accentColor = MaterialTheme.colorScheme.primary,
                            onClick = onPickDocuments,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("picker_documents_button")
                        )
                        PickerCategoryTile(
                            title = "Gambar",
                            subtitle = "Foto & Galeri",
                            icon = Icons.Rounded.Image,
                            accentColor = MaterialTheme.colorScheme.secondary,
                            onClick = onPickImages,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("picker_images_button")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PickerCategoryTile(
                            title = "Video",
                            subtitle = "Klip & Rekaman",
                            icon = Icons.Rounded.Movie,
                            accentColor = MaterialTheme.colorScheme.tertiary,
                            onClick = onPickVideos,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("picker_videos_button")
                        )
                        PickerCategoryTile(
                            title = "Semua File",
                            subtitle = "ZIP, APK, Lainnya",
                            icon = Icons.Rounded.FolderOpen,
                            accentColor = MaterialTheme.colorScheme.primary,
                            onClick = onPickAllFiles,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("picker_all_files_button")
                        )
                    }
                }
            }
        }

        if (queuedFiles.isEmpty()) {
            Surface(
                onClick = onPickAllFiles,
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("empty_picker_dropzone")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.UploadFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Antrean file masih kosong",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Ketuk kategori di atas untuk memilih satu atau banyak file sekaligus.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onToggleSelectAll,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("toggle_select_all_queue_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DoneAll,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (summary.allSelected) "Batal Pilih" else "Pilih Semua",
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (summary.selectedCount in 1 until summary.totalCount) {
                            TextButton(
                                onClick = onRemoveSelected,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("remove_selected_queue_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteSweep,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text("Hapus (${summary.selectedCount})", modifier = Modifier.padding(start = 4.dp))
                            }
                        }
                        OutlinedButton(
                            onClick = onCompressSelectedToZip,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("compress_queue_to_zip_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderZip,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Text("Kompres ZIP", modifier = Modifier.padding(start = 4.dp))
                        }
                        OutlinedButton(
                            onClick = onPickAllFiles,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("add_more_files_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Text("Tambah File", modifier = Modifier.padding(start = 4.dp))
                        }
                    }
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                items(QueueFilter.entries) { filter ->
                    val count = queuedFiles.count { filter.matches(it) }
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { onSelectFilter(filter) },
                        label = { Text("${filter.label} ($count)") },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("queue_filter_${filter.name.lowercase()}")
                    )
                }
            }
        }
    }
}

@Composable
private fun PickerCategoryTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = modifier.minimumInteractiveComponentSize()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = accentColor.copy(alpha = 0.16f)
            ) {
                Box(
                    modifier = Modifier.size(38.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun FileQueueItemCard(
    file: QueuedFile,
    isSelected: Boolean = true,
    onToggleSelected: (() -> Unit)? = null,
    onRemove: () -> Unit,
    onPreview: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val previewSpec = FilePreviewResolver.resolve(file.mimeType, file.name)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onPreview != null) {
                    Modifier.clickable(onClick = onPreview)
                } else {
                    Modifier
                }
            )
            .testTag("queued_file_card_${file.name}"),
        shape = MaterialTheme.shapes.medium,
        color = if (isSelected) {
            MaterialTheme.colorScheme.surfaceContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            1.dp,
            if (isSelected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = if (onToggleSelected != null) 4.dp else 12.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (onToggleSelected != null) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onToggleSelected() },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("queue_checkbox_${file.name}")
                )
            }
            FilePreviewThumbnail(
                uri = file.uri,
                fileName = file.name,
                mimeType = file.mimeType,
                size = 54.dp
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = previewSpec.typeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = FormatUtils.formatBytes(file.sizeBytes),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (onPreview != null) {
                IconButton(
                    onClick = onPreview,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("preview_file_button_${file.name}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Visibility,
                        contentDescription = "Pratinjau ${file.name}",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Hapus ${file.name} dari antrean",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
