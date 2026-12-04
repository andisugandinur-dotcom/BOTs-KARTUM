package com.example

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.transfer.HttpUploadMethod
import com.example.core.transfer.OnlineTransferEngine
import com.example.core.transfer.OnlineTransferMode
import com.example.core.transfer.OnlineTransferPhase
import com.example.core.transfer.QueuedFile
import com.example.data.local.CloudSyncStatus
import com.example.data.local.TransferDatabase
import com.example.data.local.TransferDirection
import com.example.data.local.TransferStatus
import com.example.data.repository.CloudTransferRepository
import com.example.data.repository.TransferHistoryRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import java.security.MessageDigest
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OnlineTransferEngineTest {

    private lateinit var context: Context
    private lateinit var db: TransferDatabase
    private lateinit var historyRepo: TransferHistoryRepository
    private lateinit var cloudRepo: CloudTransferRepository
    private lateinit var engine: OnlineTransferEngine
    private val tempFiles = mutableListOf<File>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, TransferDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        historyRepo = TransferHistoryRepository(db.transferDao())
        cloudRepo = CloudTransferRepository(db.cloudDao())
        engine = OnlineTransferEngine(context, historyRepo, cloudRepo)
    }

    @After
    fun tearDown() {
        engine.shutdown()
        db.close()
        tempFiles.forEach { it.delete() }
    }

    private fun createSampleQueuedFile(name: String, content: ByteArray, mimeType: String = "text/plain"): QueuedFile {
        val file = File(context.cacheDir, name)
        file.writeBytes(content)
        tempFiles.add(file)
        return QueuedFile(
            uri = Uri.fromFile(file),
            name = name,
            sizeBytes = content.size.toLong(),
            mimeType = mimeType
        )
    }

    @Test
    fun `url validation and response parsers handle valid and invalid inputs`() {
        assertTrue(OnlineTransferEngine.isValidHttpUrl("https://files.example.com/upload"))
        assertTrue(OnlineTransferEngine.isValidHttpUrl("http://192.168.1.5:8080/api"))
        assertFalse(OnlineTransferEngine.isValidHttpUrl(""))
        assertFalse(OnlineTransferEngine.isValidHttpUrl("ftp://example.com/file"))
        assertFalse(OnlineTransferEngine.isValidHttpUrl("https://"))

        assertEquals(
            "https://cdn.example.com/abc123",
            OnlineTransferEngine.extractShareUrlFromResponse(
                responseBody = """{"status":"ok","downloadUrl":"https://cdn.example.com/abc123"}""",
                fallbackUrl = "https://fallback.example.com"
            )
        )
        assertEquals(
            "https://transfer.sh/xyz/notes.txt",
            OnlineTransferEngine.extractShareUrlFromResponse(
                responseBody = "https://transfer.sh/xyz/notes.txt\n",
                fallbackUrl = "https://fallback.example.com"
            )
        )
        assertEquals(
            "laporan_akhir.pdf",
            OnlineTransferEngine.extractFilenameFromDisposition("attachment; filename=\"laporan_akhir.pdf\"")
        )
    }

    @Test
    fun `executeUploadFiles sends real POST multipart and updates room history and cloud link`() = runBlocking {
        val payload = "Halo KilatDrop Online Multipart Test 123456!".toByteArray(Charsets.UTF_8)
        val queuedFile = createSampleQueuedFile("dokumen_online.txt", payload)

        val server = ServerSocket(0)
        var capturedRequest = ""
        val serverThread = thread {
            server.use { srv ->
                srv.accept().use { client ->
                    val input = client.getInputStream()
                    val rawBytes = readHttpMessage(input)
                    capturedRequest = rawBytes.toString(Charsets.UTF_8)
                    val jsonResp = """{"url":"http://127.0.0.1:${srv.localPort}/files/dokumen_online.txt"}"""
                    val resp = (
                        "HTTP/1.1 200 OK\r\n" +
                            "Content-Type: application/json\r\n" +
                            "Content-Length: ${jsonResp.toByteArray().size}\r\n" +
                            "Connection: close\r\n\r\n" +
                            jsonResp
                        ).toByteArray(Charsets.UTF_8)
                    client.getOutputStream().write(resp)
                    client.getOutputStream().flush()
                }
            }
        }

        val phase = engine.executeUploadFiles(
            files = listOf(queuedFile),
            endpointUrl = "http://127.0.0.1:${server.localPort}/upload",
            method = HttpUploadMethod.POST_MULTIPART,
            bearerToken = "rahasia-123"
        )
        serverThread.join(5_000)

        assertTrue("Expected Completed but got $phase", phase is OnlineTransferPhase.Completed)
        val completed = phase as OnlineTransferPhase.Completed
        assertEquals(OnlineTransferMode.UPLOAD, completed.mode)
        assertEquals(1, completed.fileCount)
        assertEquals(payload.size.toLong(), completed.totalBytes)
        assertTrue(completed.resultUrls.first().endsWith("/files/dokumen_online.txt"))

        assertTrue(capturedRequest.contains("POST /upload HTTP/1.1"))
        assertTrue(capturedRequest.contains("Authorization: Bearer rahasia-123"))
        assertTrue(capturedRequest.contains("filename=\"dokumen_online.txt\""))
        assertTrue(capturedRequest.contains("Halo KilatDrop Online Multipart Test 123456!"))

        val records = historyRepo.allRecords.first()
        assertEquals(1, records.size)
        assertEquals(TransferDirection.SENT.name, records[0].direction)
        assertEquals(TransferStatus.COMPLETED.name, records[0].status)
        assertEquals(expectedSha256(payload), records[0].sha256Hash)

        val cloudFiles = cloudRepo.allCloudFiles.first()
        assertEquals(1, cloudFiles.size)
        assertEquals(CloudSyncStatus.SYNCED.name, cloudFiles[0].syncStatus)
        assertTrue(cloudFiles[0].shareLink.endsWith("/files/dokumen_online.txt"))
    }

    @Test
    fun `executeUploadFiles sends PUT raw stream and handles server errors accurately`() = runBlocking {
        val payload = ByteArray(2048) { (it % 127).toByte() }
        val queuedFile = createSampleQueuedFile("biner.dat", payload, "application/octet-stream")

        val okServer = ServerSocket(0)
        var capturedHeaders = ""
        val okThread = thread {
            okServer.use { srv ->
                srv.accept().use { client ->
                    val rawBytes = readHttpMessage(client.getInputStream())
                    capturedHeaders = rawBytes.toString(Charsets.ISO_8859_1).substringBefore("\r\n\r\n")
                    val body = "https://mirror.example.org/biner.dat"
                    val resp = "HTTP/1.1 201 Created\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body"
                    client.getOutputStream().write(resp.toByteArray(Charsets.UTF_8))
                }
            }
        }

        val okPhase = engine.executeUploadFiles(
            files = listOf(queuedFile),
            endpointUrl = "http://127.0.0.1:${okServer.localPort}/put/biner.dat",
            method = HttpUploadMethod.PUT_STREAM
        )
        okThread.join(5_000)

        assertTrue(okPhase is OnlineTransferPhase.Completed)
        assertTrue(capturedHeaders.startsWith("PUT /put/biner.dat"))
        assertTrue(capturedHeaders.contains("X-File-Name: biner.dat"))

        // Verify non-2xx fails cleanly and logs FAILED in Room
        val errServer = ServerSocket(0)
        val errThread = thread {
            errServer.use { srv ->
                srv.accept().use { client ->
                    readHttpMessage(client.getInputStream())
                    val err = "Unauthorized"
                    val resp = "HTTP/1.1 401 Unauthorized\r\nContent-Length: ${err.length}\r\nConnection: close\r\n\r\n$err"
                    client.getOutputStream().write(resp.toByteArray(Charsets.UTF_8))
                }
            }
        }

        val failPhase = engine.executeUploadFiles(
            files = listOf(queuedFile),
            endpointUrl = "http://127.0.0.1:${errServer.localPort}/put/biner.dat",
            method = HttpUploadMethod.PUT_STREAM
        )
        errThread.join(5_000)

        assertTrue(failPhase is OnlineTransferPhase.Failed)
        assertTrue((failPhase as OnlineTransferPhase.Failed).reason.contains("401"))
        val failedRecords = historyRepo.getByStatus(TransferStatus.FAILED).first()
        assertEquals(1, failedRecords.size)
    }

    @Test
    fun `executeDownloadFromUrl saves real bytes and records COMPLETED in history`() = runBlocking {
        val expectedBytes = "Konten File Unduhan KilatDrop 2026".toByteArray(Charsets.UTF_8)
        val server = ServerSocket(0)
        val serverThread = thread {
            server.use { srv ->
                srv.accept().use { client ->
                    val reader = client.getInputStream().bufferedReader()
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    val header = (
                        "HTTP/1.1 200 OK\r\n" +
                            "Content-Type: text/plain; charset=utf-8\r\n" +
                            "Content-Disposition: attachment; filename=\"catatan_server.txt\"\r\n" +
                            "Content-Length: ${expectedBytes.size}\r\n" +
                            "Connection: close\r\n\r\n"
                        ).toByteArray(Charsets.UTF_8)
                    client.getOutputStream().write(header)
                    client.getOutputStream().write(expectedBytes)
                    client.getOutputStream().flush()
                }
            }
        }

        val phase = engine.executeDownloadFromUrl(
            fileUrl = "http://127.0.0.1:${server.localPort}/file",
            saveToDownloads = false
        )
        serverThread.join(5_000)

        assertTrue("Expected Completed but got $phase", phase is OnlineTransferPhase.Completed)
        val completed = phase as OnlineTransferPhase.Completed
        assertEquals(OnlineTransferMode.DOWNLOAD, completed.mode)
        assertEquals("catatan_server.txt", completed.savedFileName)
        assertNotNull(completed.savedUri)

        val actualBytes = context.contentResolver.openInputStream(completed.savedUri!!)?.use { it.readBytes() }
        assertArrayEquals(expectedBytes, actualBytes)

        val records = historyRepo.allRecords.first()
        assertEquals(1, records.size)
        assertEquals(TransferDirection.RECEIVED.name, records[0].direction)
        assertEquals(TransferStatus.COMPLETED.name, records[0].status)
        assertEquals("catatan_server.txt", records[0].fileName)
        assertEquals(expectedSha256(expectedBytes), records[0].sha256Hash)
    }

    @Test
    fun `direct http share server serves landing html, downloads exact bytes, and rejects wrong token`() = runBlocking {
        val fileBytes = "Direct HTTP Share Payload XYZ".toByteArray(Charsets.UTF_8)
        val queuedFile = createSampleQueuedFile("berbagi_web.txt", fileBytes)

        val state = engine.startHttpShareServer(files = listOf(queuedFile), preferredPort = 0)
        assertTrue(state.isRunning)
        assertTrue(state.port > 0)
        assertTrue(state.shareUrl.contains("/s/${state.token}"))

        val baseUrl = "http://127.0.0.1:${state.port}"

        // 1. Landing page HTML
        val landingConn = (URL("$baseUrl/s/${state.token}").openConnection() as HttpURLConnection)
        assertEquals(200, landingConn.responseCode)
        val html = landingConn.inputStream.bufferedReader().use { it.readText() }
        assertTrue(html.contains("berbagi_web.txt"))
        assertTrue(html.contains("/dl/${state.token}/0"))
        landingConn.disconnect()

        // 2. Direct file download
        val dlConn = (URL("$baseUrl/dl/${state.token}/0").openConnection() as HttpURLConnection)
        assertEquals(200, dlConn.responseCode)
        val downloaded = dlConn.inputStream.use { it.readBytes() }
        dlConn.disconnect()
        assertArrayEquals(fileBytes, downloaded)

        // 3. Invalid token must return 404
        val badConn = (URL("$baseUrl/dl/wrongtoken12/0").openConnection() as HttpURLConnection)
        assertEquals(404, badConn.responseCode)
        badConn.disconnect()

        // Allow coroutine inside server handler to finish updating counter and Room record
        Thread.sleep(200)
        assertEquals(1, engine.httpShareState.value.downloadCount)
        val sentRecords = historyRepo.getByDirection(TransferDirection.SENT.name).first()
        assertEquals(1, sentRecords.size)
        assertEquals(TransferStatus.COMPLETED.name, sentRecords[0].status)
        assertEquals("HTTP Direct Share", sentRecords[0].encryptionCipher)

        engine.stopHttpShareServer()
        assertFalse(engine.httpShareState.value.isRunning)
    }

    private fun readHttpMessage(input: java.io.InputStream): ByteArray {
        val buffer = ByteArrayOutputStream()
        val temp = ByteArray(4096)
        var headerEnd = -1
        var expectedTotal = -1
        while (true) {
            val read = input.read(temp)
            if (read <= 0) break
            buffer.write(temp, 0, read)
            val current = buffer.toByteArray()
            if (headerEnd < 0) {
                val asText = current.toString(Charsets.ISO_8859_1)
                val idx = asText.indexOf("\r\n\r\n")
                if (idx >= 0) {
                    headerEnd = idx + 4
                    val contentLengthMatch = Regex("Content-Length:\\s*(\\d+)", RegexOption.IGNORE_CASE)
                        .find(asText.substring(0, idx))
                    val len = contentLengthMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
                    if (len != null) {
                        expectedTotal = headerEnd + len
                    }
                }
            }
            if (expectedTotal > 0 && buffer.size() >= expectedTotal) {
                break
            }
        }
        return buffer.toByteArray()
    }

    private fun expectedSha256(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }
    }
}
