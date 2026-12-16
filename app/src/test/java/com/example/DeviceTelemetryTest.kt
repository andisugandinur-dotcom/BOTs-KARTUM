package com.example

import com.example.core.network.BotsDropDeviceTelemetry
import com.example.core.network.DeviceTelemetryManager
import com.example.core.network.LiveFleetSnapshot
import com.example.core.network.NetworkInterfaceAddressUi
import com.example.core.vault.SharedVaultManager
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.net.HttpURLConnection
import java.net.URL

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DeviceTelemetryTest {

    @Test
    fun testTelemetryJsonRoundTrip_preservesAllFieldsAndNullableCoords() {
        val original = BotsDropDeviceTelemetry(
            deviceId = "botsdrop_abc123",
            userName = "Rina Wijaya",
            deviceAlias = "Pixel 8 Pro",
            deviceModel = "Google Pixel 8 Pro",
            androidVersion = "Android 15",
            appVersion = "1.0",
            localIpv4 = "192.168.1.42",
            wifiDirectIp = "192.168.49.1",
            ipv6Address = "2001:db8::1",
            publicIp = "36.84.12.10",
            networkType = "Wi-Fi",
            interfaces = listOf(
                NetworkInterfaceAddressUi(
                    interfaceName = "wlan0",
                    displayLabel = "Wi-Fi (wlan0)",
                    ipAddress = "192.168.1.42",
                    isIpv4 = true,
                    isPreferred = true
                )
            ),
            city = "Bandung",
            region = "Jawa Barat",
            country = "Indonesia",
            latitude = -6.9175,
            longitude = 107.6191,
            locationSource = "GPS Kasar Perangkat",
            vaultUrl = "http://192.168.1.42:8080",
            isVaultHosting = true,
            vaultFileCount = 12,
            connectedPeersCount = 1,
            online = true,
            lastSeenMs = 1700000000000L
        )

        val json = original.toJsonObject()
        val decoded = BotsDropDeviceTelemetry.fromJsonObject(json, isLocalDevice = true)
        assertNotNull(decoded)
        assertEquals(original.deviceId, decoded?.deviceId)
        assertEquals("Rina Wijaya", decoded?.userName)
        assertEquals("192.168.1.42", decoded?.localIpv4)
        assertEquals("36.84.12.10", decoded?.publicIp)
        assertEquals("Bandung", decoded?.city)
        assertEquals("Indonesia", decoded?.country)
        assertEquals(-6.9175, decoded?.latitude ?: 0.0, 0.0001)
        assertEquals(107.6191, decoded?.longitude ?: 0.0, 0.0001)
        assertEquals(1, decoded?.interfaces?.size)
        assertTrue(decoded?.isLocalDevice == true)

        val withoutCoords = original.copy(latitude = null, longitude = null)
        val decodedNoCoords = BotsDropDeviceTelemetry.fromJsonObject(withoutCoords.toJsonObject())
        assertNull(decodedNoCoords?.latitude)
        assertNull(decodedNoCoords?.longitude)
    }

    @Test
    fun testFleetSnapshotAggregation_countsUniqueUsersOnlineDevicesAndLocations() {
        val now = System.currentTimeMillis()
        val devices = listOf(
            BotsDropDeviceTelemetry(
                deviceId = "dev_1",
                userName = "Andi",
                deviceAlias = "Galaxy S24",
                localIpv4 = "192.168.1.10",
                city = "Jakarta",
                region = "DKI Jakarta",
                country = "Indonesia",
                online = true,
                lastSeenMs = now,
                isLocalDevice = true
            ),
            BotsDropDeviceTelemetry(
                deviceId = "dev_2",
                userName = "andi", // Same user with second device
                deviceAlias = "Tablet Tab S9",
                localIpv4 = "192.168.1.11",
                city = "Jakarta",
                region = "DKI Jakarta",
                country = "Indonesia",
                online = true,
                lastSeenMs = now - 10_000L
            ),
            BotsDropDeviceTelemetry(
                deviceId = "dev_3",
                userName = "Sari",
                deviceAlias = "Xiaomi 14",
                localIpv4 = "192.168.1.25",
                city = "Surabaya",
                region = "Jawa Timur",
                country = "Indonesia",
                online = true,
                lastSeenMs = now - 300_000L // Expired TTL -> offline
            )
        )

        val snapshot = LiveFleetSnapshot.fromDevices(
            serverDeviceId = "dev_1",
            hostDeviceName = "Galaxy S24",
            rawDevices = devices,
            nowMs = now
        )

        assertEquals(3, snapshot.totalDevices)
        assertEquals(2, snapshot.onlineDevices)
        assertEquals(2, snapshot.totalUsers)
        assertEquals(2, snapshot.locationsCount)
        assertEquals("Jakarta, Indonesia", snapshot.locationsSummary[0].label)
        assertEquals(2, snapshot.locationsSummary[0].deviceCount)
        assertEquals("Surabaya, Indonesia", snapshot.locationsSummary[1].label)
        assertEquals(0, snapshot.locationsSummary[1].onlineCount)
    }

    @Test
    fun testLiveHttpTelemetryEndpoints_heartbeatAndFleetRoundTrip() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val telemetryManager = DeviceTelemetryManager(context)
        val vaultManager = SharedVaultManager(
            context = context,
            historyRepository = null,
            deviceTelemetryManager = telemetryManager
        )

        try {
            // Confirm standard startHosting refuses empty vault while monitor mode allows empty vault
            val normalFail = vaultManager.startHosting("HP Lokal", preferredPort = 0, allowEmpty = false)
            assertFalse(normalFail.isHosting)

            telemetryManager.refreshLocalTelemetry(
                deviceId = "local_host_1",
                userName = "Budi",
                deviceAlias = "HP Budi",
                isVaultHosting = true,
                vaultFileCount = 0,
                locationSharingEnabled = true,
                forcePublicIpLookup = false
            )

            val hostState = vaultManager.startTelemetryMonitorServer("HP Budi", preferredPort = 0)
            assertTrue("Telemetry monitor server must start even when vault has 0 files", hostState.isHosting)
            val port = hostState.hostPort
            assertTrue(port > 0)

            // 1. Verify GET /api/device/telemetry
            val singleConn = (URL("http://127.0.0.1:$port/api/device/telemetry").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 5000
            }
            assertEquals(200, singleConn.responseCode)
            assertEquals("*", singleConn.getHeaderField("Access-Control-Allow-Origin"))
            val singleBody = JSONObject(singleConn.inputStream.bufferedReader().use { it.readText() })
            singleConn.disconnect()
            assertEquals("local_host_1", singleBody.getString("deviceId"))
            assertEquals("Budi", singleBody.getString("userName"))

            // 2. Verify POST /api/devices/heartbeat registers remote device with UTF-8 data
            val remotePeer = BotsDropDeviceTelemetry(
                deviceId = "remote_peer_99",
                userName = "Citra Pratiwi",
                deviceAlias = "Ponsel Citra • Yogyakarta",
                deviceModel = "OPPO Find X7",
                androidVersion = "Android 14",
                localIpv4 = "192.168.1.88",
                publicIp = "103.22.10.5",
                networkType = "Wi-Fi",
                city = "Yogyakarta",
                region = "DI Yogyakarta",
                country = "Indonesia",
                latitude = -7.7956,
                longitude = 110.3695,
                locationSource = "GPS Kasar Perangkat",
                vaultUrl = "http://192.168.1.88:8080",
                isVaultHosting = true,
                vaultFileCount = 4,
                online = true,
                lastSeenMs = System.currentTimeMillis()
            )
            val payloadBytes = remotePeer.toJsonObject().toString().toByteArray(Charsets.UTF_8)
            val postConn = (URL("http://127.0.0.1:$port/api/devices/heartbeat").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setFixedLengthStreamingMode(payloadBytes.size)
            }
            postConn.outputStream.use { it.write(payloadBytes) }
            assertEquals(200, postConn.responseCode)
            val ackJson = JSONObject(postConn.inputStream.bufferedReader().use { it.readText() })
            postConn.disconnect()
            assertTrue(ackJson.getBoolean("ok"))
            assertEquals(2, ackJson.getInt("totalDevices"))
            assertEquals(2, ackJson.getInt("totalUsers"))

            // 3. Verify GET /api/devices/live returns both host and remote peer with location summary
            val fleetConn = (URL("http://127.0.0.1:$port/api/devices/live").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 5000
            }
            assertEquals(200, fleetConn.responseCode)
            val fleetJson = JSONObject(fleetConn.inputStream.bufferedReader().use { it.readText() })
            fleetConn.disconnect()
            val fleet = LiveFleetSnapshot.fromJsonObject(fleetJson)
            assertEquals(2, fleet.totalDevices)
            assertEquals(2, fleet.totalUsers)
            assertEquals(2, fleet.onlineDevices)
            assertTrue(fleet.locationsCount >= 1)
            assertTrue(fleet.locationsSummary.any { it.label == "Yogyakarta, Indonesia" })
            val peerOut = fleet.devices.first { it.deviceId == "remote_peer_99" }
            assertEquals("192.168.1.88", peerOut.localIpv4)
            assertEquals("103.22.10.5", peerOut.publicIp)

            // 4. Verify GET / renders the embedded zero-permission live IP & user count monitor
            val portalConn = (URL("http://127.0.0.1:$port/").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 5000
            }
            assertEquals(200, portalConn.responseCode)
            val portalHtml = portalConn.inputStream.bufferedReader().use { it.readText() }
            portalConn.disconnect()
            assertTrue(portalHtml.contains("liveTelemetryPanel"))
            assertTrue(portalHtml.contains("/api/devices/live"))
        } finally {
            vaultManager.shutdown()
        }
    }

    @Test
    fun testLanPresenceDiscovery_parsesBeaconPacketAndEnrichesSenderIp() {
        var discoveredPeer: BotsDropDeviceTelemetry? = null
        val discovery = com.example.core.network.LanPresenceDiscovery(
            localDeviceProvider = { null },
            onPeerBeaconReceived = { peer -> discoveredPeer = peer },
            listenPort = 0
        )

        try {
            val beaconTelemetry = BotsDropDeviceTelemetry(
                deviceId = "lan_peer_42",
                userName = "Dewi",
                deviceAlias = "Samsung A55",
                localIpv4 = "",
                city = "Semarang",
                country = "Indonesia",
                vaultUrl = "",
                online = true,
                lastSeenMs = 1000L
            )
            val wrapper = JSONObject()
                .put("protocol", "botsdrop-presence-v1")
                .put("telemetry", beaconTelemetry.toJsonObject())
            val payload = wrapper.toString().toByteArray(Charsets.UTF_8)
            val packet = java.net.DatagramPacket(
                payload,
                payload.size,
                java.net.InetAddress.getByName("192.168.43.77"),
                8889
            )

            val parsed = discovery.parseBeaconPacket(packet)
            assertNotNull(parsed)
            assertNotNull(discoveredPeer)
            assertEquals("lan_peer_42", parsed?.deviceId)
            assertEquals("Dewi", parsed?.userName)
            assertEquals("192.168.43.77", parsed?.localIpv4)
            assertEquals("http://192.168.43.77:8080", parsed?.vaultUrl)
            assertEquals("Semarang", parsed?.city)
        } finally {
            discovery.shutdown()
        }
    }

    @Test
    fun testZeroPermissionTelemetry_respectsLocationPrivacyToggle() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val manager = DeviceTelemetryManager(context)
        try {
            val redacted = manager.refreshLocalTelemetry(
                deviceId = "local_priv_1",
                userName = "Rama",
                deviceAlias = "BOTsDrop Phone",
                locationSharingEnabled = false,
                forcePublicIpLookup = false
            )
            assertEquals("Privasi lokasi nonaktif", redacted.locationSource)
            assertEquals("", redacted.city)
            assertEquals("", redacted.country)
            assertNull(redacted.latitude)
            assertNull(redacted.longitude)

            val fleet = manager.buildLiveFleetSnapshot(includeLocalIfSharing = true)
            assertEquals(1, fleet.totalDevices)
            assertEquals(1, fleet.totalUsers)
        } finally {
            manager.shutdown()
        }
    }
}
