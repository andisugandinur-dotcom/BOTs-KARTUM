package com.example.core.network

import android.content.Context
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

class DeviceTelemetryManager(
    private val context: Context
) {
    private val cacheFile = File(context.filesDir, "device_fleet_cache.json")
    private val knownPeers = ConcurrentHashMap<String, BotsDropDeviceTelemetry>()

    private val _localTelemetry = MutableStateFlow<BotsDropDeviceTelemetry?>(null)
    val localTelemetry: StateFlow<BotsDropDeviceTelemetry?> = _localTelemetry.asStateFlow()

    private val _fleetSnapshot = MutableStateFlow(LiveFleetSnapshot())
    val fleetSnapshot: StateFlow<LiveFleetSnapshot> = _fleetSnapshot.asStateFlow()

    private val lanDiscovery = LanPresenceDiscovery(
        localDeviceProvider = {
            if (isSharingEnabled) _localTelemetry.value else null
        },
        onPeerBeaconReceived = { peer ->
            registerOrUpdatePeer(peer)
        }
    )

    @Volatile
    var isSharingEnabled: Boolean = true

    @Volatile
    private var cachedPublicIp: String = ""
    @Volatile
    private var cachedIpCity: String = ""
    @Volatile
    private var cachedIpRegion: String = ""
    @Volatile
    private var cachedIpCountry: String = ""
    @Volatile
    private var cachedIpLat: Double? = null
    @Volatile
    private var cachedIpLon: Double? = null
    @Volatile
    private var lastPublicIpLookupMs: Long = 0L

    init {
        loadPeersFromDisk()
    }

    fun startAutoDiscovery() {
        lanDiscovery.start()
    }

    fun stopAutoDiscovery() {
        lanDiscovery.stop()
    }

    fun shutdown() {
        lanDiscovery.shutdown()
    }

    suspend fun refreshLocalTelemetry(
        deviceId: String,
        userName: String,
        deviceAlias: String,
        wifiDirectGroupIp: String? = null,
        wifiDirectActive: Boolean = false,
        connectedPeersCount: Int = 0,
        isVaultHosting: Boolean = false,
        vaultUrl: String = "",
        vaultFileCount: Int = 0,
        locationSharingEnabled: Boolean = true,
        forcePublicIpLookup: Boolean = false
    ): BotsDropDeviceTelemetry = withContext(Dispatchers.IO) {
        val ipInfo = DeviceIpResolver.resolve(
            context = context,
            wifiDirectGroupIp = wifiDirectGroupIp,
            wifiDirectActive = wifiDirectActive
        )

        val now = System.currentTimeMillis()
        val shouldQueryPublic = ipInfo.isNetworkConnected && (
            forcePublicIpLookup ||
                cachedPublicIp.isBlank() ||
                (now - lastPublicIpLookupMs) > PUBLIC_IP_CACHE_TTL_MS
            )

        if (shouldQueryPublic) {
            fetchPublicIpAndGeo()
            lastPublicIpLookupMs = now
        } else if (!ipInfo.isNetworkConnected) {
            cachedPublicIp = ""
        }

        val city = if (locationSharingEnabled) cachedIpCity else ""
        val region = if (locationSharingEnabled) cachedIpRegion else ""
        val country = if (locationSharingEnabled) cachedIpCountry else ""
        val latitude = if (locationSharingEnabled) cachedIpLat else null
        val longitude = if (locationSharingEnabled) cachedIpLon else null
        val locationSource = when {
            !locationSharingEnabled -> "Privasi lokasi nonaktif"
            cachedIpCity.isNotBlank() || cachedIpCountry.isNotBlank() -> "Jaringan IP Otomatis (Tanpa Izin)"
            ipInfo.isNetworkConnected -> "Jaringan Lokal Aktif (Tanpa Izin)"
            else -> "Offline (Menunggu Jaringan)"
        }

        val resolvedVaultUrl = when {
            isVaultHosting && vaultUrl.isNotBlank() -> vaultUrl
            ipInfo.hasValidIp -> "http://${ipInfo.primaryIpv4}:8080"
            !ipInfo.wifiDirectGroupIp.isNullOrBlank() -> "http://${ipInfo.wifiDirectGroupIp}:8080"
            else -> ""
        }

        val telemetry = BotsDropDeviceTelemetry(
            deviceId = deviceId,
            userName = userName.trim(),
            deviceAlias = deviceAlias.trim().ifBlank { Build.MODEL ?: "Perangkat Android" },
            deviceModel = listOfNotNull(
                Build.MANUFACTURER?.takeIf { it.isNotBlank() },
                Build.MODEL?.takeIf { it.isNotBlank() }
            ).distinct().joinToString(" ").ifBlank { "Android" },
            androidVersion = "Android ${Build.VERSION.RELEASE ?: Build.VERSION.SDK_INT}",
            appVersion = resolveAppVersionName(),
            localIpv4 = ipInfo.primaryIpv4,
            wifiDirectIp = ipInfo.wifiDirectGroupIp.orEmpty(),
            ipv6Address = ipInfo.ipv6Address.orEmpty(),
            publicIp = cachedPublicIp,
            networkType = ipInfo.networkTypeLabel,
            interfaces = ipInfo.interfaces,
            city = city,
            region = region,
            country = country,
            latitude = latitude,
            longitude = longitude,
            locationSource = locationSource,
            vaultUrl = resolvedVaultUrl,
            isVaultHosting = isVaultHosting,
            vaultFileCount = vaultFileCount,
            connectedPeersCount = connectedPeersCount,
            online = true,
            lastSeenMs = now,
            isLocalDevice = true
        )

        _localTelemetry.value = telemetry
        rebuildSnapshot(local = telemetry)
        if (isSharingEnabled && ipInfo.isNetworkConnected) {
            lanDiscovery.broadcastNow()
        }
        telemetry
    }

    fun getLocalTelemetrySnapshot(
        shareTelemetryEnabled: Boolean = true,
        locationSharingEnabled: Boolean = true
    ): BotsDropDeviceTelemetry? {
        val current = _localTelemetry.value ?: return null
        if (!shareTelemetryEnabled) return null
        return if (locationSharingEnabled) {
            current
        } else {
            current.copy(
                city = "",
                region = "",
                country = "",
                latitude = null,
                longitude = null,
                locationSource = "Privasi lokasi nonaktif"
            )
        }
    }

    fun registerOrUpdatePeer(peer: BotsDropDeviceTelemetry): LiveFleetSnapshot {
        val localId = _localTelemetry.value?.deviceId
        if (peer.deviceId.isBlank() || peer.deviceId == localId) {
            return _fleetSnapshot.value
        }
        knownPeers[peer.deviceId] = peer.copy(
            isLocalDevice = false,
            online = true,
            lastSeenMs = System.currentTimeMillis()
        )
        persistPeersToDisk()
        return rebuildSnapshot()
    }

    fun removePeer(deviceId: String): LiveFleetSnapshot {
        knownPeers.remove(deviceId)
        persistPeersToDisk()
        return rebuildSnapshot()
    }

    fun buildLiveFleetSnapshot(
        hostDeviceName: String = "",
        includeLocalIfSharing: Boolean = true
    ): LiveFleetSnapshot {
        val local = if (includeLocalIfSharing) _localTelemetry.value else null
        return rebuildSnapshot(
            local = local,
            overrideHostName = hostDeviceName.takeIf { it.isNotBlank() }
        )
    }

    suspend fun fetchTelemetryFromPeer(rawBaseUrl: String): BotsDropDeviceTelemetry? = withContext(Dispatchers.IO) {
        val baseUrl = formatBaseUrl(rawBaseUrl)
        var fetchedTelemetry: BotsDropDeviceTelemetry? = null
        runCatching {
            val conn = (URL("$baseUrl/api/device/telemetry").openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode == 200) {
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val json = JSONObject(body)
                val parsed = BotsDropDeviceTelemetry.fromJsonObject(json, isLocalDevice = false)
                if (parsed != null) {
                    fetchedTelemetry = parsed
                    registerOrUpdatePeer(parsed)
                }
            }
            conn.disconnect()
        }

        runCatching {
            val conn = (URL("$baseUrl/api/devices/live").openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode == 200) {
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val snapshot = LiveFleetSnapshot.fromJsonObject(
                    obj = JSONObject(body),
                    localDeviceId = _localTelemetry.value?.deviceId.orEmpty()
                )
                snapshot.devices.forEach { dev ->
                    if (dev.deviceId != _localTelemetry.value?.deviceId) {
                        knownPeers[dev.deviceId] = dev.copy(isLocalDevice = false)
                    }
                }
                persistPeersToDisk()
                rebuildSnapshot()
            }
            conn.disconnect()
        }

        fetchedTelemetry
    }

    suspend fun pushHeartbeatToServer(
        rawTargetUrl: String,
        local: BotsDropDeviceTelemetry
    ): Boolean = withContext(Dispatchers.IO) {
        val baseUrl = formatBaseUrl(rawTargetUrl)
        runCatching {
            val payloadBytes = local.toJsonObject().toString().toByteArray(Charsets.UTF_8)
            val conn = (URL("$baseUrl/api/devices/heartbeat").openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
                setFixedLengthStreamingMode(payloadBytes.size)
            }
            conn.outputStream.use { it.write(payloadBytes) }
            val code = conn.responseCode
            conn.disconnect()
            code in 200..299
        }.getOrDefault(false)
    }

    suspend fun syncWithRelayServer(
        rawRelayUrl: String,
        local: BotsDropDeviceTelemetry
    ): LiveFleetSnapshot? = withContext(Dispatchers.IO) {
        val baseUrl = formatBaseUrl(rawRelayUrl)
        if (baseUrl.isBlank()) return@withContext null

        pushHeartbeatToServer(baseUrl, local)

        runCatching {
            val conn = (URL("$baseUrl/api/devices/live").openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode == 200) {
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                conn.disconnect()
                val remoteFleet = LiveFleetSnapshot.fromJsonObject(
                    obj = JSONObject(body),
                    localDeviceId = local.deviceId
                )
                remoteFleet.devices.forEach { dev ->
                    if (dev.deviceId != local.deviceId) {
                        knownPeers[dev.deviceId] = dev.copy(isLocalDevice = false)
                    }
                }
                persistPeersToDisk()
                return@withContext rebuildSnapshot(local = local)
            }
            conn.disconnect()
            null
        }.getOrNull()
    }

    private fun rebuildSnapshot(
        local: BotsDropDeviceTelemetry? = _localTelemetry.value,
        overrideHostName: String? = null
    ): LiveFleetSnapshot {
        val list = mutableListOf<BotsDropDeviceTelemetry>()
        if (local != null) list.add(local)
        val localId = local?.deviceId
        knownPeers.values.forEach { peer ->
            if (peer.deviceId != localId) {
                list.add(peer)
            }
        }
        val snapshot = LiveFleetSnapshot.fromDevices(
            serverDeviceId = local?.deviceId.orEmpty(),
            hostDeviceName = overrideHostName ?: local?.deviceAlias ?: "BOTsDrop",
            rawDevices = list
        )
        _fleetSnapshot.value = snapshot
        return snapshot
    }

    private fun fetchPublicIpAndGeo() {
        // Redundant zero-permission HTTPS IP + region lookup providers
        if (tryQueryIpWhoIs()) return
        if (tryQueryGeoJs()) return
        tryQueryIpApiCo()
    }

    private fun tryQueryIpWhoIs(): Boolean {
        return runCatching {
            val conn = (URL("https://ipwho.is/").openConnection() as HttpURLConnection).apply {
                connectTimeout = 3500
                readTimeout = 3500
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            val raw = if (code == 200) conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() } else ""
            conn.disconnect()
            if (code != 200 || raw.isBlank()) return false
            val json = JSONObject(raw)
            if (!json.optBoolean("success", true)) return false
            val ip = json.optString("ip", "").trim()
            if (ip.isBlank()) return false
            cachedPublicIp = ip
            cachedIpCity = json.optString("city", "").trim()
            cachedIpRegion = json.optString("region", "").trim()
            cachedIpCountry = json.optString("country", "").trim()
            cachedIpLat = if (json.has("latitude") && !json.isNull("latitude")) {
                json.optDouble("latitude").takeIf { it.isFinite() }
            } else null
            cachedIpLon = if (json.has("longitude") && !json.isNull("longitude")) {
                json.optDouble("longitude").takeIf { it.isFinite() }
            } else null
            true
        }.getOrDefault(false)
    }

    private fun tryQueryGeoJs(): Boolean {
        return runCatching {
            val conn = (URL("https://get.geojs.io/v1/ip/geo.json").openConnection() as HttpURLConnection).apply {
                connectTimeout = 3500
                readTimeout = 3500
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            val raw = if (code == 200) conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() } else ""
            conn.disconnect()
            if (code != 200 || raw.isBlank()) return false
            val json = JSONObject(raw)
            val ip = json.optString("ip", "").trim()
            if (ip.isBlank()) return false
            cachedPublicIp = ip
            cachedIpCity = json.optString("city", "").trim()
            cachedIpRegion = json.optString("region", "").trim()
            cachedIpCountry = json.optString("country", "").trim()
            cachedIpLat = json.optString("latitude", "").toDoubleOrNull()?.takeIf { it.isFinite() }
            cachedIpLon = json.optString("longitude", "").toDoubleOrNull()?.takeIf { it.isFinite() }
            true
        }.getOrDefault(false)
    }

    private fun tryQueryIpApiCo(): Boolean {
        return runCatching {
            val conn = (URL("https://ipapi.co/json/").openConnection() as HttpURLConnection).apply {
                connectTimeout = 3500
                readTimeout = 3500
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "BOTsDrop-Android/1.0")
            }
            val code = conn.responseCode
            val raw = if (code == 200) conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() } else ""
            conn.disconnect()
            if (code != 200 || raw.isBlank()) return false
            val json = JSONObject(raw)
            val ip = json.optString("ip", "").trim()
            if (ip.isBlank()) return false
            cachedPublicIp = ip
            cachedIpCity = json.optString("city", "").trim()
            cachedIpRegion = json.optString("region", "").trim()
            cachedIpCountry = json.optString("country_name", json.optString("country", "")).trim()
            cachedIpLat = if (json.has("latitude") && !json.isNull("latitude")) {
                json.optDouble("latitude").takeIf { it.isFinite() }
            } else null
            cachedIpLon = if (json.has("longitude") && !json.isNull("longitude")) {
                json.optDouble("longitude").takeIf { it.isFinite() }
            } else null
            true
        }.getOrDefault(false)
    }

    private fun loadPeersFromDisk() {
        if (!cacheFile.exists()) return
        runCatching {
            val raw = cacheFile.readText(Charsets.UTF_8).trim()
            if (raw.isEmpty()) return
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val parsed = BotsDropDeviceTelemetry.fromJsonObject(obj, isLocalDevice = false)
                if (parsed != null) {
                    knownPeers[parsed.deviceId] = parsed.copy(online = false)
                }
            }
            rebuildSnapshot()
        }
    }

    private fun persistPeersToDisk() {
        runCatching {
            val arr = JSONArray()
            knownPeers.values.take(200).forEach { arr.put(it.toJsonObject()) }
            cacheFile.writeText(arr.toString(), Charsets.UTF_8)
        }
    }

    private fun resolveAppVersionName(): String {
        return runCatching {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            pInfo.versionName ?: "1.0"
        }.getOrDefault("1.0")
    }

    private fun formatBaseUrl(raw: String): String {
        var trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            trimmed = "http://$trimmed"
        }
        return trimmed.removeSuffix("/")
    }

    companion object {
        private const val PUBLIC_IP_CACHE_TTL_MS = 5 * 60 * 1000L
    }
}
