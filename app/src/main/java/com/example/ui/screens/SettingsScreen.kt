package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoDelete
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.DevicesOther
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MoveToInbox
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PermDeviceInformation
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PublishedWithChanges
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.network.BotsDropDeviceTelemetry
import com.example.core.network.DeviceIpInfo
import com.example.core.network.LiveFleetSnapshot
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.UserSettings
import com.example.ui.components.BandwidthControlCard
import com.example.ui.components.DeviceIpCard
import com.example.ui.components.DeviceTelemetryCard
import com.example.ui.components.FrostedIconBadge
import com.example.ui.theme.LightPrimary
import com.example.ui.theme.TextPrimaryLight

@Composable
fun SettingsScreen(
    settings: UserSettings,
    isDarkTheme: Boolean = true,
    hasNotificationPermission: Boolean = true,
    onNotificationPermissionUpdated: () -> Unit = {},
    onUpdateDeviceAlias: (String) -> Unit,
    onToggleSasVerification: (Boolean) -> Unit,
    onToggleAutoSave: (Boolean) -> Unit,
    onToggleAutoResume: (Boolean) -> Unit = {},
    onToggleAutoCompress: (Boolean) -> Unit = {},
    onSelectThemeMode: (ThemeMode) -> Unit,
    onUpdateBandwidthLimitKbps: (Int) -> Unit = {},
    onClearAllHistory: () -> Unit,
    onOpenCloudHub: () -> Unit = {},
    onOpenWifiCamera: () -> Unit = {},
    onOpenDevices: () -> Unit = {},
    onOpenWeeklyStats: () -> Unit = {},
    onOpenQrScanner: () -> Unit = {},
    onToggleManualTheme: () -> Unit = {},
    onOpenSendP2p: () -> Unit = {},
    onOpenVault: () -> Unit = {},
    onOpenReceiveMode: () -> Unit = {},
    onShowDeviceIpDialog: () -> Unit = {},
    deviceIpInfo: DeviceIpInfo = DeviceIpInfo(),
    activeVaultUrl: String? = null,
    activeHttpShareUrl: String? = null,
    onRefreshDeviceIp: () -> Unit = {},
    localTelemetry: BotsDropDeviceTelemetry? = null,
    fleetSnapshot: LiveFleetSnapshot = LiveFleetSnapshot(),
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
    var showAliasDialog by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        onNotificationPermissionUpdated()
    }

    if (showAliasDialog) {
        var draftAlias by remember(settings.deviceAlias) { mutableStateOf(settings.deviceAlias) }
        AlertDialog(
            onDismissRequest = { showAliasDialog = false },
            title = { Text("Ubah Nama Perangkat") },
            text = {
                OutlinedTextField(
                    value = draftAlias,
                    onValueChange = { if (it.length <= 32) draftAlias = it },
                    label = { Text("Nama yang tampil saat transfer") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateDeviceAlias(draftAlias)
                        showAliasDialog = false
                    },
                    enabled = draftAlias.trim().isNotEmpty()
                ) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAliasDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Hapus Semua Riwayat?") },
            text = {
                Text("Catatan log transfer lokal akan dihapus permanen. File yang sudah tersimpan di folder Download tidak akan dihapus.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAllHistory()
                        showClearDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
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
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Quick Controls moved from TopAppBar (QR Scanner, Dark/Light Mode, Device IP)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_top_controls_row"),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SettingsQuickActionTile(
                        icon = Icons.Rounded.QrCodeScanner,
                        label = "Pindai QR",
                        highlighted = true,
                        onClick = onOpenQrScanner,
                        tag = "settings_scan_qr_button",
                        modifier = Modifier.weight(1f)
                    )
                    SettingsQuickActionTile(
                        icon = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.NightsStay,
                        label = if (isDarkTheme) "Mode Terang" else "Mode Malam",
                        highlighted = isDarkTheme,
                        onClick = onToggleManualTheme,
                        tag = "manual_theme_toggle_button",
                        modifier = Modifier.weight(1f)
                    )
                    SettingsQuickActionTile(
                        icon = Icons.Rounded.Hub,
                        label = "IP Perangkat",
                        highlighted = false,
                        onClick = onShowDeviceIpDialog,
                        tag = "settings_device_ip_quick_button",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Group 1: Pintasan Fitur Utama
            item {
                MenuSectionHeader(
                    icon = Icons.Rounded.Widgets,
                    title = "Pintasan Menu Utama"
                )
            }

            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        MenuShortcutRow(
                            icon = Icons.Rounded.CloudSync,
                            title = "Mode Cloud (Online)",
                            subtitle = "Unggah file, kelola sesi cloud & sinkronisasi jarak jauh",
                            onClick = onOpenCloudHub,
                            tag = "shortcut_cloud_hub"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        MenuShortcutRow(
                            icon = Icons.Rounded.PhotoCamera,
                            title = "Kamera Wi-Fi & Berbagi File",
                            subtitle = "Hubungkan kamera GoPro, Canon, Sony, Dashcam, atau IP Cam & bagikan file",
                            onClick = onOpenWifiCamera,
                            tag = "shortcut_wifi_camera"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        MenuShortcutRow(
                            icon = Icons.Rounded.FolderCopy,
                            title = "Penyimpanan Internal & Eksternal",
                            subtitle = "Kelola brankas file berbagi perangkat & folder kategori",
                            onClick = onOpenVault,
                            tag = "shortcut_vault_hub"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        MenuShortcutRow(
                            icon = Icons.Rounded.Sensors,
                            title = "Kirim Wi-Fi Direct",
                            subtitle = "Temukan perangkat sekitar dan kirim file langsung P2P",
                            onClick = onOpenSendP2p,
                            tag = "shortcut_send_p2p"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        MenuShortcutRow(
                            icon = Icons.Rounded.MoveToInbox,
                            title = "Mode Terima & Kode QR",
                            subtitle = "Tampilkan kode QR pairing untuk menerima file masuk",
                            onClick = onOpenReceiveMode,
                            tag = "shortcut_receive_mode"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        MenuShortcutRow(
                            icon = Icons.Rounded.DevicesOther,
                            title = "Manajemen Perangkat P2P",
                            subtitle = "Pantau & putus koneksi perangkat Wi-Fi Direct aktif",
                            onClick = onOpenDevices,
                            tag = "shortcut_devices_hub"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        MenuShortcutRow(
                            icon = Icons.Rounded.Insights,
                            title = "Statistik Volume 7 Hari",
                            subtitle = "Lihat grafik tren pengiriman & penerimaan mingguan",
                            onClick = onOpenWeeklyStats,
                            tag = "shortcut_weekly_stats"
                        )
                    }
                }
            }

            // Group 2: Identitas Perangkat
            item {
                MenuSectionHeader(
                    icon = Icons.Rounded.PermDeviceInformation,
                    title = "Identitas Perangkat"
                )
            }

            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAliasDialog = true }
                        .testTag("edit_device_alias_row")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FrostedIconBadge(
                            icon = Icons.Rounded.Badge,
                            tint = LightPrimary,
                            shape = RoundedCornerShape(10.dp),
                            containerSize = 40.dp,
                            iconSize = 20.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Nama Perangkat",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = settings.deviceAlias,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.DriveFileRenameOutline,
                            contentDescription = "Ubah nama perangkat",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            item {
                DeviceIpCard(
                    ipInfo = deviceIpInfo,
                    deviceAlias = settings.deviceAlias,
                    activeVaultUrl = activeVaultUrl,
                    activeHttpShareUrl = activeHttpShareUrl,
                    onRefreshIp = onRefreshDeviceIp
                )
            }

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

            // Group 3: Transfer & Jaringan
            item {
                MenuSectionHeader(
                    icon = Icons.Rounded.Hub,
                    title = "Transfer & Jaringan"
                )
            }

            item {
                SettingToggleCard(
                    icon = Icons.Rounded.PublishedWithChanges,
                    title = "Auto-Resume Transfer",
                    subtitle = "Lanjutkan pengiriman otomatis dari titik terakhir saat Wi-Fi Direct terputus lalu tersambung lagi",
                    checked = settings.autoResumeEnabled,
                    onCheckedChange = onToggleAutoResume,
                    tag = "toggle_autoresume_switch"
                )
            }

            item {
                SettingToggleCard(
                    icon = Icons.Rounded.FolderCopy,
                    title = "Simpan ke Download/BOTsDrop",
                    subtitle = "Simpan file yang diterima langsung ke folder Unduhan perangkat",
                    checked = settings.autoSaveToDownloads,
                    onCheckedChange = onToggleAutoSave,
                    tag = "toggle_autosave_switch"
                )
            }

            item {
                SettingToggleCard(
                    icon = Icons.Rounded.Inventory2,
                    title = "Kompres Otomatis ZIP",
                    subtitle = "Gabungkan & kompres file batch ke format ZIP sebelum transfer untuk optimasi bandwidth",
                    checked = settings.autoCompressEnabled,
                    onCheckedChange = onToggleAutoCompress,
                    tag = "toggle_autocompress_switch"
                )
            }

            item {
                BandwidthControlCard(
                    bandwidthLimitKbps = settings.bandwidthLimitKbps,
                    onUpdateBandwidthLimitKbps = onUpdateBandwidthLimitKbps
                )
            }

            // Group 4: Keamanan & Enkripsi
            item {
                MenuSectionHeader(
                    icon = Icons.Rounded.Shield,
                    title = "Keamanan & Enkripsi"
                )
            }

            item {
                SettingToggleCard(
                    icon = Icons.Rounded.EnhancedEncryption,
                    title = "Verifikasi PIN Keamanan (SAS)",
                    subtitle = "Tampilkan dialog verifikasi PIN 6-digit ECDH sebelum menerima file masuk",
                    checked = settings.requireSasVerification,
                    onCheckedChange = onToggleSasVerification,
                    tag = "toggle_sas_switch"
                )
            }

            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_security_shield),
                            contentDescription = "Ilustrasi perisai enkripsi BOTsDrop",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(136.dp)
                                .clip(MaterialTheme.shapes.medium)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = "Arsitektur Enkripsi End-to-End",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "Seluruh file ditransfer langsung antar perangkat via Wi-Fi Direct tanpa server perantara. Setiap sesi membuat kunci baru dengan ECDH P-256 + HKDF-SHA256 dan mengenkripsi potongan 256 KB memakai AES-256-GCM.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CryptoPill(text = "ECDH P-256", modifier = Modifier.weight(1f))
                            CryptoPill(text = "AES-256-GCM", modifier = Modifier.weight(1f))
                            CryptoPill(text = "SHA-256", modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // Group 5: Tampilan & Notifikasi
            item {
                MenuSectionHeader(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "Tampilan & Notifikasi"
                )
            }

            item {
                ThemeSelectorCard(
                    selectedMode = settings.themeMode,
                    isDarkTheme = isDarkTheme,
                    onSelectThemeMode = onSelectThemeMode
                )
            }

            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (hasNotificationPermission) {
                        MaterialTheme.colorScheme.surfaceContainer
                    } else {
                        MaterialTheme.colorScheme.tertiaryContainer
                    },
                    border = BorderStroke(
                        1.dp,
                        if (hasNotificationPermission) {
                            MaterialTheme.colorScheme.outlineVariant
                        } else {
                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)
                        }
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = if (hasNotificationPermission) {
                                Icons.Rounded.NotificationsActive
                            } else {
                                Icons.Rounded.NotificationsOff
                            },
                            contentDescription = null,
                            tint = if (hasNotificationPermission) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.tertiary
                            }
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Notifikasi Latar Belakang",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (hasNotificationPermission) {
                                    "Aktif — Anda akan diberi tahu saat transfer berhasil atau gagal di latar belakang."
                                } else {
                                    "Belum diizinkan — aktifkan agar progres & hasil transfer muncul saat aplikasi ditutup."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            Button(
                                onClick = {
                                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("enable_notifications_button")
                            ) {
                                Text("Aktifkan")
                            }
                        }
                    }
                }
            }

            // Group 6: Data & Penyimpanan
            item {
                MenuSectionHeader(
                    icon = Icons.Rounded.DataUsage,
                    title = "Data & Penyimpanan"
                )
            }

            item {
                OutlinedButton(
                    onClick = { showClearDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("clear_history_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoDelete,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text("Bersihkan Riwayat Transfer", modifier = Modifier.padding(start = 8.dp))
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun MenuSectionHeader(
    icon: ImageVector,
    title: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FrostedIconBadge(
            icon = icon,
            tint = LightPrimary,
            shape = RoundedCornerShape(8.dp),
            containerSize = 28.dp,
            iconSize = 16.dp
        )
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun MenuShortcutRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        FrostedIconBadge(
            icon = icon,
            tint = LightPrimary,
            shape = RoundedCornerShape(10.dp),
            containerSize = 40.dp,
            iconSize = 20.dp
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CryptoPill(
    text: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Box(
            modifier = Modifier.padding(vertical = 6.dp, horizontal = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
private fun SettingToggleCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FrostedIconBadge(
                icon = icon,
                tint = LightPrimary,
                shape = RoundedCornerShape(10.dp),
                containerSize = 40.dp,
                iconSize = 20.dp
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.testTag(tag)
            )
        }
    }
}

@Composable
private fun ThemeSelectorCard(
    selectedMode: ThemeMode,
    isDarkTheme: Boolean,
    onSelectThemeMode: (ThemeMode) -> Unit
) {
    val statusDescription = when (selectedMode) {
        ThemeMode.SYSTEM -> "Otomatis mengikuti sistem (Saat ini: ${if (isDarkTheme) "Gelap" else "Terang"})"
        ThemeMode.LIGHT -> "Mode Terang dipilih secara manual"
        ThemeMode.DARK -> "Mode Gelap Sapphire dipilih secara manual"
    }
    val modeIcon = when (selectedMode) {
        ThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
        ThemeMode.LIGHT -> Icons.Rounded.LightMode
        ThemeMode.DARK -> Icons.Rounded.NightsStay
    }
    val options = listOf(
        Triple(ThemeMode.SYSTEM, "Sistem", "theme_mode_system"),
        Triple(ThemeMode.LIGHT, "Terang", "theme_mode_light"),
        Triple(ThemeMode.DARK, "Gelap", "theme_mode_dark")
    )

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FrostedIconBadge(
                    icon = modeIcon,
                    tint = LightPrimary,
                    shape = RoundedCornerShape(10.dp),
                    containerSize = 40.dp,
                    iconSize = 20.dp
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Tema Aplikasi",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = statusDescription,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth()
            ) {
                options.forEachIndexed { index, (mode, label, tag) ->
                    val optionIcon = when (mode) {
                        ThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
                        ThemeMode.LIGHT -> Icons.Rounded.LightMode
                        ThemeMode.DARK -> Icons.Rounded.NightsStay
                    }
                    SegmentedButton(
                        selected = selectedMode == mode,
                        onClick = { onSelectThemeMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = options.size
                        ),
                        icon = {
                            SegmentedButtonDefaults.Icon(active = selectedMode == mode) {
                                Icon(
                                    imageVector = optionIcon,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag(tag)
                    ) {
                        Text(label)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsQuickActionTile(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    val containerColor = if (highlighted) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f)
    }
    val borderColor = if (highlighted) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val tint = if (highlighted) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .testTag(tag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FrostedIconBadge(
                icon = icon,
                contentDescription = label,
                tint = if (highlighted) LightPrimary else TextPrimaryLight,
                shape = CircleShape,
                containerSize = 36.dp,
                iconSize = 19.dp,
                isHighlighted = highlighted,
                highlightBorderColor = LightPrimary
            )
            Text(
                text = label,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
                color = tint,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

