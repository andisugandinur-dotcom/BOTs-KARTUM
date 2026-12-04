package com.example

import android.net.wifi.p2p.WifiP2pDevice
import com.example.core.p2p.ConnectedDeviceUi
import com.example.core.p2p.DeviceConnectionHelper
import com.example.core.p2p.PeerDeviceUi
import com.example.core.p2p.QrPairingPayload
import com.example.core.p2p.WifiDirectState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WifiDirectStateTest {

    @Test
    fun `peer status labels map all WifiP2pDevice constants cleanly`() {
        assertEquals("Tersedia", PeerDeviceUi.statusLabelFor(WifiP2pDevice.AVAILABLE))
        assertEquals("Diundang", PeerDeviceUi.statusLabelFor(WifiP2pDevice.INVITED))
        assertEquals("Terhubung", PeerDeviceUi.statusLabelFor(WifiP2pDevice.CONNECTED))
        assertEquals("Gagal", PeerDeviceUi.statusLabelFor(WifiP2pDevice.FAILED))
        assertEquals("Tidak tersedia", PeerDeviceUi.statusLabelFor(WifiP2pDevice.UNAVAILABLE))
        assertEquals("Tidak diketahui", PeerDeviceUi.statusLabelFor(99))
    }

    @Test
    fun `initial WifiDirectState defaults are safe`() {
        val state = WifiDirectState()
        assertTrue(state.isSupported)
        assertFalse(state.isP2pEnabled)
        assertFalse(state.isDiscovering)
        assertFalse(state.isConnected)
        assertTrue(state.peers.isEmpty())
        assertTrue(state.connectedPeerNames.isEmpty())
        assertTrue(state.connectedDevices.isEmpty())
    }

    @Test
    fun `mergeConnectedDevices deduplicates group members and adds connected peers`() {
        val groupDevices = listOf(
            ConnectedDeviceUi(
                deviceName = "Pixel 9",
                deviceAddress = "AA:BB:CC:DD:EE:01",
                primaryDeviceType = "Phone",
                isGroupOwner = true
            )
        )
        val discoveredPeers = listOf(
            PeerDeviceUi("Pixel 9", "aa:bb:cc:dd:ee:01", "Phone", WifiP2pDevice.CONNECTED),
            PeerDeviceUi("Galaxy S24", "aa:bb:cc:dd:ee:02", "Phone", WifiP2pDevice.CONNECTED),
            PeerDeviceUi("Tablet Lain", "aa:bb:cc:dd:ee:03", "Tablet", WifiP2pDevice.AVAILABLE)
        )

        val merged = DeviceConnectionHelper.mergeConnectedDevices(groupDevices, discoveredPeers)
        assertEquals(2, merged.size)
        assertEquals("Pixel 9", merged[0].deviceName)
        assertTrue(merged[0].isGroupOwner)
        assertEquals("Galaxy S24", merged[1].deviceName)
        assertFalse(merged[1].isGroupOwner)
    }

    @Test
    fun `mergeConnectedDevices deduplicates by name when MAC is placeholder`() {
        val groupDevices = listOf(
            ConnectedDeviceUi(
                deviceName = "Redmi Note",
                deviceAddress = QrPairingPayload.PLACEHOLDER_MAC,
                primaryDeviceType = "Phone",
                isGroupOwner = false
            )
        )
        val discoveredPeers = listOf(
            PeerDeviceUi("Redmi Note", "", "Phone", WifiP2pDevice.CONNECTED)
        )

        val merged = DeviceConnectionHelper.mergeConnectedDevices(groupDevices, discoveredPeers)
        assertEquals(1, merged.size)
    }

    @Test
    fun `pendingPeers selects invited and actively connecting devices`() {
        val peers = listOf(
            PeerDeviceUi("Peer A", "00:11:22:33:44:01", "Phone", WifiP2pDevice.INVITED),
            PeerDeviceUi("Peer B", "00:11:22:33:44:02", "Phone", WifiP2pDevice.AVAILABLE),
            PeerDeviceUi("Peer C", "00:11:22:33:44:03", "Phone", WifiP2pDevice.CONNECTED)
        )

        val pending = DeviceConnectionHelper.pendingPeers(peers, connectingPeerAddress = "00:11:22:33:44:02")
        assertEquals(2, pending.size)
        assertEquals("Peer A", pending[0].deviceName)
        assertEquals("Peer B", pending[1].deviceName)
    }
}
