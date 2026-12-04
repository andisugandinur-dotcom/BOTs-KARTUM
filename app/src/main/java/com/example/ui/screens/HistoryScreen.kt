package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.transfer.FormatUtils
import com.example.core.transfer.WeeklyTransferStatsCalculator
import com.example.data.local.TransferDirection
import com.example.data.local.TransferRecordEntity
import com.example.data.local.TransferStatus
import com.example.data.repository.HistoryFileTypeFilter
import com.example.ui.components.FilePreviewResolver
import com.example.ui.components.FrostedIconBadge
import com.example.ui.components.WeeklyVolumeTrendCard
import com.example.ui.components.iconForDocumentVisualType
import com.example.ui.theme.LightPrimary
import com.example.ui.theme.LightSecondary
import com.example.ui.viewmodel.HistoryFilter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class HistorySubTab(val label: String) {
    LOGS("Log Transfer"),
    STATS("Statistik 7 Hari")
}

@Composable
fun HistoryScreen(
    records: List<TransferRecordEntity>,
    allRecordsCount: Int,
    totalTransferredBytes: Long,
    currentFilter: HistoryFilter,
    selectedFileTypeFilter: HistoryFileTypeFilter = HistoryFileTypeFilter.ALL,
    selectedStatusFilter: TransferStatus? = null,
    searchQuery: String,
    onSelectFilter: (HistoryFilter) -> Unit,
    onSelectFileTypeFilter: (HistoryFileTypeFilter) -> Unit = {},
    onSelectStatusFilter: (TransferStatus?) -> Unit = {},
    onSearchQueryChange: (String) -> Unit,
    onOpenRecord: (Uri, String) -> Unit,
    onShareRecord: (Uri, String) -> Unit,
    onDeleteRecord: (Long) -> Unit,
    allRecordsForStats: List<TransferRecordEntity> = records,
    initialSubTab: HistorySubTab = HistorySubTab.LOGS,
    onConsumeInitialSubTab: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedRecord by remember { mutableStateOf<TransferRecordEntity?>(null) }
    var activeSubTab by rememberSaveable { mutableStateOf(initialSubTab) }

    LaunchedEffect(initialSubTab) {
        if (initialSubTab != HistorySubTab.LOGS) {
            activeSubTab = initialSubTab
            onConsumeInitialSubTab()
        }
    }

    BackHandler(enabled = activeSubTab == HistorySubTab.STATS) {
        activeSubTab = HistorySubTab.LOGS
    }

    val weeklySummary = remember(allRecordsForStats) {
        WeeklyTransferStatsCalculator.computeLast7Days(allRecordsForStats)
    }

    selectedRecord?.let { detail ->
        HistoryDetailDialog(
            record = detail,
            onDismiss = { selectedRecord = null }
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Grouped Sub-Menu Switcher
            item {
                val subTabs = listOf(
                    Triple(HistorySubTab.LOGS, Icons.Rounded.ReceiptLong, "history_subtab_logs"),
                    Triple(HistorySubTab.STATS, Icons.Rounded.Insights, "history_subtab_stats")
                )
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    subTabs.forEachIndexed { index, (tab, icon, tag) ->
                        SegmentedButton(
                            selected = activeSubTab == tab,
                            onClick = { activeSubTab = tab },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = subTabs.size
                            ),
                            icon = {
                                SegmentedButtonDefaults.Icon(active = activeSubTab == tab) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag(tag)
                        ) {
                            Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            // Summary Card
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Total Transfer Tersimpan (Room DB)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "$allRecordsCount File • ${FormatUtils.formatBytes(totalTransferredBytes)}",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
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
                                Icon(
                                    imageVector = Icons.Rounded.VerifiedUser,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "AES-256-GCM",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                }
            }

            if (activeSubTab == HistorySubTab.STATS) {
                item {
                    WeeklyVolumeTrendCard(summary = weeklySummary)
                }
                item {
                    val completedCount = allRecordsForStats.count { it.status == TransferStatus.COMPLETED.name }
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Ringkasan Aktivitas",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            DetailRow("Transfer Berhasil", "$completedCount dari $allRecordsCount catatan")
                            DetailRow("Total Terkirim (7 Hari)", FormatUtils.formatBytes(weeklySummary.totalSentBytes))
                            DetailRow("Total Diterima (7 Hari)", FormatUtils.formatBytes(weeklySummary.totalReceivedBytes))
                        }
                    }
                }
            } else {

            // Search Box
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("Cari nama file, tipe (pdf, gambar, mp4), atau perangkat...") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Cari riwayat"
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onSearchQueryChange("") },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Hapus pencarian"
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("history_search_input")
                )
            }

            // Direction Filter Chips
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = currentFilter == HistoryFilter.ALL,
                            onClick = { onSelectFilter(HistoryFilter.ALL) },
                            label = { Text("Semua") },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("filter_all")
                        )
                        FilterChip(
                            selected = currentFilter == HistoryFilter.SENT,
                            onClick = { onSelectFilter(HistoryFilter.SENT) },
                            label = { Text("Terkirim") },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("filter_sent")
                        )
                        FilterChip(
                            selected = currentFilter == HistoryFilter.RECEIVED,
                            onClick = { onSelectFilter(HistoryFilter.RECEIVED) },
                            label = { Text("Diterima") },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("filter_received")
                        )
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(HistoryFileTypeFilter.entries) { typeFilter ->
                            FilterChip(
                                selected = selectedFileTypeFilter == typeFilter,
                                onClick = { onSelectFileTypeFilter(typeFilter) },
                                label = { Text(typeFilter.label) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("history_type_filter_${typeFilter.name.lowercase()}")
                            )
                        }
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            FilterChip(
                                selected = selectedStatusFilter == null,
                                onClick = { onSelectStatusFilter(null) },
                                label = { Text("Semua Status") },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("history_status_filter_all")
                            )
                        }
                        items(TransferStatus.entries) { statusItem ->
                            FilterChip(
                                selected = selectedStatusFilter == statusItem,
                                onClick = {
                                    onSelectStatusFilter(
                                        if (selectedStatusFilter == statusItem) null else statusItem
                                    )
                                },
                                label = { Text(statusItem.label) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("history_status_filter_${statusItem.name.lowercase()}")
                            )
                        }
                    }

                    if (searchQuery.isNotBlank() ||
                        currentFilter != HistoryFilter.ALL ||
                        selectedFileTypeFilter != HistoryFileTypeFilter.ALL ||
                        selectedStatusFilter != null
                    ) {
                        Text(
                            text = "${records.size} hasil ditemukan di Room Database",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("history_search_count")
                        )
                    }
                }
            }

            if (records.isEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_empty_transfer),
                                contentDescription = "Belum ada riwayat transfer",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp)
                                    .clip(MaterialTheme.shapes.medium)
                            )
                            Text(
                                text = if (searchQuery.isNotBlank()) {
                                    "Riwayat Tidak Ditemukan"
                                } else {
                                    "Belum Ada Riwayat Transfer"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (searchQuery.isNotBlank()) {
                                    "Tidak ada catatan file yang cocok dengan kata kunci \"$searchQuery\"."
                                } else {
                                    "Setiap pengiriman dan penerimaan file via Wi-Fi Direct akan tersimpan di database lokal lengkap bersama verifikasi SHA-256."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(records, key = { it.id }) { record ->
                    HistoryRecordCard(
                        record = record,
                        onInspect = { selectedRecord = record },
                        onOpen = { uriString, mime ->
                            runCatching { Uri.parse(uriString) }.getOrNull()?.let {
                                onOpenRecord(it, mime)
                            }
                        },
                        onShare = { uriString, mime ->
                            runCatching { Uri.parse(uriString) }.getOrNull()?.let {
                                onShareRecord(it, mime)
                            }
                        },
                        onDelete = { onDeleteRecord(record.id) }
                    )
                }
            }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun HistoryRecordCard(
    record: TransferRecordEntity,
    onInspect: () -> Unit,
    onOpen: (String, String) -> Unit,
    onShare: (String, String) -> Unit,
    onDelete: () -> Unit
) {
    val isSent = record.direction == TransferDirection.SENT.name
    val dateFormatter = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())
    val formattedTime = dateFormatter.format(Date(record.timestamp))

    val parsedStatus = TransferStatus.fromRaw(record.status)
    val statusLabel = parsedStatus.label
    val statusIcon = when (parsedStatus) {
        TransferStatus.COMPLETED -> Icons.Rounded.CheckCircle
        TransferStatus.PENDING -> Icons.Rounded.Schedule
        TransferStatus.CANCELLED -> Icons.Rounded.Cancel
        TransferStatus.FAILED -> Icons.Rounded.ErrorOutline
    }
    val statusContainerColor = when (parsedStatus) {
        TransferStatus.COMPLETED -> MaterialTheme.colorScheme.secondaryContainer
        TransferStatus.PENDING -> MaterialTheme.colorScheme.primaryContainer
        TransferStatus.CANCELLED -> MaterialTheme.colorScheme.surfaceVariant
        TransferStatus.FAILED -> MaterialTheme.colorScheme.errorContainer
    }
    val statusTextColor = when (parsedStatus) {
        TransferStatus.COMPLETED -> MaterialTheme.colorScheme.secondary
        TransferStatus.PENDING -> MaterialTheme.colorScheme.primary
        TransferStatus.CANCELLED -> MaterialTheme.colorScheme.onSurfaceVariant
        TransferStatus.FAILED -> MaterialTheme.colorScheme.error
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onInspect)
            .testTag("history_card_${record.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FrostedIconBadge(
                    icon = if (isSent) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                    contentDescription = if (isSent) "Terkirim" else "Diterima",
                    tint = if (isSent) LightPrimary else LightSecondary,
                    shape = MaterialTheme.shapes.small,
                    containerSize = 40.dp,
                    iconSize = 20.dp
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = record.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${if (isSent) "Ke" else "Dari"} ${record.peerDeviceName} • $formattedTime",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = MaterialTheme.shapes.extraSmall,
                    color = statusContainerColor,
                    modifier = Modifier.testTag("history_status_badge_${record.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = statusIcon,
                            contentDescription = "Status: $statusLabel",
                            tint = statusTextColor,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusTextColor
                        )
                    }
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Hapus riwayat ${record.fileName}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            val typeSpec = FilePreviewResolver.resolve(record.mimeType, record.fileName)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = iconForDocumentVisualType(typeSpec.visualType),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = typeSpec.badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = "${FormatUtils.formatBytes(record.fileSizeBytes)} • ${FormatUtils.formatSpeed(record.averageSpeedBytesPerSec)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Text(
                    text = if (record.sha256Hash.length >= 10) {
                        "SHA-256: ${record.sha256Hash.take(10)}…"
                    } else {
                        "Tanpa hash"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            if (!isSent && record.status == TransferStatus.COMPLETED.name && !record.localUri.isNullOrBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { onShare(record.localUri, record.mimeType) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Bagikan ${record.fileName}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { onOpen(record.localUri, record.mimeType) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = "Buka ${record.fileName}",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryDetailDialog(
    record: TransferRecordEntity,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val fullDate = SimpleDateFormat("dd MMM yyyy, HH:mm:ss", Locale.getDefault())
        .format(Date(record.timestamp))
    val directionText = if (record.direction == TransferDirection.SENT.name) "Terkirim" else "Diterima"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = record.fileName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailRow("Status Transfer", TransferStatus.fromRaw(record.status).label)
                DetailRow("Arah Transfer", directionText)
                DetailRow("Perangkat Lawan", record.peerDeviceName)
                DetailRow("Ukuran File", FormatUtils.formatBytes(record.fileSizeBytes))
                DetailRow("Kecepatan Rata-rata", FormatUtils.formatSpeed(record.averageSpeedBytesPerSec))
                DetailRow("Waktu", fullDate)
                DetailRow("Enkripsi", record.encryptionCipher)
                if (record.sha256Hash != "-") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Checksum SHA-256",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    clipboard.setText(AnnotatedString(record.sha256Hash))
                                    Toast.makeText(context, "Hash SHA-256 disalin", Toast.LENGTH_SHORT).show()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = record.sha256Hash,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "Salin SHA-256",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Tutup")
            }
        }
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
