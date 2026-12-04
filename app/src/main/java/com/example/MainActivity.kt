package com.example

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoveToInbox
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.DevicesOther
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MoveToInbox
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import android.os.Build
import android.provider.Settings
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.core.network.DeviceIpResolver
import com.example.core.transfer.OnlineTransferPhase
import com.example.data.local.CloudSyncStatus
import com.example.data.preferences.ThemeResolver
import com.example.service.TransferNotificationHelper
import com.example.ui.components.DeviceIpQrDialog
import com.example.ui.components.FloatingNavDestination
import com.example.ui.components.FloatingPillBottomBar
import com.example.ui.components.QrScannerDialog
import com.example.ui.components.SapphireAtmosphericBackdrop
import com.example.ui.screens.CloudScreen
import com.example.ui.screens.DevicesScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HistorySubTab
import com.example.ui.screens.ReceiveScreen
import com.example.ui.screens.SendScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SharedVaultScreen
import com.example.ui.theme.KilatDropTheme
import com.example.ui.theme.LightPrimary
import com.example.ui.theme.RoyalBlueVibrant
import com.example.ui.theme.TextPrimaryLight
import com.example.ui.viewmodel.KilatDropViewModel
import com.example.ui.viewmodel.KilatDropViewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow

const val ROUTE_SEND = "send"
const val ROUTE_CLOUD = "cloud"
const val ROUTE_RECEIVE = "receive"
const val ROUTE_DEVICES = "devices"
const val ROUTE_HISTORY = "history"
const val ROUTE_SETTINGS = "settings"

private enum class TransferSubTab(val label: String) {
    P2P("Wi-Fi Direct"),
    VAULT("Penyimpanan"),
    CLOUD("Mode Cloud")
}

private enum class ReceiveSubTab(val label: String) {
    MODE_TERIMA("Mode Terima"),
    DEVICES("Perangkat")
}

private val NAV_ITEMS = listOf(
    FloatingNavDestination(
        route = ROUTE_SEND,
        labelRes = R.string.nav_send,
        selectedIcon = Icons.Rounded.RocketLaunch,
        unselectedIcon = Icons.Outlined.RocketLaunch,
        testTag = "nav_send_tab"
    ),
    FloatingNavDestination(
        route = ROUTE_RECEIVE,
        labelRes = R.string.nav_receive,
        selectedIcon = Icons.Rounded.MoveToInbox,
        unselectedIcon = Icons.Outlined.MoveToInbox,
        testTag = "nav_receive_tab"
    ),
    FloatingNavDestination(
        route = ROUTE_HISTORY,
        labelRes = R.string.nav_history,
        selectedIcon = Icons.Rounded.ReceiptLong,
        unselectedIcon = Icons.Outlined.ReceiptLong,
        testTag = "nav_history_tab"
    ),
    FloatingNavDestination(
        route = ROUTE_SETTINGS,
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Rounded.Widgets,
        unselectedIcon = Icons.Outlined.Widgets,
        testTag = "nav_settings_tab"
    )
)

class MainActivity : ComponentActivity() {
    private val pendingRoute = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingRoute.value = intent?.getStringExtra(TransferNotificationHelper.EXTRA_TARGET_ROUTE)
        val app = application as KilatDropApplication
        setContent {
            val viewModel: KilatDropViewModel = viewModel(
                factory = KilatDropViewModelFactory(app)
            )
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val targetRoute by pendingRoute.collectAsStateWithLifecycle()
            val systemIsDark = isSystemInDarkTheme()
            val isDarkTheme = ThemeResolver.resolveIsDarkTheme(settings.themeMode, systemIsDark)

            LaunchedEffect(isDarkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDarkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDarkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                )
            }

            DisposableEffect(Unit) {
                viewModel.registerP2pReceiver()
                onDispose {
                    viewModel.unregisterP2pReceiver()
                }
            }

            KilatDropTheme(themeMode = settings.themeMode) {
                KilatDropRootScreen(
                    viewModel = viewModel,
                    isDarkTheme = isDarkTheme,
                    systemIsDark = systemIsDark,
                    pendingTargetRoute = targetRoute,
                    onConsumeTargetRoute = { pendingRoute.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingRoute.value = intent.getStringExtra(TransferNotificationHelper.EXTRA_TARGET_ROUTE)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KilatDropRootScreen(
    viewModel: KilatDropViewModel,
    isDarkTheme: Boolean = true,
    systemIsDark: Boolean = true,
    pendingTargetRoute: String? = null,
    onConsumeTargetRoute: () -> Unit = {}
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_SEND

    val wifiState by viewModel.wifiState.collectAsStateWithLifecycle()
    val transferPhase by viewModel.transferPhase.collectAsStateWithLifecycle()
    val queuedFiles by viewModel.queuedFiles.collectAsStateWithLifecycle()
    val selectedQueueKeys by viewModel.selectedQueueKeys.collectAsStateWithLifecycle()
    val hasP2pPermission by viewModel.hasP2pPermission.collectAsStateWithLifecycle()
    val hasNotificationPermission by viewModel.hasNotificationPermission.collectAsStateWithLifecycle()
    val pendingSendAfterConnect by viewModel.pendingSendAfterConnect.collectAsStateWithLifecycle()
    val receiveModeActive by viewModel.receiveModeActive.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val allHistory by viewModel.allHistory.collectAsStateWithLifecycle()
    val filteredHistory by viewModel.filteredHistory.collectAsStateWithLifecycle()
    val historyFilter by viewModel.historyFilter.collectAsStateWithLifecycle()
    val historyFileTypeFilter by viewModel.historyFileTypeFilter.collectAsStateWithLifecycle()
    val historyStatusFilter by viewModel.historyStatusFilter.collectAsStateWithLifecycle()
    val historySearchQuery by viewModel.historySearchQuery.collectAsStateWithLifecycle()
    val cloudFiles by viewModel.cloudFiles.collectAsStateWithLifecycle()
    val cloudSessions by viewModel.cloudSessions.collectAsStateWithLifecycle()
    val onlineTransferPhase by viewModel.onlineTransferPhase.collectAsStateWithLifecycle()
    val httpShareState by viewModel.httpShareState.collectAsStateWithLifecycle()
    val sharedVaultState by viewModel.sharedVaultState.collectAsStateWithLifecycle()
    val remoteVaultState by viewModel.remoteVaultState.collectAsStateWithLifecycle()
    val deviceIpInfo by viewModel.deviceIpInfo.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current

    val activeVaultUrl = sharedVaultState.hostUrl.takeIf { sharedVaultState.isHosting && it.isNotBlank() }
    val activeHttpShareUrl = httpShareState.shareUrl.takeIf { httpShareState.isRunning && it.isNotBlank() }

    var transferSubTab by rememberSaveable { mutableStateOf(TransferSubTab.P2P) }
    var receiveSubTab by rememberSaveable { mutableStateOf(ReceiveSubTab.MODE_TERIMA) }
    var pendingHistorySubTab by remember { mutableStateOf(HistorySubTab.LOGS) }
    var showGlobalQrScanner by remember { mutableStateOf(false) }
    var showDeviceIpDialog by remember { mutableStateOf(false) }

    val activeCloudSyncCount = remember(cloudFiles, onlineTransferPhase, httpShareState) {
        val dbCount = cloudFiles.count {
            it.syncStatus == CloudSyncStatus.UPLOADING.name ||
                it.syncStatus == CloudSyncStatus.DOWNLOADING.name
        }
        val activeEngine = if (onlineTransferPhase is OnlineTransferPhase.Transferring || httpShareState.isRunning) 1 else 0
        maxOf(dbCount, activeEngine)
    }
    val connectedCount = wifiState.connectedDevices.size

    fun openUri(uri: Uri, mimeType: String?) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType ?: "*/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Buka file dengan"))
        }.onFailure {
            Toast.makeText(context, "Tidak ada aplikasi untuk membuka file ini.", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareUri(uri: Uri, mimeType: String?) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType ?: "*/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Bagikan file"))
        }.onFailure {
            Toast.makeText(context, "Gagal membagikan file.", Toast.LENGTH_SHORT).show()
        }
    }

    fun navigateTo(route: String) {
        val resolvedRoute = when (route) {
            ROUTE_CLOUD -> {
                transferSubTab = TransferSubTab.CLOUD
                ROUTE_SEND
            }
            ROUTE_DEVICES -> {
                receiveSubTab = ReceiveSubTab.DEVICES
                ROUTE_RECEIVE
            }
            else -> route
        }
        navController.navigate(resolvedRoute) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(pendingTargetRoute) {
        if (!pendingTargetRoute.isNullOrBlank()) {
            navigateTo(pendingTargetRoute)
            onConsumeTargetRoute()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        SapphireAtmosphericBackdrop(isDarkTheme = isDarkTheme)

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.4.sp
                        )
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = androidx.compose.ui.graphics.Color.Transparent,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    )
                )
            },
            bottomBar = {
                if (!useRail) {
                    FloatingPillBottomBar(
                        items = NAV_ITEMS,
                        currentRoute = currentRoute,
                        connectedCount = connectedCount,
                        activeCloudSyncCount = activeCloudSyncCount,
                        isDarkTheme = isDarkTheme,
                        onSelectRoute = { navigateTo(it) },
                        onOpenQrScanner = { showGlobalQrScanner = true }
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = androidx.compose.ui.graphics.Color.White.copy(
                            alpha = if (isDarkTheme) 0.76f else 0.86f
                        )
                    ) {
                        NAV_ITEMS.forEach { item ->
                            val selected = currentRoute == item.route
                            val label = stringResource(item.labelRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(item.route) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = LightPrimary,
                                    selectedTextColor = LightPrimary,
                                    indicatorColor = RoyalBlueVibrant.copy(alpha = 0.14f),
                                    unselectedIconColor = TextPrimaryLight.copy(alpha = 0.72f),
                                    unselectedTextColor = TextPrimaryLight.copy(alpha = 0.72f)
                                ),
                                icon = {
                                    NavTabIcon(
                                        item = item,
                                        selected = selected,
                                        label = label,
                                        connectedCount = connectedCount,
                                        activeCloudSyncCount = activeCloudSyncCount
                                    )
                                },
                                label = {
                                    Text(
                                        text = label,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_SEND,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(ROUTE_SEND) {
                        BackHandler(enabled = transferSubTab != TransferSubTab.P2P) {
                            transferSubTab = TransferSubTab.P2P
                        }
                        Column(modifier = Modifier.fillMaxSize()) {
                            GroupedSubMenuBar(
                                options = listOf(
                                    SubMenuOption(
                                        label = TransferSubTab.P2P.label,
                                        icon = Icons.Rounded.Sensors,
                                        selected = transferSubTab == TransferSubTab.P2P,
                                        testTag = "transfer_subtab_p2p",
                                        onClick = { transferSubTab = TransferSubTab.P2P }
                                    ),
                                    SubMenuOption(
                                        label = if (sharedVaultState.allHostFiles.isNotEmpty()) {
                                            "${TransferSubTab.VAULT.label} (${sharedVaultState.allHostFiles.size})"
                                        } else {
                                            TransferSubTab.VAULT.label
                                        },
                                        icon = Icons.Rounded.FolderCopy,
                                        selected = transferSubTab == TransferSubTab.VAULT,
                                        testTag = "transfer_subtab_vault",
                                        onClick = { transferSubTab = TransferSubTab.VAULT }
                                    ),
                                    SubMenuOption(
                                        label = if (activeCloudSyncCount > 0) {
                                            "${TransferSubTab.CLOUD.label} ($activeCloudSyncCount)"
                                        } else {
                                            TransferSubTab.CLOUD.label
                                        },
                                        icon = Icons.Rounded.CloudSync,
                                        selected = transferSubTab == TransferSubTab.CLOUD,
                                        testTag = "transfer_subtab_cloud",
                                        onClick = { transferSubTab = TransferSubTab.CLOUD }
                                    )
                                )
                            )

                            when (transferSubTab) {
                                TransferSubTab.P2P -> {
                                    SendScreen(
                                        wifiState = wifiState,
                                        transferPhase = transferPhase,
                                        queuedFiles = queuedFiles,
                                        selectedQueueKeys = selectedQueueKeys,
                                        hasP2pPermission = hasP2pPermission,
                                        pendingSendAfterConnect = pendingSendAfterConnect,
                                        deviceAlias = settings.deviceAlias,
                                        onPermissionsUpdated = { viewModel.refreshPermissionState() },
                                        onDiscoverPeers = { viewModel.discoverPeers() },
                                        onStopDiscovery = { viewModel.stopPeerDiscovery() },
                                        onFilesSelected = { viewModel.addFilesFromUris(it) },
                                        onToggleQueueFileSelection = { viewModel.toggleQueueFileSelection(it) },
                                        onSelectAllQueue = { viewModel.selectAllQueuedFiles() },
                                        onDeselectAllQueue = { viewModel.deselectAllQueuedFiles() },
                                        onRemoveSelectedQueue = { viewModel.removeSelectedQueuedFiles() },
                                        onRemoveFile = { viewModel.removeQueuedFile(it) },
                                        onClearQueue = { viewModel.clearQueuedFiles() },
                                        onConnectAndSend = { viewModel.connectAndSendToPeer(it) },
                                        onConnectFromQr = { viewModel.connectFromQr(it) },
                                        onCancelConnection = { viewModel.cancelPendingConnection() },
                                        onSendToConnectedGroup = { viewModel.sendToConnectedGroup() },
                                        onDisconnectGroup = { viewModel.disconnectWifiDirect() },
                                        onCancelTransfer = { viewModel.cancelTransfer() },
                                        onResumeNow = { viewModel.retryResumeNow() },
                                        onDismissTransferResult = { viewModel.dismissTransferResult() },
                                        onClearWifiError = { viewModel.clearWifiError() },
                                        bandwidthLimitKbps = settings.bandwidthLimitKbps,
                                        onUpdateBandwidthLimitKbps = { viewModel.updateBandwidthLimitKbps(it) },
                                        onSwitchToOnlineMode = { transferSubTab = TransferSubTab.CLOUD },
                                        onCompressSelectedToZip = { viewModel.compressSelectedQueueToZip() },
                                        deviceIpInfo = deviceIpInfo,
                                        activeVaultUrl = activeVaultUrl,
                                        activeHttpShareUrl = activeHttpShareUrl,
                                        onRefreshDeviceIp = { viewModel.refreshDeviceIpInfo() },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                TransferSubTab.VAULT -> {
                                    SharedVaultScreen(
                                        vaultState = sharedVaultState,
                                        remoteVaultState = remoteVaultState,
                                        deviceAlias = settings.deviceAlias,
                                        onUploadFiles = { viewModel.addFilesToVault(it) },
                                        onDeleteFile = { viewModel.deleteVaultFile(it) },
                                        onClearVault = { viewModel.clearVault() },
                                        onStartHosting = { viewModel.startHostingVault() },
                                        onStopHosting = { viewModel.stopHostingVault() },
                                        onDismissError = { viewModel.dismissVaultError() },
                                        onConnectRemote = { viewModel.connectToRemoteVault(it) },
                                        onDisconnectRemote = { viewModel.disconnectRemoteVault() },
                                        onDownloadRemoteFile = { file, onProg, onComp ->
                                            viewModel.downloadRemoteVaultFile(file, onProg, onComp)
                                        },
                                        onOpenLocalFile = { uri, mime -> openUri(uri, mime) },
                                        onRequestScanQr = { showGlobalQrScanner = true },
                                        onMoveFileToFolder = { fileId, folder -> viewModel.moveVaultFileToFolder(fileId, folder) },
                                        onCreateCustomFolder = { folder -> viewModel.createCustomVaultFolder(folder) },
                                        onDeleteCustomFolder = { folder, deleteFiles -> viewModel.deleteCustomVaultFolder(folder, deleteFiles) },
                                        onSetActiveFolderFilter = { folder -> viewModel.setActiveVaultFolderFilter(folder) },
                                        onUploadFilesToFolder = { uris, folder -> viewModel.addFilesToVault(uris, folder) },
                                        onUploadExternalFilesToFolder = { uris, folder -> viewModel.addFilesToExternalStorage(uris, folder) },
                                        onDeleteExternalFile = { viewModel.deleteExternalVaultFile(it) },
                                        onClearExternalVault = { viewModel.clearExternalVault() },
                                        onMountExternalFolder = { viewModel.mountExternalFolder(it) },
                                        onUnmountExternalFolder = { viewModel.unmountExternalFolder() },
                                        onRefreshStorage = { viewModel.refreshVaultStorage() },
                                        onMoveExternalFileToFolder = { fileId, folder -> viewModel.moveExternalVaultFileToFolder(fileId, folder) },
                                        onCreateExternalCustomFolder = { folder -> viewModel.createExternalCustomVaultFolder(folder) },
                                        onDeleteExternalCustomFolder = { folder, deleteFiles -> viewModel.deleteExternalCustomVaultFolder(folder, deleteFiles) },
                                        onSetActiveExternalFolderFilter = { folder -> viewModel.setActiveExternalVaultFolderFilter(folder) },
                                        onCopyFileToOtherStorage = { fileId, targetStorage, onComplete ->
                                            viewModel.copyVaultFileToOtherStorage(fileId, targetStorage, onComplete)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                TransferSubTab.CLOUD -> {
                                    CloudScreen(
                                        cloudFiles = cloudFiles,
                                        cloudSessions = cloudSessions,
                                        queuedFiles = queuedFiles,
                                        savedServerUrl = settings.onlineServerUrl,
                                        onlineTransferPhase = onlineTransferPhase,
                                        httpShareState = httpShareState,
                                        onFilesPickedForOnline = { viewModel.addFilesFromUris(it) },
                                        onClearOnlineQueue = { viewModel.clearQueuedFiles() },
                                        onSendFilesOnline = { serverUrl, method, token ->
                                            viewModel.sendQueuedFilesOnline(
                                                serverUrl = serverUrl,
                                                method = method,
                                                bearerToken = token
                                            )
                                        },
                                        onDownloadOnlineFile = { url, customName ->
                                            viewModel.downloadOnlineFile(url = url, customFileName = customName)
                                        },
                                        onStartHttpShareLink = { viewModel.startHttpShareLink() },
                                        onStopHttpShareLink = { viewModel.stopHttpShareLink() },
                                        onCancelOnlineTransfer = { viewModel.cancelOnlineTransfer() },
                                        onDismissOnlineResult = { viewModel.dismissOnlineResult() },
                                        onOpenSavedFile = { uri, mime -> openUri(uri, mime) },
                                        onStartDownload = { viewModel.startCloudDownload(it) },
                                        onCreateSession = { name, peer ->
                                            viewModel.createCloudSession(name, peer)
                                        },
                                        onDeleteFile = { viewModel.deleteCloudFile(it) },
                                        onDeleteSession = { viewModel.deleteCloudSession(it) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    composable(ROUTE_RECEIVE) {
                        BackHandler(enabled = receiveSubTab == ReceiveSubTab.DEVICES) {
                            receiveSubTab = ReceiveSubTab.MODE_TERIMA
                        }
                        Column(modifier = Modifier.fillMaxSize()) {
                            GroupedSubMenuBar(
                                options = listOf(
                                    SubMenuOption(
                                        label = ReceiveSubTab.MODE_TERIMA.label,
                                        icon = Icons.Rounded.QrCode2,
                                        selected = receiveSubTab == ReceiveSubTab.MODE_TERIMA,
                                        testTag = "receive_subtab_mode",
                                        onClick = { receiveSubTab = ReceiveSubTab.MODE_TERIMA }
                                    ),
                                    SubMenuOption(
                                        label = if (connectedCount > 0) {
                                            "${ReceiveSubTab.DEVICES.label} ($connectedCount)"
                                        } else {
                                            ReceiveSubTab.DEVICES.label
                                        },
                                        icon = Icons.Rounded.DevicesOther,
                                        selected = receiveSubTab == ReceiveSubTab.DEVICES,
                                        testTag = "receive_subtab_devices",
                                        onClick = { receiveSubTab = ReceiveSubTab.DEVICES }
                                    )
                                )
                            )

                            when (receiveSubTab) {
                                ReceiveSubTab.MODE_TERIMA -> {
                                    ReceiveScreen(
                                        wifiState = wifiState,
                                        transferPhase = transferPhase,
                                        receiveModeActive = receiveModeActive,
                                        hasP2pPermission = hasP2pPermission,
                                        deviceAlias = settings.deviceAlias,
                                        requireSasVerification = settings.requireSasVerification,
                                        onPermissionsUpdated = { viewModel.refreshPermissionState() },
                                        onStartReceiveMode = { viewModel.startReceiveMode() },
                                        onStopReceiveMode = { viewModel.stopReceiveMode() },
                                        onApproveSas = { viewModel.respondToSasConfirmation(true) },
                                        onRejectSas = { viewModel.respondToSasConfirmation(false) },
                                        onCancelTransfer = { viewModel.cancelTransfer() },
                                        onResumeNow = { viewModel.retryResumeNow() },
                                        onDismissResult = { viewModel.dismissTransferResult() },
                                        onOpenSavedFile = { uri, mime -> openUri(uri, mime) },
                                        deviceIpInfo = deviceIpInfo,
                                        activeVaultUrl = activeVaultUrl,
                                        activeHttpShareUrl = activeHttpShareUrl,
                                        onRefreshDeviceIp = { viewModel.refreshDeviceIpInfo() },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                ReceiveSubTab.DEVICES -> {
                                    DevicesScreen(
                                        wifiState = wifiState,
                                        hasP2pPermission = hasP2pPermission,
                                        deviceAlias = settings.deviceAlias,
                                        onPermissionsUpdated = { viewModel.refreshPermissionState() },
                                        onRefreshDevices = { viewModel.refreshConnectedDevices() },
                                        onDisconnectGroup = { viewModel.disconnectWifiDirect() },
                                        onCancelPendingConnection = { viewModel.cancelPendingConnection() },
                                        onNavigateToSend = {
                                            transferSubTab = TransferSubTab.P2P
                                            navigateTo(ROUTE_SEND)
                                        },
                                        onNavigateToReceive = {
                                            receiveSubTab = ReceiveSubTab.MODE_TERIMA
                                        },
                                        onOpenQrScanner = { showGlobalQrScanner = true },
                                        deviceIpInfo = deviceIpInfo,
                                        activeVaultUrl = activeVaultUrl,
                                        activeHttpShareUrl = activeHttpShareUrl,
                                        onRefreshDeviceIp = { viewModel.refreshDeviceIpInfo() },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    composable(ROUTE_HISTORY) {
                        val totalBytes = allHistory.sumOf { it.fileSizeBytes }
                        HistoryScreen(
                            records = filteredHistory,
                            allRecordsCount = allHistory.size,
                            totalTransferredBytes = totalBytes,
                            currentFilter = historyFilter,
                            selectedFileTypeFilter = historyFileTypeFilter,
                            selectedStatusFilter = historyStatusFilter,
                            searchQuery = historySearchQuery,
                            onSelectFilter = { viewModel.setHistoryFilter(it) },
                            onSelectFileTypeFilter = { viewModel.setHistoryFileTypeFilter(it) },
                            onSelectStatusFilter = { viewModel.setHistoryStatusFilter(it) },
                            onSearchQueryChange = { viewModel.setHistorySearchQuery(it) },
                            onOpenRecord = { uri, mime -> openUri(uri, mime) },
                            onShareRecord = { uri, mime -> shareUri(uri, mime) },
                            onDeleteRecord = { viewModel.deleteHistoryRecord(it) },
                            allRecordsForStats = allHistory,
                            initialSubTab = pendingHistorySubTab,
                            onConsumeInitialSubTab = { pendingHistorySubTab = HistorySubTab.LOGS }
                        )
                    }

                    composable(ROUTE_SETTINGS) {
                        SettingsScreen(
                            settings = settings,
                            isDarkTheme = isDarkTheme,
                            hasNotificationPermission = hasNotificationPermission,
                            onNotificationPermissionUpdated = { viewModel.refreshPermissionState() },
                            onUpdateDeviceAlias = { viewModel.updateDeviceAlias(it) },
                            onToggleSasVerification = { viewModel.updateRequireSasVerification(it) },
                            onToggleAutoSave = { viewModel.updateAutoSaveToDownloads(it) },
                            onToggleAutoResume = { viewModel.updateAutoResumeEnabled(it) },
                            onToggleAutoCompress = { viewModel.updateAutoCompressEnabled(it) },
                            onSelectThemeMode = { viewModel.updateThemeMode(it) },
                            onUpdateBandwidthLimitKbps = { viewModel.updateBandwidthLimitKbps(it) },
                            onClearAllHistory = { viewModel.clearAllHistory() },
                            onOpenCloudHub = { navigateTo(ROUTE_CLOUD) },
                            onOpenDevices = { navigateTo(ROUTE_DEVICES) },
                            onOpenWeeklyStats = {
                                pendingHistorySubTab = HistorySubTab.STATS
                                navigateTo(ROUTE_HISTORY)
                            },
                            onOpenQrScanner = { showGlobalQrScanner = true },
                            onToggleManualTheme = { viewModel.toggleManualTheme(systemIsDark) },
                            onOpenSendP2p = {
                                transferSubTab = TransferSubTab.P2P
                                navigateTo(ROUTE_SEND)
                            },
                            onOpenVault = {
                                transferSubTab = TransferSubTab.VAULT
                                navigateTo(ROUTE_SEND)
                            },
                            onOpenReceiveMode = {
                                receiveSubTab = ReceiveSubTab.MODE_TERIMA
                                navigateTo(ROUTE_RECEIVE)
                            },
                            onShowDeviceIpDialog = {
                                viewModel.refreshDeviceIpInfo()
                                showDeviceIpDialog = true
                            },
                            deviceIpInfo = deviceIpInfo,
                            activeVaultUrl = activeVaultUrl,
                            activeHttpShareUrl = activeHttpShareUrl,
                            onRefreshDeviceIp = { viewModel.refreshDeviceIpInfo() }
                        )
                    }
                }
            }
        }

        if (showGlobalQrScanner) {
            QrScannerDialog(
                onQrScanned = { payload ->
                    showGlobalQrScanner = false
                    val rawText = payload.rawText.trim()
                    if (rawText.startsWith("http://", ignoreCase = true) || rawText.startsWith("https://", ignoreCase = true)) {
                        viewModel.connectToRemoteVault(rawText)
                        transferSubTab = TransferSubTab.VAULT
                        navigateTo(ROUTE_SEND)
                        Toast.makeText(context, "Menghubungkan ke $rawText...", Toast.LENGTH_SHORT).show()
                    } else {
                        viewModel.connectFromQr(payload)
                        Toast.makeText(
                            context,
                            "Menghubungkan ke ${payload.deviceName}...",
                            Toast.LENGTH_SHORT
                        ).show()
                        if (currentRoute != ROUTE_SEND && !(currentRoute == ROUTE_RECEIVE && receiveSubTab == ReceiveSubTab.DEVICES)) {
                            transferSubTab = TransferSubTab.P2P
                            navigateTo(ROUTE_SEND)
                        }
                    }
                },
                onDismiss = { showGlobalQrScanner = false }
            )
        }

        if (wifiState.showWifiPrompt) {
            AlertDialog(
                onDismissRequest = { viewModel.dismissWifiPrompt() },
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.WifiOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                title = {
                    Text(
                        text = "Wi-Fi Direct Memerlukan Wi-Fi",
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                text = {
                    Text(
                        text = "Wi-Fi atau Wi-Fi Direct saat ini nonaktif pada perangkat Anda. Silakan aktifkan Wi-Fi untuk mulai memindai perangkat sekitar atau mentransfer file.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.dismissWifiPrompt()
                            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                Intent(Settings.Panel.ACTION_WIFI)
                            } else {
                                Intent(Settings.ACTION_WIFI_SETTINGS)
                            }
                            runCatching { context.startActivity(intent) }
                                .onFailure {
                                    runCatching {
                                        context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
                                    }
                                }
                        }
                    ) {
                        Text("Buka Pengaturan Wi-Fi")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.dismissWifiPrompt() }) {
                        Text("Batal")
                    }
                }
            )
        }

        if (showDeviceIpDialog) {
            DeviceIpQrDialog(
                ipInfo = deviceIpInfo,
                deviceAlias = settings.deviceAlias,
                activeVaultUrl = activeVaultUrl,
                activeHttpShareUrl = activeHttpShareUrl,
                onCopyInfo = {
                    val shareText = DeviceIpResolver.buildShareableIpText(
                        deviceAlias = settings.deviceAlias,
                        ipInfo = deviceIpInfo,
                        activeVaultUrl = activeVaultUrl,
                        activeHttpShareUrl = activeHttpShareUrl
                    )
                    clipboard.setText(AnnotatedString(shareText))
                    Toast.makeText(context, "Info IP perangkat disalin", Toast.LENGTH_SHORT).show()
                },
                onShareDirect = {
                    val shareText = DeviceIpResolver.buildShareableIpText(
                        deviceAlias = settings.deviceAlias,
                        ipInfo = deviceIpInfo,
                        activeVaultUrl = activeVaultUrl,
                        activeHttpShareUrl = activeHttpShareUrl
                    )
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "Alamat IP Perangkat BOTsDrop")
                        putExtra(Intent.EXTRA_TEXT, shareText)
                    }
                    runCatching {
                        context.startActivity(Intent.createChooser(intent, "Bagikan Alamat IP Perangkat"))
                    }.onFailure {
                        Toast.makeText(context, "Tidak dapat membuka menu berbagi", Toast.LENGTH_SHORT).show()
                    }
                },
                onDismiss = { showDeviceIpDialog = false }
            )
        }
    }
}

private data class SubMenuOption(
    val label: String,
    val icon: ImageVector,
    val selected: Boolean,
    val testTag: String,
    val onClick: () -> Unit
)

@Composable
private fun GroupedSubMenuBar(
    options: List<SubMenuOption>
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.78f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)),
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                options.forEach { option ->
                    val pillColor = if (option.selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        androidx.compose.ui.graphics.Color.Transparent
                    }
                    val contentColor = if (option.selected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .background(
                                color = pillColor,
                                shape = RoundedCornerShape(22.dp)
                            )
                            .clickable(onClick = option.onClick)
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                            .testTag(option.testTag),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = option.icon,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = contentColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NavTabIcon(
    item: FloatingNavDestination,
    selected: Boolean,
    label: String,
    connectedCount: Int,
    activeCloudSyncCount: Int
) {
    val iconVector = if (selected) item.selectedIcon else item.unselectedIcon
    val badgeCount = when (item.route) {
        ROUTE_RECEIVE -> connectedCount
        ROUTE_SEND -> activeCloudSyncCount
        else -> 0
    }
    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                ) {
                    Text(badgeCount.toString())
                }
            }
        ) {
            Icon(imageVector = iconVector, contentDescription = label)
        }
    } else {
        Icon(imageVector = iconVector, contentDescription = label)
    }
}
