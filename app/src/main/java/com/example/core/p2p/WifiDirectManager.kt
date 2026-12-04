package com.example.core.p2p

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.NetworkInfo
import android.net.wifi.WifiManager
import android.net.wifi.WpsInfo
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pGroup
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class PeerDeviceUi(
    val deviceName: String,
    val deviceAddress: String,
    val primaryDeviceType: String,
    val status: Int
) {
    val statusLabel: String
        get() = statusLabelFor(status)

    companion object {
        fun statusLabelFor(status: Int): String = when (status) {
            WifiP2pDevice.AVAILABLE -> "Tersedia"
            WifiP2pDevice.INVITED -> "Diundang"
            WifiP2pDevice.CONNECTED -> "Terhubung"
            WifiP2pDevice.FAILED -> "Gagal"
            WifiP2pDevice.UNAVAILABLE -> "Tidak tersedia"
            else -> "Tidak diketahui"
        }
    }
}

data class ConnectedDeviceUi(
    val deviceName: String,
    val deviceAddress: String,
    val primaryDeviceType: String,
    val isGroupOwner: Boolean,
    val status: Int = WifiP2pDevice.CONNECTED
)

object DeviceConnectionHelper {
    fun mergeConnectedDevices(
        groupDevices: List<ConnectedDeviceUi>,
        discoveredPeers: List<PeerDeviceUi>
    ): List<ConnectedDeviceUi> {
        val seenKeys = mutableSetOf<String>()
        val result = mutableListOf<ConnectedDeviceUi>()

        fun keyFor(name: String, address: String): String {
            val cleanAddr = address.trim().lowercase()
            return if (cleanAddr.isNotEmpty() && cleanAddr != QrPairingPayload.PLACEHOLDER_MAC) {
                "mac:$cleanAddr"
            } else {
                "name:${name.trim().lowercase()}"
            }
        }

        groupDevices.forEach { device ->
            val key = keyFor(device.deviceName, device.deviceAddress)
            if (seenKeys.add(key)) {
                result.add(device)
            }
        }

        discoveredPeers
            .filter { it.status == WifiP2pDevice.CONNECTED }
            .forEach { peer ->
                val key = keyFor(peer.deviceName, peer.deviceAddress)
                if (seenKeys.add(key)) {
                    result.add(
                        ConnectedDeviceUi(
                            deviceName = peer.deviceName,
                            deviceAddress = peer.deviceAddress,
                            primaryDeviceType = peer.primaryDeviceType,
                            isGroupOwner = false,
                            status = peer.status
                        )
                    )
                }
            }

        return result
    }

    fun pendingPeers(
        peers: List<PeerDeviceUi>,
        connectingPeerAddress: String?
    ): List<PeerDeviceUi> {
        return peers.filter { peer ->
            peer.status == WifiP2pDevice.INVITED ||
                (!connectingPeerAddress.isNullOrBlank() && peer.deviceAddress == connectingPeerAddress)
        }
    }
}

data class WifiDirectState(
    val isSupported: Boolean = true,
    val isWifiEnabled: Boolean = true,
    val isP2pEnabled: Boolean = false,
    val showWifiPrompt: Boolean = false,
    val isDiscovering: Boolean = false,
    val isGroupActive: Boolean = false,
    val isConnected: Boolean = false,
    val isGroupOwner: Boolean = false,
    val groupOwnerAddress: String? = null,
    val groupNetworkName: String? = null,
    val groupPassphrase: String? = null,
    val connectingPeerAddress: String? = null,
    val connectedPeerNames: List<String> = emptyList(),
    val connectedDevices: List<ConnectedDeviceUi> = emptyList(),
    val localDeviceName: String = Build.MODEL ?: "Perangkat Ini",
    val localDeviceAddress: String = "",
    val peers: List<PeerDeviceUi> = emptyList(),
    val statusMessage: String = "Siap memindai perangkat di sekitar",
    val errorMessage: String? = null
)

class WifiDirectManager(private val context: Context) {

    private val manager: WifiP2pManager? =
        context.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager

    private val wifiManager =
        context.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    private var retryChannel = false
    private var channel: WifiP2pManager.Channel? = initChannel()

    private val _state = MutableStateFlow(
        WifiDirectState(
            isSupported = manager != null && channel != null,
            isWifiEnabled = wifiManager?.isWifiEnabled ?: true
        )
    )
    val state: StateFlow<WifiDirectState> = _state.asStateFlow()

    private var isReceiverRegistered = false

    private val intentFilter = IntentFilter().apply {
        addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
        addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
        addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
        addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION)
        addAction(WifiP2pManager.WIFI_P2P_DISCOVERY_CHANGED_ACTION)
        addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
    }

    private fun initChannel(): WifiP2pManager.Channel? {
        return manager?.initialize(context, Looper.getMainLooper()) {
            if (!retryChannel) {
                retryChannel = true
                channel = initChannel()
                _state.update {
                    it.copy(
                        isSupported = manager != null && channel != null,
                        statusMessage = "Menghubungkan ulang saluran Wi-Fi Direct..."
                    )
                }
            } else {
                _state.update {
                    it.copy(
                        errorMessage = "Saluran Wi-Fi Direct terputus. Mulai ulang pemindaian."
                    )
                }
            }
        }
    }

    private val receiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                WifiManager.WIFI_STATE_CHANGED_ACTION -> {
                    val wifiStateInt = intent.getIntExtra(
                        WifiManager.EXTRA_WIFI_STATE,
                        WifiManager.WIFI_STATE_UNKNOWN
                    )
                    val wifiEnabled = wifiStateInt == WifiManager.WIFI_STATE_ENABLED
                    _state.update {
                        it.copy(
                            isWifiEnabled = wifiEnabled,
                            showWifiPrompt = if (wifiEnabled) false else it.showWifiPrompt
                        )
                    }
                }

                WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
                    val p2pState = intent.getIntExtra(
                        WifiP2pManager.EXTRA_WIFI_STATE,
                        WifiP2pManager.WIFI_P2P_STATE_DISABLED
                    )
                    val enabled = p2pState == WifiP2pManager.WIFI_P2P_STATE_ENABLED
                    _state.update {
                        it.copy(
                            isP2pEnabled = enabled,
                            isDiscovering = if (enabled) it.isDiscovering else false,
                            statusMessage = if (enabled) {
                                "Wi-Fi Direct aktif"
                            } else {
                                "Aktifkan Wi-Fi pada perangkat untuk memakai Wi-Fi Direct"
                            }
                        )
                    }
                }

                WifiP2pManager.WIFI_P2P_DISCOVERY_CHANGED_ACTION -> {
                    val discoveryState = intent.getIntExtra(
                        WifiP2pManager.EXTRA_DISCOVERY_STATE,
                        WifiP2pManager.WIFI_P2P_DISCOVERY_STOPPED
                    )
                    val started = discoveryState == WifiP2pManager.WIFI_P2P_DISCOVERY_STARTED
                    _state.update {
                        it.copy(
                            isDiscovering = started,
                            statusMessage = if (started) {
                                "Pemindaian Wi-Fi Direct aktif"
                            } else if (it.peers.isEmpty() && !it.isConnected) {
                                "Pemindaian selesai — ketuk Pindai untuk mencari ulang"
                            } else {
                                it.statusMessage
                            }
                        )
                    }
                }

                WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
                    requestPeers()
                }

                WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                    val networkInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(
                            WifiP2pManager.EXTRA_NETWORK_INFO,
                            NetworkInfo::class.java
                        )
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(WifiP2pManager.EXTRA_NETWORK_INFO)
                    }
                    if (networkInfo?.isConnected == true) {
                        requestConnectionInfo()
                        requestGroupInfo()
                        requestPeers()
                    } else {
                        _state.update {
                            it.copy(
                                isConnected = false,
                                isGroupOwner = false,
                                groupOwnerAddress = null,
                                groupNetworkName = null,
                                groupPassphrase = null,
                                connectedPeerNames = emptyList(),
                                connectedDevices = emptyList(),
                                isGroupActive = false,
                                connectingPeerAddress = null
                            )
                        }
                        requestPeers()
                    }
                }

                WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION -> {
                    val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(
                            WifiP2pManager.EXTRA_WIFI_P2P_DEVICE,
                            WifiP2pDevice::class.java
                        )
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(WifiP2pManager.EXTRA_WIFI_P2P_DEVICE)
                    }
                    if (device != null) {
                        _state.update {
                            it.copy(
                                localDeviceName = device.deviceName.ifBlank { Build.MODEL ?: "Perangkat Ini" },
                                localDeviceAddress = device.deviceAddress ?: ""
                            )
                        }
                    }
                }
            }
        }
    }

    fun hasRequiredP2pPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.NEARBY_WIFI_DEVICES
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    @SuppressLint("MissingPermission")
    fun registerReceiver() {
        if (isReceiverRegistered) return
        if (channel == null) {
            channel = initChannel()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, intentFilter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, intentFilter)
        }
        isReceiverRegistered = true
        if (hasRequiredP2pPermission()) {
            requestDeviceInfoIfSupported()
            requestConnectionInfo()
            requestGroupInfo()
            requestPeers()
        }
    }

    fun unregisterReceiver() {
        if (!isReceiverRegistered) return
        runCatching { context.unregisterReceiver(receiver) }
        isReceiverRegistered = false
    }

    @SuppressLint("MissingPermission")
    private fun requestDeviceInfoIfSupported() {
        val mgr = manager ?: return
        val ch = channel ?: return
        if (!hasRequiredP2pPermission()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            mgr.requestDeviceInfo(ch) { device ->
                if (device != null) {
                    _state.update {
                        it.copy(
                            localDeviceName = device.deviceName.ifBlank { Build.MODEL ?: "Perangkat Ini" },
                            localDeviceAddress = device.deviceAddress ?: ""
                        )
                    }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun discoverPeers() {
        val mgr = manager ?: return
        val ch = channel ?: initChannel() ?: return
        if (!hasRequiredP2pPermission()) {
            _state.update {
                it.copy(
                    isDiscovering = false,
                    errorMessage = "Izin perangkat Wi-Fi di sekitar diperlukan untuk memindai."
                )
            }
            return
        }
        _state.update {
            it.copy(
                isDiscovering = true,
                errorMessage = null,
                statusMessage = "Memindai perangkat Wi-Fi Direct di sekitar..."
            )
        }
        mgr.discoverPeers(ch, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                _state.update {
                    it.copy(
                        isDiscovering = true,
                        statusMessage = "Pemindaian aktif — pilih perangkat tujuan"
                    )
                }
                requestPeers()
            }

            override fun onFailure(reasonCode: Int) {
                _state.update {
                    it.copy(
                        isDiscovering = false,
                        errorMessage = mapFailureReason("Gagal memulai pemindaian", reasonCode)
                    )
                }
            }
        })
    }

    fun stopPeerDiscovery() {
        val mgr = manager ?: return
        val ch = channel ?: return
        mgr.stopPeerDiscovery(ch, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                _state.update {
                    it.copy(
                        isDiscovering = false,
                        statusMessage = "Pemindaian dihentikan"
                    )
                }
            }

            override fun onFailure(reasonCode: Int) {
                _state.update { it.copy(isDiscovering = false) }
            }
        })
    }

    @SuppressLint("MissingPermission")
    fun connectToPeer(deviceAddress: String, preferClientRole: Boolean = true) {
        val mgr = manager ?: return
        val ch = channel ?: initChannel() ?: return
        if (!hasRequiredP2pPermission()) {
            _state.update {
                it.copy(errorMessage = "Izin Wi-Fi Direct belum diberikan.")
            }
            return
        }
        val config = WifiP2pConfig().apply {
            this.deviceAddress = deviceAddress
            wps.setup = WpsInfo.PBC
            groupOwnerIntent = if (preferClientRole) 1 else 14
        }
        _state.update {
            it.copy(
                errorMessage = null,
                connectingPeerAddress = deviceAddress,
                statusMessage = "Mengirim undangan koneksi Wi-Fi Direct..."
            )
        }
        mgr.connect(ch, config, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                _state.update {
                    it.copy(
                        statusMessage = "Permintaan koneksi dikirim. Menunggu persetujuan perangkat..."
                    )
                }
                requestPeers()
            }

            override fun onFailure(reasonCode: Int) {
                _state.update {
                    it.copy(
                        connectingPeerAddress = null,
                        errorMessage = mapFailureReason("Koneksi Wi-Fi Direct gagal", reasonCode)
                    )
                }
            }
        })
    }

    @SuppressLint("MissingPermission")
    fun connectFromQrPayload(payload: QrPairingPayload) {
        val mgr = manager ?: return
        val ch = channel ?: initChannel() ?: return
        if (!hasRequiredP2pPermission()) {
            _state.update {
                it.copy(errorMessage = "Izin perangkat Wi-Fi di sekitar diperlukan untuk terhubung.")
            }
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && payload.hasDirectGroupCredentials()) {
            val ssid = payload.networkName!!
            val pass = payload.passphrase!!
            val config = WifiP2pConfig.Builder()
                .setNetworkName(ssid)
                .setPassphrase(pass)
                .enablePersistentMode(false)
                .build()

            _state.update {
                it.copy(
                    errorMessage = null,
                    connectingPeerAddress = payload.deviceAddress ?: ssid,
                    statusMessage = "Menghubungkan via QR ke ${payload.deviceName}..."
                )
            }
            mgr.connect(ch, config, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    _state.update {
                        it.copy(
                            statusMessage = "Terhubung ke grup ${payload.deviceName}, menyiapkan jalur data..."
                        )
                    }
                    requestConnectionInfo()
                    requestGroupInfo()
                }

                override fun onFailure(reasonCode: Int) {
                    if (payload.hasValidDeviceAddress()) {
                        connectToPeer(payload.deviceAddress!!, preferClientRole = true)
                    } else {
                        _state.update {
                            it.copy(
                                connectingPeerAddress = null,
                                errorMessage = mapFailureReason("Koneksi via QR gagal", reasonCode)
                            )
                        }
                    }
                }
            })
            return
        }

        if (payload.hasValidDeviceAddress()) {
            connectToPeer(payload.deviceAddress!!, preferClientRole = true)
        } else {
            _state.update {
                it.copy(
                    errorMessage = "Data grup QR tidak kompatibel dengan versi Android ini atau belum lengkap."
                )
            }
        }
    }

    fun cancelConnect() {
        val mgr = manager ?: return
        val ch = channel ?: return
        mgr.cancelConnect(ch, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                _state.update {
                    it.copy(
                        connectingPeerAddress = null,
                        statusMessage = "Permintaan koneksi dibatalkan"
                    )
                }
                requestPeers()
            }

            override fun onFailure(reasonCode: Int) {
                _state.update {
                    it.copy(
                        connectingPeerAddress = null,
                        statusMessage = "Koneksi dibatalkan"
                    )
                }
            }
        })
    }

    @SuppressLint("MissingPermission")
    fun createGroupForReceiving() {
        val mgr = manager ?: return
        val ch = channel ?: initChannel() ?: return
        if (!hasRequiredP2pPermission()) {
            _state.update {
                it.copy(errorMessage = "Izin perangkat Wi-Fi di sekitar diperlukan untuk mode terima.")
            }
            return
        }
        _state.update {
            it.copy(
                errorMessage = null,
                statusMessage = "Menyiapkan grup Wi-Fi Direct agar siap menerima..."
            )
        }
        mgr.createGroup(ch, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                _state.update {
                    it.copy(
                        isGroupActive = true,
                        statusMessage = "Mode Terima aktif. Perangkat Anda dapat ditemukan oleh pengirim."
                    )
                }
                requestConnectionInfo()
                requestGroupInfo()
            }

            override fun onFailure(reasonCode: Int) {
                if (reasonCode == WifiP2pManager.BUSY) {
                    requestConnectionInfo()
                    requestGroupInfo()
                } else {
                    _state.update {
                        it.copy(
                            errorMessage = mapFailureReason("Gagal membuka grup Wi-Fi Direct", reasonCode)
                        )
                    }
                }
            }
        })
    }

    fun disconnectGroup() {
        val mgr = manager ?: return
        val ch = channel ?: return
        mgr.removeGroup(ch, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                _state.update {
                    it.copy(
                        isGroupActive = false,
                        isConnected = false,
                        isGroupOwner = false,
                        groupOwnerAddress = null,
                        groupNetworkName = null,
                        groupPassphrase = null,
                        connectedPeerNames = emptyList(),
                        connectedDevices = emptyList(),
                        connectingPeerAddress = null,
                        statusMessage = "Koneksi Wi-Fi Direct diputus"
                    )
                }
                requestPeers()
            }

            override fun onFailure(reasonCode: Int) {
                _state.update {
                    it.copy(
                        isGroupActive = false,
                        isConnected = false,
                        groupOwnerAddress = null,
                        groupNetworkName = null,
                        groupPassphrase = null,
                        connectedPeerNames = emptyList(),
                        connectedDevices = emptyList(),
                        connectingPeerAddress = null
                    )
                }
            }
        })
    }

    @SuppressLint("MissingPermission")
    fun requestPeers() {
        val mgr = manager ?: return
        val ch = channel ?: return
        if (!hasRequiredP2pPermission()) return
        mgr.requestPeers(ch) { peerList ->
            val mapped = peerList.deviceList.map { device ->
                PeerDeviceUi(
                    deviceName = device.deviceName.ifBlank { "Perangkat Wi-Fi Direct" },
                    deviceAddress = device.deviceAddress,
                    primaryDeviceType = device.primaryDeviceType ?: "Android",
                    status = device.status
                )
            }.sortedBy { it.status }
            _state.update {
                val mergedConnected = DeviceConnectionHelper.mergeConnectedDevices(
                    groupDevices = it.connectedDevices,
                    discoveredPeers = mapped
                )
                it.copy(
                    peers = mapped,
                    connectedDevices = mergedConnected,
                    statusMessage = when {
                        it.isConnected -> it.statusMessage
                        mapped.isEmpty() -> "Belum ada perangkat terdeteksi di sekitar"
                        else -> "${mapped.size} perangkat ditemukan"
                    }
                )
            }
        }
    }

    fun requestConnectionInfo() {
        val mgr = manager ?: return
        val ch = channel ?: return
        mgr.requestConnectionInfo(ch) { info: WifiP2pInfo? ->
            if (info != null && info.groupFormed) {
                _state.update {
                    it.copy(
                        isConnected = true,
                        isGroupActive = true,
                        isGroupOwner = info.isGroupOwner,
                        groupOwnerAddress = info.groupOwnerAddress?.hostAddress,
                        connectingPeerAddress = null,
                        statusMessage = if (info.isGroupOwner) {
                            "Terhubung sebagai Host Grup (${info.groupOwnerAddress?.hostAddress ?: "192.168.49.1"})"
                        } else {
                            "Terhubung ke ${info.groupOwnerAddress?.hostAddress ?: "Host"}"
                        }
                    )
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun requestGroupInfo() {
        val mgr = manager ?: return
        val ch = channel ?: return
        if (!hasRequiredP2pPermission()) return
        mgr.requestGroupInfo(ch) { group: WifiP2pGroup? ->
            if (group != null) {
                val groupDevices = buildList {
                    if (!group.isGroupOwner) {
                        group.owner?.let { owner ->
                            add(
                                ConnectedDeviceUi(
                                    deviceName = owner.deviceName.ifBlank { "Host Wi-Fi Direct" },
                                    deviceAddress = owner.deviceAddress ?: "",
                                    primaryDeviceType = owner.primaryDeviceType ?: "Android",
                                    isGroupOwner = true,
                                    status = owner.status
                                )
                            )
                        }
                    }
                    group.clientList.forEach { client ->
                        add(
                            ConnectedDeviceUi(
                                deviceName = client.deviceName.ifBlank { "Perangkat Klien" },
                                deviceAddress = client.deviceAddress ?: "",
                                primaryDeviceType = client.primaryDeviceType ?: "Android",
                                isGroupOwner = false,
                                status = client.status
                            )
                        )
                    }
                }
                _state.update { current ->
                    val merged = DeviceConnectionHelper.mergeConnectedDevices(
                        groupDevices = groupDevices,
                        discoveredPeers = current.peers
                    )
                    current.copy(
                        isGroupActive = true,
                        groupNetworkName = group.networkName,
                        groupPassphrase = group.passphrase,
                        connectedPeerNames = merged.map { it.deviceName }.distinct(),
                        connectedDevices = merged
                    )
                }
            }
        }
    }

    fun refreshConnectionStatus() {
        if (!hasRequiredP2pPermission()) return
        requestDeviceInfoIfSupported()
        requestConnectionInfo()
        requestGroupInfo()
        requestPeers()
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun checkWifiEnabledBeforeTransfer(): Boolean {
        val currentWifiEnabled = wifiManager?.isWifiEnabled ?: true
        val currentP2pEnabled = state.value.isP2pEnabled
        if (!currentWifiEnabled || !currentP2pEnabled) {
            _state.update {
                it.copy(
                    isWifiEnabled = currentWifiEnabled,
                    showWifiPrompt = true,
                    errorMessage = "Wi-Fi atau Wi-Fi Direct nonaktif. Harap aktifkan Wi-Fi untuk memulai transfer."
                )
            }
            return false
        }
        _state.update {
            it.copy(
                isWifiEnabled = true,
                showWifiPrompt = false
            )
        }
        return true
    }

    fun dismissWifiPrompt() {
        _state.update { it.copy(showWifiPrompt = false) }
    }

    private fun mapFailureReason(prefix: String, reasonCode: Int): String {
        val detail = when (reasonCode) {
            WifiP2pManager.P2P_UNSUPPORTED -> "Wi-Fi Direct tidak didukung pada perangkat ini."
            WifiP2pManager.BUSY -> "Sistem Wi-Fi sibuk, coba beberapa detik lagi."
            WifiP2pManager.ERROR -> "Pastikan Wi-Fi & Layanan Lokasi aktif."
            else -> "Kode galat: $reasonCode"
        }
        return "$prefix: $detail"
    }
}
