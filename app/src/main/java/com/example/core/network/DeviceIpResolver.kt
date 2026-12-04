package com.example.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.NetworkInterface
import java.util.Locale

data class NetworkInterfaceAddressUi(
    val interfaceName: String,
    val displayLabel: String,
    val ipAddress: String,
    val isIpv4: Boolean,
    val isPreferred: Boolean
)

data class DeviceIpInfo(
    val primaryIpv4: String = "",
    val ipv6Address: String? = null,
    val wifiDirectGroupIp: String? = null,
    val networkTypeLabel: String = "Offline",
    val isNetworkConnected: Boolean = false,
    val interfaces: List<NetworkInterfaceAddressUi> = emptyList(),
    val lastUpdatedMs: Long = System.currentTimeMillis()
) {
    val hasValidIp: Boolean
        get() = primaryIpv4.isNotBlank() && primaryIpv4 != "127.0.0.1"

    val displayIp: String
        get() = when {
            hasValidIp -> primaryIpv4
            !wifiDirectGroupIp.isNullOrBlank() -> wifiDirectGroupIp
            else -> "Tidak tersedia"
        }
}

object DeviceIpResolver {

    fun resolve(
        context: Context? = null,
        wifiDirectGroupIp: String? = null,
        wifiDirectActive: Boolean = false
    ): DeviceIpInfo {
        val rawInterfaces = runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        }.getOrDefault(emptyList())

        return resolveFromInterfaces(
            networkInterfaces = rawInterfaces,
            context = context,
            wifiDirectGroupIp = wifiDirectGroupIp,
            wifiDirectActive = wifiDirectActive
        )
    }

    internal fun resolveFromInterfaces(
        networkInterfaces: List<NetworkInterface>,
        context: Context? = null,
        wifiDirectGroupIp: String? = null,
        wifiDirectActive: Boolean = false
    ): DeviceIpInfo {
        val collected = mutableListOf<NetworkInterfaceAddressUi>()
        var bestIpv4: String = ""
        var bestIpv4Score = Int.MIN_VALUE
        var bestIpv6: String? = null
        var bestIpv6Score = Int.MIN_VALUE

        networkInterfaces
            .filter { iface ->
                runCatching { iface.isUp && !iface.isLoopback }.getOrDefault(false)
            }
            .forEach { iface ->
                val rawName = iface.name.orEmpty().lowercase(Locale.US)
                val addresses = runCatching { iface.inetAddresses.toList() }.getOrDefault(emptyList())
                addresses.forEach { addr ->
                    if (addr.isLoopbackAddress) return@forEach
                    val host = addr.hostAddress?.substringBefore('%').orEmpty()
                    if (host.isBlank()) return@forEach

                    when (addr) {
                        is Inet4Address -> {
                            val score = scoreInterface(rawName, addr.isSiteLocalAddress)
                            if (score > bestIpv4Score) {
                                bestIpv4Score = score
                                bestIpv4 = host
                            }
                            collected.add(
                                NetworkInterfaceAddressUi(
                                    interfaceName = iface.name.orEmpty(),
                                    displayLabel = labelForInterface(rawName),
                                    ipAddress = host,
                                    isIpv4 = true,
                                    isPreferred = false
                                )
                            )
                        }
                        is Inet6Address -> {
                            if (!addr.isLinkLocalAddress) {
                                val score = scoreInterface(rawName, addr.isSiteLocalAddress)
                                if (score > bestIpv6Score) {
                                    bestIpv6Score = score
                                    bestIpv6 = host
                                }
                                collected.add(
                                    NetworkInterfaceAddressUi(
                                        interfaceName = iface.name.orEmpty(),
                                        displayLabel = labelForInterface(rawName),
                                        ipAddress = host,
                                        isIpv4 = false,
                                        isPreferred = false
                                    )
                                )
                            }
                        }
                    }
                }
            }

        val markedInterfaces = collected
            .map { item ->
                item.copy(isPreferred = item.isIpv4 && item.ipAddress == bestIpv4 && bestIpv4.isNotBlank())
            }
            .sortedWith(
                compareByDescending<NetworkInterfaceAddressUi> { it.isPreferred }
                    .thenByDescending { it.isIpv4 }
                    .thenBy { it.displayLabel }
            )

        val transportLabel = detectTransportLabel(
            context = context,
            bestInterfaceName = markedInterfaces.firstOrNull { it.isPreferred }?.interfaceName,
            hasValidIp = bestIpv4.isNotBlank(),
            wifiDirectActive = wifiDirectActive
        )

        return DeviceIpInfo(
            primaryIpv4 = bestIpv4,
            ipv6Address = bestIpv6,
            wifiDirectGroupIp = wifiDirectGroupIp?.takeIf { it.isNotBlank() },
            networkTypeLabel = transportLabel,
            isNetworkConnected = bestIpv4.isNotBlank() || !wifiDirectGroupIp.isNullOrBlank(),
            interfaces = markedInterfaces,
            lastUpdatedMs = System.currentTimeMillis()
        )
    }

    private fun scoreInterface(name: String, isSiteLocal: Boolean): Int {
        var score = if (isSiteLocal) 100 else 20
        score += when {
            name.startsWith("wlan") -> 60
            name.startsWith("ap") || name.startsWith("swlan") -> 55
            name.startsWith("p2p") -> 50
            name.startsWith("eth") -> 45
            name.startsWith("rndis") || name.startsWith("usb") -> 35
            name.startsWith("rmnet") || name.startsWith("ccmni") -> 10
            name.startsWith("tun") -> 5
            else -> 15
        }
        return score
    }

    internal fun labelForInterface(rawName: String): String {
        val name = rawName.lowercase(Locale.US)
        return when {
            name.startsWith("wlan") -> "Wi-Fi ($rawName)"
            name.startsWith("ap") || name.startsWith("swlan") -> "Hotspot ($rawName)"
            name.startsWith("p2p") -> "Wi-Fi Direct ($rawName)"
            name.startsWith("eth") -> "Ethernet / LAN ($rawName)"
            name.startsWith("rndis") || name.startsWith("usb") -> "Tethering USB ($rawName)"
            name.startsWith("rmnet") || name.startsWith("ccmni") -> "Data Seluler ($rawName)"
            name.startsWith("tun") -> "VPN ($rawName)"
            else -> "Jaringan ($rawName)"
        }
    }

    private fun detectTransportLabel(
        context: Context?,
        bestInterfaceName: String?,
        hasValidIp: Boolean,
        wifiDirectActive: Boolean
    ): String {
        if (context != null) {
            runCatching {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                val activeNetwork = cm?.activeNetwork
                val caps = cm?.getNetworkCapabilities(activeNetwork)
                if (caps != null) {
                    when {
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> return "Wi-Fi"
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> return "Ethernet / LAN"
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) && !wifiDirectActive -> return "Seluler"
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> return "VPN / Lokal"
                    }
                }
            }
        }
        val iface = bestInterfaceName?.lowercase(Locale.US).orEmpty()
        return when {
            wifiDirectActive -> "Wi-Fi Direct"
            iface.startsWith("wlan") -> "Wi-Fi"
            iface.startsWith("ap") || iface.startsWith("swlan") -> "Hotspot"
            iface.startsWith("p2p") -> "Wi-Fi Direct"
            iface.startsWith("eth") -> "Ethernet / LAN"
            iface.startsWith("rmnet") || iface.startsWith("ccmni") -> "Seluler"
            hasValidIp -> "Jaringan Lokal"
            else -> "Offline"
        }
    }

    fun buildShareableIpText(
        deviceAlias: String,
        ipInfo: DeviceIpInfo,
        activeVaultUrl: String? = null,
        activeHttpShareUrl: String? = null
    ): String {
        val effectiveIp = ipInfo.displayIp
        val sb = StringBuilder()
        sb.appendLine("Info Jaringan Perangkat BOTsDrop")
        sb.appendLine("Perangkat: $deviceAlias")
        sb.appendLine("Alamat IP: $effectiveIp")
        sb.appendLine("Koneksi: ${ipInfo.networkTypeLabel}")
        if (!ipInfo.wifiDirectGroupIp.isNullOrBlank() && ipInfo.wifiDirectGroupIp != effectiveIp) {
            sb.appendLine("IP Grup Wi-Fi Direct: ${ipInfo.wifiDirectGroupIp}")
        }
        if (!ipInfo.ipv6Address.isNullOrBlank()) {
            sb.appendLine("IPv6: ${ipInfo.ipv6Address}")
        }
        if (!activeVaultUrl.isNullOrBlank()) {
            sb.appendLine("Tautan Penyimpanan Langsung: $activeVaultUrl")
        } else if (!activeHttpShareUrl.isNullOrBlank()) {
            sb.appendLine("Tautan Transfer HTTP: $activeHttpShareUrl")
        } else if (ipInfo.hasValidIp) {
            sb.appendLine("Alamat Port Default: http://${ipInfo.primaryIpv4}:8080")
        }
        return sb.toString().trim()
    }

    fun buildQrContent(
        ipInfo: DeviceIpInfo,
        activeVaultUrl: String? = null,
        activeHttpShareUrl: String? = null,
        defaultPort: Int = 8080
    ): String {
        if (!activeVaultUrl.isNullOrBlank()) return activeVaultUrl
        if (!activeHttpShareUrl.isNullOrBlank()) return activeHttpShareUrl
        val targetIp = when {
            ipInfo.hasValidIp -> ipInfo.primaryIpv4
            !ipInfo.wifiDirectGroupIp.isNullOrBlank() -> ipInfo.wifiDirectGroupIp
            else -> "127.0.0.1"
        }
        return "http://$targetIp:$defaultPort"
    }
}
