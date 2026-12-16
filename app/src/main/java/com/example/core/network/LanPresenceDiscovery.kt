package com.example.core.network

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface

class LanPresenceDiscovery(
    private val localDeviceProvider: () -> BotsDropDeviceTelemetry?,
    private val onPeerBeaconReceived: (BotsDropDeviceTelemetry) -> Unit,
    private val listenPort: Int = DEFAULT_DISCOVERY_PORT
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var receiveSocket: DatagramSocket? = null
    private var listenerJob: Job? = null
    private var advertiserJob: Job? = null

    val boundPort: Int
        get() = receiveSocket?.localPort ?: listenPort

    fun start() {
        if (listenerJob?.isActive == true) return
        listenerJob = scope.launch {
            runCatching {
                val socket = DatagramSocket(null).apply {
                    reuseAddress = true
                    broadcast = true
                    soTimeout = 4000
                    bind(InetSocketAddress(listenPort))
                }
                receiveSocket = socket
                val buf = ByteArray(MAX_PACKET_BYTES)
                while (isActive && !socket.isClosed) {
                    val packet = DatagramPacket(buf, buf.size)
                    val received = runCatching {
                        socket.receive(packet)
                        true
                    }.getOrDefault(false)
                    if (!received) continue
                    parseBeaconPacket(packet)
                }
            }
        }

        advertiserJob = scope.launch {
            while (isActive) {
                broadcastNow()
                delay(BEACON_INTERVAL_MS)
            }
        }
    }

    fun broadcastNow(targetPort: Int = listenPort) {
        val telemetry = localDeviceProvider() ?: return
        runCatching {
            val wrapper = JSONObject().apply {
                put("protocol", PROTOCOL_TAG)
                put("telemetry", telemetry.toJsonObject())
            }
            val bytes = wrapper.toString().toByteArray(Charsets.UTF_8)
            if (bytes.size > MAX_PACKET_BYTES) return

            DatagramSocket().use { sender ->
                sender.broadcast = true
                val targets = collectBroadcastAddresses()
                targets.forEach { addr ->
                    runCatching {
                        sender.send(DatagramPacket(bytes, bytes.size, addr, targetPort))
                    }
                }
            }
        }
    }

    internal fun parseBeaconPacket(packet: DatagramPacket): BotsDropDeviceTelemetry? {
        return runCatching {
            val raw = String(packet.data, packet.offset, packet.length, Charsets.UTF_8).trim()
            if (!raw.startsWith("{")) return null
            val wrapper = JSONObject(raw)
            if (wrapper.optString("protocol") != PROTOCOL_TAG) return null
            val payloadObj = wrapper.optJSONObject("telemetry") ?: return null
            val parsed = BotsDropDeviceTelemetry.fromJsonObject(payloadObj, isLocalDevice = false)
                ?: return null
            val senderIp = packet.address?.hostAddress?.substringBefore('%').orEmpty()
            val fixedLocalIp = parsed.localIpv4.ifBlank { senderIp }
            val fixedVaultUrl = parsed.vaultUrl.ifBlank {
                if (fixedLocalIp.isNotBlank()) "http://$fixedLocalIp:8080" else ""
            }
            val enriched = parsed.copy(
                localIpv4 = fixedLocalIp,
                vaultUrl = fixedVaultUrl,
                online = true,
                lastSeenMs = System.currentTimeMillis()
            )
            onPeerBeaconReceived(enriched)
            enriched
        }.getOrNull()
    }

    private fun collectBroadcastAddresses(): List<InetAddress> {
        val result = linkedSetOf<InetAddress>()
        runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .filter { runCatching { it.isUp && !it.isLoopback }.getOrDefault(false) }
                .forEach { iface ->
                    iface.interfaceAddresses.forEach { ifaceAddr ->
                        ifaceAddr.broadcast?.let { result.add(it) }
                    }
                }
        }
        runCatching { result.add(InetAddress.getByName("255.255.255.255")) }
        return result.toList()
    }

    fun stop() {
        listenerJob?.cancel()
        listenerJob = null
        advertiserJob?.cancel()
        advertiserJob = null
        runCatching { receiveSocket?.close() }
        receiveSocket = null
    }

    fun shutdown() {
        stop()
        scope.cancel()
    }

    companion object {
        const val DEFAULT_DISCOVERY_PORT = 8889
        private const val BEACON_INTERVAL_MS = 10_000L
        private const val MAX_PACKET_BYTES = 16 * 1024
        private const val PROTOCOL_TAG = "botsdrop-presence-v1"
    }
}
