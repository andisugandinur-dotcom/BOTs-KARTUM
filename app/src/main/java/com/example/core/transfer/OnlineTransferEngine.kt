package com.example.core.transfer

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.example.data.local.CloudSyncStatus
import com.example.data.local.TransferDirection
import com.example.data.local.TransferRecordEntity
import com.example.data.local.TransferStatus
import com.example.data.repository.CloudTransferRepository
import com.example.data.repository.TransferHistoryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

enum class HttpUploadMethod(val label: String) {
    POST_MULTIPART("POST Multipart"),
    PUT_STREAM("PUT Raw Stream")
}

enum class OnlineTransferMode {
    UPLOAD,
    DOWNLOAD
}

sealed interface OnlineTransferPhase {
    data object Idle : OnlineTransferPhase

    data class Transferring(
        val mode: OnlineTransferMode,
        val currentFileName: String,
        val currentFileIndex: Int,
        val totalFiles: Int,
        val bytesTransferred: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long,
        val targetLabel: String,
        val etaSeconds: Long = 0L,
        val peakSpeedBytesPerSec: Long = 0L
    ) : OnlineTransferPhase

    data class Completed(
        val mode: OnlineTransferMode,
        val targetLabel: String,
        val fileCount: Int,
        val totalBytes: Long,
        val averageSpeedBytesPerSec: Long,
        val resultUrls: List<String>,
        val savedUri: Uri? = null,
        val savedFileName: String? = null
    ) : OnlineTransferPhase

    data class Failed(
        val reason: String
    ) : OnlineTransferPhase
}

data class HttpShareServerState(
    val isRunning: Boolean = false,
    val shareUrl: String = "",
    val token: String = "",
    val port: Int = 0,
    val fileNames: List<String> = emptyList(),
    val totalBytes: Long = 0L,
    val downloadCount: Int = 0,
    val errorMessage: String? = null
)

class OnlineTransferEngine(
    private val context: Context,
    private val historyRepository: TransferHistoryRepository,
    private val cloudRepository: CloudTransferRepository? = null
) {
    companion object {
        const val DEFAULT_SHARE_PORT = 8990
        private const val CHUNK_SIZE_BYTES = 64 * 1024
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 30_000
        private const val PROGRESS_EMIT_INTERVAL_MS = 80L
        private const val MAX_REDIRECTS = 5

        fun isValidHttpUrl(rawUrl: String): Boolean {
            return parseHttpUri(rawUrl) != null
        }

        fun parseHttpUri(rawUrl: String): URI? {
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty()) return null
            return runCatching {
                val uri = URI(trimmed)
                val scheme = uri.scheme?.lowercase(Locale.US)
                if ((scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()) {
                    uri
                } else {
                    null
                }
            }.getOrNull()
        }

        fun extractShareUrlFromResponse(responseBody: String, fallbackUrl: String): String {
            val trimmed = responseBody.trim()
            if (trimmed.isEmpty()) return fallbackUrl
            if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                val firstLine = trimmed.lineSequence().firstOrNull()?.trim().orEmpty()
                if (isValidHttpUrl(firstLine)) return firstLine
            }
            if (trimmed.startsWith("{")) {
                runCatching {
                    val json = JSONObject(trimmed)
                    val directKeys = listOf("url", "downloadUrl", "download_url", "shareUrl", "share_url", "share_link", "link")
                    for (key in directKeys) {
                        val candidate = json.optString(key, "").trim()
                        if (isValidHttpUrl(candidate)) return candidate
                    }
                    val dataObj = json.optJSONObject("data")
                    if (dataObj != null) {
                        for (key in directKeys) {
                            val candidate = dataObj.optString(key, "").trim()
                            if (isValidHttpUrl(candidate)) return candidate
                        }
                    }
                }
            }
            return fallbackUrl
        }

        fun extractFilenameFromDisposition(disposition: String?): String? {
            if (disposition.isNullOrBlank()) return null
            val utf8Match = Regex("filename\\*\\s*=\\s*UTF-8''([^;]+)", RegexOption.IGNORE_CASE)
                .find(disposition)
                ?.groupValues
                ?.getOrNull(1)
                ?.trim()
            if (!utf8Match.isNullOrBlank()) {
                return sanitizeFileName(runCatching { URLDecoder.decode(utf8Match, "UTF-8") }.getOrDefault(utf8Match))
            }
            val quotedMatch = Regex("filename\\s*=\\s*\"([^\"]+)\"", RegexOption.IGNORE_CASE)
                .find(disposition)
                ?.groupValues
                ?.getOrNull(1)
                ?.trim()
            if (!quotedMatch.isNullOrBlank()) return sanitizeFileName(quotedMatch)

            val bareMatch = Regex("filename\\s*=\\s*([^;]+)", RegexOption.IGNORE_CASE)
                .find(disposition)
                ?.groupValues
                ?.getOrNull(1)
                ?.trim()
                ?.trim('"')
            if (!bareMatch.isNullOrBlank()) return sanitizeFileName(bareMatch)
            return null
        }

        fun sanitizeFileName(raw: String): String {
            val base = raw.substringAfterLast('/').substringAfterLast('\\').trim()
            val cleaned = base.replace(Regex("[\\r\\n\"<>|:*?]"), "_")
            return if (cleaned.isBlank()) "file_${System.currentTimeMillis()}" else cleaned
        }

        fun resolveLocalIpv4Address(): String {
            return runCatching {
                val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                val candidates = interfaces
                    .filter { it.isUp && !it.isLoopback }
                    .flatMap { iface ->
                        iface.inetAddresses.toList()
                            .filterIsInstance<Inet4Address>()
                            .filter { !it.isLoopbackAddress }
                            .map { iface.name.lowercase(Locale.US) to it }
                    }
                val preferred = candidates.firstOrNull { (name, addr) ->
                    addr.isSiteLocalAddress && (name.startsWith("wlan") || name.startsWith("eth") || name.startsWith("ap"))
                } ?: candidates.firstOrNull { (_, addr) -> addr.isSiteLocalAddress }
                ?: candidates.firstOrNull()
                preferred?.second?.hostAddress ?: "127.0.0.1"
            }.getOrDefault("127.0.0.1")
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _phase = MutableStateFlow<OnlineTransferPhase>(OnlineTransferPhase.Idle)
    val phase: StateFlow<OnlineTransferPhase> = _phase.asStateFlow()

    private val _httpShareState = MutableStateFlow(HttpShareServerState())
    val httpShareState: StateFlow<HttpShareServerState> = _httpShareState.asStateFlow()

    private var activeJob: Job? = null
    @Volatile
    private var activeConnection: HttpURLConnection? = null
    private val cancelled = AtomicBoolean(false)

    private var shareServerJob: Job? = null
    @Volatile
    private var shareServerSocket: ServerSocket? = null
    private val shareDownloadCounter = AtomicInteger(0)

    fun startUploadFiles(
        files: List<QueuedFile>,
        endpointUrl: String,
        method: HttpUploadMethod = HttpUploadMethod.POST_MULTIPART,
        bearerToken: String = "",
        onServiceStateChange: ((running: Boolean, status: String, progressPercent: Int) -> Unit)? = null
    ) {
        activeJob?.cancel()
        cancelled.set(false)
        activeJob = scope.launch {
            try {
                onServiceStateChange?.invoke(true, "Mengirim ${files.size} file ke server...", 0)
                val result = executeUploadFiles(
                    files = files,
                    endpointUrl = endpointUrl,
                    method = method,
                    bearerToken = bearerToken,
                    onProgressNotification = { status, percent ->
                        onServiceStateChange?.invoke(true, status, percent)
                    }
                )
                onServiceStateChange?.invoke(false, "Selesai", if (result is OnlineTransferPhase.Completed) 100 else -1)
            } finally {
                onServiceStateChange?.invoke(false, "Selesai", -1)
            }
        }
    }

    fun startDownloadFromUrl(
        fileUrl: String,
        customFileName: String? = null,
        bearerToken: String = "",
        saveToDownloads: Boolean = true,
        cloudFileId: Long? = null,
        onServiceStateChange: ((running: Boolean, status: String, progressPercent: Int) -> Unit)? = null
    ) {
        activeJob?.cancel()
        cancelled.set(false)
        activeJob = scope.launch {
            try {
                onServiceStateChange?.invoke(true, "Mengunduh file dari internet...", 0)
                val result = executeDownloadFromUrl(
                    fileUrl = fileUrl,
                    customFileName = customFileName,
                    bearerToken = bearerToken,
                    saveToDownloads = saveToDownloads,
                    cloudFileId = cloudFileId,
                    onProgressNotification = { status, percent ->
                        onServiceStateChange?.invoke(true, status, percent)
                    }
                )
                onServiceStateChange?.invoke(false, "Selesai", if (result is OnlineTransferPhase.Completed) 100 else -1)
            } finally {
                onServiceStateChange?.invoke(false, "Selesai", -1)
            }
        }
    }

    suspend fun executeUploadFiles(
        files: List<QueuedFile>,
        endpointUrl: String,
        method: HttpUploadMethod = HttpUploadMethod.POST_MULTIPART,
        bearerToken: String = "",
        onProgressNotification: ((status: String, progressPercent: Int) -> Unit)? = null
    ): OnlineTransferPhase {
        val parsedUri = parseHttpUri(endpointUrl)
        if (parsedUri == null) {
            val failed = OnlineTransferPhase.Failed("URL server harus diawali http:// atau https:// yang valid.")
            _phase.value = failed
            return failed
        }
        if (files.isEmpty()) {
            val failed = OnlineTransferPhase.Failed("Pilih minimal satu file untuk dikirim secara online.")
            _phase.value = failed
            return failed
        }

        val targetHost = parsedUri.host ?: endpointUrl
        val isHttps = parsedUri.scheme.equals("https", ignoreCase = true)
        val cipherLabel = if (isHttps) "TLS / HTTPS" else "HTTP/1.1"
        val resolvedFiles = files.map { file ->
            if (file.sizeBytes > 0L) file else file.copy(sizeBytes = resolveUriSize(file.uri))
        }
        val totalBatchBytes = resolvedFiles.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        var transferredBatchBytes = 0L
        val sessionStartMs = System.currentTimeMillis()
        val resultUrls = mutableListOf<String>()
        cancelled.set(false)

        for ((index, file) in resolvedFiles.withIndex()) {
            if (cancelled.get()) {
                val failed = OnlineTransferPhase.Failed("Pengiriman online dibatalkan.")
                _phase.value = failed
                return failed
            }

            val historyId = historyRepository.insert(
                TransferRecordEntity(
                    fileName = file.name,
                    fileSizeBytes = file.sizeBytes.coerceAtLeast(0L),
                    mimeType = file.mimeType,
                    direction = TransferDirection.SENT.name,
                    peerDeviceName = targetHost,
                    status = TransferStatus.PENDING.name,
                    sha256Hash = "-",
                    encryptionCipher = cipherLabel,
                    averageSpeedBytesPerSec = 0L,
                    localUri = file.uri.toString()
                )
            )

            val cloudId = cloudRepository?.uploadFile(
                fileName = file.name,
                fileSizeBytes = file.sizeBytes.coerceAtLeast(0L),
                mimeType = file.mimeType,
                localUri = file.uri.toString(),
                shareLink = endpointUrl.trim(),
                cloudSessionId = "http-$targetHost",
                initialStatus = CloudSyncStatus.UPLOADING
            )

            var conn: HttpURLConnection? = null
            val fileStartMs = System.currentTimeMillis()
            var fileBytesSent = 0L

            try {
                val inputStream = context.contentResolver.openInputStream(file.uri)
                    ?: throw IllegalStateException("Tidak dapat membuka file ${file.name}")

                conn = (URL(endpointUrl.trim()).openConnection() as HttpURLConnection).apply {
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    doOutput = true
                    doInput = true
                    useCaches = false
                    requestMethod = if (method == HttpUploadMethod.PUT_STREAM) "PUT" else "POST"
                    if (bearerToken.isNotBlank()) {
                        setRequestProperty("Authorization", "Bearer ${bearerToken.trim()}")
                    }
                    setRequestProperty("User-Agent", "BOTsDrop-Android/1.0")
                }
                activeConnection = conn

                val digest = MessageDigest.getInstance("SHA-256")
                val safeName = sanitizeFileName(file.name)
                val safeMime = file.mimeType.ifBlank { "application/octet-stream" }

                if (method == HttpUploadMethod.POST_MULTIPART) {
                    val boundary = "----KilatDropBoundary${UUID.randomUUID().toString().replace("-", "")}"
                    val preamble = (
                        "--$boundary\r\n" +
                            "Content-Disposition: form-data; name=\"file\"; filename=\"$safeName\"\r\n" +
                            "Content-Type: $safeMime\r\n\r\n"
                        ).toByteArray(Charsets.UTF_8)
                    val epilogue = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)
                    conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                    if (file.sizeBytes >= 0L) {
                        val contentLength = preamble.size.toLong() + file.sizeBytes + epilogue.size.toLong()
                        if (contentLength <= Int.MAX_VALUE) {
                            conn.setFixedLengthStreamingMode(contentLength.toInt())
                        } else {
                            conn.setFixedLengthStreamingMode(contentLength)
                        }
                    } else {
                        conn.setChunkedStreamingMode(CHUNK_SIZE_BYTES)
                    }

                    inputStream.use { rawIn ->
                        BufferedOutputStream(conn.outputStream, CHUNK_SIZE_BYTES).use { out ->
                            out.write(preamble)
                            fileBytesSent = streamWithProgress(
                                input = rawIn,
                                output = out,
                                digest = digest,
                                fileSize = file.sizeBytes,
                                baseTransferredBytes = transferredBatchBytes,
                                totalBatchBytes = totalBatchBytes,
                                fileName = file.name,
                                fileIndex = index + 1,
                                totalFiles = resolvedFiles.size,
                                targetLabel = targetHost,
                                mode = OnlineTransferMode.UPLOAD,
                                sessionStartMs = sessionStartMs,
                                cloudFileId = cloudId,
                                onProgressNotification = onProgressNotification
                            )
                            out.write(epilogue)
                            out.flush()
                        }
                    }
                } else {
                    conn.setRequestProperty("Content-Type", safeMime)
                    conn.setRequestProperty("X-File-Name", safeName)
                    if (file.sizeBytes >= 0L) {
                        if (file.sizeBytes <= Int.MAX_VALUE) {
                            conn.setFixedLengthStreamingMode(file.sizeBytes.toInt())
                        } else {
                            conn.setFixedLengthStreamingMode(file.sizeBytes)
                        }
                    } else {
                        conn.setChunkedStreamingMode(CHUNK_SIZE_BYTES)
                    }

                    inputStream.use { rawIn ->
                        BufferedOutputStream(conn.outputStream, CHUNK_SIZE_BYTES).use { out ->
                            fileBytesSent = streamWithProgress(
                                input = rawIn,
                                output = out,
                                digest = digest,
                                fileSize = file.sizeBytes,
                                baseTransferredBytes = transferredBatchBytes,
                                totalBatchBytes = totalBatchBytes,
                                fileName = file.name,
                                fileIndex = index + 1,
                                totalFiles = resolvedFiles.size,
                                targetLabel = targetHost,
                                mode = OnlineTransferMode.UPLOAD,
                                sessionStartMs = sessionStartMs,
                                cloudFileId = cloudId,
                                onProgressNotification = onProgressNotification
                            )
                            out.flush()
                        }
                    }
                }

                val responseCode = conn.responseCode
                val responseText = readResponseBody(conn, responseCode in 200..299)
                if (responseCode !in 200..299) {
                    val snippet = responseText.take(140).ifBlank { conn.responseMessage ?: "HTTP Error" }
                    throw IllegalStateException("Server menolak unggahan (HTTP $responseCode): $snippet")
                }

                val shaHex = digest.digest().joinToString("") { "%02x".format(it) }
                val elapsedMs = (System.currentTimeMillis() - fileStartMs).coerceAtLeast(1L)
                val avgSpeed = (fileBytesSent * 1000L) / elapsedMs
                val resolvedUrl = extractShareUrlFromResponse(responseText, endpointUrl.trim())
                resultUrls.add(resolvedUrl)
                transferredBatchBytes += fileBytesSent

                historyRepository.updateOutcome(
                    id = historyId,
                    status = TransferStatus.COMPLETED,
                    sha256Hash = shaHex,
                    averageSpeedBytesPerSec = avgSpeed,
                    localUri = file.uri.toString()
                )
                if (cloudId != null) {
                    cloudRepository?.updateFileResult(
                        id = cloudId,
                        shareLink = resolvedUrl,
                        status = CloudSyncStatus.SYNCED,
                        uploadProgress = 1f
                    )
                }
            } catch (ce: CancellationException) {
                historyRepository.updateStatus(historyId, TransferStatus.CANCELLED)
                if (cloudId != null) cloudRepository?.updateStatus(cloudId, CloudSyncStatus.ERROR)
                val failed = OnlineTransferPhase.Failed("Pengiriman online dibatalkan.")
                _phase.value = failed
                return failed
            } catch (e: Exception) {
                val status = if (cancelled.get()) TransferStatus.CANCELLED else TransferStatus.FAILED
                historyRepository.updateStatus(historyId, status)
                if (cloudId != null) cloudRepository?.updateStatus(cloudId, CloudSyncStatus.ERROR)
                val msg = if (cancelled.get()) {
                    "Pengiriman online dibatalkan."
                } else {
                    e.message ?: "Gagal mengirim file ke server internet."
                }
                val failed = OnlineTransferPhase.Failed(msg)
                _phase.value = failed
                return failed
            } finally {
                if (activeConnection === conn) activeConnection = null
                runCatching { conn?.disconnect() }
            }
        }

        val totalElapsedMs = (System.currentTimeMillis() - sessionStartMs).coerceAtLeast(1L)
        val totalAvgSpeed = (transferredBatchBytes * 1000L) / totalElapsedMs
        val completed = OnlineTransferPhase.Completed(
            mode = OnlineTransferMode.UPLOAD,
            targetLabel = targetHost,
            fileCount = resolvedFiles.size,
            totalBytes = transferredBatchBytes,
            averageSpeedBytesPerSec = totalAvgSpeed,
            resultUrls = resultUrls
        )
        _phase.value = completed
        return completed
    }

    suspend fun executeDownloadFromUrl(
        fileUrl: String,
        customFileName: String? = null,
        bearerToken: String = "",
        saveToDownloads: Boolean = true,
        cloudFileId: Long? = null,
        onProgressNotification: ((status: String, progressPercent: Int) -> Unit)? = null
    ): OnlineTransferPhase {
        val parsedUri = parseHttpUri(fileUrl)
        if (parsedUri == null) {
            if (cloudFileId != null) cloudRepository?.updateStatus(cloudFileId, CloudSyncStatus.ERROR)
            val failed = OnlineTransferPhase.Failed("Tautan unduhan harus berupa URL http:// atau https:// yang valid.")
            _phase.value = failed
            return failed
        }

        cancelled.set(false)
        val startMs = System.currentTimeMillis()
        var conn: HttpURLConnection? = null
        var historyId: Long? = null
        var outputTarget: OutputTarget? = null

        try {
            if (cloudFileId != null) {
                cloudRepository?.startDownload(cloudFileId)
            }

            conn = openConnectionWithRedirects(fileUrl.trim(), bearerToken)
            activeConnection = conn

            val responseCode = conn.responseCode
            if (responseCode !in 200..299) {
                val errBody = readResponseBody(conn, isSuccess = false).take(140)
                throw IllegalStateException("Gagal mengunduh (HTTP $responseCode)${if (errBody.isNotBlank()) ": $errBody" else ""}")
            }

            val finalUri = runCatching { conn.url.toURI() }.getOrDefault(parsedUri)
            val targetHost = finalUri.host ?: parsedUri.host ?: fileUrl
            val isHttps = finalUri.scheme.equals("https", ignoreCase = true)
            val cipherLabel = if (isHttps) "TLS / HTTPS" else "HTTP/1.1"

            val disposition = conn.getHeaderField("Content-Disposition")
            val contentTypeHeader = conn.contentType?.substringBefore(';')?.trim()
            val urlPathName = finalUri.path?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            val resolvedName = sanitizeFileName(
                customFileName?.trim()?.takeIf { it.isNotEmpty() }
                    ?: extractFilenameFromDisposition(disposition)
                    ?: urlPathName
                    ?: "unduhan_${System.currentTimeMillis()}"
            )
            val mimeType = contentTypeHeader?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
                ?: inferMimeType(resolvedName)
            val contentLength = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                conn.contentLengthLong
            } else {
                conn.contentLength.toLong()
            }

            historyId = historyRepository.insert(
                TransferRecordEntity(
                    fileName = resolvedName,
                    fileSizeBytes = contentLength.coerceAtLeast(0L),
                    mimeType = mimeType,
                    direction = TransferDirection.RECEIVED.name,
                    peerDeviceName = targetHost,
                    status = TransferStatus.PENDING.name,
                    sha256Hash = "-",
                    encryptionCipher = cipherLabel,
                    averageSpeedBytesPerSec = 0L,
                    localUri = null
                )
            )

            outputTarget = openOutputTarget(
                fileName = resolvedName,
                mimeType = mimeType,
                saveToDownloads = saveToDownloads
            )

            val digest = MessageDigest.getInstance("SHA-256")
            val rateTracker = TransferRateTracker()
            var downloadedBytes = 0L
            var lastEmitTime = 0L

            BufferedInputStream(conn.inputStream, CHUNK_SIZE_BYTES).use { input ->
                outputTarget.outputStream.use { out ->
                    val buffer = ByteArray(CHUNK_SIZE_BYTES)
                    while (true) {
                        if (cancelled.get()) throw CancellationException("Unduhan dibatalkan")
                        val read = input.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        downloadedBytes += read
                        val liveSpeed = rateTracker.recordBytes(read.toLong())

                        val now = System.currentTimeMillis()
                        if (now - lastEmitTime >= PROGRESS_EMIT_INTERVAL_MS || (contentLength > 0L && downloadedBytes >= contentLength)) {
                            lastEmitTime = now
                            val remaining = if (contentLength > downloadedBytes) contentLength - downloadedBytes else 0L
                            val etaSec = rateTracker.estimateEtaSeconds(remaining)
                            val phase = OnlineTransferPhase.Transferring(
                                mode = OnlineTransferMode.DOWNLOAD,
                                currentFileName = resolvedName,
                                currentFileIndex = 1,
                                totalFiles = 1,
                                bytesTransferred = downloadedBytes,
                                totalBytes = contentLength.coerceAtLeast(downloadedBytes),
                                speedBytesPerSec = liveSpeed,
                                targetLabel = targetHost,
                                etaSeconds = etaSec,
                                peakSpeedBytesPerSec = rateTracker.peakBytesPerSec
                            )
                            _phase.value = phase
                            val pct = if (contentLength > 0L) {
                                ((downloadedBytes * 100L) / contentLength).toInt().coerceIn(0, 100)
                            } else {
                                -1
                            }
                            onProgressNotification?.invoke("Mengunduh $resolvedName (${FormatUtils.formatSpeed(liveSpeed)})", pct)
                            if (cloudFileId != null && contentLength > 0L) {
                                cloudRepository?.updateDownloadProgress(
                                    cloudFileId,
                                    (downloadedBytes.toFloat() / contentLength.toFloat()).coerceIn(0f, 0.99f)
                                )
                            }
                        }
                    }
                    out.flush()
                }
            }

            outputTarget.onFinalize()
            val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            val avgSpeed = (downloadedBytes * 1000L) / elapsedMs
            val shaHex = digest.digest().joinToString("") { "%02x".format(it) }

            historyRepository.updateOutcome(
                id = historyId,
                status = TransferStatus.COMPLETED,
                sha256Hash = shaHex,
                averageSpeedBytesPerSec = avgSpeed,
                localUri = outputTarget.uri.toString()
            )
            if (cloudFileId != null) {
                cloudRepository?.updateDownloadProgress(cloudFileId, 1f)
            }

            val completed = OnlineTransferPhase.Completed(
                mode = OnlineTransferMode.DOWNLOAD,
                targetLabel = targetHost,
                fileCount = 1,
                totalBytes = downloadedBytes,
                averageSpeedBytesPerSec = avgSpeed,
                resultUrls = listOf(fileUrl.trim()),
                savedUri = outputTarget.uri,
                savedFileName = resolvedName
            )
            _phase.value = completed
            return completed
        } catch (ce: CancellationException) {
            outputTarget?.onDeleteIncomplete?.invoke()
            historyId?.let { historyRepository.updateStatus(it, TransferStatus.CANCELLED) }
            if (cloudFileId != null) cloudRepository?.updateStatus(cloudFileId, CloudSyncStatus.ERROR)
            val failed = OnlineTransferPhase.Failed("Unduhan online dibatalkan.")
            _phase.value = failed
            return failed
        } catch (e: Exception) {
            outputTarget?.onDeleteIncomplete?.invoke()
            historyId?.let {
                val status = if (cancelled.get()) TransferStatus.CANCELLED else TransferStatus.FAILED
                historyRepository.updateStatus(it, status)
            }
            if (cloudFileId != null) cloudRepository?.updateStatus(cloudFileId, CloudSyncStatus.ERROR)
            val msg = if (cancelled.get()) {
                "Unduhan online dibatalkan."
            } else {
                e.message ?: "Gagal mengunduh file dari URL."
            }
            val failed = OnlineTransferPhase.Failed(msg)
            _phase.value = failed
            return failed
        } finally {
            if (activeConnection === conn) activeConnection = null
            runCatching { conn?.disconnect() }
        }
    }

    fun startHttpShareServer(
        files: List<QueuedFile>,
        preferredPort: Int = DEFAULT_SHARE_PORT
    ): HttpShareServerState {
        stopHttpShareServer()
        if (files.isEmpty()) {
            val state = HttpShareServerState(
                isRunning = false,
                errorMessage = "Pilih minimal satu file untuk membagikan tautan web."
            )
            _httpShareState.value = state
            return state
        }

        val resolvedFiles = files.map { file ->
            if (file.sizeBytes > 0L) file else file.copy(sizeBytes = resolveUriSize(file.uri))
        }
        val socket = runCatching { ServerSocket(preferredPort) }
            .getOrElse { runCatching { ServerSocket(0) }.getOrNull() }

        if (socket == null) {
            val state = HttpShareServerState(
                isRunning = false,
                errorMessage = "Tidak dapat membuka server HTTP pada perangkat ini."
            )
            _httpShareState.value = state
            return state
        }

        shareServerSocket = socket
        shareDownloadCounter.set(0)
        val token = UUID.randomUUID().toString().replace("-", "").take(12)
        val ip = resolveLocalIpv4Address()
        val port = socket.localPort
        val shareUrl = "http://$ip:$port/s/$token"
        val initialState = HttpShareServerState(
            isRunning = true,
            shareUrl = shareUrl,
            token = token,
            port = port,
            fileNames = resolvedFiles.map { it.name },
            totalBytes = resolvedFiles.sumOf { it.sizeBytes.coerceAtLeast(0L) },
            downloadCount = 0,
            errorMessage = null
        )
        _httpShareState.value = initialState

        shareServerJob = scope.launch {
            while (isActive && !socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                launch {
                    handleHttpShareClient(client, resolvedFiles, token)
                }
            }
        }
        return initialState
    }

    fun stopHttpShareServer() {
        shareServerJob?.cancel()
        shareServerJob = null
        runCatching { shareServerSocket?.close() }
        shareServerSocket = null
        _httpShareState.value = HttpShareServerState(isRunning = false)
    }

    fun cancelActiveTransfer() {
        cancelled.set(true)
        activeJob?.cancel()
        runCatching { activeConnection?.disconnect() }
    }

    fun dismissResult() {
        if (_phase.value !is OnlineTransferPhase.Transferring) {
            _phase.value = OnlineTransferPhase.Idle
        }
    }

    fun shutdown() {
        cancelActiveTransfer()
        stopHttpShareServer()
        scope.cancel()
    }

    private suspend fun handleHttpShareClient(
        socket: Socket,
        files: List<QueuedFile>,
        token: String
    ) {
        socket.use { client ->
            runCatching {
                client.soTimeout = READ_TIMEOUT_MS
                val reader = BufferedReader(InputStreamReader(client.getInputStream(), Charsets.UTF_8))
                val requestLine = reader.readLine()?.trim() ?: return@runCatching
                // Drain HTTP headers until blank line
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                }

                val parts = requestLine.split(' ')
                if (parts.size < 2) {
                    writeHttpTextResponse(client.getOutputStream(), 400, "Bad Request", "text/plain", "Permintaan tidak valid")
                    return@runCatching
                }
                val method = parts[0].uppercase(Locale.US)
                val rawPath = parts[1].substringBefore('?')
                val out = BufferedOutputStream(client.getOutputStream(), CHUNK_SIZE_BYTES)

                when {
                    rawPath == "/s/$token" || rawPath == "/s/$token/" -> {
                        val html = buildShareLandingHtml(files, token)
                        writeHttpTextResponse(out, 200, "OK", "text/html; charset=utf-8", html)
                    }
                    rawPath.startsWith("/dl/$token/") -> {
                        val indexStr = rawPath.removePrefix("/dl/$token/").substringBefore('/')
                        val fileIdx = indexStr.toIntOrNull()
                        val targetFile = if (fileIdx != null && fileIdx in files.indices) files[fileIdx] else null
                        if (targetFile == null) {
                            writeHttpTextResponse(out, 404, "Not Found", "text/plain; charset=utf-8", "File tidak ditemukan")
                            return@runCatching
                        }
                        if (method == "HEAD") {
                            writeDownloadHeaders(out, targetFile)
                            out.flush()
                            return@runCatching
                        }
                        if (method != "GET") {
                            writeHttpTextResponse(out, 405, "Method Not Allowed", "text/plain; charset=utf-8", "Metode tidak didukung")
                            return@runCatching
                        }

                        val remoteHost = client.inetAddress?.hostAddress ?: "Browser Web"
                        serveFileDownload(out, targetFile, remoteHost)
                    }
                    else -> {
                        writeHttpTextResponse(out, 404, "Not Found", "text/plain; charset=utf-8", "Tautan tidak ditemukan atau sudah kedaluwarsa")
                    }
                }
            }
        }
    }

    private suspend fun serveFileDownload(
        out: OutputStream,
        file: QueuedFile,
        remoteHost: String
    ) {
        val stream = context.contentResolver.openInputStream(file.uri)
        if (stream == null) {
            writeHttpTextResponse(out, 500, "Internal Server Error", "text/plain; charset=utf-8", "Gagal membaca file")
            return
        }

        val startMs = System.currentTimeMillis()
        val digest = MessageDigest.getInstance("SHA-256")
        var sentBytes = 0L

        writeDownloadHeaders(out, file)
        stream.use { rawIn ->
            val buffer = ByteArray(CHUNK_SIZE_BYTES)
            while (true) {
                val read = rawIn.read(buffer)
                if (read <= 0) break
                out.write(buffer, 0, read)
                digest.update(buffer, 0, read)
                sentBytes += read
            }
        }
        out.flush()

        val count = shareDownloadCounter.incrementAndGet()
        _httpShareState.value = _httpShareState.value.copy(downloadCount = count)

        val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        val avgSpeed = (sentBytes * 1000L) / elapsedMs
        val shaHex = digest.digest().joinToString("") { "%02x".format(it) }
        historyRepository.insert(
            TransferRecordEntity(
                fileName = file.name,
                fileSizeBytes = sentBytes,
                mimeType = file.mimeType,
                direction = TransferDirection.SENT.name,
                peerDeviceName = remoteHost,
                status = TransferStatus.COMPLETED.name,
                sha256Hash = shaHex,
                encryptionCipher = "HTTP Direct Share",
                averageSpeedBytesPerSec = avgSpeed,
                localUri = file.uri.toString()
            )
        )
    }

    private fun writeDownloadHeaders(out: OutputStream, file: QueuedFile) {
        val safeName = sanitizeFileName(file.name)
        val mime = file.mimeType.ifBlank { "application/octet-stream" }
        val headers = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: ").append(mime).append("\r\n")
            append("Content-Disposition: attachment; filename=\"").append(safeName).append("\"\r\n")
            if (file.sizeBytes >= 0L) {
                append("Content-Length: ").append(file.sizeBytes).append("\r\n")
            }
            append("Accept-Ranges: none\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(headers.toByteArray(Charsets.UTF_8))
    }

    private fun writeHttpTextResponse(
        out: OutputStream,
        statusCode: Int,
        reason: String,
        contentType: String,
        body: String
    ) {
        val bodyBytes = body.toByteArray(Charsets.UTF_8)
        val headers = (
            "HTTP/1.1 $statusCode $reason\r\n" +
                "Content-Type: $contentType\r\n" +
                "Content-Length: ${bodyBytes.size}\r\n" +
                "Connection: close\r\n\r\n"
            ).toByteArray(Charsets.UTF_8)
        out.write(headers)
        out.write(bodyBytes)
        out.flush()
    }

    private fun buildShareLandingHtml(files: List<QueuedFile>, token: String): String {
        val itemsHtml = files.mapIndexed { idx, file ->
            val escapedName = file.name
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
            val sizeText = if (file.sizeBytes >= 0L) FormatUtils.formatBytes(file.sizeBytes) else "Ukuran dinamis"
            """
            <div style="display:flex;justify-content:space-between;align-items:center;padding:12px;border:1px solid #334155;border-radius:10px;margin-bottom:10px;background:#1e293b;">
              <div style="overflow:hidden;padding-right:12px;">
                <div style="font-weight:600;color:#f8fafc;word-break:break-all;">$escapedName</div>
                <div style="font-size:12px;color:#94a3b8;margin-top:4px;">$sizeText</div>
              </div>
              <a href="/dl/$token/$idx" style="background:#38bdf8;color:#0f172a;text-decoration:none;padding:8px 14px;border-radius:8px;font-weight:600;white-space:nowrap;">Unduh</a>
            </div>
            """.trimIndent()
        }.joinToString("\n")

        return """
            <!doctype html>
            <html lang="id">
            <head>
              <meta charset="utf-8"/>
              <meta name="viewport" content="width=device-width,initial-scale=1"/>
              <title>BOTsDrop • Berbagi Online</title>
            </head>
            <body style="font-family:system-ui,sans-serif;background:#0f172a;color:#e2e8f0;margin:0;padding:24px;">
              <div style="max-width:560px;margin:0 auto;">
                <h2 style="margin-bottom:4px;color:#38bdf8;">BOTsDrop Web Share</h2>
                <p style="margin-top:0;color:#94a3b8;font-size:14px;">${files.size} file siap diunduh langsung dari perangkat pengirim.</p>
                $itemsHtml
              </div>
            </body>
            </html>
        """.trimIndent()
    }

    private suspend fun streamWithProgress(
        input: InputStream,
        output: OutputStream,
        digest: MessageDigest,
        fileSize: Long,
        baseTransferredBytes: Long,
        totalBatchBytes: Long,
        fileName: String,
        fileIndex: Int,
        totalFiles: Int,
        targetLabel: String,
        mode: OnlineTransferMode,
        sessionStartMs: Long,
        cloudFileId: Long?,
        onProgressNotification: ((String, Int) -> Unit)?
    ): Long {
        val buffer = ByteArray(CHUNK_SIZE_BYTES)
        val rateTracker = TransferRateTracker()
        var fileTransferred = 0L
        var lastEmitTime = 0L
        BufferedInputStream(input, CHUNK_SIZE_BYTES).use { bufferedIn ->
            while (true) {
                if (cancelled.get()) throw CancellationException("Transfer dibatalkan")
                val read = bufferedIn.read(buffer)
                if (read <= 0) break
                output.write(buffer, 0, read)
                digest.update(buffer, 0, read)
                fileTransferred += read
                val liveSpeed = rateTracker.recordBytes(read.toLong())

                val now = System.currentTimeMillis()
                if (now - lastEmitTime >= PROGRESS_EMIT_INTERVAL_MS || (fileSize > 0L && fileTransferred >= fileSize)) {
                    lastEmitTime = now
                    val totalSent = baseTransferredBytes + fileTransferred
                    val effectiveTotal = totalBatchBytes.coerceAtLeast(totalSent)
                    val remaining = (effectiveTotal - totalSent).coerceAtLeast(0L)
                    val etaSec = rateTracker.estimateEtaSeconds(remaining)
                    _phase.value = OnlineTransferPhase.Transferring(
                        mode = mode,
                        currentFileName = fileName,
                        currentFileIndex = fileIndex,
                        totalFiles = totalFiles,
                        bytesTransferred = totalSent,
                        totalBytes = effectiveTotal,
                        speedBytesPerSec = liveSpeed,
                        targetLabel = targetLabel,
                        etaSeconds = etaSec,
                        peakSpeedBytesPerSec = rateTracker.peakBytesPerSec
                    )
                    val pct = if (effectiveTotal > 0L) {
                        ((totalSent * 100L) / effectiveTotal).toInt().coerceIn(0, 100)
                    } else {
                        -1
                    }
                    onProgressNotification?.invoke(
                        "Mengirim $fileName ($fileIndex/$totalFiles) • ${FormatUtils.formatSpeed(liveSpeed)}",
                        pct
                    )
                    if (cloudFileId != null && fileSize > 0L) {
                        cloudRepository?.updateUploadProgress(
                            cloudFileId,
                            (fileTransferred.toFloat() / fileSize.toFloat()).coerceIn(0f, 0.99f)
                        )
                    }
                }
            }
        }
        return fileTransferred
    }

    private fun openConnectionWithRedirects(initialUrl: String, bearerToken: String): HttpURLConnection {
        var currentUrl = initialUrl
        var redirects = 0
        while (true) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                requestMethod = "GET"
                if (bearerToken.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer ${bearerToken.trim()}")
                }
                setRequestProperty("User-Agent", "BOTsDrop-Android/1.0")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank() || redirects >= MAX_REDIRECTS) {
                    throw IllegalStateException("Terlalu banyak pengalihan URL (HTTP $code).")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
                redirects++
                continue
            }
            return conn
        }
    }

    private fun readResponseBody(conn: HttpURLConnection, isSuccess: Boolean): String {
        val stream = runCatching {
            if (isSuccess) conn.inputStream else conn.errorStream
        }.getOrNull() ?: return ""
        return runCatching {
            stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrDefault("")
    }

    private fun resolveUriSize(uri: Uri): Long {
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                afd.length
            } ?: -1L
        }.getOrDefault(-1L)
    }

    private fun inferMimeType(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        if (ext.isBlank()) return "application/octet-stream"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }

    private data class OutputTarget(
        val uri: Uri,
        val outputStream: OutputStream,
        val onFinalize: () -> Unit,
        val onDeleteIncomplete: () -> Unit
    )

    private fun openOutputTarget(
        fileName: String,
        mimeType: String,
        saveToDownloads: Boolean
    ): OutputTarget {
        if (saveToDownloads && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/BOTsDrop")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                val stream = resolver.openOutputStream(uri)
                if (stream != null) {
                    return OutputTarget(
                        uri = uri,
                        outputStream = BufferedOutputStream(stream, CHUNK_SIZE_BYTES),
                        onFinalize = {
                            val done = ContentValues().apply {
                                put(MediaStore.Downloads.IS_PENDING, 0)
                            }
                            resolver.update(uri, done, null, null)
                        },
                        onDeleteIncomplete = {
                            runCatching { resolver.delete(uri, null, null) }
                        }
                    )
                }
            }
        }

        val dir = File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir,
            "BOTsDrop"
        ).apply { mkdirs() }
        val uniqueFile = createUniqueFile(dir, fileName)
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            uniqueFile
        )
        return OutputTarget(
            uri = contentUri,
            outputStream = BufferedOutputStream(FileOutputStream(uniqueFile), CHUNK_SIZE_BYTES),
            onFinalize = {},
            onDeleteIncomplete = { runCatching { uniqueFile.delete() } }
        )
    }

    private fun createUniqueFile(dir: File, fileName: String): File {
        var candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val dotIdx = fileName.lastIndexOf('.')
        val base = if (dotIdx > 0) fileName.substring(0, dotIdx) else fileName
        val ext = if (dotIdx > 0) fileName.substring(dotIdx) else ""
        var counter = 1
        while (candidate.exists()) {
            candidate = File(dir, "${base}_($counter)$ext")
            counter++
        }
        return candidate
    }
}
