package com.example.core.transfer

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.core.crypto.SecureTransferProtocol
import com.example.core.crypto.SessionCryptoContext
import com.example.data.local.TransferDirection
import com.example.data.local.TransferRecordEntity
import com.example.data.local.TransferStatus
import com.example.data.repository.TransferHistoryRepository
import com.example.service.TransferNotificationHelper
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

class TransferEngine(
    private val context: Context,
    private val historyRepository: TransferHistoryRepository
) {
    companion object {
        const val TRANSFER_PORT = 8988
        private const val PROTOCOL_MAGIC = 0x4B445250 // "KDRP"
        private const val ROLE_SENDER = 1
        private const val ROLE_RECEIVER = 2
        private const val FRAME_DATA: Byte = 1
        private const val FRAME_EOF: Byte = 2
        private const val SOCKET_TIMEOUT_MS = 30_000
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _phase = MutableStateFlow<TransferPhase>(TransferPhase.Idle)
    val phase: StateFlow<TransferPhase> = _phase.asStateFlow()

    private var activeJob: Job? = null
    private var activeServerSocket: ServerSocket? = null
    private var activeSocket: Socket? = null
    private val cancelled = AtomicBoolean(false)
    private val activeBandwidthLimitBytesPerSec = AtomicLong(0L)
    private val autoResumeEnabled = AtomicBoolean(true)
    private var sasDecisionDeferred: CompletableDeferred<Boolean>? = null

    private val stagingStore = ResumeStagingStore(context.filesDir)
    private val approvedSessionIds = Collections.synchronizedSet(mutableSetOf<String>())
    private val sessionRecordIds = ConcurrentHashMap<String, Long>()
    @Volatile
    private var activeSessionId: String? = null

    private suspend fun ensurePendingRecord(
        sessionKey: String,
        fileName: String,
        fileSizeBytes: Long,
        mimeType: String,
        direction: TransferDirection,
        peerDeviceName: String,
        localUri: String?
    ): Long {
        val existingId = sessionRecordIds[sessionKey]
        if (existingId != null) {
            historyRepository.updateStatus(existingId, TransferStatus.PENDING)
            return existingId
        }
        val insertedId = historyRepository.insert(
            TransferRecordEntity(
                fileName = fileName,
                fileSizeBytes = fileSizeBytes,
                mimeType = mimeType,
                direction = direction.name,
                peerDeviceName = peerDeviceName,
                status = TransferStatus.PENDING.name,
                sha256Hash = "-",
                averageSpeedBytesPerSec = 0L,
                localUri = localUri
            )
        )
        sessionRecordIds[sessionKey] = insertedId
        return insertedId
    }

    private suspend fun finalizeRecordOutcome(
        sessionKey: String?,
        fallbackRecord: TransferRecordEntity,
        status: TransferStatus,
        sha256Hash: String,
        averageSpeedBytesPerSec: Long,
        localUri: String?
    ) {
        val existingId = sessionKey?.let { sessionRecordIds.remove(it) }
        if (existingId != null) {
            historyRepository.updateOutcome(
                id = existingId,
                status = status,
                sha256Hash = sha256Hash,
                averageSpeedBytesPerSec = averageSpeedBytesPerSec,
                localUri = localUri
            )
        } else {
            historyRepository.insert(
                fallbackRecord.copy(
                    status = status.name,
                    sha256Hash = sha256Hash,
                    averageSpeedBytesPerSec = averageSpeedBytesPerSec,
                    localUri = localUri
                )
            )
        }
    }

    fun setBandwidthLimitKbps(kbps: Int) {
        activeBandwidthLimitBytesPerSec.set(BandwidthConfig.kbpsToBytesPerSec(kbps))
    }

    fun setAutoResumeEnabled(enabled: Boolean) {
        autoResumeEnabled.set(enabled)
    }

    fun startSending(
        files: List<QueuedFile>,
        localDeviceName: String,
        isGroupOwner: Boolean,
        groupOwnerAddress: String?,
        resumeSessionId: String? = null,
        resumeAttempt: Int = 0,
        onServiceStateChange: (Boolean, String, Int) -> Unit
    ) {
        if (files.isEmpty()) return
        stopActiveJobAndSockets()
        cancelled.set(false)

        val sessionId = resumeSessionId ?: ResumeProtocolHelper.newSessionId()
        activeSessionId = sessionId
        val totalBatchBytes = files.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        val previousPaused = _phase.value as? TransferPhase.PausedWaitingReconnect

        activeJob = scope.launch {
            val startBanner = if (resumeAttempt > 0) {
                "Menyambung ulang sesi terenkripsi ($resumeAttempt/${ResumeProtocolHelper.MAX_AUTO_RESUME_ATTEMPTS})..."
            } else {
                "Menghubungkan sesi transfer terenkripsi..."
            }
            onServiceStateChange(true, startBanner, -1)

            var socket: Socket? = null
            var serverSocket: ServerSocket? = null
            var transferHandshakeReached = false
            var enteringAutoResumePause = false
            var lastPeerName = previousPaused?.peerName ?: "Perangkat Tujuan"
            var lastFileName = previousPaused?.currentFileName ?: files.first().name
            var lastFileIndex = previousPaused?.currentFileIndex ?: 1
            var lastTotalTransferred = previousPaused?.totalBytesTransferred ?: 0L
            var currentSpeed = 0L
            var currentFileInProgress: QueuedFile? = null
            var currentSendRecordKey: String? = null

            try {
                if (resumeAttempt == 0) {
                    _phase.value = TransferPhase.ConnectingSocket
                }
                socket = if (isGroupOwner) {
                    serverSocket = ServerSocket(TRANSFER_PORT).also { activeServerSocket = it }
                    serverSocket.soTimeout = SOCKET_TIMEOUT_MS
                    serverSocket.accept()
                } else {
                    val host = groupOwnerAddress
                        ?: throw IllegalStateException("Alamat Group Owner Wi-Fi Direct belum tersedia.")
                    connectWithRetry(host, TRANSFER_PORT)
                }
                activeSocket = socket
                configureFastSocket(socket)

                val input = DataInputStream(
                    BufferedInputStream(socket.getInputStream(), SecureTransferProtocol.CHUNK_SIZE_BYTES)
                )
                val output = DataOutputStream(
                    BufferedOutputStream(socket.getOutputStream(), SecureTransferProtocol.CHUNK_SIZE_BYTES)
                )

                // 1. Handshake & ECDH Key Agreement
                _phase.value = TransferPhase.Handshaking
                val (crypto, peerName) = performHandshake(
                    input = input,
                    output = output,
                    localName = localDeviceName,
                    localRole = ROLE_SENDER
                )
                transferHandshakeReached = true
                lastPeerName = peerName

                // 2. Send encrypted batch manifest with sessionId
                val manifestBytes = ResumeProtocolHelper.encodeManifest(
                    sessionId = sessionId,
                    entries = files.map {
                        ManifestEntry(
                            name = it.name,
                            sizeBytes = it.sizeBytes,
                            mimeType = it.mimeType
                        )
                    }
                )
                SecureTransferProtocol.writeEncryptedFrame(
                    output = output,
                    aesKey = crypto.aesKey,
                    streamId = 0,
                    sequence = 0L,
                    plaintext = manifestBytes
                )
                output.flush()

                // 3. Wait for receiver's acceptance + resume byte offsets
                val approvalFrame = SecureTransferProtocol.readEncryptedFrame(
                    input = input,
                    aesKey = crypto.aesKey,
                    streamId = 0,
                    sequence = 1L
                )
                val approval = ResumeProtocolHelper.decodeApprovalAndOffsets(approvalFrame, files.size)
                if (!approval.approved) {
                    throw IllegalStateException("Transfer ditolak oleh perangkat penerima.")
                }

                // 4. Stream remaining bytes with AES-256-GCM + full-file SHA-256
                val startTimeMs = System.currentTimeMillis()
                val initialResumedBytes = ResumeProtocolHelper.computeInitialResumedBytes(
                    fileSizes = files.map { it.sizeBytes },
                    offsets = approval.offsets
                )
                var totalTransferred = initialResumedBytes
                lastTotalTransferred = totalTransferred
                var bytesTransferredThisAttempt = 0L

                val buffer = ByteArray(SecureTransferProtocol.CHUNK_SIZE_BYTES + 1)
                val rateTracker = TransferRateTracker()
                val bandwidthLimiter = BandwidthLimiter()

                files.forEachIndexed { fileIdx, queuedFile ->
                    if (cancelled.get()) throw InterruptedException("Transfer dibatalkan.")
                    val resumeOffset = approval.offsets.getOrElse(fileIdx) { 0L }
                    if (resumeOffset == ResumeProtocolHelper.OFFSET_ALREADY_COMPLETED) {
                        return@forEachIndexed
                    }

                    currentFileInProgress = queuedFile
                    lastFileName = queuedFile.name
                    lastFileIndex = fileIdx + 1
                    val recordKey = "$sessionId:send:$fileIdx"
                    currentSendRecordKey = recordKey
                    ensurePendingRecord(
                        sessionKey = recordKey,
                        fileName = queuedFile.name,
                        fileSizeBytes = queuedFile.sizeBytes,
                        mimeType = queuedFile.mimeType,
                        direction = TransferDirection.SENT,
                        peerDeviceName = peerName,
                        localUri = queuedFile.uri.toString()
                    )

                    val streamId = fileIdx + 1
                    var seq = 0L
                    var fileSent = resumeOffset.coerceIn(0L, queuedFile.sizeBytes.coerceAtLeast(0L))
                    val digest = MessageDigest.getInstance("SHA-256")

                    context.contentResolver.openInputStream(queuedFile.uri)?.use { fileInput ->
                        if (fileSent > 0L) {
                            ResumeProtocolHelper.hashPrefixAndAdvance(
                                input = fileInput,
                                bytesToAdvance = fileSent,
                                digest = digest
                            )
                        }
                        while (isActive && !cancelled.get()) {
                            val currentLimit = activeBandwidthLimitBytesPerSec.get()
                            val chunkReadSize = bandwidthLimiter.nextReadSize(
                                SecureTransferProtocol.CHUNK_SIZE_BYTES,
                                currentLimit
                            )
                            val read = fileInput.read(buffer, 1, chunkReadSize)
                            if (read <= 0) break
                            buffer[0] = FRAME_DATA
                            digest.update(buffer, 1, read)
                            SecureTransferProtocol.writeEncryptedFrame(
                                output = output,
                                aesKey = crypto.aesKey,
                                streamId = streamId,
                                sequence = seq++,
                                plaintext = buffer,
                                offset = 0,
                                length = read + 1
                            )
                            if (currentLimit > 0L) {
                                output.flush()
                            }
                            fileSent += read
                            totalTransferred += read
                            bytesTransferredThisAttempt += read
                            lastTotalTransferred = totalTransferred

                            currentSpeed = rateTracker.recordBytes(read.toLong())
                            val remainingBytes = (totalBatchBytes - totalTransferred).coerceAtLeast(0L)
                            val etaSeconds = rateTracker.estimateEtaSeconds(remainingBytes)

                            _phase.value = TransferPhase.Transferring(
                                mode = TransferMode.SENDING,
                                peerName = peerName,
                                sasCode = crypto.sasCode,
                                currentFileName = queuedFile.name,
                                currentFileIndex = fileIdx + 1,
                                totalFiles = files.size,
                                currentFileBytes = fileSent,
                                currentFileTotalBytes = queuedFile.sizeBytes.coerceAtLeast(fileSent),
                                totalBytesTransferred = totalTransferred,
                                totalBatchBytes = totalBatchBytes.coerceAtLeast(totalTransferred),
                                speedBytesPerSec = currentSpeed,
                                etaSeconds = etaSeconds,
                                bandwidthLimitBytesPerSec = currentLimit,
                                peakSpeedBytesPerSec = rateTracker.peakBytesPerSec
                            )
                            val percent = FormatUtils.progressPercent(totalTransferred, totalBatchBytes)
                            onServiceStateChange(
                                true,
                                "Mengirim ${queuedFile.name} (${FormatUtils.formatSpeed(currentSpeed)})",
                                percent
                            )
                            bandwidthLimiter.acquireAndPace(read, currentLimit)
                        }
                    } ?: throw IllegalStateException("Tidak dapat membuka file: ${queuedFile.name}")

                    if (cancelled.get()) throw InterruptedException("Transfer dibatalkan.")

                    // Send EOF + full-file SHA-256 verification trailer
                    val shaHex = SecureTransferProtocol.sha256Hex(digest)
                    val shaBytes = shaHex.toByteArray(Charsets.UTF_8)
                    val trailer = ByteArray(1 + shaBytes.size).apply {
                        this[0] = FRAME_EOF
                        System.arraycopy(shaBytes, 0, this, 1, shaBytes.size)
                    }
                    SecureTransferProtocol.writeEncryptedFrame(
                        output = output,
                        aesKey = crypto.aesKey,
                        streamId = streamId,
                        sequence = seq,
                        plaintext = trailer
                    )
                    output.flush()

                    val totalElapsedSec = ((System.currentTimeMillis() - startTimeMs) / 1000.0).coerceAtLeast(0.1)
                    val avgSpeed = (bytesTransferredThisAttempt / totalElapsedSec).toLong()

                    finalizeRecordOutcome(
                        sessionKey = currentSendRecordKey,
                        fallbackRecord = TransferRecordEntity(
                            fileName = queuedFile.name,
                            fileSizeBytes = queuedFile.sizeBytes,
                            mimeType = queuedFile.mimeType,
                            direction = TransferDirection.SENT.name,
                            peerDeviceName = peerName,
                            localUri = queuedFile.uri.toString()
                        ),
                        status = TransferStatus.COMPLETED,
                        sha256Hash = shaHex,
                        averageSpeedBytesPerSec = avgSpeed,
                        localUri = queuedFile.uri.toString()
                    )
                    currentFileInProgress = null
                    currentSendRecordKey = null
                }

                // Wait for final integrity ACK from receiver
                val ackFrame = SecureTransferProtocol.readEncryptedFrame(
                    input = input,
                    aesKey = crypto.aesKey,
                    streamId = 9999,
                    sequence = 0L
                )
                val verified = ackFrame.isNotEmpty() && ackFrame[0].toInt() == 1
                val totalElapsedSec = ((System.currentTimeMillis() - startTimeMs) / 1000.0).coerceAtLeast(0.1)
                val avgSpeed = (bytesTransferredThisAttempt / totalElapsedSec).toLong()

                activeSessionId = null
                _phase.value = TransferPhase.Completed(
                    mode = TransferMode.SENDING,
                    peerName = peerName,
                    fileCount = files.size,
                    totalBytes = totalTransferred,
                    averageSpeedBytesPerSec = avgSpeed,
                    lastSavedUri = null,
                    lastSavedFileName = files.lastOrNull()?.name,
                    verifiedSha256 = verified
                )
                TransferNotificationHelper.notifyTransferSuccess(
                    context = context,
                    mode = TransferMode.SENDING,
                    peerName = peerName,
                    fileCount = files.size,
                    totalBytes = totalTransferred,
                    averageSpeedBytesPerSec = avgSpeed,
                    verifiedSha256 = verified
                )
            } catch (e: Exception) {
                val canAutoResume = ResumeProtocolHelper.shouldAttemptAutoResume(
                    cancelled = cancelled.get(),
                    handshakeReached = transferHandshakeReached,
                    autoResumeEnabled = autoResumeEnabled.get(),
                    currentAttempt = resumeAttempt,
                    error = e
                )
                if (canAutoResume) {
                    enteringAutoResumePause = true
                    val nextAttempt = resumeAttempt + 1
                    val percent = FormatUtils.progressPercent(lastTotalTransferred, totalBatchBytes)
                    _phase.value = TransferPhase.PausedWaitingReconnect(
                        sessionId = sessionId,
                        mode = TransferMode.SENDING,
                        peerName = lastPeerName,
                        currentFileName = lastFileName,
                        currentFileIndex = lastFileIndex,
                        totalFiles = files.size,
                        totalBytesTransferred = lastTotalTransferred,
                        totalBatchBytes = totalBatchBytes,
                        attempt = nextAttempt,
                        maxAttempts = ResumeProtocolHelper.MAX_AUTO_RESUME_ATTEMPTS,
                        reason = e.message ?: "Koneksi Wi-Fi Direct terganggu"
                    )
                    onServiceStateChange(
                        true,
                        "Menunggu sambung ulang otomatis ($nextAttempt/${ResumeProtocolHelper.MAX_AUTO_RESUME_ATTEMPTS})...",
                        percent
                    )
                } else {
                    activeSessionId = null
                    currentFileInProgress?.let { failedFile ->
                        finalizeRecordOutcome(
                            sessionKey = currentSendRecordKey,
                            fallbackRecord = TransferRecordEntity(
                                fileName = failedFile.name,
                                fileSizeBytes = failedFile.sizeBytes,
                                mimeType = failedFile.mimeType,
                                direction = TransferDirection.SENT.name,
                                peerDeviceName = lastPeerName,
                                localUri = failedFile.uri.toString()
                            ),
                            status = if (cancelled.get()) TransferStatus.CANCELLED else TransferStatus.FAILED,
                            sha256Hash = "-",
                            averageSpeedBytesPerSec = currentSpeed,
                            localUri = failedFile.uri.toString()
                        )
                    }
                    val errorMsg = if (cancelled.get()) {
                        "Transfer dibatalkan."
                    } else {
                        e.message ?: "Terjadi kendala saat mengirim file via Wi-Fi Direct."
                    }
                    _phase.value = TransferPhase.Failed(errorMsg)
                    if (!cancelled.get() || transferHandshakeReached) {
                        TransferNotificationHelper.notifyTransferFailure(
                            context = context,
                            mode = TransferMode.SENDING,
                            reason = errorMsg,
                            wasCancelled = cancelled.get()
                        )
                    }
                }
            } finally {
                closeResources(socket, serverSocket)
                if (!enteringAutoResumePause) {
                    onServiceStateChange(false, "", -1)
                }
            }
        }
    }

    fun startReceiving(
        localDeviceName: String,
        isGroupOwner: Boolean,
        groupOwnerAddress: String?,
        requireSasConfirmation: Boolean,
        saveToDownloads: Boolean,
        resumeSessionId: String? = null,
        resumeAttempt: Int = 0,
        onServiceStateChange: (Boolean, String, Int) -> Unit
    ) {
        stopActiveJobAndSockets()
        cancelled.set(false)

        val previousPaused = _phase.value as? TransferPhase.PausedWaitingReconnect
        if (resumeSessionId != null) {
            activeSessionId = resumeSessionId
        }

        activeJob = scope.launch {
            val startBanner = if (resumeAttempt > 0) {
                "Menunggu pengirim menyambung ulang ($resumeAttempt/${ResumeProtocolHelper.MAX_AUTO_RESUME_ATTEMPTS})..."
            } else {
                "Menunggu koneksi pengirim Wi-Fi Direct..."
            }
            onServiceStateChange(true, startBanner, -1)

            var socket: Socket? = null
            var serverSocket: ServerSocket? = null
            var transferHandshakeReached = false
            var enteringAutoResumePause = false
            var sessionIdInProgress: String? = resumeSessionId ?: previousPaused?.sessionId
            var lastPeerName = previousPaused?.peerName ?: "Pengirim"
            var lastFileName = previousPaused?.currentFileName ?: ""
            var lastFileIndex = previousPaused?.currentFileIndex ?: 1
            var lastTotalFiles = previousPaused?.totalFiles ?: 1
            var lastTotalReceived = previousPaused?.totalBytesTransferred ?: 0L
            var lastTotalBatchBytes = previousPaused?.totalBatchBytes ?: 0L
            var currentSpeed = 0L
            var activeManifestItem: ManifestEntry? = null
            var currentReceiveRecordKey: String? = null

            try {
                if (resumeAttempt == 0) {
                    _phase.value = TransferPhase.WaitingForPeer
                }
                socket = if (isGroupOwner || groupOwnerAddress == null) {
                    serverSocket = ServerSocket(TRANSFER_PORT).also { activeServerSocket = it }
                    if (resumeAttempt > 0) {
                        serverSocket.soTimeout = SOCKET_TIMEOUT_MS
                    }
                    serverSocket.accept()
                } else {
                    connectWithRetry(groupOwnerAddress, TRANSFER_PORT)
                }
                activeSocket = socket
                configureFastSocket(socket)

                val input = DataInputStream(
                    BufferedInputStream(socket.getInputStream(), SecureTransferProtocol.CHUNK_SIZE_BYTES)
                )
                val output = DataOutputStream(
                    BufferedOutputStream(socket.getOutputStream(), SecureTransferProtocol.CHUNK_SIZE_BYTES)
                )

                // 1. Handshake & ECDH
                _phase.value = TransferPhase.Handshaking
                val (crypto, peerName) = performHandshake(
                    input = input,
                    output = output,
                    localName = localDeviceName,
                    localRole = ROLE_RECEIVER
                )
                transferHandshakeReached = true
                lastPeerName = peerName

                // 2. Read encrypted resumable manifest
                val manifestBytes = SecureTransferProtocol.readEncryptedFrame(
                    input = input,
                    aesKey = crypto.aesKey,
                    streamId = 0,
                    sequence = 0L
                )
                val manifest = ResumeProtocolHelper.decodeManifest(manifestBytes)
                val sessionId = manifest.sessionId
                sessionIdInProgress = sessionId
                activeSessionId = sessionId
                val incomingFiles = manifest.entries
                val totalBatchBytes = incomingFiles.sumOf { it.sizeBytes.coerceAtLeast(0L) }
                lastTotalBatchBytes = totalBatchBytes
                lastTotalFiles = incomingFiles.size

                // 3. Optional SAS Confirmation (skip re-prompting for an already-approved auto-resume session)
                if (requireSasConfirmation && !approvedSessionIds.contains(sessionId)) {
                    val deferred = CompletableDeferred<Boolean>().also { sasDecisionDeferred = it }
                    _phase.value = TransferPhase.AwaitingSasConfirmation(
                        sasCode = crypto.sasCode,
                        keyFingerprint = crypto.keyFingerprint,
                        peerName = peerName,
                        fileCount = incomingFiles.size,
                        totalBytes = totalBatchBytes
                    )
                    val approved = deferred.await()
                    if (!approved) {
                        val rejectBytes = ResumeProtocolHelper.encodeApprovalAndOffsets(
                            approved = false,
                            offsets = LongArray(incomingFiles.size)
                        )
                        SecureTransferProtocol.writeEncryptedFrame(
                            output = output,
                            aesKey = crypto.aesKey,
                            streamId = 0,
                            sequence = 1L,
                            plaintext = rejectBytes
                        )
                        output.flush()
                        throw IllegalStateException("Anda menolak permintaan transfer.")
                    }
                    approvedSessionIds.add(sessionId)
                } else {
                    approvedSessionIds.add(sessionId)
                }

                // 4. Compute exact byte offsets from staging store and return to sender
                val resumeOffsets = stagingStore.computeOffsetsForSession(sessionId, incomingFiles)
                val approvalPayload = ResumeProtocolHelper.encodeApprovalAndOffsets(
                    approved = true,
                    offsets = resumeOffsets
                )
                SecureTransferProtocol.writeEncryptedFrame(
                    output = output,
                    aesKey = crypto.aesKey,
                    streamId = 0,
                    sequence = 1L,
                    plaintext = approvalPayload
                )
                output.flush()

                // 5. Receive and decrypt each file into app-private staging, then finalize atomically
                val startTimeMs = System.currentTimeMillis()
                val initialResumedBytes = ResumeProtocolHelper.computeInitialResumedBytes(
                    fileSizes = incomingFiles.map { it.sizeBytes },
                    offsets = resumeOffsets
                )
                var totalReceived = initialResumedBytes
                lastTotalReceived = totalReceived
                var bytesReceivedThisAttempt = 0L

                val rateTracker = TransferRateTracker()
                var lastSavedUri: Uri? = null
                var lastSavedName: String? = null
                var lastSavedMimeType: String? = null
                var allVerified = true

                incomingFiles.forEachIndexed { fileIdx, manifestItem ->
                    if (cancelled.get()) throw InterruptedException("Transfer dibatalkan.")
                    val resumeOffset = resumeOffsets.getOrElse(fileIdx) { 0L }
                    if (resumeOffset == ResumeProtocolHelper.OFFSET_ALREADY_COMPLETED) {
                        return@forEachIndexed
                    }

                    activeManifestItem = manifestItem
                    lastFileName = manifestItem.name
                    lastFileIndex = fileIdx + 1
                    val recordKey = "$sessionId:recv:$fileIdx"
                    currentReceiveRecordKey = recordKey
                    ensurePendingRecord(
                        sessionKey = recordKey,
                        fileName = manifestItem.name,
                        fileSizeBytes = manifestItem.sizeBytes,
                        mimeType = manifestItem.mimeType,
                        direction = TransferDirection.RECEIVED,
                        peerDeviceName = peerName,
                        localUri = null
                    )

                    val streamId = fileIdx + 1
                    var seq = 0L
                    val partFile = stagingStore.partFile(sessionId, fileIdx)
                    val effectiveOffset = if (partFile.exists()) {
                        resumeOffset.coerceIn(0L, partFile.length())
                    } else {
                        0L
                    }
                    var fileReceived = effectiveOffset
                    val digest = MessageDigest.getInstance("SHA-256")
                    if (effectiveOffset > 0L) {
                        stagingStore.seedDigestFromFilePrefix(partFile, effectiveOffset, digest)
                    }

                    var expectedSha256: String? = null
                    val receiveLimiter = BandwidthLimiter()
                    BufferedOutputStream(
                        FileOutputStream(partFile, effectiveOffset > 0L),
                        SecureTransferProtocol.CHUNK_SIZE_BYTES
                    ).use { fileOut ->
                        while (isActive && !cancelled.get()) {
                            val chunk = SecureTransferProtocol.readEncryptedFrame(
                                input = input,
                                aesKey = crypto.aesKey,
                                streamId = streamId,
                                sequence = seq++
                            )
                            if (chunk.isEmpty()) continue
                            if (chunk[0] == FRAME_EOF) {
                                expectedSha256 = String(chunk, 1, chunk.size - 1, Charsets.UTF_8)
                                break
                            }
                            if (chunk[0] != FRAME_DATA) {
                                throw IllegalStateException("Tipe frame tidak dikenal.")
                            }
                            val payloadLen = chunk.size - 1
                            fileOut.write(chunk, 1, payloadLen)
                            digest.update(chunk, 1, payloadLen)
                            fileReceived += payloadLen
                            totalReceived += payloadLen
                            bytesReceivedThisAttempt += payloadLen
                            lastTotalReceived = totalReceived

                            currentSpeed = rateTracker.recordBytes(payloadLen.toLong())
                            val remainingBytes = (totalBatchBytes - totalReceived).coerceAtLeast(0L)
                            val etaSeconds = rateTracker.estimateEtaSeconds(remainingBytes)
                            val currentLimit = activeBandwidthLimitBytesPerSec.get()

                            _phase.value = TransferPhase.Transferring(
                                mode = TransferMode.RECEIVING,
                                peerName = peerName,
                                sasCode = crypto.sasCode,
                                currentFileName = manifestItem.name,
                                currentFileIndex = fileIdx + 1,
                                totalFiles = incomingFiles.size,
                                currentFileBytes = fileReceived,
                                currentFileTotalBytes = manifestItem.sizeBytes.coerceAtLeast(fileReceived),
                                totalBytesTransferred = totalReceived,
                                totalBatchBytes = totalBatchBytes.coerceAtLeast(totalReceived),
                                speedBytesPerSec = currentSpeed,
                                etaSeconds = etaSeconds,
                                bandwidthLimitBytesPerSec = currentLimit,
                                peakSpeedBytesPerSec = rateTracker.peakBytesPerSec
                            )
                            receiveLimiter.acquireAndPace(payloadLen, currentLimit)
                            val percent = FormatUtils.progressPercent(totalReceived, totalBatchBytes)
                            onServiceStateChange(
                                true,
                                "Menerima ${manifestItem.name} (${FormatUtils.formatSpeed(currentSpeed)})",
                                percent
                            )
                        }
                        fileOut.flush()
                    }

                    if (cancelled.get()) throw InterruptedException("Transfer dibatalkan.")

                    val actualSha256 = SecureTransferProtocol.sha256Hex(digest)
                    val isVerified = expectedSha256 != null && expectedSha256 == actualSha256
                    if (!isVerified) {
                        allVerified = false
                        stagingStore.clearFilePart(sessionId, fileIdx)
                        throw IllegalStateException("Verifikasi SHA-256 gagal untuk ${manifestItem.name}")
                    }

                    val targetDestination = openOutputTarget(
                        fileName = manifestItem.name,
                        mimeType = manifestItem.mimeType,
                        saveToDownloads = saveToDownloads
                    )
                    try {
                        copyStagingFileToTarget(partFile, targetDestination)
                        targetDestination.onFinalize()
                    } catch (copyError: Exception) {
                        targetDestination.onDeleteIncomplete()
                        throw copyError
                    }
                    stagingStore.markFileCompleted(sessionId, fileIdx)

                    lastSavedUri = targetDestination.uri
                    lastSavedName = manifestItem.name
                    lastSavedMimeType = manifestItem.mimeType

                    val totalElapsedSec = ((System.currentTimeMillis() - startTimeMs) / 1000.0).coerceAtLeast(0.1)
                    val avgSpeed = (bytesReceivedThisAttempt / totalElapsedSec).toLong()

                    finalizeRecordOutcome(
                        sessionKey = currentReceiveRecordKey,
                        fallbackRecord = TransferRecordEntity(
                            fileName = manifestItem.name,
                            fileSizeBytes = fileReceived,
                            mimeType = manifestItem.mimeType,
                            direction = TransferDirection.RECEIVED.name,
                            peerDeviceName = peerName,
                            localUri = targetDestination.uri.toString()
                        ),
                        status = TransferStatus.COMPLETED,
                        sha256Hash = actualSha256,
                        averageSpeedBytesPerSec = avgSpeed,
                        localUri = targetDestination.uri.toString()
                    )
                    activeManifestItem = null
                    currentReceiveRecordKey = null
                }

                // Send final integrity ACK
                SecureTransferProtocol.writeEncryptedFrame(
                    output = output,
                    aesKey = crypto.aesKey,
                    streamId = 9999,
                    sequence = 0L,
                    plaintext = byteArrayOf(if (allVerified) 1 else 0)
                )
                output.flush()

                stagingStore.clearSession(sessionId)
                approvedSessionIds.remove(sessionId)
                activeSessionId = null

                val totalElapsedSec = ((System.currentTimeMillis() - startTimeMs) / 1000.0).coerceAtLeast(0.1)
                val avgSpeed = (bytesReceivedThisAttempt / totalElapsedSec).toLong()

                _phase.value = TransferPhase.Completed(
                    mode = TransferMode.RECEIVING,
                    peerName = peerName,
                    fileCount = incomingFiles.size,
                    totalBytes = totalReceived,
                    averageSpeedBytesPerSec = avgSpeed,
                    lastSavedUri = lastSavedUri,
                    lastSavedFileName = lastSavedName,
                    verifiedSha256 = allVerified
                )
                TransferNotificationHelper.notifyTransferSuccess(
                    context = context,
                    mode = TransferMode.RECEIVING,
                    peerName = peerName,
                    fileCount = incomingFiles.size,
                    totalBytes = totalReceived,
                    averageSpeedBytesPerSec = avgSpeed,
                    verifiedSha256 = allVerified,
                    lastSavedUri = lastSavedUri,
                    lastSavedMimeType = lastSavedMimeType
                )
            } catch (e: Exception) {
                val canAutoResume = ResumeProtocolHelper.shouldAttemptAutoResume(
                    cancelled = cancelled.get(),
                    handshakeReached = transferHandshakeReached,
                    autoResumeEnabled = autoResumeEnabled.get(),
                    currentAttempt = resumeAttempt,
                    error = e
                )
                if (canAutoResume && sessionIdInProgress != null) {
                    enteringAutoResumePause = true
                    val nextAttempt = resumeAttempt + 1
                    val percent = FormatUtils.progressPercent(lastTotalReceived, lastTotalBatchBytes)
                    _phase.value = TransferPhase.PausedWaitingReconnect(
                        sessionId = sessionIdInProgress,
                        mode = TransferMode.RECEIVING,
                        peerName = lastPeerName,
                        currentFileName = lastFileName.ifBlank { "Menunggu berkas..." },
                        currentFileIndex = lastFileIndex,
                        totalFiles = lastTotalFiles,
                        totalBytesTransferred = lastTotalReceived,
                        totalBatchBytes = lastTotalBatchBytes,
                        attempt = nextAttempt,
                        maxAttempts = ResumeProtocolHelper.MAX_AUTO_RESUME_ATTEMPTS,
                        reason = e.message ?: "Koneksi Wi-Fi Direct terganggu"
                    )
                    onServiceStateChange(
                        true,
                        "Menunggu pengirim menyambung ulang ($nextAttempt/${ResumeProtocolHelper.MAX_AUTO_RESUME_ATTEMPTS})...",
                        percent
                    )
                } else {
                    sessionIdInProgress?.let {
                        stagingStore.clearSession(it)
                        approvedSessionIds.remove(it)
                    }
                    activeSessionId = null
                    activeManifestItem?.let { failedItem ->
                        finalizeRecordOutcome(
                            sessionKey = currentReceiveRecordKey,
                            fallbackRecord = TransferRecordEntity(
                                fileName = failedItem.name,
                                fileSizeBytes = failedItem.sizeBytes,
                                mimeType = failedItem.mimeType,
                                direction = TransferDirection.RECEIVED.name,
                                peerDeviceName = lastPeerName,
                                localUri = null
                            ),
                            status = if (cancelled.get()) TransferStatus.CANCELLED else TransferStatus.FAILED,
                            sha256Hash = "-",
                            averageSpeedBytesPerSec = currentSpeed,
                            localUri = null
                        )
                    }
                    val errorMsg = if (cancelled.get()) {
                        "Transfer dibatalkan."
                    } else {
                        e.message ?: "Terjadi kendala saat menerima file via Wi-Fi Direct."
                    }
                    _phase.value = TransferPhase.Failed(errorMsg)
                    if (!cancelled.get() || transferHandshakeReached) {
                        TransferNotificationHelper.notifyTransferFailure(
                            context = context,
                            mode = TransferMode.RECEIVING,
                            reason = errorMsg,
                            wasCancelled = cancelled.get()
                        )
                    }
                }
            } finally {
                closeResources(socket, serverSocket)
                if (!enteringAutoResumePause) {
                    onServiceStateChange(false, "", -1)
                }
            }
        }
    }

    fun failAutoResume(reason: String, mode: TransferMode) {
        stopActiveJobAndSockets()
        activeSessionId?.let {
            stagingStore.clearSession(it)
            approvedSessionIds.remove(it)
        }
        activeSessionId = null
        _phase.value = TransferPhase.Failed(reason)
        TransferNotificationHelper.notifyTransferFailure(
            context = context,
            mode = mode,
            reason = reason,
            wasCancelled = false
        )
    }

    fun updatePausedAttempt(attempt: Int, reason: String) {
        val current = _phase.value as? TransferPhase.PausedWaitingReconnect ?: return
        _phase.value = current.copy(attempt = attempt, reason = reason)
    }

    fun respondToSasConfirmation(accepted: Boolean) {
        sasDecisionDeferred?.complete(accepted)
        sasDecisionDeferred = null
    }

    fun cancelActiveTransfer() {
        cancelled.set(true)
        sasDecisionDeferred?.complete(false)
        sasDecisionDeferred = null
        activeJob?.cancel()
        activeJob = null
        closeResources(activeSocket, activeServerSocket)
        activeSessionId?.let {
            stagingStore.clearSession(it)
            approvedSessionIds.remove(it)
        }
        activeSessionId = null
        _phase.value = TransferPhase.Idle
    }

    fun resetPhaseToIdle() {
        _phase.value = TransferPhase.Idle
    }

    private fun stopActiveJobAndSockets() {
        sasDecisionDeferred?.complete(false)
        sasDecisionDeferred = null
        activeJob?.cancel()
        activeJob = null
        closeResources(activeSocket, activeServerSocket)
    }

    private suspend fun connectWithRetry(host: String, port: Int): Socket {
        var lastError: Exception? = null
        repeat(16) {
            if (cancelled.get()) throw InterruptedException("Dibatalkan")
            try {
                val s = Socket()
                s.connect(InetSocketAddress(host, port), 2500)
                return s
            } catch (e: Exception) {
                lastError = e
                delay(500L)
            }
        }
        throw lastError ?: IllegalStateException("Tidak dapat terhubung ke $host:$port")
    }

    private fun configureFastSocket(socket: Socket) {
        socket.tcpNoDelay = true
        socket.soTimeout = SOCKET_TIMEOUT_MS
        runCatching {
            socket.sendBufferSize = SecureTransferProtocol.CHUNK_SIZE_BYTES * 2
            socket.receiveBufferSize = SecureTransferProtocol.CHUNK_SIZE_BYTES * 2
        }
    }

    private fun performHandshake(
        input: DataInputStream,
        output: DataOutputStream,
        localName: String,
        localRole: Int
    ): Pair<SessionCryptoContext, String> {
        val localKeyPair = SecureTransferProtocol.generateEphemeralKeyPair()
        val localPubBytes = localKeyPair.public.encoded
        val nameBytes = localName.toByteArray(Charsets.UTF_8)

        output.writeInt(PROTOCOL_MAGIC)
        output.writeInt(localRole)
        output.writeInt(nameBytes.size)
        output.write(nameBytes)
        output.writeInt(localPubBytes.size)
        output.write(localPubBytes)
        output.flush()

        val remoteMagic = input.readInt()
        require(remoteMagic == PROTOCOL_MAGIC) { "Protokol perangkat lawan tidak kompatibel." }
        val remoteRole = input.readInt()
        require(remoteRole != localRole) {
            "Kedua perangkat berada pada mode yang sama. Pilih satu pengirim dan satu penerima."
        }
        val remoteNameLen = input.readInt().coerceIn(1, 256)
        val remoteNameBytes = ByteArray(remoteNameLen)
        input.readFully(remoteNameBytes)
        val remoteName = String(remoteNameBytes, Charsets.UTF_8)

        val remotePubLen = input.readInt().coerceIn(32, 1024)
        val remotePubBytes = ByteArray(remotePubLen)
        input.readFully(remotePubBytes)

        val crypto = SecureTransferProtocol.deriveSessionContext(localKeyPair, remotePubBytes)
        return crypto to remoteName
    }

    private fun copyStagingFileToTarget(partFile: File, target: OutputTarget) {
        FileInputStream(partFile).use { input ->
            target.outputStream.use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                }
                output.flush()
            }
        }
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
                        outputStream = BufferedOutputStream(stream, SecureTransferProtocol.CHUNK_SIZE_BYTES),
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
            outputStream = BufferedOutputStream(FileOutputStream(uniqueFile), SecureTransferProtocol.CHUNK_SIZE_BYTES),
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

    private fun closeResources(socket: Socket?, serverSocket: ServerSocket?) {
        runCatching { socket?.close() }
        runCatching { serverSocket?.close() }
        if (activeSocket === socket) activeSocket = null
        if (activeServerSocket === serverSocket) activeServerSocket = null
    }
}
