package com.example.ui.components

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Http
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.transfer.FormatUtils
import com.example.core.transfer.HttpShareServerState
import com.example.core.transfer.HttpUploadMethod
import com.example.core.transfer.OnlineTransferEngine
import com.example.core.transfer.OnlineTransferMode
import com.example.core.transfer.OnlineTransferPhase
import com.example.core.transfer.QueuedFile

@Composable
fun OnlineTransferStatusCard(
    phase: OnlineTransferPhase,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onCopyUrl: (String) -> Unit,
    onOpenSavedFile: (Uri, String?) -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(visible = phase !is OnlineTransferPhase.Idle, modifier = modifier) {
        when (phase) {
            is OnlineTransferPhase.Idle -> Unit
            is OnlineTransferPhase.Transferring -> {
                val fraction = FormatUtils.progressFraction(phase.bytesTransferred, phase.totalBytes)
                val percent = FormatUtils.progressPercent(phase.bytesTransferred, phase.totalBytes)
                val isUpload = phase.mode == OnlineTransferMode.UPLOAD
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)),
                    modifier = Modifier.testTag("online_transfer_progress_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TransferCircularProgressIndicator(
                                progress = fraction,
                                size = 64.dp,
                                strokeWidth = 5.dp,
                                accentStart = MaterialTheme.colorScheme.tertiary,
                                accentEnd = MaterialTheme.colorScheme.primary,
                                subLabel = if (isUpload && phase.totalFiles > 1) "${phase.currentFileIndex}/${phase.totalFiles}" else null
                            )

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isUpload) Icons.Rounded.CloudUpload else Icons.Rounded.CloudDownload,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (isUpload) {
                                            "Mengirim ke ${phase.targetLabel}"
                                        } else {
                                            "Mengunduh dari ${phase.targetLabel}"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Text(
                                    text = phase.currentFileName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        LinearProgressIndicator(
                            progress = { fraction },
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(MaterialTheme.shapes.small)
                        )

                        RealTimeTransferRateIndicator(
                            speedBytesPerSec = phase.speedBytesPerSec,
                            transferredBytes = phase.bytesTransferred,
                            totalBytes = phase.totalBytes,
                            etaSeconds = phase.etaSeconds,
                            peakSpeedBytesPerSec = phase.peakSpeedBytesPerSec,
                            accentColor = MaterialTheme.colorScheme.tertiary,
                            secondaryColor = MaterialTheme.colorScheme.primary,
                            containerTestTag = "online_real_time_transfer_rate_indicator",
                            speedTestTag = "online_transfer_speed_text",
                            etaTestTag = "online_transfer_eta_text",
                            sparklineTestTag = "online_transfer_rate_sparkline"
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            OutlinedButton(
                                onClick = onCancel,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("cancel_online_transfer_button")
                            ) {
                                Text("Batalkan")
                            }
                        }
                    }
                }
            }

            is OnlineTransferPhase.Completed -> {
                val isUpload = phase.mode == OnlineTransferMode.UPLOAD
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
                    modifier = Modifier.testTag("online_transfer_completed_card")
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
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = if (isUpload) {
                                    "Berhasil dikirim ke ${phase.targetLabel}"
                                } else {
                                    "Berhasil diunduh dari ${phase.targetLabel}"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "${phase.fileCount} file • ${FormatUtils.formatBytes(phase.totalBytes)} • Rata-rata ${FormatUtils.formatSpeed(phase.averageSpeedBytesPerSec)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        val primaryResultUrl = phase.resultUrls.firstOrNull()
                        if (isUpload && !primaryResultUrl.isNullOrBlank()) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surface
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = primaryResultUrl,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { onCopyUrl(primaryResultUrl) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = "Salin tautan hasil",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!isUpload && phase.savedUri != null) {
                                OutlinedButton(
                                    onClick = { onOpenSavedFile(phase.savedUri, null) },
                                    modifier = Modifier
                                        .padding(end = 8.dp)
                                        .minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text("Buka File", modifier = Modifier.padding(start = 6.dp))
                                }
                            }
                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("dismiss_online_result_button")
                            ) {
                                Text("Tutup")
                            }
                        }
                    }
                }
            }

            is OnlineTransferPhase.Failed -> {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                    modifier = Modifier.testTag("online_transfer_failed_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = "Transfer Online Gagal",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Text(
                            text = phase.reason,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("dismiss_online_result_button")
                            ) {
                                Text("Tutup")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun OnlineServerUploadCard(
    queuedFiles: List<QueuedFile>,
    serverUrl: String,
    bearerToken: String,
    uploadMethod: HttpUploadMethod,
    isTransferring: Boolean,
    onServerUrlChange: (String) -> Unit,
    onBearerTokenChange: (String) -> Unit,
    onMethodChange: (HttpUploadMethod) -> Unit,
    onPickFiles: () -> Unit,
    onClearQueue: () -> Unit,
    onStartUpload: () -> Unit,
    modifier: Modifier = Modifier
) {
    val totalBytes = queuedFiles.sumOf { it.sizeBytes.coerceAtLeast(0L) }
    val urlValid = OnlineTransferEngine.isValidHttpUrl(serverUrl)

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Language,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Kirim File ke Server Internet (HTTP / HTTPS)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Unggah langsung ke server tujuan atau endpoint relay Anda.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (queuedFiles.isEmpty()) {
                                "Belum ada file dipilih"
                            } else {
                                "${queuedFiles.size} file siap kirim (${FormatUtils.formatBytes(totalBytes)})"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (queuedFiles.isNotEmpty()) {
                            Text(
                                text = queuedFiles.joinToString(", ") { it.name },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (queuedFiles.isNotEmpty()) {
                            IconButton(
                                onClick = onClearQueue,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Clear,
                                    contentDescription = "Kosongkan antrean file",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onPickFiles,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("online_pick_files_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Text("Pilih", modifier = Modifier.padding(start = 6.dp))
                        }
                    }
                }
            }

            OutlinedTextField(
                value = serverUrl,
                onValueChange = onServerUrlChange,
                label = { Text("URL Server / Endpoint Unggah") },
                placeholder = { Text("https://server-anda.com/upload") },
                singleLine = true,
                isError = serverUrl.isNotBlank() && !urlValid,
                supportingText = if (serverUrl.isNotBlank() && !urlValid) {
                    { Text("Gunakan alamat lengkap http:// atau https://") }
                } else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("online_server_url_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HttpUploadMethod.entries.forEach { method ->
                    FilterChip(
                        selected = uploadMethod == method,
                        onClick = { onMethodChange(method) },
                        label = { Text(method.label) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("upload_method_${method.name.lowercase()}")
                    )
                }
            }

            OutlinedTextField(
                value = bearerToken,
                onValueChange = onBearerTokenChange,
                label = { Text("Token Bearer (Opsional)") },
                placeholder = { Text("Kosongkan jika endpoint publik") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("online_bearer_token_input")
            )

            Button(
                onClick = onStartUpload,
                enabled = !isTransferring && queuedFiles.isNotEmpty() && urlValid,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("start_online_upload_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (isTransferring) "Sedang Mengirim..." else "Kirim Online Sekarang",
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }
    }
}

@Composable
fun HttpDirectShareCard(
    shareState: HttpShareServerState,
    hasQueuedFiles: Boolean,
    onStartShare: () -> Unit,
    onStopShare: () -> Unit,
    onCopyUrl: (String) -> Unit,
    onShareUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (shareState.isRunning) {
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = modifier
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
                    imageVector = Icons.Rounded.Http,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Berbagi Tautan Web Langsung",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Buat tautan unduhan HTTP langsung dari perangkat ini untuk browser penerima.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (shareState.errorMessage != null) {
                Text(
                    text = shareState.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (shareState.isRunning) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = shareState.shareUrl,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.testTag("http_share_active_url")
                        )
                        Text(
                            text = "${shareState.fileNames.size} file • ${FormatUtils.formatBytes(shareState.totalBytes)} • ${shareState.downloadCount} unduhan selesai",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onCopyUrl(shareState.shareUrl) },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text("Salin", modifier = Modifier.padding(start = 6.dp))
                            }
                            OutlinedButton(
                                onClick = { onShareUrl(shareState.shareUrl) },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text("Bagikan", modifier = Modifier.padding(start = 6.dp))
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = onStopShare,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("stop_http_share_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Stop,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text("Hentikan Tautan Web", modifier = Modifier.padding(start = 6.dp))
                }
            } else {
                Button(
                    onClick = onStartShare,
                    enabled = hasQueuedFiles,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("start_http_share_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Link,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (hasQueuedFiles) "Buat Tautan Web Langsung" else "Pilih File untuk Buat Tautan",
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun OnlineUrlDownloadCard(
    downloadUrl: String,
    customFileName: String,
    isTransferring: Boolean,
    onDownloadUrlChange: (String) -> Unit,
    onCustomFileNameChange: (String) -> Unit,
    onStartDownload: () -> Unit,
    modifier: Modifier = Modifier
) {
    val urlValid = OnlineTransferEngine.isValidHttpUrl(downloadUrl)

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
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
                    imageVector = Icons.Rounded.CloudDownload,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Unduh File dari Tautan Internet",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Simpan file langsung dari URL HTTP/HTTPS ke folder Downloads/BOTsDrop.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            OutlinedTextField(
                value = downloadUrl,
                onValueChange = onDownloadUrlChange,
                label = { Text("Tautan Unduhan (URL)") },
                placeholder = { Text("https://contoh.com/dokumen.pdf") },
                singleLine = true,
                isError = downloadUrl.isNotBlank() && !urlValid,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("online_download_url_input")
            )

            OutlinedTextField(
                value = customFileName,
                onValueChange = onCustomFileNameChange,
                label = { Text("Nama File Simpanan (Opsional)") },
                placeholder = { Text("Otomatis dari header / URL") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("online_download_filename_input")
            )

            OutlinedButton(
                onClick = onStartDownload,
                enabled = !isTransferring && urlValid,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("start_online_download_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudDownload,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Text("Unduh dari Internet", modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}
