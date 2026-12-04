package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TransferDao {
    @Query("SELECT * FROM transfer_records ORDER BY timestamp DESC")
    fun getAllRecords(): Flow<List<TransferRecordEntity>>

    @Query("SELECT * FROM transfer_records WHERE direction = :direction ORDER BY timestamp DESC")
    fun getRecordsByDirection(direction: String): Flow<List<TransferRecordEntity>>

    @Query("SELECT * FROM transfer_records WHERE status = :status ORDER BY timestamp DESC")
    fun getRecordsByStatus(status: String): Flow<List<TransferRecordEntity>>

    @Query(
        "SELECT * FROM transfer_records " +
            "WHERE fileName LIKE '%' || :query || '%' ESCAPE '\\' " +
            "OR mimeType LIKE '%' || :query || '%' ESCAPE '\\' " +
            "OR peerDeviceName LIKE '%' || :query || '%' ESCAPE '\\' " +
            "OR status LIKE '%' || :query || '%' ESCAPE '\\' " +
            "ORDER BY timestamp DESC"
    )
    fun searchRecords(query: String): Flow<List<TransferRecordEntity>>

    @Query(
        "SELECT * FROM transfer_records " +
            "WHERE (:direction IS NULL OR direction = :direction) " +
            "AND (:status IS NULL OR status = :status) " +
            "AND (:query = '' " +
            "OR fileName LIKE '%' || :query || '%' ESCAPE '\\' " +
            "OR mimeType LIKE '%' || :query || '%' ESCAPE '\\' " +
            "OR peerDeviceName LIKE '%' || :query || '%' ESCAPE '\\' " +
            "OR status LIKE '%' || :query || '%' ESCAPE '\\' " +
            "OR (:mimeAlias != '' AND (" +
            "mimeType LIKE '%' || :mimeAlias || '%' ESCAPE '\\' " +
            "OR fileName LIKE '%' || :mimeAlias || '%' ESCAPE '\\'))) " +
            "ORDER BY timestamp DESC"
    )
    fun queryRecords(
        direction: String?,
        query: String,
        mimeAlias: String = "",
        status: String? = null
    ): Flow<List<TransferRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecord(record: TransferRecordEntity): Long

    @Query("UPDATE transfer_records SET status = :status WHERE id = :id")
    suspend fun updateRecordStatus(id: Long, status: String)

    @Query(
        "UPDATE transfer_records " +
            "SET status = :status, " +
            "sha256Hash = :sha256Hash, " +
            "averageSpeedBytesPerSec = :averageSpeedBytesPerSec, " +
            "localUri = COALESCE(:localUri, localUri), " +
            "timestamp = :timestamp " +
            "WHERE id = :id"
    )
    suspend fun updateRecordOutcome(
        id: Long,
        status: String,
        sha256Hash: String,
        averageSpeedBytesPerSec: Long,
        localUri: String?,
        timestamp: Long
    )

    @Query("DELETE FROM transfer_records WHERE id = :id")
    suspend fun deleteRecordById(id: Long)

    @Query("DELETE FROM transfer_records")
    suspend fun clearAll()
}
