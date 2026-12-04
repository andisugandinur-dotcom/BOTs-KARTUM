package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CloudDao {
    @Query("SELECT * FROM cloud_files ORDER BY timestamp DESC")
    fun getAllCloudFiles(): Flow<List<CloudFileEntity>>

    @Query("SELECT * FROM cloud_sessions ORDER BY createdAt DESC")
    fun getAllCloudSessions(): Flow<List<CloudSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCloudFile(file: CloudFileEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCloudSession(session: CloudSessionEntity): Long

    @Query("SELECT * FROM cloud_files WHERE id = :id LIMIT 1")
    suspend fun getCloudFileById(id: Long): CloudFileEntity?

    @Query("UPDATE cloud_files SET uploadProgress = :progress, syncStatus = :status WHERE id = :id")
    suspend fun updateUploadProgress(id: Long, progress: Float, status: String)

    @Query("UPDATE cloud_files SET downloadProgress = :progress, syncStatus = :status WHERE id = :id")
    suspend fun updateDownloadProgress(id: Long, progress: Float, status: String)

    @Query("UPDATE cloud_files SET shareLink = :shareLink, uploadProgress = :progress, syncStatus = :status WHERE id = :id")
    suspend fun updateFileResult(id: Long, shareLink: String, progress: Float, status: String)

    @Query("UPDATE cloud_files SET syncStatus = :status WHERE id = :id")
    suspend fun updateSyncStatus(id: Long, status: String)

    @Query("DELETE FROM cloud_files WHERE id = :id")
    suspend fun deleteCloudFile(id: Long)

    @Query("DELETE FROM cloud_sessions WHERE id = :id")
    suspend fun deleteCloudSession(id: Long)

    @Query("DELETE FROM cloud_files")
    suspend fun clearAllFiles()

    @Query("DELETE FROM cloud_sessions")
    suspend fun clearAllSessions()
}
