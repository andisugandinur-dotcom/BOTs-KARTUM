package com.example.data.repository

import com.example.data.local.CloudDao
import com.example.data.local.CloudFileEntity
import com.example.data.local.CloudSessionEntity
import com.example.data.local.CloudSyncStatus
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class CloudTransferRepository(private val cloudDao: CloudDao) {
    val allCloudFiles: Flow<List<CloudFileEntity>> = cloudDao.getAllCloudFiles()
    val allCloudSessions: Flow<List<CloudSessionEntity>> = cloudDao.getAllCloudSessions()

    suspend fun getFileById(id: Long): CloudFileEntity? = cloudDao.getCloudFileById(id)

    suspend fun uploadFile(
        fileName: String,
        fileSizeBytes: Long,
        mimeType: String,
        localUri: String? = null,
        shareLink: String = "",
        cloudSessionId: String = "http-" + UUID.randomUUID().toString().take(6),
        initialStatus: CloudSyncStatus = CloudSyncStatus.UPLOADING
    ): Long {
        val initialProgress = if (initialStatus == CloudSyncStatus.SYNCED) 1f else 0f
        val entity = CloudFileEntity(
            fileName = fileName,
            fileSizeBytes = fileSizeBytes,
            mimeType = mimeType,
            uploadProgress = initialProgress,
            downloadProgress = 1f,
            syncStatus = initialStatus.name,
            shareLink = shareLink,
            cloudSessionId = cloudSessionId,
            localUri = localUri
        )
        return cloudDao.insertCloudFile(entity)
    }

    suspend fun updateUploadProgress(id: Long, progress: Float) {
        val status = if (progress >= 1f) CloudSyncStatus.SYNCED.name else CloudSyncStatus.UPLOADING.name
        cloudDao.updateUploadProgress(id, progress.coerceIn(0f, 1f), status)
    }

    suspend fun updateFileResult(
        id: Long,
        shareLink: String,
        status: CloudSyncStatus,
        uploadProgress: Float = if (status == CloudSyncStatus.SYNCED) 1f else 0f
    ) {
        cloudDao.updateFileResult(
            id = id,
            shareLink = shareLink,
            progress = uploadProgress.coerceIn(0f, 1f),
            status = status.name
        )
    }

    suspend fun updateStatus(id: Long, status: CloudSyncStatus) {
        cloudDao.updateSyncStatus(id, status.name)
    }

    suspend fun startDownload(id: Long) {
        cloudDao.updateDownloadProgress(id, 0f, CloudSyncStatus.DOWNLOADING.name)
    }

    suspend fun updateDownloadProgress(id: Long, progress: Float) {
        val status = if (progress >= 1f) CloudSyncStatus.SYNCED.name else CloudSyncStatus.DOWNLOADING.name
        cloudDao.updateDownloadProgress(id, progress.coerceIn(0f, 1f), status)
    }

    suspend fun createSession(sessionName: String, peerName: String, fileCount: Int, totalBytes: Long): Long {
        val entity = CloudSessionEntity(
            sessionId = "room-" + UUID.randomUUID().toString().take(6),
            sessionName = sessionName,
            peerName = peerName,
            fileCount = fileCount,
            totalBytes = totalBytes,
            status = "ACTIVE"
        )
        return cloudDao.insertCloudSession(entity)
    }

    suspend fun deleteFile(id: Long) {
        cloudDao.deleteCloudFile(id)
    }

    suspend fun deleteSession(id: Long) {
        cloudDao.deleteCloudSession(id)
    }

    suspend fun clearAll() {
        cloudDao.clearAllFiles()
        cloudDao.clearAllSessions()
    }
}
