package com.example

import com.example.core.camera.CameraConnectionState
import com.example.core.camera.CameraProtocolPreset
import com.example.core.camera.WifiCameraManager
import com.example.core.camera.WifiCameraQrCodec
import com.example.core.camera.WifiCameraQrPayload
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class WifiCameraManagerTest {

    @Test
    fun parseGoProMediaList_extractsPhotosAndVideos() {
        val context = RuntimeEnvironment.getApplication()
        val manager = WifiCameraManager(context)
        try {
            val json = """
                {
                  "id": "12345",
                  "media": [
                    {
                      "d": "100GOPRO",
                      "fs": [
                        { "n": "GOPR0101.JPG", "s": "2450123" },
                        { "n": "GH010102.MP4", "s": "45123456" }
                      ]
                    }
                  ]
                }
            """.trimIndent()

            val items = manager.parseGoProMediaList("http://10.5.5.9:8080", json)
            assertEquals(2, items.size)

            assertEquals("GOPR0101.JPG", items[0].name)
            assertTrue(items[0].isImage)
            assertFalse(items[0].isVideo)
            assertEquals(2450123L, items[0].sizeBytes)
            assertEquals("http://10.5.5.9:8080/videos/DCIM/100GOPRO/GOPR0101.JPG", items[0].downloadUrl)
            assertEquals("http://10.5.5.9:8080/gopro/media/thumbnail?path=100GOPRO/GOPR0101.JPG", items[0].thumbnailUrl)

            assertEquals("GH010102.MP4", items[1].name)
            assertTrue(items[1].isVideo)
            assertEquals(45123456L, items[1].sizeBytes)
        } finally {
            manager.shutdown()
        }
    }

    @Test
    fun parseCanonCcapiContents_extractsRelativeUrls() {
        val context = RuntimeEnvironment.getApplication()
        val manager = WifiCameraManager(context)
        try {
            val json = """
                {
                  "url": [
                    "/ccapi/ver100/contents/sd/100CANON/IMG_0001.JPG",
                    "/ccapi/ver100/contents/sd/100CANON/MVI_0002.MP4"
                  ]
                }
            """.trimIndent()

            val items = manager.parseCanonCcapiContents("http://192.168.1.2:8080", json)
            assertEquals(2, items.size)
            assertEquals("IMG_0001.JPG", items[0].name)
            assertEquals("http://192.168.1.2:8080/ccapi/ver100/contents/sd/100CANON/IMG_0001.JPG", items[0].downloadUrl)
            assertTrue(items[0].isImage)
            assertEquals("MVI_0002.MP4", items[1].name)
            assertTrue(items[1].isVideo)
        } finally {
            manager.shutdown()
        }
    }

    @Test
    fun connectCaptureAndDownload_realLocalHttpCameraServer() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val manager = WifiCameraManager(context)
        val jpegBytes = byteArrayOf(
            0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(),
            0x00, 0x10, 0x4A, 0x46, 0x49, 0x46, 0x00, 0x01,
            0xFF.toByte(), 0xD9.toByte()
        )
        val videoBytes = "FAKE_MP4_PAYLOAD_BOTSDROP_CAMERA".toByteArray(Charsets.UTF_8)

        val serverSocket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        val running = java.util.concurrent.atomic.AtomicBoolean(true)
        val serverThread = thread(start = true) {
            while (running.get()) {
                val client = runCatching { serverSocket.accept() }.getOrNull() ?: break
                thread(start = true) {
                    client.use { sock ->
                        val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
                        val requestLine = reader.readLine() ?: return@use
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isBlank()) break
                        }
                        val path = requestLine.split(" ").getOrNull(1) ?: "/"
                        val out = sock.getOutputStream()
                        when (path) {
                            "/DCIM/" -> {
                                val html = """
                                    <html><body>
                                      <a href="/DCIM/100MEDIA/">100MEDIA/</a>
                                    </body></html>
                                """.trimIndent().toByteArray(Charsets.UTF_8)
                                out.write(
                                    ("HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: ${html.size}\r\n\r\n")
                                        .toByteArray(Charsets.UTF_8)
                                )
                                out.write(html)
                            }
                            "/DCIM/100MEDIA/" -> {
                                val html = """
                                    <html><body>
                                      <a href="IMG_2026.JPG">IMG_2026.JPG</a>
                                      <a href="CLIP_01.MP4">CLIP_01.MP4</a>
                                    </body></html>
                                """.trimIndent().toByteArray(Charsets.UTF_8)
                                out.write(
                                    ("HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: ${html.size}\r\n\r\n")
                                        .toByteArray(Charsets.UTF_8)
                                )
                                out.write(html)
                            }
                            "/DCIM/100MEDIA/IMG_2026.JPG", "/capture" -> {
                                out.write(
                                    ("HTTP/1.1 200 OK\r\nContent-Type: image/jpeg\r\nContent-Length: ${jpegBytes.size}\r\n\r\n")
                                        .toByteArray(Charsets.UTF_8)
                                )
                                out.write(jpegBytes)
                            }
                            "/DCIM/100MEDIA/CLIP_01.MP4" -> {
                                out.write(
                                    ("HTTP/1.1 200 OK\r\nContent-Type: video/mp4\r\nContent-Length: ${videoBytes.size}\r\n\r\n")
                                        .toByteArray(Charsets.UTF_8)
                                )
                                out.write(videoBytes)
                            }
                            else -> {
                                out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\n\r\n".toByteArray(Charsets.UTF_8))
                            }
                        }
                        out.flush()
                    }
                }
            }
        }

        try {
            val baseUrl = "http://127.0.0.1:${serverSocket.localPort}"
            val state = manager.connectToCameraInternal(baseUrl, CameraProtocolPreset.AUTO)
            assertTrue("Expected Connected state, got $state", state is CameraConnectionState.Connected)
            val connected = state as CameraConnectionState.Connected
            assertEquals("$baseUrl/capture", connected.snapshotUrl)
            assertEquals(2, connected.files.size)
            assertTrue(connected.files.any { it.name == "IMG_2026.JPG" && it.isImage })
            assertTrue(connected.files.any { it.name == "CLIP_01.MP4" && it.isVideo })

            val snapped = manager.captureAndSaveSnapshot(saveToDownloads = false)
            assertNotNull("Expected snapshot capture to succeed", snapped)
            assertTrue(snapped!!.isDownloaded)
            assertNotNull(snapped.localSavedUri)
            val snappedPath = snapped.localFilePath
            assertNotNull(snappedPath)
            assertEquals(jpegBytes.size.toLong(), File(snappedPath!!).length())

            val clip = connected.files.first { it.name == "CLIP_01.MP4" }
            val downloadedClip = manager.downloadCameraFile(clip, saveToDownloads = false)
            assertNotNull("Expected MP4 download to succeed", downloadedClip)
            assertTrue(downloadedClip!!.isDownloaded)
            assertNotNull(downloadedClip.localSavedUri)
            assertEquals(videoBytes.size.toLong(), downloadedClip.sizeBytes)
            assertEquals("FAKE_MP4_PAYLOAD_BOTSDROP_CAMERA", File(downloadedClip.localFilePath!!).readText())
        } finally {
            running.set(false)
            runCatching { serverSocket.close() }
            runCatching { serverThread.join(1000) }
            manager.shutdown()
        }
    }

    @Test
    fun wifiCameraQrCodec_roundTripAndIpDecode() {
        val original = WifiCameraQrPayload(
            cameraUrl = "http://10.5.5.9:8080",
            cameraName = "GoPro Hero 12",
            preset = CameraProtocolPreset.GOPRO,
            wifiSsid = "GOPRO_HERO12",
            wifiPassword = "cam+pass/99",
            username = "admin",
            password = "pw!"
        )
        val encoded = WifiCameraQrCodec.encode(original)
        assertTrue(encoded.startsWith("botsdrop://camera?"))

        val decoded = WifiCameraQrCodec.decode(encoded)
        assertNotNull(decoded)
        assertEquals(original.cameraUrl, decoded?.cameraUrl)
        assertEquals(original.cameraName, decoded?.cameraName)
        assertEquals(original.preset, decoded?.preset)
        assertEquals(original.wifiSsid, decoded?.wifiSsid)
        assertEquals(original.wifiPassword, decoded?.wifiPassword)
        assertEquals(original.username, decoded?.username)
        assertEquals(original.password, decoded?.password)

        val ipOnly = WifiCameraQrCodec.decode("192.168.4.1/capture")
        assertNotNull(ipOnly)
        assertEquals("http://192.168.4.1/capture", ipOnly?.cameraUrl)
        assertEquals(CameraProtocolPreset.IP_SNAPSHOT, ipOnly?.preset)
    }

    @Test
    fun connectViaCameraQrInternal_connectsUsingEncodedBotsdropCameraQr() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val manager = WifiCameraManager(context)
        val jpegBytes = byteArrayOf(
            0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(),
            0x00, 0x10, 0x4A, 0x46, 0x49, 0x46, 0x00, 0x01,
            0xFF.toByte(), 0xD9.toByte()
        )
        val serverSocket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val running = java.util.concurrent.atomic.AtomicBoolean(true)
        val serverThread = thread(start = true) {
            while (running.get()) {
                val client = runCatching { serverSocket.accept() }.getOrNull() ?: break
                thread(start = true) {
                    client.use { sock ->
                        val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
                        val requestLine = reader.readLine() ?: return@use
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isBlank()) break
                        }
                        val path = requestLine.split(" ").getOrNull(1) ?: "/"
                        val out = sock.getOutputStream()
                        if (path == "/capture") {
                            out.write(
                                ("HTTP/1.1 200 OK\r\nContent-Type: image/jpeg\r\nContent-Length: ${jpegBytes.size}\r\n\r\n")
                                    .toByteArray(Charsets.UTF_8)
                            )
                            out.write(jpegBytes)
                        } else {
                            out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\n\r\n".toByteArray(Charsets.UTF_8))
                        }
                        out.flush()
                    }
                }
            }
        }

        try {
            val qrUri = WifiCameraQrCodec.encode(
                WifiCameraQrPayload(
                    cameraUrl = "http://127.0.0.1:${serverSocket.localPort}/capture",
                    cameraName = "ESP32 Studio",
                    preset = CameraProtocolPreset.IP_SNAPSHOT
                )
            )
            val result = manager.connectViaCameraQrInternal(qrUri)
            assertTrue("Expected Connected state, got $result", result is CameraConnectionState.Connected)
            val connected = result as CameraConnectionState.Connected
            assertEquals(CameraProtocolPreset.IP_SNAPSHOT, connected.preset)
            assertEquals("http://127.0.0.1:${serverSocket.localPort}/capture", connected.snapshotUrl)
        } finally {
            running.set(false)
            runCatching { serverSocket.close() }
            runCatching { serverThread.join(1000) }
            manager.shutdown()
        }
    }
}
