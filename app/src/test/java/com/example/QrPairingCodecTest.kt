package com.example

import com.example.core.p2p.QrPairingCodec
import com.example.core.p2p.QrPairingPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QrPairingCodecTest {

    @Test
    fun encodeAndDecode_kilatDropPayloadRoundTrip() {
        val original = QrPairingPayload(
            deviceName = "Pixel 9 Andi & Co",
            deviceAddress = "aa:bb:cc:dd:ee:ff",
            networkName = "DIRECT-XY-KilatDrop",
            passphrase = "pass+word/123"
        )

        val encoded = QrPairingCodec.encode(original)
        assertTrue(encoded.startsWith("kilatdrop://pair?"))

        val decoded = QrPairingCodec.decode(encoded)
        assertNotNull(decoded)
        assertEquals(original.deviceName, decoded?.deviceName)
        assertEquals(original.deviceAddress, decoded?.deviceAddress)
        assertEquals(original.networkName, decoded?.networkName)
        assertEquals(original.passphrase, decoded?.passphrase)
        assertTrue(decoded!!.hasDirectGroupCredentials())
    }

    @Test
    fun encode_omitsPlaceholderMacAddress() {
        val payload = QrPairingPayload(
            deviceName = "Galaxy S24",
            deviceAddress = QrPairingPayload.PLACEHOLDER_MAC,
            networkName = "DIRECT-AB-Host",
            passphrase = "secret88"
        )
        assertFalse(payload.hasValidDeviceAddress())
        val encoded = QrPairingCodec.encode(payload)
        assertFalse(encoded.contains("02:00:00:00:00:00"))
        assertFalse(encoded.contains("02%3A00"))

        val decoded = QrPairingCodec.decode(encoded)
        assertNotNull(decoded)
        assertNull(decoded?.deviceAddress)
        assertTrue(decoded!!.hasDirectGroupCredentials())
    }

    @Test
    fun decode_supportsStandardWifiQrFormat() {
        val standardQr = "WIFI:T:WPA;S:DIRECT-99-Kilat;P:p\\;ass\\:123;;"
        val decoded = QrPairingCodec.decode(standardQr)
        assertNotNull(decoded)
        assertEquals("DIRECT-99-Kilat", decoded?.networkName)
        assertEquals("p;ass:123", decoded?.passphrase)
        assertTrue(decoded!!.isConnectable())
    }

    @Test
    fun decode_supportsCameraQrAndOpenWifiQr() {
        val camQr = "botsdrop://camera?v=1&url=http%3A%2F%2F10.5.5.9%3A8080&name=GoPro+Hero&preset=GOPRO&ssid=GP_AP&wp=secret123"
        val decodedCam = QrPairingCodec.decode(camQr)
        assertNotNull(decodedCam)
        assertEquals("GoPro Hero", decodedCam?.deviceName)
        assertEquals("GP_AP", decodedCam?.networkName)
        assertEquals("secret123", decodedCam?.passphrase)
        assertEquals(camQr, decodedCam?.rawText)

        val openWifiQr = "WIFI:T:nopass;S:ESP32_CAM;;"
        val decodedOpenWifi = QrPairingCodec.decode(openWifiQr)
        assertNotNull(decodedOpenWifi)
        assertEquals("ESP32_CAM", decodedOpenWifi?.networkName)

        val plainIpQr = QrPairingCodec.decode("192.168.4.1/capture")
        assertNotNull(plainIpQr)
        assertEquals("http://192.168.4.1/capture", plainIpQr?.rawText)
    }

    @Test
    fun decode_rejectsUnrelatedOrIncompleteQrCodes() {
        assertNull(QrPairingCodec.decode(""))
        assertNull(QrPairingCodec.decode("https://example.com"))
        assertNull(QrPairingCodec.decode("kilatdrop://pair?v=1&n=OnlyName"))
        assertNull(QrPairingCodec.decode("kilatdrop://pair?v=1&n=BadMac&a=02:00:00:00:00:00"))
    }
}
