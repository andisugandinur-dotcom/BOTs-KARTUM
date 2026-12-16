package com.example.core.camera

import android.content.ContentValues
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.core.network.DeviceIpResolver
import com.example.core.p2p.QrPairingCodec
import com.example.data.local.TransferDirection
import com.example.data.local.TransferRecordEntity
import com.example.data.local.TransferStatus
import com.example.data.repository.TransferHistoryRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Semaphore
import java.util.regex.Pattern

class WifiCameraManager(
    private val context: Context,
    private val historyRepository: TransferHistoryRepository? = null
) {
    companion object {
        private const val CONNECT_TIMEOUT_MS = 4_000
        private const val READ_TIMEOUT_MS = 10_000
        private const val PROBE_TIMEOUT_MS = 350
        private const val SSDP_TIMEOUT_MS = 1_400
        private const val CHUNK_SIZE = 32 * 1024

        private val SNAPSHOT_CANDIDATE_PATHS = listOf(
            "/capture",
            "/shot.jpg",
            "/snapshot.jpg",
            "/jpg/image.jpg",
            "/cam.jpg",
            "/photo.jpg",
            "/image.jpg",
            "/liveview.jpg",
            "/SnapshotJPEG"
        )

        private val DIRECTORY_CANDIDATE_PATHS = listOf(
            "/DCIM/",
            "/SD/",
            "/files/",
            "/media/",
            "/"
        )

        private val HREF_PATTERN: Pattern = Pattern.compile(
            """<a\s+[^>]*href\s*=\s*["']([^"']+)["'][^>]*>(.*?)</a>""",
            Pattern.CASE_INSENSITIVE or Pattern.DOTALL
        )
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cameraCacheDir = File(context.filesDir, "wifi_camera_files").apply { mkdirs() }

    private val _uiState = MutableStateFlow(WifiCameraUiState())
    val uiState: StateFlow<WifiCameraUiState> = _uiState.asStateFlow()

    @Volatile
    private var boundWifiNetworkCallback: ConnectivityManager.NetworkCallback? = null

    init {
        refreshNetworkSummary()
    }

    fun refreshNetworkSummary() {
        scope.launch {
            val ipInfo = DeviceIpResolver.resolve(context = context)
            val gateway = resolveWifiGatewayIp()
            val ssid = resolveCurrentWifiSsid()
            _uiState.update {
                it.copy(
                    gatewayIp = gateway,
                    localIpv4 = ipInfo.primaryIpv4.takeIf { ip -> ip.isNotBlank() },
                    activeWifiSsid = ssid
                )
            }
        }
    }

    fun discoverWifiCameras() {
        if (_uiState.value.isScanning) return
        scope.launch {
            val ipInfo = DeviceIpResolver.resolve(context = context)
            val localIp = ipInfo.primaryIpv4.takeIf { it.isNotBlank() }
            val gatewayIp = resolveWifiGatewayIp()

            _uiState.update {
                it.copy(
                    isScanning = true,
                    localIpv4 = localIp,
                    gatewayIp = gatewayIp,
                    scanStatusText = "Memeriksa gateway Wi-Fi, SSDP, & jaringan kamera lokal..."
                )
            }

            val foundMap = linkedMapOf<String, DiscoveredWifiCamera>()

            // 1. SSDP UDP multicast discovery (Sony, UPnP MediaServer, IP Cams)
            val ssdpCameras = runCatching { discoverViaSsdp() }.getOrDefault(emptyList())
            ssdpCameras.forEach { cam -> foundMap[cam.baseUrl] = cam }

            // 2. Probe high-priority camera hotspot & gateway IPs
            val priorityTargets = buildList {
                if (!gatewayIp.isNullOrBlank()) {
                    add(gatewayIp to 8080)
                    add(gatewayIp to 80)
                    add(gatewayIp to 8000)
                    add(gatewayIp to 81)
                }
                add("10.5.5.9" to 8080)       // GoPro AP
                add("192.168.122.1" to 8080) // Sony AP
                add("192.168.42.1" to 80)    // Yi / SJCAM / Dashcam AP
                add("192.168.4.1" to 80)     // ESP32-CAM AP
                add("192.168.1.254" to 80)   // Generic Action Cam AP
                add("192.168.1.1" to 80)
                add("192.168.1.1" to 8080)
            }.distinct()

            val priorityProbed = probeEndpointsInParallel(priorityTargets, sourceLabel = "Hotspot / Gateway Wi-Fi")
            priorityProbed.forEach { cam -> foundMap.putIfAbsent(cam.baseUrl, cam) }

            // 3. Scan active /24 Wi-Fi subnet if local IP is available
            val prefix = localIp?.substringBeforeLast('.', "")?.takeIf {
                it.count { ch -> ch == '.' } == 2 && !it.startsWith("127.")
            }
            if (prefix != null) {
                _uiState.update {
                    it.copy(
                        discoveredCameras = foundMap.values.toList(),
                        scanStatusText = "Memindai subnet Wi-Fi $prefix.x untuk kamera IP / Wi-Fi..."
                    )
                }
                val subnetTargets = buildList {
                    for (host in 1..254) {
                        val ip = "$prefix.$host"
                        if (ip == localIp) continue
                        add(ip to 8080)
                        add(ip to 80)
                        add(ip to 81)
                    }
                }
                val subnetFound = probeEndpointsInParallel(subnetTargets, sourceLabel = "Jaringan Wi-Fi ($prefix.x)")
                subnetFound.forEach { cam -> foundMap.putIfAbsent(cam.baseUrl, cam) }
            }

            val results = foundMap.values.toList()
            _uiState.update {
                it.copy(
                    isScanning = false,
                    discoveredCameras = results,
                    scanStatusText = if (results.isEmpty()) {
                        "Belum ditemukan kamera Wi-Fi otomatis. Pastikan ponsel terhubung ke Wi-Fi kamera atau masukkan IP kamera secara manual."
                    } else {
                        "Ditemukan ${results.size} kamera / server media Wi-Fi."
                    }
                )
            }
        }
    }

    private suspend fun probeEndpointsInParallel(
        targets: List<Pair<String, Int>>,
        sourceLabel: String
    ): List<DiscoveredWifiCamera> = coroutineScope {
        val gate = Semaphore(24)
        targets.map { (ip, port) ->
            async(Dispatchers.IO) {
                gate.acquire()
                try {
                    if (!isTcpPortOpen(ip, port, PROBE_TIMEOUT_MS)) return@async null
                    inspectReachableCameraHost(ip, port, sourceLabel)
                } finally {
                    gate.release()
                }
            }
        }.awaitAll().filterNotNull()
    }

    private fun isTcpPortOpen(host: String, port: Int, timeoutMs: Int): Boolean {
        return runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                true
            }
        }.getOrDefault(false)
    }

    private fun inspectReachableCameraHost(
        ip: String,
        port: Int,
        sourceLabel: String
    ): DiscoveredWifiCamera? {
        val baseUrl = if (port == 80) "http://$ip" else "http://$ip:$port"

        // Check GoPro endpoint
        val goProBody = httpGetText("$baseUrl/gopro/media/list", timeoutMs = 1200)
            ?: httpGetText("$baseUrl/gp/gpMediaList", timeoutMs = 1200)
        if (goProBody != null && goProBody.contains("\"media\"")) {
            return DiscoveredWifiCamera(
                id = "cam_${ip}_$port",
                name = "Kamera GoPro Wi-Fi ($ip)",
                hostIp = ip,
                port = port,
                baseUrl = baseUrl,
                protocolHint = "OpenGoPro Wi-Fi Media API",
                sourceLabel = sourceLabel,
                preset = CameraProtocolPreset.GOPRO,
                supportsMediaList = true
            )
        }

        // Check Canon CCAPI
        val canonBody = httpGetText("$baseUrl/ccapi", timeoutMs = 1200)
            ?: httpGetText("$baseUrl/ccapi/ver100/contents", timeoutMs = 1200)
        if (canonBody != null && (canonBody.contains("ver100") || canonBody.contains("\"url\""))) {
            return DiscoveredWifiCamera(
                id = "cam_${ip}_$port",
                name = "Kamera Canon Wi-Fi ($ip)",
                hostIp = ip,
                port = port,
                baseUrl = baseUrl,
                protocolHint = "Canon CCAPI Wi-Fi",
                sourceLabel = sourceLabel,
                preset = CameraProtocolPreset.CANON_CCAPI,
                supportsMediaList = true
            )
        }

        // Check BOTsDrop / JSON media endpoint
        val jsonBody = httpGetText("$baseUrl/api/vault/files", timeoutMs = 1000)
        if (jsonBody != null && jsonBody.contains("\"files\"")) {
            val alias = runCatching { JSONObject(jsonBody).optString("hostDeviceName") }
                .getOrNull().orEmpty().ifBlank { "Perangkat Kamera ($ip)" }
            return DiscoveredWifiCamera(
                id = "cam_${ip}_$port",
                name = alias,
                hostIp = ip,
                port = port,
                baseUrl = baseUrl,
                protocolHint = "HTTP Media JSON",
                sourceLabel = sourceLabel,
                preset = CameraProtocolPreset.AUTO,
                supportsMediaList = true
            )
        }

        // Check snapshot endpoint
        for (path in listOf("/capture", "/shot.jpg", "/snapshot.jpg", "/jpg/image.jpg", "/cam.jpg")) {
            val snapUrl = "$baseUrl$path"
            if (isImageEndpoint(snapUrl)) {
                return DiscoveredWifiCamera(
                    id = "cam_${ip}_$port",
                    name = "Kamera IP / Snapshot ($ip)",
                    hostIp = ip,
                    port = port,
                    baseUrl = baseUrl,
                    protocolHint = "Kamera IP JPEG Snapshot",
                    sourceLabel = sourceLabel,
                    preset = CameraProtocolPreset.IP_SNAPSHOT,
                    snapshotUrl = snapUrl,
                    supportsMediaList = false
                )
            }
        }

        // Check HTTP directory / DCIM index
        val dcimHtml = httpGetText("$baseUrl/DCIM/", timeoutMs = 1000)
        val rootHtml = dcimHtml ?: httpGetText("$baseUrl/", timeoutMs = 1000)
        if (rootHtml != null && (rootHtml.contains("<a ", ignoreCase = true) || rootHtml.contains("cam", ignoreCase = true) || rootHtml.contains("dcim", ignoreCase = true))) {
            return DiscoveredWifiCamera(
                id = "cam_${ip}_$port",
                name = "Kamera Wi-Fi HTTP ($ip)",
                hostIp = ip,
                port = port,
                baseUrl = baseUrl,
                protocolHint = if (dcimHtml != null) "Folder /DCIM/ HTTP" else "Server Web Kamera",
                sourceLabel = sourceLabel,
                preset = CameraProtocolPreset.DASHCAM_HTTP,
                supportsMediaList = true
            )
        }

        return null
    }

    private fun discoverViaSsdp(): List<DiscoveredWifiCamera> {
        val cameras = mutableListOf<DiscoveredWifiCamera>()
        val searchPayload = (
            "M-SEARCH * HTTP/1.1\r\n" +
                "HOST: 239.255.255.250:1900\r\n" +
                "MAN: \"ssdp:discover\"\r\n" +
                "MX: 1\r\n" +
                "ST: ssdp:all\r\n\r\n"
            ).toByteArray(Charsets.UTF_8)

        DatagramSocket().use { socket ->
            socket.soTimeout = SSDP_TIMEOUT_MS
            socket.broadcast = true
            val group = InetAddress.getByName("239.255.255.250")
            socket.send(DatagramPacket(searchPayload, searchPayload.size, group, 1900))

            val seenHosts = mutableSetOf<String>()
            val buf = ByteArray(2048)
            val deadline = System.currentTimeMillis() + SSDP_TIMEOUT_MS
            while (System.currentTimeMillis() < deadline) {
                val packet = DatagramPacket(buf, buf.size)
                val received = runCatching {
                    socket.receive(packet)
                    true
                }.getOrDefault(false)
                if (!received) break

                val resp = String(packet.data, 0, packet.length, Charsets.UTF_8)
                val lower = resp.lowercase(Locale.US)
                val looksLikeCamera = lower.contains("camera") ||
                    lower.contains("sony") ||
                    lower.contains("canon") ||
                    lower.contains("gopro") ||
                    lower.contains("mediaserver") ||
                    lower.contains("scalarwebapi") ||
                    lower.contains("onvif")
                if (!looksLikeCamera) continue

                val locationLine = resp.lines()
                    .firstOrNull { it.startsWith("LOCATION:", ignoreCase = true) }
                    ?.substringAfter(':')
                    ?.trim()
                val senderIp = packet.address?.hostAddress.orEmpty()
                val parsedUri = locationLine?.let { runCatching { URI(it) }.getOrNull() }
                val hostIp = parsedUri?.host ?: senderIp
                if (hostIp.isBlank() || !seenHosts.add(hostIp)) continue

                val port = parsedUri?.port?.takeIf { it > 0 } ?: 80
                val baseUrl = if (port == 80) "http://$hostIp" else "http://$hostIp:$port"
                val preset = when {
                    lower.contains("sony") || lower.contains("scalarwebapi") -> CameraProtocolPreset.SONY_REMOTE
                    lower.contains("canon") -> CameraProtocolPreset.CANON_CCAPI
                    lower.contains("gopro") -> CameraProtocolPreset.GOPRO
                    else -> CameraProtocolPreset.AUTO
                }
                cameras.add(
                    DiscoveredWifiCamera(
                        id = "ssdp_${hostIp}_$port",
                        name = "${preset.label} ($hostIp)",
                        hostIp = hostIp,
                        port = port,
                        baseUrl = baseUrl,
                        protocolHint = "SSDP / UPnP Kamera",
                        sourceLabel = "Penemuan SSDP Wi-Fi",
                        preset = preset,
                        supportsMediaList = true
                    )
                )
            }
        }
        return cameras
    }

    fun connectViaCameraQr(rawQrText: String) {
        scope.launch {
            connectViaCameraQrInternal(rawQrText)
        }
    }

    suspend fun connectViaCameraQrInternal(rawQrText: String): CameraConnectionState = withContext(Dispatchers.IO) {
        val trimmed = rawQrText.trim()
        val camQr = WifiCameraQrCodec.decode(trimmed)
        val p2pOrWifiQr = if (camQr == null) QrPairingCodec.decode(trimmed) else null

        val ssid = camQr?.wifiSsid?.takeIf { it.isNotBlank() }
            ?: p2pOrWifiQr?.networkName?.takeIf { it.isNotBlank() }
            ?: ""
        val wifiPassword = camQr?.wifiPassword?.takeIf { it.isNotBlank() }
            ?: p2pOrWifiQr?.passphrase?.takeIf { it.isNotBlank() }
            ?: ""
        var targetUrl = camQr?.cameraUrl?.trim().orEmpty()
        val preset = camQr?.preset ?: CameraProtocolPreset.AUTO
        val username = camQr?.username.orEmpty()
        val password = camQr?.password.orEmpty()

        if (ssid.isBlank() && targetUrl.isBlank()) {
            val err = CameraConnectionState.Error("Kode QR tidak berisi alamat kamera atau kredensial Wi-Fi kamera yang valid.")
            _uiState.update { it.copy(connectionState = err) }
            return@withContext err
        }

        if (ssid.isNotBlank()) {
            val currentSsid = resolveCurrentWifiSsid()
            val alreadyOnSsid = currentSsid != null && currentSsid.equals(ssid, ignoreCase = true)
            if (!alreadyOnSsid) {
                _uiState.update {
                    it.copy(
                        connectionState = CameraConnectionState.Connecting("Wi-Fi: $ssid"),
                        wifiBindingMessage = "Menghubungkan ke Wi-Fi kamera \"$ssid\"..."
                    )
                }
                val wifiJoined = connectToCameraWifiAp(ssid, wifiPassword)
                if (!wifiJoined) {
                    val passHint = if (wifiPassword.isNotBlank()) " (Sandi: $wifiPassword)" else ""
                    val msg = "Belum tersambung ke Wi-Fi \"$ssid\"$passHint. Sambungkan Wi-Fi kamera via tombol Buka Wi-Fi lalu coba lagi."
                    val err = CameraConnectionState.Error(msg)
                    _uiState.update {
                        it.copy(
                            wifiBindingMessage = null,
                            connectionState = err
                        )
                    }
                    return@withContext err
                }
                delay(700L)
                refreshNetworkSummary()
            }
        }

        if (targetUrl.isBlank()) {
            val gatewayIp = resolveWifiGatewayIp()
            val candidateTargets = buildList {
                if (!gatewayIp.isNullOrBlank()) {
                    add(gatewayIp to 8080)
                    add(gatewayIp to 80)
                    add(gatewayIp to 81)
                }
                add("10.5.5.9" to 8080)
                add("192.168.122.1" to 8080)
                add("192.168.42.1" to 80)
                add("192.168.4.1" to 80)
                add("192.168.1.254" to 80)
            }.distinct()

            val discovered = probeEndpointsInParallel(candidateTargets, sourceLabel = "QR Wi-Fi Kamera ($ssid)")
            if (discovered.isNotEmpty()) {
                _uiState.update {
                    it.copy(
                        discoveredCameras = (discovered + it.discoveredCameras).distinctBy { cam -> cam.baseUrl },
                        wifiBindingMessage = "Terhubung ke Wi-Fi $ssid — kamera terdeteksi di ${discovered.first().baseUrl}"
                    )
                }
                targetUrl = discovered.first().snapshotUrl ?: discovered.first().baseUrl
            } else if (!gatewayIp.isNullOrBlank()) {
                targetUrl = "http://$gatewayIp"
            }
        }

        if (targetUrl.isBlank()) {
            val msg = "Wi-Fi kamera \"$ssid\" terhubung, tetapi IP server kamera belum ditemukan otomatis. Masukkan IP kamera secara manual."
            val err = CameraConnectionState.Error(msg)
            _uiState.update { it.copy(connectionState = err) }
            return@withContext err
        }

        connectToCameraInternal(
            rawUrl = targetUrl,
            preset = preset,
            username = username,
            password = password
        )
    }

    private suspend fun connectToCameraWifiAp(ssid: String, passphrase: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return false
        }
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        releaseWifiNetworkBinding()

        val deferred = CompletableDeferred<Boolean>()
        val specifierBuilder = WifiNetworkSpecifier.Builder().setSsid(ssid)
        if (passphrase.isNotBlank()) {
            specifierBuilder.setWpa2Passphrase(passphrase)
        }
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .setNetworkSpecifier(specifierBuilder.build())
            .build()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                runCatching { cm.bindProcessToNetwork(network) }
                _uiState.update {
                    it.copy(
                        activeWifiSsid = ssid,
                        wifiBindingMessage = "Terhubung ke hotspot kamera $ssid"
                    )
                }
                deferred.complete(true)
            }

            override fun onUnavailable() {
                deferred.complete(false)
            }

            override fun onLost(network: Network) {
                runCatching { cm.bindProcessToNetwork(null) }
                _uiState.update { it.copy(wifiBindingMessage = null) }
            }
        }

        boundWifiNetworkCallback = callback
        return runCatching {
            cm.requestNetwork(request, callback)
            val ok = withTimeoutOrNull(22_000L) { deferred.await() } ?: false
            if (!ok) {
                releaseWifiNetworkBinding()
            }
            ok
        }.getOrElse {
            releaseWifiNetworkBinding()
            false
        }
    }

    private fun releaseWifiNetworkBinding() {
        val cm = runCatching {
            context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        }.getOrNull() ?: return
        runCatching { cm.bindProcessToNetwork(null) }
        boundWifiNetworkCallback?.let { cb ->
            runCatching { cm.unregisterNetworkCallback(cb) }
        }
        boundWifiNetworkCallback = null
        _uiState.update { it.copy(wifiBindingMessage = null) }
    }

    @Suppress("DEPRECATION")
    private fun resolveCurrentWifiSsid(): String? {
        return runCatching {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val raw = wm?.connectionInfo?.ssid?.trim()?.trim('"').orEmpty()
            raw.takeIf { it.isNotBlank() && !it.equals("<unknown ssid>", ignoreCase = true) }
        }.getOrNull()
    }

    fun connectToCamera(
        rawUrl: String,
        preset: CameraProtocolPreset = CameraProtocolPreset.AUTO,
        username: String = "",
        password: String = ""
    ) {
        scope.launch {
            connectToCameraInternal(rawUrl, preset, username, password)
        }
    }

    suspend fun connectToCameraInternal(
        rawUrl: String,
        preset: CameraProtocolPreset = CameraProtocolPreset.AUTO,
        username: String = "",
        password: String = ""
    ): CameraConnectionState = withContext(Dispatchers.IO) {
        val normalizedUrl = normalizeCameraUrl(rawUrl, preset)
        if (normalizedUrl.isBlank()) {
            val err = CameraConnectionState.Error("Alamat IP atau URL kamera tidak boleh kosong.")
            _uiState.update { it.copy(connectionState = err) }
            return@withContext err
        }

        val authHeader = buildBasicAuthHeader(username, password)
        _uiState.update {
            it.copy(connectionState = CameraConnectionState.Connecting(normalizedUrl))
        }

        return@withContext runCatching {
            val parsedUri = URI(normalizedUrl)
            val baseOrigin = buildBaseOrigin(parsedUri)
            val explicitPath = parsedUri.rawPath.orEmpty()

            // Try media list + snapshot detection according to preset or auto
            val result = resolveCameraSession(
                baseOrigin = baseOrigin,
                explicitUrl = normalizedUrl,
                explicitPath = explicitPath,
                preset = preset,
                authHeader = authHeader
            )

            _uiState.update {
                it.copy(
                    connectionState = result,
                    lastSnapshotBytes = null,
                    lastSnapshotSavedUri = null,
                    lastSnapshotFileName = null
                )
            }

            // If snapshot endpoint exists, automatically grab an initial live preview frame
            if (result.snapshotUrl != null) {
                fetchPreviewFrameInternal(result.snapshotUrl, authHeader)
            }
            result
        }.getOrElse { ex ->
            val msg = ex.message?.takeIf { it.isNotBlank() }
                ?: "Tidak dapat menghubungi kamera di $normalizedUrl. Pastikan ponsel terhubung ke Wi-Fi kamera."
            val err = CameraConnectionState.Error(msg)
            _uiState.update { it.copy(connectionState = err) }
            err
        }
    }

    private fun resolveCameraSession(
        baseOrigin: String,
        explicitUrl: String,
        explicitPath: String,
        preset: CameraProtocolPreset,
        authHeader: String?
    ): CameraConnectionState.Connected {
        val collectedFiles = mutableListOf<CameraMediaFile>()
        var detectedProtocol = preset.label
        var resolvedPreset = preset
        var snapshotUrl: String? = null
        var cameraName = "Kamera Wi-Fi (${URI(baseOrigin).host ?: baseOrigin})"

        // Case 0: Direct image/snapshot URL entered by user
        if (explicitPath.endsWith(".jpg", ignoreCase = true) ||
            explicitPath.endsWith(".jpeg", ignoreCase = true) ||
            explicitPath.endsWith("/capture", ignoreCase = true) ||
            explicitPath.endsWith("/shot.jpg", ignoreCase = true) ||
            explicitPath.endsWith("/snapshot.jpg", ignoreCase = true)
        ) {
            if (isImageEndpoint(explicitUrl, authHeader)) {
                snapshotUrl = explicitUrl
                resolvedPreset = CameraProtocolPreset.IP_SNAPSHOT
                detectedProtocol = "Kamera IP Snapshot"
            }
        }

        // Case 1: GoPro API
        if (preset == CameraProtocolPreset.GOPRO || preset == CameraProtocolPreset.AUTO) {
            val gpJson = httpGetText("$baseOrigin/gopro/media/list", authHeader)
                ?: httpGetText("$baseOrigin/gp/gpMediaList", authHeader)
            if (gpJson != null && gpJson.contains("\"media\"")) {
                collectedFiles.addAll(parseGoProMediaList(baseOrigin, gpJson))
                resolvedPreset = CameraProtocolPreset.GOPRO
                detectedProtocol = "GoPro OpenGoPro Wi-Fi"
                cameraName = "Kamera GoPro (${URI(baseOrigin).host})"
                // Check GoPro live snapshot/stream availability
                if (isImageEndpoint("$baseOrigin/gopro/camera/stream/start", authHeader)) {
                    snapshotUrl = "$baseOrigin/gopro/camera/stream/start"
                }
            }
        }

        // Case 2: Canon CCAPI
        if (collectedFiles.isEmpty() && (preset == CameraProtocolPreset.CANON_CCAPI || preset == CameraProtocolPreset.AUTO)) {
            val ccapiList = tryFetchCanonCcapiFiles(baseOrigin, authHeader)
            if (ccapiList.isNotEmpty()) {
                collectedFiles.addAll(ccapiList)
                resolvedPreset = CameraProtocolPreset.CANON_CCAPI
                detectedProtocol = "Canon CCAPI Wi-Fi"
                cameraName = "Kamera Canon (${URI(baseOrigin).host})"
            }
            if (snapshotUrl == null && isImageEndpoint("$baseOrigin/ccapi/ver100/shooting/liveview/flipdetail", authHeader)) {
                snapshotUrl = "$baseOrigin/ccapi/ver100/shooting/liveview/flipdetail"
            }
        }

        // Case 3: Generic / BOTsDrop JSON API
        if (collectedFiles.isEmpty() && preset == CameraProtocolPreset.AUTO) {
            val jsonResp = httpGetText("$baseOrigin/api/vault/files", authHeader)
                ?: if (explicitPath.endsWith(".json", ignoreCase = true)) httpGetText(explicitUrl, authHeader) else null
            if (jsonResp != null && jsonResp.contains("\"files\"")) {
                collectedFiles.addAll(parseGenericVaultJson(baseOrigin, jsonResp))
                runCatching {
                    val root = JSONObject(jsonResp)
                    val hostName = root.optString("hostDeviceName").trim()
                    if (hostName.isNotEmpty()) cameraName = hostName
                }
                detectedProtocol = "Server Media Wi-Fi"
            }
        }

        // Case 4: HTML Directory Index (/DCIM/, /SD/, explicit path, or root /)
        if (collectedFiles.isEmpty() &&
            (preset == CameraProtocolPreset.DASHCAM_HTTP || preset == CameraProtocolPreset.AUTO || preset == CameraProtocolPreset.SONY_REMOTE)
        ) {
            val pathsToCheck = buildList {
                if (explicitPath.isNotBlank() && explicitPath != "/") add(explicitUrl)
                DIRECTORY_CANDIDATE_PATHS.forEach { add("$baseOrigin$it") }
            }.distinct()

            for (dirUrl in pathsToCheck) {
                val html = httpGetText(dirUrl, authHeader) ?: continue
                if (html.contains("<a ", ignoreCase = true)) {
                    val parsed = parseHtmlDirectoryRecursive(
                        dirUrl = dirUrl,
                        html = html,
                        authHeader = authHeader,
                        maxSubFolders = 4
                    )
                    if (parsed.isNotEmpty()) {
                        collectedFiles.addAll(parsed)
                        if (preset == CameraProtocolPreset.AUTO) {
                            resolvedPreset = CameraProtocolPreset.DASHCAM_HTTP
                            detectedProtocol = "Folder HTTP Kamera"
                        }
                        break
                    }
                }
            }
        }

        // Case 5: Probe Snapshot Endpoints if none found yet
        if (snapshotUrl == null) {
            for (path in SNAPSHOT_CANDIDATE_PATHS) {
                val candidate = "$baseOrigin$path"
                if (isImageEndpoint(candidate, authHeader)) {
                    snapshotUrl = candidate
                    if (collectedFiles.isEmpty()) {
                        resolvedPreset = CameraProtocolPreset.IP_SNAPSHOT
                        detectedProtocol = "Kamera IP / Snapshot HTTP"
                    }
                    break
                }
            }
        }

        // Verify at least one endpoint responded if nothing was collected
        if (collectedFiles.isEmpty() && snapshotUrl == null) {
            val rootCheck = httpGetText(explicitUrl, authHeader)
                ?: httpGetText(baseOrigin, authHeader)
                ?: throw IllegalStateException("Kamera di $baseOrigin tidak merespons protokol HTTP/Wi-Fi yang didukung.")

            // Root responded with HTML/text even if no media files yet
            if (rootCheck.isBlank()) {
                throw IllegalStateException("Koneksi terbuka di $baseOrigin tetapi tidak ada daftar file atau snapshot.")
            }
        }

        val notice = when {
            collectedFiles.isNotEmpty() && snapshotUrl != null ->
                "Siap! ${collectedFiles.size} file kamera & pratinjau snapshot tersedia."
            collectedFiles.isNotEmpty() ->
                "${collectedFiles.size} file dari memori kamera siap diunduh dan dibagikan."
            snapshotUrl != null ->
                "Pratinjau kamera aktif. Tekan 'Ambil Foto' untuk menyimpan & membagikan gambar."
            else ->
                "Terhubung ke server kamera, belum ada file media ditemukan di direktori utama."
        }

        return CameraConnectionState.Connected(
            cameraName = cameraName,
            baseUrl = baseOrigin,
            protocolLabel = detectedProtocol,
            preset = resolvedPreset,
            snapshotUrl = snapshotUrl,
            files = collectedFiles.distinctBy { it.downloadUrl },
            authHeader = authHeader,
            statusNotice = notice
        )
    }

    fun refreshConnectedFiles() {
        val current = _uiState.value.connectionState as? CameraConnectionState.Connected ?: return
        scope.launch {
            _uiState.update {
                val st = it.connectionState as? CameraConnectionState.Connected ?: return@update it
                it.copy(connectionState = st.copy(isLoadingFiles = true))
            }
            runCatching {
                val refreshed = resolveCameraSession(
                    baseOrigin = current.baseUrl,
                    explicitUrl = current.baseUrl,
                    explicitPath = "/",
                    preset = current.preset,
                    authHeader = current.authHeader
                )
                // Preserve localSavedUri / isDownloaded state
                val previousByUrl = current.files.associateBy { it.downloadUrl }
                val merged = refreshed.files.map { item ->
                    val prev = previousByUrl[item.downloadUrl]
                    if (prev != null && prev.isDownloaded) {
                        item.copy(
                            isDownloaded = true,
                            localSavedUri = prev.localSavedUri,
                            localFilePath = prev.localFilePath
                        )
                    } else {
                        item
                    }
                }
                _uiState.update {
                    it.copy(connectionState = refreshed.copy(files = merged, isLoadingFiles = false))
                }
            }.onFailure {
                _uiState.update {
                    val st = it.connectionState as? CameraConnectionState.Connected ?: return@update it
                    it.copy(
                        connectionState = st.copy(
                            isLoadingFiles = false,
                            statusNotice = "Gagal memuat ulang daftar file kamera."
                        )
                    )
                }
            }
        }
    }

    fun refreshLivePreview() {
        val connected = _uiState.value.connectionState as? CameraConnectionState.Connected ?: return
        val snapUrl = connected.snapshotUrl ?: return
        scope.launch {
            fetchPreviewFrameInternal(snapUrl, connected.authHeader)
        }
    }

    private fun fetchPreviewFrameInternal(snapshotUrl: String, authHeader: String?) {
        val bytes = httpGetBytes(snapshotUrl, authHeader, timeoutMs = 4_500) ?: return
        if (bytes.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    lastSnapshotBytes = bytes,
                    lastSnapshotCapturedAtMs = System.currentTimeMillis()
                )
            }
        }
    }

    suspend fun captureAndSaveSnapshot(saveToDownloads: Boolean = true): CameraMediaFile? = withContext(Dispatchers.IO) {
        val connected = _uiState.value.connectionState as? CameraConnectionState.Connected ?: return@withContext null

        _uiState.update {
            val st = it.connectionState as? CameraConnectionState.Connected ?: return@update it
            it.copy(connectionState = st.copy(isCapturingSnapshot = true))
        }

        return@withContext try {
            // For GoPro, trigger shutter if no direct snapshot URL
            if (connected.preset == CameraProtocolPreset.GOPRO && connected.snapshotUrl == null) {
                httpGetText("${connected.baseUrl}/gopro/camera/shutter/start", connected.authHeader, timeoutMs = 2000)
                refreshConnectedFiles()
                return@withContext null
            }

            val snapUrl = connected.snapshotUrl ?: return@withContext null
            val bytes = httpGetBytes(snapUrl, connected.authHeader, timeoutMs = 6000)
                ?: return@withContext null
            if (bytes.isEmpty()) return@withContext null

            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = "CAM_BOTsDrop_$stamp.jpg"
            val savedResult = saveBytesToDeviceStorage(
                fileName = fileName,
                mimeType = "image/jpeg",
                bytes = bytes,
                saveToDownloads = saveToDownloads
            )

            val sha256 = sha256Hex(bytes)
            historyRepository?.insert(
                TransferRecordEntity(
                    fileName = fileName,
                    fileSizeBytes = bytes.size.toLong(),
                    mimeType = "image/jpeg",
                    direction = TransferDirection.RECEIVED.name,
                    peerDeviceName = connected.cameraName,
                    status = TransferStatus.COMPLETED.name,
                    sha256Hash = sha256,
                    encryptionCipher = "Wi-Fi Kamera HTTP",
                    averageSpeedBytesPerSec = bytes.size.toLong(),
                    localUri = savedResult.first?.toString()
                )
            )

            val newFile = CameraMediaFile(
                id = "snap_${System.currentTimeMillis()}",
                name = fileName,
                downloadUrl = snapUrl,
                thumbnailUrl = snapUrl,
                sizeBytes = bytes.size.toLong(),
                mimeType = "image/jpeg",
                folderName = "Jepretan Kamera Wi-Fi",
                isImage = true,
                isDownloaded = true,
                localSavedUri = savedResult.first,
                localFilePath = savedResult.second
            )

            _uiState.update { state ->
                val cur = state.connectionState as? CameraConnectionState.Connected
                val updatedConn = cur?.copy(
                    isCapturingSnapshot = false,
                    files = listOf(newFile) + cur.files,
                    statusNotice = "Foto $fileName berhasil diambil & siap dibagikan!"
                ) ?: state.connectionState
                state.copy(
                    connectionState = updatedConn,
                    lastSnapshotBytes = bytes,
                    lastSnapshotSavedUri = savedResult.first,
                    lastSnapshotFileName = fileName,
                    lastSnapshotCapturedAtMs = System.currentTimeMillis()
                )
            }
            newFile
        } finally {
            _uiState.update { state ->
                val cur = state.connectionState as? CameraConnectionState.Connected ?: return@update state
                state.copy(connectionState = cur.copy(isCapturingSnapshot = false))
            }
        }
    }

    suspend fun downloadCameraFile(
        file: CameraMediaFile,
        saveToDownloads: Boolean = true
    ): CameraMediaFile? = withContext(Dispatchers.IO) {
        if (file.isDownloaded && file.localSavedUri != null) {
            return@withContext file
        }
        val connected = _uiState.value.connectionState as? CameraConnectionState.Connected
        val authHeader = connected?.authHeader

        _uiState.update {
            it.copy(downloadingFileIds = it.downloadingFileIds + (file.id to 0))
        }

        val startNs = System.nanoTime()
        return@withContext runCatching {
            val conn = (URL(file.downloadUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                instanceFollowRedirects = true
                if (!authHeader.isNullOrBlank()) {
                    setRequestProperty("Authorization", authHeader)
                }
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                conn.disconnect()
                throw IllegalStateException("HTTP $code saat mengunduh ${file.name}")
            }

            val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: file.sizeBytes
            val digest = MessageDigest.getInstance("SHA-256")
            val tempFile = File(cameraCacheDir, "tmp_${UUID.randomUUID()}_${sanitizeFileName(file.name)}")

            conn.inputStream.use { input ->
                FileOutputStream(tempFile).use { fos ->
                    val buffer = ByteArray(CHUNK_SIZE)
                    var downloaded = 0L
                    var lastReportPct = -1
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        fos.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        downloaded += read
                        if (totalBytes > 0L) {
                            val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            if (pct != lastReportPct && (pct % 5 == 0 || pct == 100)) {
                                lastReportPct = pct
                                _uiState.update {
                                    it.copy(downloadingFileIds = it.downloadingFileIds + (file.id to pct))
                                }
                            }
                        }
                    }
                }
            }
            conn.disconnect()

            val elapsedSec = ((System.nanoTime() - startNs).coerceAtLeast(1L)) / 1_000_000_000.0
            val actualSize = tempFile.length()
            val speedBps = (actualSize / elapsedSec).toLong().coerceAtLeast(0L)
            val sha256 = digest.digest().joinToString("") { "%02x".format(it) }

            val finalSaved = persistDownloadedFile(
                sourceTempFile = tempFile,
                fileName = file.name,
                mimeType = file.mimeType,
                saveToDownloads = saveToDownloads
            )

            historyRepository?.insert(
                TransferRecordEntity(
                    fileName = file.name,
                    fileSizeBytes = actualSize,
                    mimeType = file.mimeType,
                    direction = TransferDirection.RECEIVED.name,
                    peerDeviceName = connected?.cameraName ?: "Kamera Wi-Fi",
                    status = TransferStatus.COMPLETED.name,
                    sha256Hash = sha256,
                    encryptionCipher = "Wi-Fi Kamera HTTP",
                    averageSpeedBytesPerSec = speedBps,
                    localUri = finalSaved.first?.toString()
                )
            )

            val updatedFile = file.copy(
                sizeBytes = if (actualSize > 0L) actualSize else file.sizeBytes,
                isDownloaded = true,
                localSavedUri = finalSaved.first,
                localFilePath = finalSaved.second
            )

            _uiState.update { state ->
                val cur = state.connectionState as? CameraConnectionState.Connected
                val updatedFiles = cur?.files?.map { if (it.id == file.id) updatedFile else it }
                state.copy(
                    downloadingFileIds = state.downloadingFileIds - file.id,
                    connectionState = if (cur != null && updatedFiles != null) {
                        cur.copy(files = updatedFiles)
                    } else {
                        state.connectionState
                    }
                )
            }
            updatedFile
        }.getOrElse {
            _uiState.update { state ->
                val cur = state.connectionState as? CameraConnectionState.Connected
                state.copy(
                    downloadingFileIds = state.downloadingFileIds - file.id,
                    connectionState = cur?.copy(
                        statusNotice = "Gagal mengunduh ${file.name}: ${it.message}"
                    ) ?: state.connectionState
                )
            }
            null
        }
    }

    fun disconnectCamera() {
        releaseWifiNetworkBinding()
        _uiState.update {
            it.copy(
                connectionState = CameraConnectionState.Idle,
                wifiBindingMessage = null,
                downloadingFileIds = emptyMap(),
                lastSnapshotBytes = null,
                lastSnapshotSavedUri = null,
                lastSnapshotFileName = null
            )
        }
    }

    fun dismissError() {
        if (_uiState.value.connectionState is CameraConnectionState.Error) {
            _uiState.update { it.copy(connectionState = CameraConnectionState.Idle) }
        }
    }

    // =========================================================================
    // Protocol Parsers (GoPro, Canon CCAPI, Generic JSON, HTML Directory Index)
    // =========================================================================

    internal fun parseGoProMediaList(baseOrigin: String, jsonText: String): List<CameraMediaFile> {
        val result = mutableListOf<CameraMediaFile>()
        runCatching {
            val root = JSONObject(jsonText)
            val mediaArray = root.optJSONArray("media") ?: return result
            for (i in 0 until mediaArray.length()) {
                val dirObj = mediaArray.getJSONObject(i)
                val dirName = dirObj.optString("d", "100GOPRO")
                val filesArray = dirObj.optJSONArray("fs") ?: continue
                for (j in 0 until filesArray.length()) {
                    val fObj = filesArray.getJSONObject(j)
                    val fileName = fObj.optString("n").trim()
                    if (fileName.isBlank()) continue
                    val sizeBytes = fObj.optString("s").toLongOrNull() ?: fObj.optLong("s", 0L)
                    val downloadUrl = "$baseOrigin/videos/DCIM/$dirName/$fileName"
                    val thumbUrl = "$baseOrigin/gopro/media/thumbnail?path=$dirName/$fileName"
                    result.add(buildMediaFile(fileName, downloadUrl, thumbUrl, sizeBytes, dirName))
                }
            }
        }
        return result
    }

    internal fun parseCanonCcapiContents(baseOrigin: String, jsonText: String): List<CameraMediaFile> {
        val result = mutableListOf<CameraMediaFile>()
        runCatching {
            val root = JSONObject(jsonText)
            val urls = root.optJSONArray("url") ?: root.optJSONArray("path") ?: return result
            for (i in 0 until urls.length()) {
                val rawItem = urls.getString(i).trim()
                if (rawItem.isBlank()) continue
                val fullUrl = resolveUrl(baseOrigin, rawItem)
                val fileName = fullUrl.substringAfterLast('/').substringBefore('?').ifBlank { "CANON_$i.JPG" }
                val lower = fileName.lowercase(Locale.US)
                if (lower.contains('.')) {
                    result.add(buildMediaFile(fileName, fullUrl, fullUrl, 0L, "Canon CCAPI"))
                }
            }
        }
        return result
    }

    private fun tryFetchCanonCcapiFiles(baseOrigin: String, authHeader: String?): List<CameraMediaFile> {
        val rootJson = httpGetText("$baseOrigin/ccapi/ver100/contents", authHeader) ?: return emptyList()
        val result = mutableListOf<CameraMediaFile>()
        runCatching {
            val root = JSONObject(rootJson)
            val storages = root.optJSONArray("url") ?: root.optJSONArray("path") ?: JSONArray()
            for (i in 0 until storages.length()) {
                val storageUrl = resolveUrl(baseOrigin, storages.getString(i))
                val folderJson = httpGetText(storageUrl, authHeader) ?: continue
                val fObj = JSONObject(folderJson)
                val folders = fObj.optJSONArray("url") ?: fObj.optJSONArray("path") ?: continue
                for (j in 0 until minOf(folders.length(), 4)) {
                    val dirUrl = resolveUrl(baseOrigin, folders.getString(j))
                    val dirJson = httpGetText(dirUrl, authHeader) ?: continue
                    result.addAll(parseCanonCcapiContents(baseOrigin, dirJson))
                }
            }
        }
        if (result.isEmpty()) {
            result.addAll(parseCanonCcapiContents(baseOrigin, rootJson))
        }
        return result
    }

    internal fun parseGenericVaultJson(baseOrigin: String, jsonText: String): List<CameraMediaFile> {
        val result = mutableListOf<CameraMediaFile>()
        runCatching {
            val root = JSONObject(jsonText)
            val filesArray = root.optJSONArray("files") ?: return result
            for (i in 0 until filesArray.length()) {
                val obj = filesArray.getJSONObject(i)
                val name = obj.optString("name").trim()
                if (name.isBlank()) continue
                val rawDl = obj.optString("downloadUrl").ifBlank { obj.optString("rawUrl") }
                val rawPreview = obj.optString("previewUrl").ifBlank { obj.optString("thumbnailUrl") }
                if (rawDl.isBlank()) continue
                val dlUrl = resolveUrl(baseOrigin, rawDl)
                val thumbUrl = if (rawPreview.isNotBlank()) resolveUrl(baseOrigin, rawPreview) else null
                val sizeBytes = obj.optLong("sizeBytes", 0L)
                val folder = obj.optString("folderCategory", "Kamera Wi-Fi")
                result.add(buildMediaFile(name, dlUrl, thumbUrl, sizeBytes, folder))
            }
        }
        return result
    }

    private fun parseHtmlDirectoryRecursive(
        dirUrl: String,
        html: String,
        authHeader: String?,
        maxSubFolders: Int
    ): List<CameraMediaFile> {
        val links = extractHtmlLinks(dirUrl, html)
        val files = mutableListOf<CameraMediaFile>()
        val subDirs = mutableListOf<String>()

        val dirFolderName = runCatching {
            URI(dirUrl).path.trimEnd('/').substringAfterLast('/').ifBlank { "Kamera Wi-Fi" }
        }.getOrDefault("Kamera Wi-Fi")

        for ((href, label) in links) {
            val cleanHref = href.substringBefore('#')
            if (cleanHref.isBlank() || cleanHref.startsWith("?") || cleanHref.startsWith("javascript:", true)) continue
            if (cleanHref == "../" || cleanHref == ".." || cleanHref == "/" || label.contains("Parent Directory", true)) continue

            val resolved = resolveUrl(dirUrl, cleanHref)
            val name = label.replace(Regex("<[^>]*>"), "").trim()
                .ifBlank { resolved.trimEnd('/').substringAfterLast('/').substringBefore('?') }

            if (resolved.endsWith("/") && !resolved.equals(dirUrl, ignoreCase = true)) {
                if (subDirs.size < maxSubFolders && resolved.startsWith(dirUrl.substringBeforeLast('/') + "/", ignoreCase = true)) {
                    subDirs.add(resolved)
                }
            } else if (isSupportedMediaFileName(resolved.substringBefore('?')) || isSupportedMediaFileName(name)) {
                val fileName = resolved.substringAfterLast('/').substringBefore('?').ifBlank { name }
                val thumb = if (isImageFileName(fileName)) resolved else null
                files.add(buildMediaFile(fileName, resolved, thumb, 0L, dirFolderName))
            }
        }

        // Crawl 1 level of camera subfolders (e.g., /DCIM/100MEDIA/, /DCIM/100CANON/)
        for (subDir in subDirs) {
            val subHtml = httpGetText(subDir, authHeader, timeoutMs = 1500) ?: continue
            val subLinks = extractHtmlLinks(subDir, subHtml)
            val subFolderName = subDir.trimEnd('/').substringAfterLast('/').ifBlank { dirFolderName }
            for ((href, label) in subLinks) {
                val cleanHref = href.substringBefore('#')
                if (cleanHref.isBlank() || cleanHref.startsWith("?") || cleanHref == "../" || cleanHref == "..") continue
                val resolved = resolveUrl(subDir, cleanHref)
                if (resolved.endsWith("/")) continue
                val fileName = resolved.substringAfterLast('/').substringBefore('?')
                    .ifBlank { label.replace(Regex("<[^>]*>"), "").trim() }
                if (isSupportedMediaFileName(fileName)) {
                    val thumb = if (isImageFileName(fileName)) resolved else null
                    files.add(buildMediaFile(fileName, resolved, thumb, 0L, subFolderName))
                }
            }
        }
        return files
    }

    internal fun extractHtmlLinks(baseUrl: String, html: String): List<Pair<String, String>> {
        val list = mutableListOf<Pair<String, String>>()
        val matcher = HREF_PATTERN.matcher(html)
        while (matcher.find()) {
            val href = matcher.group(1)?.trim().orEmpty()
            val label = matcher.group(2)?.trim().orEmpty()
            if (href.isNotBlank()) {
                list.add(href to label)
            }
        }
        return list
    }

    private fun buildMediaFile(
        name: String,
        downloadUrl: String,
        thumbnailUrl: String?,
        sizeBytes: Long,
        folderName: String
    ): CameraMediaFile {
        val mime = inferMimeType(name)
        val lower = name.lowercase(Locale.US)
        val isImage = mime.startsWith("image/") || isImageFileName(lower)
        val isVideo = mime.startsWith("video/") || isVideoFileName(lower)
        val isAudio = mime.startsWith("audio/") || lower.endsWith(".mp3") || lower.endsWith(".wav") || lower.endsWith(".m4a")
        return CameraMediaFile(
            id = UUID.nameUUIDFromBytes(downloadUrl.toByteArray(Charsets.UTF_8)).toString(),
            name = name,
            downloadUrl = downloadUrl,
            thumbnailUrl = thumbnailUrl,
            sizeBytes = sizeBytes,
            mimeType = mime,
            folderName = folderName,
            isImage = isImage,
            isVideo = isVideo,
            isAudio = isAudio
        )
    }

    // =========================================================================
    // Storage & Networking Helpers
    // =========================================================================

    private fun saveBytesToDeviceStorage(
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        saveToDownloads: Boolean
    ): Pair<Uri?, String?> {
        val safeName = sanitizeFileName(fileName)
        if (saveToDownloads && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/BOTsDrop")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = runCatching { resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) }.getOrNull()
            if (uri != null) {
                runCatching {
                    resolver.openOutputStream(uri)?.use { it.write(bytes) }
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    return uri to null
                }
            }
        }

        val destDir = if (saveToDownloads) {
            File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "BOTsDrop").apply { mkdirs() }
        } else {
            cameraCacheDir
        }
        val destFile = resolveUniqueFile(destDir, safeName)
        FileOutputStream(destFile).use { it.write(bytes) }
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", destFile)
        }.getOrElse { Uri.fromFile(destFile) }
        return uri to destFile.absolutePath
    }

    private fun persistDownloadedFile(
        sourceTempFile: File,
        fileName: String,
        mimeType: String,
        saveToDownloads: Boolean
    ): Pair<Uri?, String?> {
        val safeName = sanitizeFileName(fileName)
        if (saveToDownloads && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/BOTsDrop")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = runCatching { resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) }.getOrNull()
            if (uri != null) {
                val copied = runCatching {
                    resolver.openOutputStream(uri)?.use { out ->
                        sourceTempFile.inputStream().use { input -> input.copyTo(out) }
                    }
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    true
                }.getOrDefault(false)
                if (copied) {
                    sourceTempFile.delete()
                    return uri to null
                }
            }
        }

        val destDir = if (saveToDownloads) {
            File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "BOTsDrop").apply { mkdirs() }
        } else {
            cameraCacheDir
        }
        val destFile = resolveUniqueFile(destDir, safeName)
        if (!sourceTempFile.renameTo(destFile)) {
            sourceTempFile.copyTo(destFile, overwrite = true)
            sourceTempFile.delete()
        }
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", destFile)
        }.getOrElse { Uri.fromFile(destFile) }
        return uri to destFile.absolutePath
    }

    private fun resolveUniqueFile(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val dotIdx = name.lastIndexOf('.')
        val base = if (dotIdx > 0) name.substring(0, dotIdx) else name
        val ext = if (dotIdx > 0) name.substring(dotIdx) else ""
        var counter = 1
        while (candidate.exists()) {
            candidate = File(dir, "${base}_($counter)$ext")
            counter++
        }
        return candidate
    }

    private fun resolveWifiGatewayIp(): String? {
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val network = cm?.activeNetwork
            val caps = cm?.getNetworkCapabilities(network)
            if (network != null && caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                val lp = cm.getLinkProperties(network)
                val gw = lp?.routes
                    ?.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
                    ?.gateway?.hostAddress
                if (!gw.isNullOrBlank() && gw != "0.0.0.0") return gw
            }
        }
        @Suppress("DEPRECATION")
        return runCatching {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val gwInt = wm?.dhcpInfo?.gateway ?: 0
            if (gwInt == 0) null
            else String.format(
                Locale.US,
                "%d.%d.%d.%d",
                gwInt and 0xff,
                gwInt shr 8 and 0xff,
                gwInt shr 16 and 0xff,
                gwInt shr 24 and 0xff
            )
        }.getOrNull()
    }

    private fun normalizeCameraUrl(raw: String, preset: CameraProtocolPreset): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        val withScheme = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else {
            "http://$trimmed"
        }
        val uri = runCatching { URI(withScheme) }.getOrNull() ?: return withScheme
        val hasExplicitPort = uri.port > 0
        return if (!hasExplicitPort && preset.defaultPort != 80 && uri.host != null) {
            val path = uri.rawPath.orEmpty()
            val query = uri.rawQuery?.let { "?$it" }.orEmpty()
            "${uri.scheme}://${uri.host}:${preset.defaultPort}$path$query"
        } else {
            withScheme
        }
    }

    private fun buildBaseOrigin(uri: URI): String {
        val scheme = uri.scheme ?: "http"
        val host = uri.host ?: return uri.toString().trimEnd('/')
        val portPart = if (uri.port > 0) ":${uri.port}" else ""
        return "$scheme://$host$portPart"
    }

    private fun resolveUrl(baseUrl: String, relativeOrAbsolute: String): String {
        if (relativeOrAbsolute.startsWith("http://", true) || relativeOrAbsolute.startsWith("https://", true)) {
            return relativeOrAbsolute
        }
        return runCatching { URL(URL(baseUrl), relativeOrAbsolute).toString() }
            .getOrDefault("${baseUrl.trimEnd('/')}/${relativeOrAbsolute.trimStart('/')}")
    }

    private fun buildBasicAuthHeader(username: String, password: String): String? {
        if (username.isBlank() && password.isBlank()) return null
        val token = Base64.encodeToString("$username:$password".toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        return "Basic $token"
    }

    private fun httpGetText(url: String, authHeader: String? = null, timeoutMs: Int = CONNECT_TIMEOUT_MS): String? {
        return runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs + 1_500
                requestMethod = "GET"
                instanceFollowRedirects = true
                if (!authHeader.isNullOrBlank()) setRequestProperty("Authorization", authHeader)
            }
            val code = conn.responseCode
            val text = if (code in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                null
            }
            conn.disconnect()
            text
        }.getOrNull()
    }

    private fun httpGetBytes(url: String, authHeader: String? = null, timeoutMs: Int = CONNECT_TIMEOUT_MS): ByteArray? {
        return runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs + 2_000
                requestMethod = "GET"
                instanceFollowRedirects = true
                if (!authHeader.isNullOrBlank()) setRequestProperty("Authorization", authHeader)
            }
            val code = conn.responseCode
            val bytes = if (code in 200..299) {
                conn.inputStream.use { readLimitedBytes(it, 12 * 1024 * 1024) }
            } else {
                null
            }
            conn.disconnect()
            bytes
        }.getOrNull()
    }

    private fun isImageEndpoint(url: String, authHeader: String? = null): Boolean {
        return runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 1_200
                readTimeout = 2_000
                requestMethod = "GET"
                instanceFollowRedirects = true
                if (!authHeader.isNullOrBlank()) setRequestProperty("Authorization", authHeader)
            }
            val code = conn.responseCode
            val contentType = conn.contentType?.lowercase(Locale.US).orEmpty()
            val ok = if (code in 200..299) {
                if (contentType.startsWith("image/") || contentType.contains("multipart/x-mixed-replace")) {
                    true
                } else {
                    val header = ByteArray(4)
                    val read = conn.inputStream.read(header)
                    read >= 2 && (
                        (header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte()) || // JPEG
                            (header[0] == 0x89.toByte() && header[1] == 0x50.toByte()) // PNG
                        )
                }
            } else {
                false
            }
            conn.disconnect()
            ok
        }.getOrDefault(false)
    }

    private fun readLimitedBytes(input: InputStream, maxBytes: Int): ByteArray {
        val baos = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (total < maxBytes) {
            val read = input.read(buf, 0, minOf(buf.size, maxBytes - total))
            if (read <= 0) break
            baos.write(buf, 0, read)
            total += read
        }
        return baos.toByteArray()
    }

    private fun isImageFileName(name: String): Boolean {
        val lower = name.lowercase(Locale.US)
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") ||
            lower.endsWith(".webp") || lower.endsWith(".heic") || lower.endsWith(".dng") ||
            lower.endsWith(".cr2") || lower.endsWith(".cr3") || lower.endsWith(".arw") ||
            lower.endsWith(".nef") || lower.endsWith(".raf")
    }

    private fun isVideoFileName(name: String): Boolean {
        val lower = name.lowercase(Locale.US)
        return lower.endsWith(".mp4") || lower.endsWith(".mov") || lower.endsWith(".avi") ||
            lower.endsWith(".mkv") || lower.endsWith(".webm") || lower.endsWith(".3gp") ||
            lower.endsWith(".lrv") || lower.endsWith(".thm")
    }

    private fun isSupportedMediaFileName(name: String): Boolean {
        val lower = name.lowercase(Locale.US)
        return isImageFileName(lower) || isVideoFileName(lower) ||
            lower.endsWith(".mp3") || lower.endsWith(".wav") || lower.endsWith(".m4a") ||
            lower.endsWith(".pdf") || lower.endsWith(".zip") || lower.endsWith(".txt")
    }

    private fun inferMimeType(name: String): String {
        val lower = name.lowercase(Locale.US)
        return when {
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
            lower.endsWith(".png") -> "image/png"
            lower.endsWith(".webp") -> "image/webp"
            lower.endsWith(".mp4") || lower.endsWith(".lrv") -> "video/mp4"
            lower.endsWith(".mov") -> "video/quicktime"
            lower.endsWith(".mkv") -> "video/x-matroska"
            lower.endsWith(".avi") -> "video/x-msvideo"
            lower.endsWith(".mp3") -> "audio/mpeg"
            lower.endsWith(".wav") -> "audio/wav"
            lower.endsWith(".m4a") -> "audio/mp4"
            lower.endsWith(".pdf") -> "application/pdf"
            lower.endsWith(".zip") -> "application/zip"
            else -> "application/octet-stream"
        }
    }

    private fun sanitizeFileName(name: String): String {
        return name.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "camera_file" }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun shutdown() {
        releaseWifiNetworkBinding()
        scope.cancel()
    }
}
