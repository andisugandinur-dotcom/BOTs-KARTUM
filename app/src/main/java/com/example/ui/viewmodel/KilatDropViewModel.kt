package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.KilatDropApplication
import com.example.core.camera.CameraMediaFile
import com.example.core.camera.CameraProtocolPreset
import com.example.core.camera.WifiCameraManager
import com.example.core.camera.WifiCameraUiState
import com.example.core.network.BotsDropDeviceTelemetry
import com.example.core.network.DeviceIpInfo
import com.example.core.network.DeviceIpResolver
import com.example.core.network.DeviceTelemetryManager
import com.example.core.network.LiveFleetSnapshot
import com.example.core.p2p.PeerDeviceUi
import com.example.core.p2p.QrPairingPayload
import com.example.core.p2p.WifiDirectManager
import com.example.core.p2p.WifiDirectState
import com.example.core.transfer.BatchQueueManager
import com.example.core.transfer.FormatUtils
import com.example.core.transfer.HttpShareServerState
import com.example.core.transfer.HttpUploadMethod
import com.example.core.transfer.OnlineTransferEngine
import com.example.core.transfer.OnlineTransferPhase
import com.example.core.transfer.QueuedFile
import com.example.core.transfer.ResumeProtocolHelper
import com.example.core.transfer.TransferEngine
import com.example.core.transfer.TransferMode
import com.example.core.transfer.TransferPhase
import com.example.core.transfer.ZipCompressionHelper
import com.example.core.vault.RemoteVaultFile
import com.example.core.vault.RemoteVaultState
import com.example.core.vault.SharedVaultManager
import com.example.core.vault.SharedVaultState
import com.example.core.vault.VaultFileItem
import com.example.core.vault.VaultStorageType
import com.example.data.local.TransferDirection
import com.example.data.local.TransferRecordEntity
import com.example.data.local.TransferStatus
import com.example.data.preferences.SettingsRepository
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.ThemeResolver
import com.example.data.preferences.UserSettings
import com.example.data.local.CloudFileEntity
import com.example.data.local.CloudSessionEntity
import com.example.data.repository.CloudTransferRepository
import com.example.data.repository.HistoryFileTypeFilter
import com.example.data.repository.TransferHistoryRepository
import com.example.service.TransferForegroundService
import com.example.service.TransferNotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

enum class HistoryFilter {
    ALL,
    SENT,
    RECEIVED
}

private data class HistoryQueryParams(
    val filter: HistoryFilter,
    val query: String,
    val typeFilter: HistoryFileTypeFilter,
    val statusFilter: TransferStatus?
)

class KilatDropViewModel(
    application: Application,
    private val wifiDirectManager: WifiDirectManager,
    private val transferEngine: TransferEngine,
    private val onlineTransferEngine: OnlineTransferEngine,
    private val historyRepository: TransferHistoryRepository,
    private val settingsRepository: SettingsRepository,
    private val cloudRepository: CloudTransferRepository,
    private val sharedVaultManager: SharedVaultManager = (application as KilatDropApplication).sharedVaultManager,
    private val wifiCameraManager: WifiCameraManager = (application as KilatDropApplication).wifiCameraManager,
    private val deviceTelemetryManager: DeviceTelemetryManager = (application as KilatDropApplication).deviceTelemetryManager
) : AndroidViewModel(application) {

    val wifiState: StateFlow<WifiDirectState> = wifiDirectManager.state
    val transferPhase: StateFlow<TransferPhase> = transferEngine.phase
    val onlineTransferPhase: StateFlow<OnlineTransferPhase> = onlineTransferEngine.phase
    val httpShareState: StateFlow<HttpShareServerState> = onlineTransferEngine.httpShareState
    val sharedVaultState: StateFlow<SharedVaultState> = sharedVaultManager.vaultState
    val remoteVaultState: StateFlow<RemoteVaultState> = sharedVaultManager.remoteVaultState
    val wifiCameraState: StateFlow<WifiCameraUiState> = wifiCameraManager.uiState
    val deviceTelemetry: StateFlow<BotsDropDeviceTelemetry?> = deviceTelemetryManager.localTelemetry
    val fleetSnapshot: StateFlow<LiveFleetSnapshot> = deviceTelemetryManager.fleetSnapshot

    private val _deviceIpInfo = MutableStateFlow(DeviceIpInfo())
    val deviceIpInfo: StateFlow<DeviceIpInfo> = _deviceIpInfo.asStateFlow()

    private val _telemetrySyncBusy = MutableStateFlow(false)
    val telemetrySyncBusy: StateFlow<Boolean> = _telemetrySyncBusy.asStateFlow()

    val settings: StateFlow<UserSettings> = settingsRepository.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UserSettings()
        )

    private val _queuedFiles = MutableStateFlow<List<QueuedFile>>(emptyList())
    val queuedFiles: StateFlow<List<QueuedFile>> = _queuedFiles.asStateFlow()

    private val _selectedQueueKeys = MutableStateFlow<Set<String>>(emptySet())
    val selectedQueueKeys: StateFlow<Set<String>> = _selectedQueueKeys.asStateFlow()

    private val _historyFilter = MutableStateFlow(HistoryFilter.ALL)
    val historyFilter: StateFlow<HistoryFilter> = _historyFilter.asStateFlow()

    private val _historySearchQuery = MutableStateFlow("")
    val historySearchQuery: StateFlow<String> = _historySearchQuery.asStateFlow()

    private val _historyFileTypeFilter = MutableStateFlow(HistoryFileTypeFilter.ALL)
    val historyFileTypeFilter: StateFlow<HistoryFileTypeFilter> = _historyFileTypeFilter.asStateFlow()

    private val _historyStatusFilter = MutableStateFlow<TransferStatus?>(null)
    val historyStatusFilter: StateFlow<TransferStatus?> = _historyStatusFilter.asStateFlow()

    val allHistory: StateFlow<List<TransferRecordEntity>> = historyRepository.allRecords
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val filteredHistory: StateFlow<List<TransferRecordEntity>> = combine(
        _historyFilter,
        _historySearchQuery,
        _historyFileTypeFilter,
        _historyStatusFilter
    ) { filter, query, typeFilter, statusFilter ->
        HistoryQueryParams(filter, query, typeFilter, statusFilter)
    }.flatMapLatest { params ->
        val direction = when (params.filter) {
            HistoryFilter.ALL -> null
            HistoryFilter.SENT -> TransferDirection.SENT.name
            HistoryFilter.RECEIVED -> TransferDirection.RECEIVED.name
        }
        historyRepository.queryHistory(
            direction = direction,
            rawQuery = params.query,
            fileTypeFilter = params.typeFilter,
            statusFilter = params.statusFilter
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val cloudFiles: StateFlow<List<CloudFileEntity>> = cloudRepository.allCloudFiles
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val cloudSessions: StateFlow<List<CloudSessionEntity>> = cloudRepository.allCloudSessions
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    private val _hasP2pPermission = MutableStateFlow(wifiDirectManager.hasRequiredP2pPermission())
    val hasP2pPermission: StateFlow<Boolean> = _hasP2pPermission.asStateFlow()

    private val _hasNotificationPermission = MutableStateFlow(
        TransferNotificationHelper.hasNotificationPermission(application)
    )
    val hasNotificationPermission: StateFlow<Boolean> = _hasNotificationPermission.asStateFlow()

    private val _pendingSendAfterConnect = MutableStateFlow(false)
    val pendingSendAfterConnect: StateFlow<Boolean> = _pendingSendAfterConnect.asStateFlow()

    private val _receiveModeActive = MutableStateFlow(false)
    val receiveModeActive: StateFlow<Boolean> = _receiveModeActive.asStateFlow()

    private var lastTargetPeerAddress: String? = null
    private var lastTargetQrPayload: QrPairingPayload? = null
    private var autoResumeJob: Job? = null
    private var telemetryLoopJob: Job? = null
    @Volatile
    private var userPausedMonitorServer: Boolean = false
    private var lastPausedSessionObserved: String? = null
    private var lastPausedAttemptObserved: Int = -1
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    init {
        refreshDeviceIpInfo()
        registerNetworkCallback()
        telemetryLoopJob = viewModelScope.launch(Dispatchers.IO) {
            val initialSettings = settingsRepository.settingsFlow.first()
            sharedVaultManager.isTelemetryShareEnabled = initialSettings.telemetryShareEnabled
            sharedVaultManager.isTelemetryLocationEnabled = initialSettings.telemetryLocationEnabled
            deviceTelemetryManager.isSharingEnabled = initialSettings.telemetryShareEnabled

            if (initialSettings.telemetryShareEnabled) {
                deviceTelemetryManager.startAutoDiscovery()
                if (!sharedVaultManager.vaultState.value.isHosting && !userPausedMonitorServer) {
                    sharedVaultManager.startTelemetryMonitorServer(initialSettings.deviceAlias)
                }
                val initialTelemetry = refreshTelemetrySuspend(initialSettings, forcePublicLookup = true)
                if (initialSettings.telemetryRelayUrl.isNotBlank()) {
                    deviceTelemetryManager.syncWithRelayServer(initialSettings.telemetryRelayUrl, initialTelemetry)
                }
            } else {
                refreshTelemetrySuspend(initialSettings, forcePublicLookup = false)
            }

            while (isActive) {
                delay(15_000L)
                val currentSettings = settings.value
                if (currentSettings.telemetryShareEnabled) {
                    deviceTelemetryManager.startAutoDiscovery()
                    if (!sharedVaultManager.vaultState.value.isHosting && !userPausedMonitorServer) {
                        sharedVaultManager.startTelemetryMonitorServer(currentSettings.deviceAlias)
                    }
                    val latestTelemetry = refreshTelemetrySuspend(currentSettings, forcePublicLookup = false)
                    if (currentSettings.telemetryRelayUrl.isNotBlank()) {
                        deviceTelemetryManager.syncWithRelayServer(currentSettings.telemetryRelayUrl, latestTelemetry)
                    }
                }
            }
        }
        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { userSettings ->
                transferEngine.setBandwidthLimitKbps(userSettings.bandwidthLimitKbps)
                transferEngine.setAutoResumeEnabled(userSettings.autoResumeEnabled)
                sharedVaultManager.isTelemetryShareEnabled = userSettings.telemetryShareEnabled
                sharedVaultManager.isTelemetryLocationEnabled = userSettings.telemetryLocationEnabled
                deviceTelemetryManager.isSharingEnabled = userSettings.telemetryShareEnabled
                if (userSettings.telemetryShareEnabled) {
                    deviceTelemetryManager.startAutoDiscovery()
                }
                refreshDeviceTelemetry(forcePublicLookup = false)
            }
        }
        viewModelScope.launch {
            var wasConnected = false
            wifiState.collect { state ->
                refreshDeviceIpInfo(state)
                refreshDeviceTelemetry(forcePublicLookup = false)
                val validConnectedMac = state.connectedDevices
                    .map { it.deviceAddress }
                    .firstOrNull { addr ->
                        addr.isNotBlank() && addr != QrPairingPayload.PLACEHOLDER_MAC
                    }
                if (validConnectedMac != null) {
                    lastTargetPeerAddress = validConnectedMac
                }

                if (state.isConnected && !wasConnected) {
                    if (_pendingSendAfterConnect.value) {
                        _pendingSendAfterConnect.value = false
                        launchSendSession(state)
                    } else if (_receiveModeActive.value && !state.isGroupOwner && state.groupOwnerAddress != null) {
                        launchReceiveSession(state)
                    }
                }
                wasConnected = state.isConnected
            }
        }
        viewModelScope.launch {
            transferPhase.collect { phase ->
                when (phase) {
                    is TransferPhase.PausedWaitingReconnect -> {
                        if (lastPausedSessionObserved != phase.sessionId ||
                            lastPausedAttemptObserved != phase.attempt
                        ) {
                            lastPausedSessionObserved = phase.sessionId
                            lastPausedAttemptObserved = phase.attempt
                            scheduleAutoResume(phase, immediate = false)
                        }
                    }
                    is TransferPhase.Idle,
                    is TransferPhase.Completed,
                    is TransferPhase.Failed -> {
                        lastPausedSessionObserved = null
                        lastPausedAttemptObserved = -1
                        autoResumeJob?.cancel()
                        autoResumeJob = null
                    }
                    else -> Unit
                }
            }
        }
    }

    fun refreshDeviceIpInfo(currentWifiState: WifiDirectState = wifiState.value) {
        viewModelScope.launch(Dispatchers.IO) {
            val resolved = DeviceIpResolver.resolve(
                context = getApplication(),
                wifiDirectGroupIp = currentWifiState.groupOwnerAddress,
                wifiDirectActive = currentWifiState.isConnected || currentWifiState.isGroupActive
            )
            _deviceIpInfo.value = resolved
        }
    }

    private suspend fun refreshTelemetrySuspend(
        currentSettings: UserSettings = settings.value,
        forcePublicLookup: Boolean = false
    ): BotsDropDeviceTelemetry {
        val deviceId = settingsRepository.getOrCreateTelemetryDeviceId()
        val currentWifi = wifiState.value
        val vaultState = sharedVaultManager.vaultState.value
        return deviceTelemetryManager.refreshLocalTelemetry(
            deviceId = deviceId,
            userName = currentSettings.telemetryUserName,
            deviceAlias = currentSettings.deviceAlias,
            wifiDirectGroupIp = currentWifi.groupOwnerAddress,
            wifiDirectActive = currentWifi.isConnected || currentWifi.isGroupActive,
            connectedPeersCount = currentWifi.connectedDevices.size,
            isVaultHosting = vaultState.isHosting,
            vaultUrl = vaultState.hostUrl,
            vaultFileCount = vaultState.allHostFiles.size,
            locationSharingEnabled = currentSettings.telemetryLocationEnabled,
            forcePublicIpLookup = forcePublicLookup
        )
    }

    fun refreshDeviceTelemetry(forcePublicLookup: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            refreshTelemetrySuspend(forcePublicLookup = forcePublicLookup)
        }
    }

    fun updateTelemetryUserName(userName: String) {
        viewModelScope.launch {
            settingsRepository.updateTelemetryUserName(userName)
            refreshDeviceTelemetry(forcePublicLookup = false)
        }
    }

    fun updateTelemetryShareEnabled(enabled: Boolean) {
        sharedVaultManager.isTelemetryShareEnabled = enabled
        deviceTelemetryManager.isSharingEnabled = enabled
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepository.updateTelemetryShareEnabled(enabled)
            if (enabled) {
                userPausedMonitorServer = false
                deviceTelemetryManager.startAutoDiscovery()
                if (!sharedVaultManager.vaultState.value.isHosting) {
                    sharedVaultManager.startTelemetryMonitorServer(settings.value.deviceAlias)
                }
                refreshTelemetrySuspend(forcePublicLookup = true)
            } else {
                deviceTelemetryManager.stopAutoDiscovery()
                if (sharedVaultManager.vaultState.value.isHosting && sharedVaultManager.vaultState.value.allHostFiles.isEmpty()) {
                    sharedVaultManager.stopHosting()
                }
                refreshTelemetrySuspend(forcePublicLookup = false)
            }
        }
    }

    fun updateTelemetryLocationEnabled(enabled: Boolean) {
        sharedVaultManager.isTelemetryLocationEnabled = enabled
        viewModelScope.launch {
            settingsRepository.updateTelemetryLocationEnabled(enabled)
            refreshDeviceTelemetry(forcePublicLookup = false)
        }
    }

    fun updateTelemetryRelayUrl(url: String) {
        viewModelScope.launch {
            settingsRepository.updateTelemetryRelayUrl(url)
        }
    }

    fun startTelemetryMonitorServer() {
        userPausedMonitorServer = false
        deviceTelemetryManager.startAutoDiscovery()
        val alias = settings.value.deviceAlias
        sharedVaultManager.startTelemetryMonitorServer(alias)
        refreshDeviceTelemetry(forcePublicLookup = true)
    }

    fun stopTelemetryMonitorServer() {
        userPausedMonitorServer = true
        sharedVaultManager.stopHosting()
        refreshDeviceTelemetry(forcePublicLookup = false)
    }

    fun syncTelemetryWithRelay(
        customRelayUrl: String? = null,
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            _telemetrySyncBusy.value = true
            try {
                val targetUrl = (customRelayUrl ?: settings.value.telemetryRelayUrl).trim()
                if (targetUrl.isEmpty()) {
                    withContext(Dispatchers.Main) { onComplete?.invoke(false) }
                    return@launch
                }
                val deviceId = settingsRepository.getOrCreateTelemetryDeviceId()
                val currentSettings = settings.value
                val currentWifi = wifiState.value
                val vaultState = sharedVaultManager.vaultState.value
                val local = deviceTelemetryManager.refreshLocalTelemetry(
                    deviceId = deviceId,
                    userName = currentSettings.telemetryUserName,
                    deviceAlias = currentSettings.deviceAlias,
                    wifiDirectGroupIp = currentWifi.groupOwnerAddress,
                    wifiDirectActive = currentWifi.isConnected || currentWifi.isGroupActive,
                    connectedPeersCount = currentWifi.connectedDevices.size,
                    isVaultHosting = vaultState.isHosting,
                    vaultUrl = vaultState.hostUrl,
                    vaultFileCount = vaultState.allHostFiles.size,
                    locationSharingEnabled = currentSettings.telemetryLocationEnabled,
                    forcePublicIpLookup = true
                )
                val synced = deviceTelemetryManager.syncWithRelayServer(targetUrl, local) != null
                withContext(Dispatchers.Main) { onComplete?.invoke(synced) }
            } finally {
                _telemetrySyncBusy.value = false
            }
        }
    }

    private fun registerNetworkCallback() {
        runCatching {
            val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    refreshDeviceIpInfo()
                    refreshDeviceTelemetry(forcePublicLookup = true)
                }

                override fun onLost(network: Network) {
                    refreshDeviceIpInfo()
                    refreshDeviceTelemetry(forcePublicLookup = false)
                }

                override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                    refreshDeviceIpInfo()
                    refreshDeviceTelemetry(forcePublicLookup = false)
                }
            }
            cm.registerDefaultNetworkCallback(callback)
            networkCallback = callback
        }
    }

    fun refreshPermissionState() {
        _hasP2pPermission.value = wifiDirectManager.hasRequiredP2pPermission()
        _hasNotificationPermission.value =
            TransferNotificationHelper.hasNotificationPermission(getApplication())
        refreshDeviceTelemetry(forcePublicLookup = false)
    }

    fun registerP2pReceiver() {
        wifiDirectManager.registerReceiver()
        refreshPermissionState()
        refreshDeviceIpInfo()
    }

    fun unregisterP2pReceiver() {
        wifiDirectManager.unregisterReceiver()
    }

    fun discoverPeers() {
        if (!wifiDirectManager.checkWifiEnabledBeforeTransfer()) return
        refreshPermissionState()
        wifiDirectManager.discoverPeers()
    }

    fun stopPeerDiscovery() {
        wifiDirectManager.stopPeerDiscovery()
    }

    fun addFilesFromUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val resolver = getApplication<Application>().contentResolver
        viewModelScope.launch(Dispatchers.IO) {
            val resolved = uris.mapNotNull { uri ->
                runCatching {
                    resolver.takePersistableUriPermission(
                        uri,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                var name = "file_${System.currentTimeMillis()}"
                var size = 0L
                runCatching {
                    resolver.query(uri, null, null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                            if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                            if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                        }
                    }
                }
                if (size <= 0L) {
                    runCatching {
                        resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                            if (afd.length > 0L) size = afd.length
                        }
                    }
                }
                val mime = resolver.getType(uri) ?: "application/octet-stream"
                QueuedFile(
                    uri = uri,
                    name = name,
                    sizeBytes = size,
                    mimeType = mime
                )
            }
            _queuedFiles.update { existing ->
                BatchQueueManager.mergeUniqueFiles(existing, resolved)
            }
            _selectedQueueKeys.update { existing ->
                existing + BatchQueueManager.selectAll(resolved)
            }
        }
    }

    fun removeQueuedFile(uri: Uri) {
        val key = uri.toString()
        _queuedFiles.update { list -> list.filterNot { it.uri == uri } }
        _selectedQueueKeys.update { it - key }
    }

    fun toggleQueueFileSelection(uri: Uri) {
        _selectedQueueKeys.update { current ->
            BatchQueueManager.toggleSelection(current, uri.toString())
        }
    }

    fun selectAllQueuedFiles() {
        _selectedQueueKeys.value = BatchQueueManager.selectAll(_queuedFiles.value)
    }

    fun deselectAllQueuedFiles() {
        _selectedQueueKeys.value = emptySet()
    }

    fun removeSelectedQueuedFiles() {
        val selected = _selectedQueueKeys.value
        if (selected.isEmpty()) return
        _queuedFiles.update { list -> list.filterNot { BatchQueueManager.keyOf(it) in selected } }
        _selectedQueueKeys.value = emptySet()
    }

    fun clearQueuedFiles() {
        _queuedFiles.value = emptyList()
        _selectedQueueKeys.value = emptySet()
    }

    private fun selectedFilesToSend(): List<QueuedFile> {
        return BatchQueueManager.filterSelectedFiles(_queuedFiles.value, _selectedQueueKeys.value)
    }

    fun connectToPeerOnly(peer: PeerDeviceUi) {
        if (!wifiDirectManager.checkWifiEnabledBeforeTransfer()) return
        _pendingSendAfterConnect.value = false
        lastTargetPeerAddress = peer.deviceAddress
        lastTargetQrPayload = null
        wifiDirectManager.connectToPeer(peer.deviceAddress, preferClientRole = true)
    }

    fun cancelPendingConnection() {
        _pendingSendAfterConnect.value = false
        wifiDirectManager.cancelConnect()
    }

    fun connectAndSendToPeer(peer: PeerDeviceUi) {
        if (!wifiDirectManager.checkWifiEnabledBeforeTransfer()) return
        lastTargetPeerAddress = peer.deviceAddress
        lastTargetQrPayload = null
        if (selectedFilesToSend().isEmpty()) {
            connectToPeerOnly(peer)
            return
        }
        val currentWifi = wifiState.value
        if (currentWifi.isConnected) {
            launchSendSession(currentWifi)
        } else {
            _pendingSendAfterConnect.value = true
            wifiDirectManager.connectToPeer(peer.deviceAddress, preferClientRole = true)
        }
    }

    fun connectFromQr(payload: QrPairingPayload) {
        if (!wifiDirectManager.checkWifiEnabledBeforeTransfer()) return
        refreshPermissionState()
        lastTargetQrPayload = payload
        if (payload.hasValidDeviceAddress()) {
            lastTargetPeerAddress = payload.deviceAddress
        }
        val hasSelected = selectedFilesToSend().isNotEmpty()
        val currentWifi = wifiState.value
        if (currentWifi.isConnected) {
            if (hasSelected) {
                launchSendSession(currentWifi)
            }
            return
        }
        _pendingSendAfterConnect.value = hasSelected
        wifiDirectManager.connectFromQrPayload(payload)
    }

    fun sendToConnectedGroup() {
        if (!wifiDirectManager.checkWifiEnabledBeforeTransfer()) return
        val currentWifi = wifiState.value
        if (currentWifi.isConnected && selectedFilesToSend().isNotEmpty()) {
            launchSendSession(currentWifi)
        }
    }

    private fun launchSendSession(
        wifi: WifiDirectState,
        resumeSessionId: String? = null,
        resumeAttempt: Int = 0
    ) {
        if (!wifiDirectManager.checkWifiEnabledBeforeTransfer()) return
        val files = selectedFilesToSend()
        if (files.isEmpty()) return
        val localAlias = settings.value.deviceAlias
        viewModelScope.launch(Dispatchers.IO) {
            val resolved = resolveFilesToTransfer(files)
            transferEngine.startSending(
                files = resolved,
                localDeviceName = localAlias,
                isGroupOwner = wifi.isGroupOwner,
                groupOwnerAddress = wifi.groupOwnerAddress,
                resumeSessionId = resumeSessionId,
                resumeAttempt = resumeAttempt,
                onServiceStateChange = { running, status, progressPercent ->
                    updateForegroundService(
                        running = running,
                        title = "Mengirim File via Wi-Fi Direct",
                        body = status,
                        progressPercent = progressPercent
                    )
                }
            )
        }
    }

    fun startReceiveMode() {
        if (!wifiDirectManager.checkWifiEnabledBeforeTransfer()) return
        refreshPermissionState()
        _receiveModeActive.value = true
        wifiDirectManager.createGroupForReceiving()
        launchReceiveSession(wifiState.value)
    }

    private fun launchReceiveSession(
        wifi: WifiDirectState,
        resumeSessionId: String? = null,
        resumeAttempt: Int = 0
    ) {
        val currentSettings = settings.value
        transferEngine.startReceiving(
            localDeviceName = currentSettings.deviceAlias,
            isGroupOwner = wifi.isGroupOwner || wifi.groupOwnerAddress == null,
            groupOwnerAddress = wifi.groupOwnerAddress,
            requireSasConfirmation = currentSettings.requireSasVerification,
            saveToDownloads = currentSettings.autoSaveToDownloads,
            resumeSessionId = resumeSessionId,
            resumeAttempt = resumeAttempt,
            onServiceStateChange = { running, status, progressPercent ->
                updateForegroundService(
                    running = running,
                    title = "Menerima File via Wi-Fi Direct",
                    body = status,
                    progressPercent = progressPercent
                )
            }
        )
    }

    fun retryResumeNow() {
        val paused = transferPhase.value as? TransferPhase.PausedWaitingReconnect ?: return
        scheduleAutoResume(paused, immediate = true)
    }

    private fun scheduleAutoResume(
        paused: TransferPhase.PausedWaitingReconnect,
        immediate: Boolean
    ) {
        autoResumeJob?.cancel()
        autoResumeJob = viewModelScope.launch {
            if (!settings.value.autoResumeEnabled && !immediate) {
                transferEngine.failAutoResume(
                    reason = "Transfer terputus karena auto-resume dinonaktifkan.",
                    mode = paused.mode
                )
                updateForegroundService(false, "", "")
                return@launch
            }

            if (!immediate) {
                delay(if (paused.mode == TransferMode.SENDING) 1800L else 1000L)
            }

            val currentPhase = transferPhase.value as? TransferPhase.PausedWaitingReconnect ?: return@launch
            if (currentPhase.sessionId != paused.sessionId) return@launch

            if (paused.mode == TransferMode.SENDING) {
                if (selectedFilesToSend().isEmpty()) {
                    transferEngine.failAutoResume(
                        reason = "Antrean file kosong, pengiriman tidak dapat dilanjutkan.",
                        mode = TransferMode.SENDING
                    )
                    updateForegroundService(false, "", "")
                    return@launch
                }

                var attempt = currentPhase.attempt
                while (attempt <= paused.maxAttempts) {
                    val liveWifi = wifiState.value
                    if (liveWifi.isConnected && (liveWifi.isGroupOwner || liveWifi.groupOwnerAddress != null)) {
                        launchSendSession(
                            wifi = liveWifi,
                            resumeSessionId = paused.sessionId,
                            resumeAttempt = attempt
                        )
                        return@launch
                    }

                    lastPausedAttemptObserved = attempt
                    val percent = FormatUtils.progressPercent(paused.totalBytesTransferred, paused.totalBatchBytes)
                    transferEngine.updatePausedAttempt(
                        attempt = attempt,
                        reason = "Menghubungkan kembali Wi-Fi Direct ($attempt/${paused.maxAttempts})..."
                    )
                    updateForegroundService(
                        running = true,
                        title = "Mengirim File via Wi-Fi Direct",
                        body = "Menyambung ulang Wi-Fi Direct ($attempt/${paused.maxAttempts})...",
                        progressPercent = percent
                    )

                    wifiDirectManager.discoverPeers()
                    val qr = lastTargetQrPayload
                    val addr = lastTargetPeerAddress
                    if (qr != null) {
                        wifiDirectManager.connectFromQrPayload(qr)
                    } else if (!addr.isNullOrBlank()) {
                        wifiDirectManager.connectToPeer(addr, preferClientRole = true)
                    }

                    val reconnected = withTimeoutOrNull(10_000L) {
                        wifiState.first { state ->
                            state.isConnected && (state.isGroupOwner || state.groupOwnerAddress != null)
                        }
                    }
                    if (reconnected != null) {
                        delay(600L)
                        launchSendSession(
                            wifi = wifiState.value,
                            resumeSessionId = paused.sessionId,
                            resumeAttempt = attempt
                        )
                        return@launch
                    }

                    attempt++
                    if (attempt <= paused.maxAttempts) {
                        delay(2000L)
                    }
                }

                transferEngine.failAutoResume(
                    reason = "Koneksi Wi-Fi Direct tidak tersambung kembali setelah ${paused.maxAttempts} percobaan.",
                    mode = TransferMode.SENDING
                )
                updateForegroundService(false, "", "")
            } else {
                if (!_receiveModeActive.value) {
                    transferEngine.failAutoResume(
                        reason = "Mode terima dimatikan sebelum koneksi tersambung kembali.",
                        mode = TransferMode.RECEIVING
                    )
                    updateForegroundService(false, "", "")
                    return@launch
                }

                if (!wifiState.value.isGroupActive && !wifiState.value.isConnected) {
                    wifiDirectManager.createGroupForReceiving()
                    withTimeoutOrNull(8_000L) {
                        wifiState.first { it.isGroupActive || it.isConnected }
                    }
                }

                launchReceiveSession(
                    wifi = wifiState.value,
                    resumeSessionId = paused.sessionId,
                    resumeAttempt = currentPhase.attempt
                )
            }
        }
    }

    fun stopReceiveMode() {
        autoResumeJob?.cancel()
        autoResumeJob = null
        _receiveModeActive.value = false
        transferEngine.cancelActiveTransfer()
        wifiDirectManager.disconnectGroup()
        updateForegroundService(false, "", "")
    }

    fun respondToSasConfirmation(accepted: Boolean) {
        transferEngine.respondToSasConfirmation(accepted)
    }

    fun cancelTransfer() {
        autoResumeJob?.cancel()
        autoResumeJob = null
        _pendingSendAfterConnect.value = false
        _receiveModeActive.value = false
        transferEngine.cancelActiveTransfer()
        updateForegroundService(false, "", "")
    }

    fun dismissTransferResult() {
        transferEngine.resetPhaseToIdle()
    }

    fun disconnectWifiDirect() {
        autoResumeJob?.cancel()
        autoResumeJob = null
        _pendingSendAfterConnect.value = false
        _receiveModeActive.value = false
        transferEngine.cancelActiveTransfer()
        updateForegroundService(false, "", "")
        wifiDirectManager.disconnectGroup()
    }

    fun refreshConnectedDevices() {
        refreshPermissionState()
        wifiDirectManager.refreshConnectionStatus()
    }

    fun clearWifiError() {
        wifiDirectManager.clearError()
    }

    fun dismissWifiPrompt() {
        wifiDirectManager.dismissWifiPrompt()
    }

    fun setHistoryFilter(filter: HistoryFilter) {
        _historyFilter.value = filter
    }

    fun setHistorySearchQuery(query: String) {
        _historySearchQuery.value = query
    }

    fun setHistoryFileTypeFilter(filter: HistoryFileTypeFilter) {
        _historyFileTypeFilter.value = filter
    }

    fun setHistoryStatusFilter(status: TransferStatus?) {
        _historyStatusFilter.value = status
    }

    fun deleteHistoryRecord(id: Long) {
        viewModelScope.launch {
            historyRepository.deleteById(id)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            historyRepository.clearAll()
        }
    }

    fun updateDeviceAlias(alias: String) {
        viewModelScope.launch {
            settingsRepository.updateDeviceAlias(alias)
        }
    }

    fun updateRequireSasVerification(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateRequireSasVerification(enabled)
        }
    }

    fun updateAutoSaveToDownloads(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateAutoSaveToDownloads(enabled)
        }
    }

    fun updateThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            settingsRepository.updateThemeMode(mode)
        }
    }

    fun toggleManualTheme(systemIsDark: Boolean) {
        val nextMode = ThemeResolver.toggleManualMode(
            currentMode = settings.value.themeMode,
            systemIsDark = systemIsDark
        )
        viewModelScope.launch {
            settingsRepository.updateThemeMode(nextMode)
        }
    }

    fun updateBandwidthLimitKbps(kbps: Int) {
        transferEngine.setBandwidthLimitKbps(kbps)
        viewModelScope.launch {
            settingsRepository.updateBandwidthLimitKbps(kbps)
        }
    }

    fun updateAutoResumeEnabled(enabled: Boolean) {
        transferEngine.setAutoResumeEnabled(enabled)
        viewModelScope.launch {
            settingsRepository.updateAutoResumeEnabled(enabled)
        }
    }

    fun updateAutoCompressEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateAutoCompressEnabled(enabled)
        }
    }

    fun compressSelectedQueueToZip() {
        viewModelScope.launch(Dispatchers.IO) {
            val files = selectedFilesToSend().ifEmpty { _queuedFiles.value }
            if (files.isEmpty()) return@launch
            val zipFile = ZipCompressionHelper.compressFilesToZip(getApplication(), files)
            if (zipFile != null) {
                _queuedFiles.update { existing ->
                    val filtered = existing.filterNot { f -> BatchQueueManager.keyOf(f) in _selectedQueueKeys.value }
                    filtered + zipFile
                }
                _selectedQueueKeys.value = setOf(BatchQueueManager.keyOf(zipFile))
            }
        }
    }

    private suspend fun resolveFilesToTransfer(files: List<QueuedFile>): List<QueuedFile> {
        if (files.isEmpty()) return files
        val shouldCompress = settings.value.autoCompressEnabled && (files.size > 1 || !files.first().name.endsWith(".zip", ignoreCase = true))
        if (!shouldCompress) return files
        val zipped = ZipCompressionHelper.compressFilesToZip(getApplication(), files)
        return if (zipped != null) listOf(zipped) else files
    }

    fun updateOnlineServerUrl(url: String) {
        viewModelScope.launch {
            settingsRepository.updateOnlineServerUrl(url)
        }
    }

    fun sendFilesOnline(
        files: List<QueuedFile>,
        serverUrl: String,
        method: HttpUploadMethod = HttpUploadMethod.POST_MULTIPART,
        bearerToken: String = ""
    ) {
        val trimmedUrl = serverUrl.trim()
        if (OnlineTransferEngine.isValidHttpUrl(trimmedUrl)) {
            viewModelScope.launch {
                settingsRepository.updateOnlineServerUrl(trimmedUrl)
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            val resolved = resolveFilesToTransfer(files)
            onlineTransferEngine.startUploadFiles(
                files = resolved,
                endpointUrl = trimmedUrl,
                method = method,
                bearerToken = bearerToken,
                onServiceStateChange = { running, status, progressPercent ->
                    updateForegroundService(
                        running = running,
                        title = "Mengirim File via Internet",
                        body = status,
                        progressPercent = progressPercent
                    )
                }
            )
        }
    }

    fun sendQueuedFilesOnline(
        serverUrl: String,
        method: HttpUploadMethod = HttpUploadMethod.POST_MULTIPART,
        bearerToken: String = ""
    ) {
        val files = selectedFilesToSend().ifEmpty { _queuedFiles.value }
        sendFilesOnline(
            files = files,
            serverUrl = serverUrl,
            method = method,
            bearerToken = bearerToken
        )
    }

    fun downloadOnlineFile(
        url: String,
        customFileName: String? = null,
        bearerToken: String = ""
    ) {
        onlineTransferEngine.startDownloadFromUrl(
            fileUrl = url,
            customFileName = customFileName,
            bearerToken = bearerToken,
            saveToDownloads = settings.value.autoSaveToDownloads,
            onServiceStateChange = { running, status, progressPercent ->
                updateForegroundService(
                    running = running,
                    title = "Mengunduh File via Internet",
                    body = status,
                    progressPercent = progressPercent
                )
            }
        )
    }

    fun startHttpShareLink(files: List<QueuedFile> = selectedFilesToSend().ifEmpty { _queuedFiles.value }) {
        viewModelScope.launch(Dispatchers.IO) {
            val state = onlineTransferEngine.startHttpShareServer(files)
            if (state.isRunning && state.shareUrl.isNotBlank()) {
                cloudRepository.createSession(
                    sessionName = "Tautan Web Langsung (${files.size} file)",
                    peerName = state.shareUrl,
                    fileCount = files.size,
                    totalBytes = state.totalBytes
                )
            }
        }
    }

    fun stopHttpShareLink() {
        onlineTransferEngine.stopHttpShareServer()
    }

    fun cancelOnlineTransfer() {
        onlineTransferEngine.cancelActiveTransfer()
    }

    fun dismissOnlineResult() {
        onlineTransferEngine.dismissResult()
    }

    fun uploadFileToCloud(uri: Uri, name: String, sizeBytes: Long, mimeType: String) {
        addFilesFromUris(listOf(uri))
        val configuredUrl = settings.value.onlineServerUrl.trim()
        if (OnlineTransferEngine.isValidHttpUrl(configuredUrl)) {
            val file = QueuedFile(uri = uri, name = name, sizeBytes = sizeBytes, mimeType = mimeType)
            sendFilesOnline(files = listOf(file), serverUrl = configuredUrl)
        }
    }

    fun startCloudDownload(fileId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val entity = cloudRepository.getFileById(fileId)
            val link = entity?.shareLink?.trim().orEmpty()
            onlineTransferEngine.startDownloadFromUrl(
                fileUrl = link,
                customFileName = entity?.fileName,
                saveToDownloads = settings.value.autoSaveToDownloads,
                cloudFileId = fileId,
                onServiceStateChange = { running, status, progressPercent ->
                    updateForegroundService(
                        running = running,
                        title = "Mengunduh File Cloud",
                        body = status,
                        progressPercent = progressPercent
                    )
                }
            )
        }
    }

    fun createCloudSession(sessionName: String, peerName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val selected = selectedFilesToSend().ifEmpty { _queuedFiles.value }
            cloudRepository.createSession(
                sessionName = sessionName,
                peerName = peerName,
                fileCount = selected.size,
                totalBytes = selected.sumOf { it.sizeBytes.coerceAtLeast(0L) }
            )
        }
    }

    fun deleteCloudFile(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            cloudRepository.deleteFile(id)
        }
    }

    fun deleteCloudSession(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            cloudRepository.deleteSession(id)
        }
    }

    // Shared Vault (Penyimpanan Internal, Eksternal & Berbagi Langsung Pengguna Lain)
    fun addFilesToVault(uris: List<Uri>, targetFolder: String? = null) {
        viewModelScope.launch {
            sharedVaultManager.saveUrisToVault(uris, targetFolder)
        }
    }

    fun moveVaultFileToFolder(fileId: String, newFolder: String) {
        sharedVaultManager.moveFileToFolder(fileId, newFolder)
    }

    fun createCustomVaultFolder(folderName: String) {
        sharedVaultManager.createCustomFolder(folderName)
    }

    fun deleteCustomVaultFolder(folderName: String, deleteFiles: Boolean = false) {
        sharedVaultManager.deleteCustomFolder(folderName, deleteFiles)
    }

    fun setActiveVaultFolderFilter(folderName: String?) {
        sharedVaultManager.setActiveFolderFilter(folderName)
    }

    fun deleteVaultFile(id: String) {
        sharedVaultManager.deleteFile(id)
    }

    fun clearVault() {
        sharedVaultManager.clearVault()
    }

    // Penyimpanan Eksternal & SAF
    fun addFilesToExternalStorage(uris: List<Uri>, targetFolder: String? = null) {
        viewModelScope.launch {
            sharedVaultManager.saveUrisToExternalStorage(uris, targetFolder)
        }
    }

    fun mountExternalFolder(treeUri: Uri) {
        viewModelScope.launch {
            sharedVaultManager.mountExternalFolderTree(treeUri)
        }
    }

    fun unmountExternalFolder() {
        sharedVaultManager.unmountExternalFolderTree()
    }

    fun refreshVaultStorage() {
        sharedVaultManager.refreshStorage()
    }

    fun moveExternalVaultFileToFolder(fileId: String, newFolder: String) {
        sharedVaultManager.moveExternalFileToFolder(fileId, newFolder)
    }

    fun createExternalCustomVaultFolder(folderName: String) {
        sharedVaultManager.createExternalCustomFolder(folderName)
    }

    fun deleteExternalCustomVaultFolder(folderName: String, deleteFiles: Boolean = false) {
        sharedVaultManager.deleteExternalCustomFolder(folderName, deleteFiles)
    }

    fun setActiveExternalVaultFolderFilter(folderName: String?) {
        sharedVaultManager.setActiveExternalFolderFilter(folderName)
    }

    fun deleteExternalVaultFile(id: String) {
        sharedVaultManager.deleteExternalFile(id)
    }

    fun clearExternalVault() {
        sharedVaultManager.clearExternalAppVault()
    }

    fun copyVaultFileToOtherStorage(
        fileId: String,
        targetStorage: VaultStorageType,
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val result = sharedVaultManager.transferFileBetweenStorages(fileId, targetStorage)
            onComplete?.invoke(result != null)
        }
    }

    fun startHostingVault() {
        val alias = settings.value.deviceAlias
        sharedVaultManager.startHosting(alias)
    }

    fun stopHostingVault() {
        sharedVaultManager.stopHosting()
    }

    fun dismissVaultError() {
        sharedVaultManager.dismissError()
    }

    fun connectToRemoteVault(targetUrl: String) {
        viewModelScope.launch {
            sharedVaultManager.connectToRemoteVault(targetUrl)
        }
    }

    fun disconnectRemoteVault() {
        sharedVaultManager.disconnectRemoteVault()
    }

    fun downloadRemoteVaultFile(
        file: RemoteVaultFile,
        onProgress: ((progressPercent: Int, speedBps: Long) -> Unit)? = null,
        onComplete: ((success: Boolean) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val success = sharedVaultManager.downloadRemoteVaultFile(
                file = file,
                saveToDownloads = settings.value.autoSaveToDownloads,
                onProgress = onProgress
            )
            onComplete?.invoke(success)
        }
    }

    // Kamera Wi-Fi & Berbagi File
    fun refreshWifiCameraNetworkSummary() {
        wifiCameraManager.refreshNetworkSummary()
    }

    fun discoverWifiCameras() {
        wifiCameraManager.discoverWifiCameras()
    }

    fun connectToWifiCamera(
        rawUrl: String,
        preset: CameraProtocolPreset = CameraProtocolPreset.AUTO,
        username: String = "",
        password: String = ""
    ) {
        wifiCameraManager.connectToCamera(
            rawUrl = rawUrl,
            preset = preset,
            username = username,
            password = password
        )
    }

    fun connectWifiCameraFromQr(rawQrText: String) {
        wifiCameraManager.connectViaCameraQr(rawQrText)
    }

    fun refreshWifiCameraFiles() {
        wifiCameraManager.refreshConnectedFiles()
    }

    fun refreshWifiCameraPreview() {
        wifiCameraManager.refreshLivePreview()
    }

    fun disconnectWifiCamera() {
        wifiCameraManager.disconnectCamera()
    }

    fun dismissWifiCameraError() {
        wifiCameraManager.dismissError()
    }

    fun captureWifiCameraPhoto(
        addToQueue: Boolean = false,
        onCaptured: ((CameraMediaFile?) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val captured = wifiCameraManager.captureAndSaveSnapshot(
                saveToDownloads = settings.value.autoSaveToDownloads
            )
            if (captured != null && addToQueue) {
                val uri = captured.localSavedUri
                if (uri != null) {
                    val qf = QueuedFile(
                        uri = uri,
                        name = captured.name,
                        sizeBytes = captured.sizeBytes,
                        mimeType = captured.mimeType
                    )
                    _queuedFiles.update { existing ->
                        BatchQueueManager.mergeUniqueFiles(existing, listOf(qf))
                    }
                    _selectedQueueKeys.update { existing ->
                        existing + BatchQueueManager.selectAll(listOf(qf))
                    }
                }
            }
            withContext(Dispatchers.Main) {
                onCaptured?.invoke(captured)
            }
        }
    }

    fun downloadWifiCameraFile(
        file: CameraMediaFile,
        onComplete: ((CameraMediaFile?) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val result = wifiCameraManager.downloadCameraFile(
                file = file,
                saveToDownloads = settings.value.autoSaveToDownloads
            )
            withContext(Dispatchers.Main) {
                onComplete?.invoke(result)
            }
        }
    }

    fun addCameraFilesToSendQueue(
        files: List<CameraMediaFile>,
        onComplete: ((Int) -> Unit)? = null
    ) {
        if (files.isEmpty()) {
            onComplete?.invoke(0)
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val readyQueued = mutableListOf<QueuedFile>()
            for (file in files) {
                val resolved = if (file.isDownloaded && file.localSavedUri != null) {
                    file
                } else {
                    wifiCameraManager.downloadCameraFile(
                        file = file,
                        saveToDownloads = settings.value.autoSaveToDownloads
                    )
                }
                val uri = resolved?.localSavedUri
                if (resolved != null && uri != null) {
                    readyQueued.add(
                        QueuedFile(
                            uri = uri,
                            name = resolved.name,
                            sizeBytes = resolved.sizeBytes,
                            mimeType = resolved.mimeType
                        )
                    )
                }
            }
            if (readyQueued.isNotEmpty()) {
                _queuedFiles.update { existing ->
                    BatchQueueManager.mergeUniqueFiles(existing, readyQueued)
                }
                _selectedQueueKeys.update { existing ->
                    existing + BatchQueueManager.selectAll(readyQueued)
                }
            }
            withContext(Dispatchers.Main) {
                onComplete?.invoke(readyQueued.size)
            }
        }
    }

    fun saveCameraFilesToVault(
        files: List<CameraMediaFile>,
        onComplete: ((Int) -> Unit)? = null
    ) {
        if (files.isEmpty()) {
            onComplete?.invoke(0)
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val uris = mutableListOf<Uri>()
            for (file in files) {
                val resolved = if (file.isDownloaded && file.localSavedUri != null) {
                    file
                } else {
                    wifiCameraManager.downloadCameraFile(
                        file = file,
                        saveToDownloads = settings.value.autoSaveToDownloads
                    )
                }
                resolved?.localSavedUri?.let { uris.add(it) }
            }
            val savedCount = if (uris.isNotEmpty()) {
                sharedVaultManager.saveUrisToVault(uris, "Kamera Wi-Fi").size
            } else {
                0
            }
            withContext(Dispatchers.Main) {
                onComplete?.invoke(savedCount)
            }
        }
    }

    fun prepareCameraFilesForSystemShare(
        files: List<CameraMediaFile>,
        onReady: (List<Pair<Uri, String>>) -> Unit
    ) {
        if (files.isEmpty()) {
            onReady(emptyList())
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val sharePairs = mutableListOf<Pair<Uri, String>>()
            for (file in files) {
                val resolved = if (file.isDownloaded && file.localSavedUri != null) {
                    file
                } else {
                    wifiCameraManager.downloadCameraFile(
                        file = file,
                        saveToDownloads = settings.value.autoSaveToDownloads
                    )
                }
                val uri = resolved?.localSavedUri
                if (resolved != null && uri != null) {
                    sharePairs.add(uri to resolved.mimeType)
                }
            }
            withContext(Dispatchers.Main) {
                onReady(sharePairs)
            }
        }
    }

    private fun updateForegroundService(
        running: Boolean,
        title: String,
        body: String,
        progressPercent: Int = -1
    ) {
        val ctx = getApplication<Application>()
        if (running) {
            runCatching {
                TransferForegroundService.startOrUpdate(ctx, title, body, progressPercent)
            }
        } else {
            runCatching { TransferForegroundService.stop(ctx) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        telemetryLoopJob?.cancel()
        autoResumeJob?.cancel()
        networkCallback?.let { cb ->
            runCatching {
                val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                cm?.unregisterNetworkCallback(cb)
            }
        }
        networkCallback = null
        deviceTelemetryManager.shutdown()
        onlineTransferEngine.shutdown()
        sharedVaultManager.shutdown()
        wifiCameraManager.shutdown()
        unregisterP2pReceiver()
    }
}

class KilatDropViewModelFactory(
    private val app: KilatDropApplication
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return KilatDropViewModel(
            application = app,
            wifiDirectManager = app.wifiDirectManager,
            transferEngine = app.transferEngine,
            onlineTransferEngine = app.onlineTransferEngine,
            historyRepository = app.historyRepository,
            settingsRepository = app.settingsRepository,
            cloudRepository = app.cloudRepository,
            sharedVaultManager = app.sharedVaultManager,
            wifiCameraManager = app.wifiCameraManager,
            deviceTelemetryManager = app.deviceTelemetryManager
        ) as T
    }
}
