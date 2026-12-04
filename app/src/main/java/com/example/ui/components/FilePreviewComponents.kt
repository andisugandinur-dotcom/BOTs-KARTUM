package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.core.transfer.FormatUtils
import com.example.core.transfer.QueuedFile

enum class PreviewMode {
    COIL_IMAGE_THUMBNAIL,
    DOCUMENT_ICON
}

enum class DocumentVisualType {
    IMAGE,
    PDF,
    WORD,
    SPREADSHEET,
    PRESENTATION,
    TEXT_CODE,
    ARCHIVE,
    VIDEO,
    AUDIO,
    APK,
    GENERIC
}

data class FilePreviewSpec(
    val mode: PreviewMode,
    val visualType: DocumentVisualType,
    val badgeText: String,
    val typeLabel: String
)

object FilePreviewResolver {
    private val IMAGE_EXTENSIONS = setOf(
        "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif"
    )
    private val PDF_EXTENSIONS = setOf("pdf")
    private val WORD_EXTENSIONS = setOf("doc", "docx", "odt", "rtf", "pages")
    private val SPREADSHEET_EXTENSIONS = setOf("xls", "xlsx", "ods", "csv", "tsv", "numbers")
    private val PRESENTATION_EXTENSIONS = setOf("ppt", "pptx", "odp", "key")
    private val TEXT_CODE_EXTENSIONS = setOf(
        "txt", "md", "json", "xml", "yaml", "yml", "html", "css", "js", "ts", "kt", "java", "py", "log", "csv"
    )
    private val ARCHIVE_EXTENSIONS = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz")
    private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "mov", "avi", "webm", "3gp", "m4v")
    private val AUDIO_EXTENSIONS = setOf("mp3", "wav", "aac", "flac", "ogg", "m4a", "opus")
    private val APK_EXTENSIONS = setOf("apk", "apks", "aab")

    fun extractExtension(fileName: String): String {
        val clean = fileName.trim()
        val dotIdx = clean.lastIndexOf('.')
        if (dotIdx <= 0 || dotIdx >= clean.length - 1) return ""
        return clean.substring(dotIdx + 1).lowercase().take(6)
    }

    fun resolve(mimeType: String, fileName: String): FilePreviewSpec {
        val lowerMime = mimeType.trim().lowercase()
        val ext = extractExtension(fileName)
        val badgeFromExt = ext.uppercase().take(4).ifBlank { "FILE" }

        if (lowerMime.startsWith("image/") || ext in IMAGE_EXTENSIONS) {
            return FilePreviewSpec(
                mode = PreviewMode.COIL_IMAGE_THUMBNAIL,
                visualType = DocumentVisualType.IMAGE,
                badgeText = if (ext.isNotBlank()) ext.uppercase().take(4) else "IMG",
                typeLabel = "Gambar"
            )
        }

        if (lowerMime == "application/pdf" || ext in PDF_EXTENSIONS) {
            return FilePreviewSpec(
                mode = PreviewMode.DOCUMENT_ICON,
                visualType = DocumentVisualType.PDF,
                badgeText = "PDF",
                typeLabel = "Dokumen PDF"
            )
        }

        if (lowerMime.contains("wordprocessingml") ||
            lowerMime.contains("msword") ||
            lowerMime.contains("opendocument.text") ||
            ext in WORD_EXTENSIONS
        ) {
            return FilePreviewSpec(
                mode = PreviewMode.DOCUMENT_ICON,
                visualType = DocumentVisualType.WORD,
                badgeText = if (ext.isNotBlank()) ext.uppercase().take(4) else "DOC",
                typeLabel = "Dokumen Kata"
            )
        }

        if (lowerMime.contains("spreadsheetml") ||
            lowerMime.contains("ms-excel") ||
            lowerMime.contains("opendocument.spreadsheet") ||
            ext in SPREADSHEET_EXTENSIONS
        ) {
            return FilePreviewSpec(
                mode = PreviewMode.DOCUMENT_ICON,
                visualType = DocumentVisualType.SPREADSHEET,
                badgeText = if (ext.isNotBlank()) ext.uppercase().take(4) else "XLS",
                typeLabel = "Lembar Kerja"
            )
        }

        if (lowerMime.contains("presentationml") ||
            lowerMime.contains("ms-powerpoint") ||
            lowerMime.contains("opendocument.presentation") ||
            ext in PRESENTATION_EXTENSIONS
        ) {
            return FilePreviewSpec(
                mode = PreviewMode.DOCUMENT_ICON,
                visualType = DocumentVisualType.PRESENTATION,
                badgeText = if (ext.isNotBlank()) ext.uppercase().take(4) else "PPT",
                typeLabel = "Presentasi"
            )
        }

        if (lowerMime.startsWith("video/") || ext in VIDEO_EXTENSIONS) {
            return FilePreviewSpec(
                mode = PreviewMode.DOCUMENT_ICON,
                visualType = DocumentVisualType.VIDEO,
                badgeText = if (ext.isNotBlank()) ext.uppercase().take(4) else "VID",
                typeLabel = "Video"
            )
        }

        if (lowerMime.startsWith("audio/") || ext in AUDIO_EXTENSIONS) {
            return FilePreviewSpec(
                mode = PreviewMode.DOCUMENT_ICON,
                visualType = DocumentVisualType.AUDIO,
                badgeText = if (ext.isNotBlank()) ext.uppercase().take(4) else "AUD",
                typeLabel = "Audio"
            )
        }

        if (lowerMime == "application/vnd.android.package-archive" || ext in APK_EXTENSIONS) {
            return FilePreviewSpec(
                mode = PreviewMode.DOCUMENT_ICON,
                visualType = DocumentVisualType.APK,
                badgeText = if (ext.isNotBlank()) ext.uppercase().take(4) else "APK",
                typeLabel = "Paket Android"
            )
        }

        if (lowerMime.contains("zip") ||
            lowerMime.contains("rar") ||
            lowerMime.contains("7z") ||
            lowerMime.contains("tar") ||
            lowerMime.contains("compressed") ||
            ext in ARCHIVE_EXTENSIONS
        ) {
            return FilePreviewSpec(
                mode = PreviewMode.DOCUMENT_ICON,
                visualType = DocumentVisualType.ARCHIVE,
                badgeText = if (ext.isNotBlank()) ext.uppercase().take(4) else "ZIP",
                typeLabel = "Arsip"
            )
        }

        if (lowerMime.startsWith("text/") ||
            lowerMime == "application/json" ||
            lowerMime == "application/xml" ||
            ext in TEXT_CODE_EXTENSIONS
        ) {
            return FilePreviewSpec(
                mode = PreviewMode.DOCUMENT_ICON,
                visualType = DocumentVisualType.TEXT_CODE,
                badgeText = if (ext.isNotBlank()) ext.uppercase().take(4) else "TXT",
                typeLabel = "Berkas Teks"
            )
        }

        return FilePreviewSpec(
            mode = PreviewMode.DOCUMENT_ICON,
            visualType = DocumentVisualType.GENERIC,
            badgeText = badgeFromExt,
            typeLabel = "Berkas"
        )
    }
}

fun iconForDocumentVisualType(type: DocumentVisualType): ImageVector = when (type) {
    DocumentVisualType.IMAGE -> Icons.Rounded.Image
    DocumentVisualType.PDF -> Icons.Rounded.PictureAsPdf
    DocumentVisualType.WORD -> Icons.AutoMirrored.Rounded.Article
    DocumentVisualType.SPREADSHEET -> Icons.Rounded.TableChart
    DocumentVisualType.PRESENTATION -> Icons.Rounded.Slideshow
    DocumentVisualType.TEXT_CODE -> Icons.Rounded.Code
    DocumentVisualType.ARCHIVE -> Icons.Rounded.FolderZip
    DocumentVisualType.VIDEO -> Icons.Rounded.Movie
    DocumentVisualType.AUDIO -> Icons.Rounded.AudioFile
    DocumentVisualType.APK -> Icons.Rounded.Android
    DocumentVisualType.GENERIC -> Icons.AutoMirrored.Rounded.InsertDriveFile
}

@Composable
private fun visualColorsFor(type: DocumentVisualType): Pair<Color, Color> {
    return when (type) {
        DocumentVisualType.PDF -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.error
        DocumentVisualType.WORD -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.primary
        DocumentVisualType.SPREADSHEET -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.secondary
        DocumentVisualType.PRESENTATION -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.tertiary
        DocumentVisualType.ARCHIVE -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.tertiary
        DocumentVisualType.APK -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.secondary
        DocumentVisualType.VIDEO -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.tertiary
        DocumentVisualType.AUDIO -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.secondary
        DocumentVisualType.IMAGE -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.primary
        DocumentVisualType.TEXT_CODE,
        DocumentVisualType.GENERIC -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
}

@Composable
fun FilePreviewThumbnail(
    uri: Uri,
    fileName: String,
    mimeType: String,
    size: Dp = 54.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val spec = FilePreviewResolver.resolve(mimeType = mimeType, fileName = fileName)
    val (containerColor, accentColor) = visualColorsFor(spec.visualType)

    Surface(
        modifier = modifier
            .size(size)
            .clip(MaterialTheme.shapes.small),
        shape = MaterialTheme.shapes.small,
        color = containerColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        if (spec.mode == PreviewMode.COIL_IMAGE_THUMBNAIL) {
            Box(modifier = Modifier.fillMaxSize()) {
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(uri)
                        .crossfade(true)
                        .build(),
                    contentDescription = "Thumbnail gambar $fileName",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("coil_thumbnail_image"),
                    loading = {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = accentColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    error = {
                        DocumentIconBadgeBox(
                            icon = Icons.Rounded.BrokenImage,
                            badgeText = spec.badgeText,
                            accentColor = accentColor,
                            showBadge = size >= 48.dp
                        )
                    }
                )
            }
        } else {
            DocumentIconBadgeBox(
                icon = iconForDocumentVisualType(spec.visualType),
                badgeText = spec.badgeText,
                accentColor = accentColor,
                showBadge = size >= 46.dp,
                modifier = Modifier.testTag("document_type_icon_${spec.visualType.name.lowercase()}")
            )
        }
    }
}

@Composable
private fun DocumentIconBadgeBox(
    icon: ImageVector,
    badgeText: String,
    accentColor: Color,
    showBadge: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = "Ikon berkas $badgeText",
            tint = accentColor,
            modifier = Modifier.size(if (showBadge) 22.dp else 20.dp)
        )
        if (showBadge) {
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Clip
            )
        }
    }
}

@Composable
fun FilePreviewDialog(
    file: QueuedFile,
    onRemove: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val spec = FilePreviewResolver.resolve(mimeType = file.mimeType, fileName = file.name)
    val (containerColor, accentColor) = visualColorsFor(spec.visualType)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Pratinjau Berkas",
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (spec.mode == PreviewMode.COIL_IMAGE_THUMBNAIL) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 160.dp, max = 260.dp)
                    ) {
                        SubcomposeAsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(file.uri)
                                .crossfade(true)
                                .build(),
                            contentDescription = "Pratinjau penuh ${file.name}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 160.dp, max = 260.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .testTag("dialog_coil_preview_image"),
                            loading = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 160.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                }
                            },
                            error = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 160.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.BrokenImage,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(36.dp)
                                        )
                                        Text(
                                            text = "Pratinjau gambar tidak tersedia",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        )
                    }
                } else {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = containerColor.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(MaterialTheme.shapes.small)
                                    .background(containerColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = iconForDocumentVisualType(spec.visualType),
                                    contentDescription = spec.typeLabel,
                                    tint = accentColor,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = spec.typeLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Format ${spec.badgeText} • ${file.mimeType}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = file.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${spec.typeLabel} (${spec.badgeText}) • ${FormatUtils.formatBytes(file.sizeBytes)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("preview_close_button")
            ) {
                Text("Tutup")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = {
                    onRemove()
                    onDismiss()
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("preview_remove_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Text("Hapus", modifier = Modifier.padding(start = 6.dp))
            }
        }
    )
}
