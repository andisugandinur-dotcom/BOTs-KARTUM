package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class CloudSyncStatus {
    SYNCED,
    UPLOADING,
    DOWNLOADING,
    PENDING,
    PAUSED,
    ERROR
}

@Entity(tableName = "cloud_files")
data class CloudFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    val fileSizeBytes: Long,
    val mimeType: String,
    val uploadProgress: Float = 1f, // 0f to 1f
    val downloadProgress: Float = 1f, // 0f to 1f
    val syncStatus: String = CloudSyncStatus.SYNCED.name,
    val shareLink: String = "",
    val cloudSessionId: String = "",
    val localUri: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "cloud_sessions")
data class CloudSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: String,
    val sessionName: String,
    val peerName: String,
    val fileCount: Int,
    val totalBytes: Long,
    val status: String = "ACTIVE", // ACTIVE, COMPLETED, PAUSED
    val createdAt: Long = System.currentTimeMillis()
)
