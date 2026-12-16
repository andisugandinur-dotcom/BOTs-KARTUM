package com.example.core.network

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class BotsDropDeviceTelemetry(
    val deviceId: String,
    val userName: String = "",
    val deviceAlias: String = "",
    val deviceModel: String = "",
    val androidVersion: String = "",
    val appVersion: String = "1.0",
    val localIpv4: String = "",
    val wifiDirectIp: String = "",
    val ipv6Address: String = "",
    val publicIp: String = "",
    val networkType: String = "Offline",
    val interfaces: List<NetworkInterfaceAddressUi> = emptyList(),
    val city: String = "",
    val region: String = "",
    val country: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationSource: String = "Belum tersedia",
    val vaultUrl: String = "",
    val isVaultHosting: Boolean = false,
    val vaultFileCount: Int = 0,
    val connectedPeersCount: Int = 0,
    val online: Boolean = true,
    val lastSeenMs: Long = System.currentTimeMillis(),
    val isLocalDevice: Boolean = false
) {
    val effectiveUserLabel: String
        get() = userName.trim().ifBlank { deviceAlias.trim().ifBlank { deviceId } }

    val formattedLocation: String
        get() {
            val parts = listOf(city.trim(), region.trim(), country.trim()).filter { it.isNotBlank() }
            return if (parts.isNotEmpty()) parts.joinToString(", ") else "Lokasi belum tersedia"
        }

    fun toJsonObject(): JSONObject {
        val obj = JSONObject()
        obj.put("deviceId", deviceId)
        obj.put("userName", userName)
        obj.put("deviceAlias", deviceAlias)
        obj.put("deviceModel", deviceModel)
        obj.put("androidVersion", androidVersion)
        obj.put("appVersion", appVersion)
        obj.put("localIpv4", localIpv4)
        obj.put("wifiDirectIp", wifiDirectIp)
        obj.put("ipv6Address", ipv6Address)
        obj.put("publicIp", publicIp)
        obj.put("networkType", networkType)

        val ifacesArr = JSONArray()
        interfaces.forEach { iface ->
            ifacesArr.put(
                JSONObject().apply {
                    put("interfaceName", iface.interfaceName)
                    put("displayLabel", iface.displayLabel)
                    put("ipAddress", iface.ipAddress)
                    put("isIpv4", iface.isIpv4)
                    put("isPreferred", iface.isPreferred)
                }
            )
        }
        obj.put("interfaces", ifacesArr)

        obj.put("city", city)
        obj.put("region", region)
        obj.put("country", country)
        if (latitude != null && latitude.isFinite()) {
            obj.put("latitude", latitude)
        } else {
            obj.put("latitude", JSONObject.NULL)
        }
        if (longitude != null && longitude.isFinite()) {
            obj.put("longitude", longitude)
        } else {
            obj.put("longitude", JSONObject.NULL)
        }
        obj.put("locationSource", locationSource)
        obj.put("vaultUrl", vaultUrl)
        obj.put("isVaultHosting", isVaultHosting)
        obj.put("vaultFileCount", vaultFileCount)
        obj.put("connectedPeersCount", connectedPeersCount)
        obj.put("online", online)
        obj.put("lastSeenMs", lastSeenMs)
        return obj
    }

    companion object {
        fun fromJsonObject(obj: JSONObject, isLocalDevice: Boolean = false): BotsDropDeviceTelemetry? {
            val id = obj.optString("deviceId", "").trim()
            if (id.isEmpty()) return null

            val ifaces = mutableListOf<NetworkInterfaceAddressUi>()
            val arr = obj.optJSONArray("interfaces")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val ip = item.optString("ipAddress", "").trim()
                    if (ip.isEmpty()) continue
                    ifaces.add(
                        NetworkInterfaceAddressUi(
                            interfaceName = item.optString("interfaceName", ""),
                            displayLabel = item.optString("displayLabel", ""),
                            ipAddress = ip,
                            isIpv4 = item.optBoolean("isIpv4", true),
                            isPreferred = item.optBoolean("isPreferred", false)
                        )
                    )
                }
            }

            val lat = if (obj.has("latitude") && !obj.isNull("latitude")) {
                obj.optDouble("latitude").takeIf { it.isFinite() }
            } else {
                null
            }
            val lon = if (obj.has("longitude") && !obj.isNull("longitude")) {
                obj.optDouble("longitude").takeIf { it.isFinite() }
            } else {
                null
            }

            return BotsDropDeviceTelemetry(
                deviceId = id,
                userName = obj.optString("userName", ""),
                deviceAlias = obj.optString("deviceAlias", ""),
                deviceModel = obj.optString("deviceModel", ""),
                androidVersion = obj.optString("androidVersion", ""),
                appVersion = obj.optString("appVersion", "1.0"),
                localIpv4 = obj.optString("localIpv4", ""),
                wifiDirectIp = obj.optString("wifiDirectIp", ""),
                ipv6Address = obj.optString("ipv6Address", ""),
                publicIp = obj.optString("publicIp", ""),
                networkType = obj.optString("networkType", "Offline"),
                interfaces = ifaces,
                city = obj.optString("city", ""),
                region = obj.optString("region", ""),
                country = obj.optString("country", ""),
                latitude = lat,
                longitude = lon,
                locationSource = obj.optString("locationSource", "Belum tersedia"),
                vaultUrl = obj.optString("vaultUrl", ""),
                isVaultHosting = obj.optBoolean("isVaultHosting", false),
                vaultFileCount = obj.optInt("vaultFileCount", 0),
                connectedPeersCount = obj.optInt("connectedPeersCount", 0),
                online = obj.optBoolean("online", true),
                lastSeenMs = obj.optLong("lastSeenMs", System.currentTimeMillis()),
                isLocalDevice = isLocalDevice
            )
        }
    }
}

data class LocationRegionCount(
    val label: String,
    val city: String,
    val region: String,
    val country: String,
    val deviceCount: Int,
    val onlineCount: Int
) {
    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("label", label)
        put("city", city)
        put("region", region)
        put("country", country)
        put("deviceCount", deviceCount)
        put("onlineCount", onlineCount)
    }

    companion object {
        fun fromJsonObject(obj: JSONObject): LocationRegionCount = LocationRegionCount(
            label = obj.optString("label", ""),
            city = obj.optString("city", ""),
            region = obj.optString("region", ""),
            country = obj.optString("country", ""),
            deviceCount = obj.optInt("deviceCount", 0),
            onlineCount = obj.optInt("onlineCount", 0)
        )
    }
}

data class LiveFleetSnapshot(
    val serverDeviceId: String = "",
    val hostDeviceName: String = "",
    val totalUsers: Int = 0,
    val totalDevices: Int = 0,
    val onlineDevices: Int = 0,
    val locationsCount: Int = 0,
    val locationsSummary: List<LocationRegionCount> = emptyList(),
    val devices: List<BotsDropDeviceTelemetry> = emptyList(),
    val generatedAtMs: Long = System.currentTimeMillis()
) {
    fun toJsonObject(): JSONObject {
        val root = JSONObject()
        root.put("serverDeviceId", serverDeviceId)
        root.put("hostDeviceName", hostDeviceName)
        root.put("totalUsers", totalUsers)
        root.put("totalDevices", totalDevices)
        root.put("onlineDevices", onlineDevices)
        root.put("locationsCount", locationsCount)
        root.put("generatedAtMs", generatedAtMs)

        val locArr = JSONArray()
        locationsSummary.forEach { locArr.put(it.toJsonObject()) }
        root.put("locationsSummary", locArr)

        val devArr = JSONArray()
        devices.forEach { devArr.put(it.toJsonObject()) }
        root.put("devices", devArr)
        return root
    }

    companion object {
        const val ONLINE_TTL_MS = 120_000L

        fun fromDevices(
            serverDeviceId: String,
            hostDeviceName: String,
            rawDevices: List<BotsDropDeviceTelemetry>,
            nowMs: Long = System.currentTimeMillis()
        ): LiveFleetSnapshot {
            val normalizedDevices = rawDevices
                .distinctBy { it.deviceId }
                .map { dev ->
                    val isAlive = dev.isLocalDevice || (dev.online && (nowMs - dev.lastSeenMs) <= ONLINE_TTL_MS)
                    dev.copy(online = isAlive)
                }
                .sortedWith(
                    compareByDescending<BotsDropDeviceTelemetry> { it.isLocalDevice }
                        .thenByDescending { it.online }
                        .thenByDescending { it.lastSeenMs }
                )

            val uniqueUsers = normalizedDevices
                .map { it.effectiveUserLabel.lowercase(Locale.US) }
                .filter { it.isNotBlank() }
                .distinct()
                .size

            val locMap = linkedMapOf<String, MutableList<BotsDropDeviceTelemetry>>()
            normalizedDevices.forEach { dev ->
                val city = dev.city.trim()
                val region = dev.region.trim()
                val country = dev.country.trim()
                val label = when {
                    city.isNotEmpty() && country.isNotEmpty() -> "$city, $country"
                    city.isNotEmpty() && region.isNotEmpty() -> "$city, $region"
                    city.isNotEmpty() -> city
                    region.isNotEmpty() && country.isNotEmpty() -> "$region, $country"
                    country.isNotEmpty() -> country
                    else -> ""
                }
                if (label.isNotEmpty()) {
                    locMap.getOrPut(label) { mutableListOf() }.add(dev)
                }
            }

            val locationList = locMap.entries.map { (label, group) ->
                val sample = group.first()
                LocationRegionCount(
                    label = label,
                    city = sample.city.trim(),
                    region = sample.region.trim(),
                    country = sample.country.trim(),
                    deviceCount = group.size,
                    onlineCount = group.count { it.online }
                )
            }.sortedByDescending { it.deviceCount }

            return LiveFleetSnapshot(
                serverDeviceId = serverDeviceId,
                hostDeviceName = hostDeviceName,
                totalUsers = uniqueUsers,
                totalDevices = normalizedDevices.size,
                onlineDevices = normalizedDevices.count { it.online },
                locationsCount = locationList.size,
                locationsSummary = locationList,
                devices = normalizedDevices,
                generatedAtMs = nowMs
            )
        }

        fun fromJsonObject(obj: JSONObject, localDeviceId: String = ""): LiveFleetSnapshot {
            val devicesArr = obj.optJSONArray("devices") ?: JSONArray()
            val devices = mutableListOf<BotsDropDeviceTelemetry>()
            for (i in 0 until devicesArr.length()) {
                val item = devicesArr.optJSONObject(i) ?: continue
                val parsed = BotsDropDeviceTelemetry.fromJsonObject(
                    obj = item,
                    isLocalDevice = item.optString("deviceId", "") == localDeviceId
                )
                if (parsed != null) devices.add(parsed)
            }
            val serverId = obj.optString("serverDeviceId", "")
            val hostName = obj.optString("hostDeviceName", "")
            return if (devices.isNotEmpty()) {
                fromDevices(
                    serverDeviceId = serverId,
                    hostDeviceName = hostName,
                    rawDevices = devices
                )
            } else {
                val locArr = obj.optJSONArray("locationsSummary") ?: JSONArray()
                val locs = mutableListOf<LocationRegionCount>()
                for (i in 0 until locArr.length()) {
                    locArr.optJSONObject(i)?.let { locs.add(LocationRegionCount.fromJsonObject(it)) }
                }
                LiveFleetSnapshot(
                    serverDeviceId = serverId,
                    hostDeviceName = hostName,
                    totalUsers = obj.optInt("totalUsers", 0),
                    totalDevices = obj.optInt("totalDevices", 0),
                    onlineDevices = obj.optInt("onlineDevices", 0),
                    locationsCount = obj.optInt("locationsCount", locs.size),
                    locationsSummary = locs,
                    devices = emptyList(),
                    generatedAtMs = obj.optLong("generatedAtMs", System.currentTimeMillis())
                )
            }
        }
    }
}
