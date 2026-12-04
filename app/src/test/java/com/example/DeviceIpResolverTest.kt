package com.example

import com.example.core.network.DeviceIpInfo
import com.example.core.network.DeviceIpResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceIpResolverTest {

    @Test
    fun resolveFromInterfaces_emptyAndOffline_returnsUnavailable() {
        val info = DeviceIpResolver.resolveFromInterfaces(
            networkInterfaces = emptyList(),
            context = null,
            wifiDirectGroupIp = null,
            wifiDirectActive = false
        )

        assertFalse(info.hasValidIp)
        assertFalse(info.isNetworkConnected)
        assertEquals("Tidak tersedia", info.displayIp)
        assertEquals("Offline", info.networkTypeLabel)
        assertTrue(info.interfaces.isEmpty())
    }

    @Test
    fun resolveFromInterfaces_wifiDirectFallback_usesGroupOwnerIp() {
        val info = DeviceIpResolver.resolveFromInterfaces(
            networkInterfaces = emptyList(),
            context = null,
            wifiDirectGroupIp = "192.168.49.1",
            wifiDirectActive = true
        )

        assertFalse(info.hasValidIp)
        assertTrue(info.isNetworkConnected)
        assertEquals("192.168.49.1", info.displayIp)
        assertEquals("Wi-Fi Direct", info.networkTypeLabel)
    }

    @Test
    fun resolve_onJvm_doesNotThrow() {
        val info = DeviceIpResolver.resolve(context = null)
        assertNotNull(info)
        assertNotNull(info.networkTypeLabel)
    }

    @Test
    fun labelForInterface_mapsKnownInterfacesCorrectly() {
        assertEquals("Wi-Fi (wlan0)", DeviceIpResolver.labelForInterface("wlan0"))
        assertEquals("Wi-Fi Direct (p2p-wlan0-0)", DeviceIpResolver.labelForInterface("p2p-wlan0-0"))
        assertEquals("Hotspot (ap0)", DeviceIpResolver.labelForInterface("ap0"))
        assertEquals("Ethernet / LAN (eth0)", DeviceIpResolver.labelForInterface("eth0"))
        assertEquals("Data Seluler (rmnet_data0)", DeviceIpResolver.labelForInterface("rmnet_data0"))
        assertEquals("VPN (tun0)", DeviceIpResolver.labelForInterface("tun0"))
    }

    @Test
    fun buildShareableIpText_includesPrimaryAndActiveUrls() {
        val ipInfo = DeviceIpInfo(
            primaryIpv4 = "192.168.1.42",
            ipv6Address = "fe80::1",
            wifiDirectGroupIp = "192.168.49.1",
            networkTypeLabel = "Wi-Fi",
            isNetworkConnected = true
        )

        val withVault = DeviceIpResolver.buildShareableIpText(
            deviceAlias = "Galaxy-A55",
            ipInfo = ipInfo,
            activeVaultUrl = "http://192.168.1.42:8989"
        )
        assertTrue(withVault.contains("Info Jaringan Perangkat BOTsDrop"))
        assertTrue(withVault.contains("Perangkat: Galaxy-A55"))
        assertTrue(withVault.contains("Alamat IP: 192.168.1.42"))
        assertTrue(withVault.contains("Koneksi: Wi-Fi"))
        assertTrue(withVault.contains("IP Grup Wi-Fi Direct: 192.168.49.1"))
        assertTrue(withVault.contains("Tautan Penyimpanan Langsung: http://192.168.1.42:8989"))

        val withDefaultPort = DeviceIpResolver.buildShareableIpText(
            deviceAlias = "Pixel-8",
            ipInfo = ipInfo
        )
        assertTrue(withDefaultPort.contains("Alamat Port Default: http://192.168.1.42:8080"))
    }

    @Test
    fun buildQrContent_prioritizesActiveUrlsThenIpv4ThenP2p() {
        val ipInfo = DeviceIpInfo(
            primaryIpv4 = "192.168.1.50",
            wifiDirectGroupIp = "192.168.49.1",
            networkTypeLabel = "Wi-Fi",
            isNetworkConnected = true
        )

        assertEquals(
            "http://192.168.1.50:8989",
            DeviceIpResolver.buildQrContent(
                ipInfo = ipInfo,
                activeVaultUrl = "http://192.168.1.50:8989",
                activeHttpShareUrl = "http://192.168.1.50:9000"
            )
        )
        assertEquals(
            "http://192.168.1.50:9000",
            DeviceIpResolver.buildQrContent(
                ipInfo = ipInfo,
                activeHttpShareUrl = "http://192.168.1.50:9000"
            )
        )
        assertEquals(
            "http://192.168.1.50:8080",
            DeviceIpResolver.buildQrContent(ipInfo = ipInfo)
        )

        val p2pOnly = DeviceIpInfo(
            primaryIpv4 = "",
            wifiDirectGroupIp = "192.168.49.1",
            networkTypeLabel = "Wi-Fi Direct",
            isNetworkConnected = true
        )
        assertEquals(
            "http://192.168.49.1:8080",
            DeviceIpResolver.buildQrContent(ipInfo = p2pOnly)
        )
    }
}
