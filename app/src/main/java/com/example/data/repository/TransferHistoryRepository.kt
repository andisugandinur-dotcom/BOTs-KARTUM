package com.example.data.repository

import com.example.data.local.TransferDao
import com.example.data.local.TransferRecordEntity
import com.example.data.local.TransferStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class TransferHistoryRepository(private val transferDao: TransferDao) {
    val allRecords: Flow<List<TransferRecordEntity>> = transferDao.getAllRecords()

    fun getByDirection(direction: String): Flow<List<TransferRecordEntity>> =
        transferDao.getRecordsByDirection(direction)

    fun getByStatus(status: TransferStatus): Flow<List<TransferRecordEntity>> =
        transferDao.getRecordsByStatus(status.name)

    fun search(query: String): Flow<List<TransferRecordEntity>> {
        val escaped = TransferHistorySearchHelper.escapeSqlLike(query)
        return if (escaped.isEmpty()) {
            transferDao.getAllRecords()
        } else {
            transferDao.searchRecords(escaped)
        }
    }

    fun queryHistory(
        direction: String?,
        rawQuery: String,
        fileTypeFilter: HistoryFileTypeFilter = HistoryFileTypeFilter.ALL,
        statusFilter: TransferStatus? = null
    ): Flow<List<TransferRecordEntity>> {
        val trimmed = rawQuery.trim()
        val broadCategory = TransferHistorySearchHelper.resolveBroadTypeKeyword(trimmed)
        val statusKeyword = TransferHistorySearchHelper.resolveStatusKeyword(trimmed)
        // Untuk kata kunci kategori luas atau kata kunci status lokal (mis. "dokumen", "gagal", "berhasil"),
        // ambil daftar terfilter arah/status dari Room lalu cocokkan secara akurat terhadap label/ekstensi.
        val bypassSqlTextFilter = broadCategory != null || statusKeyword != null
        val sqlQuery = if (bypassSqlTextFilter) "" else TransferHistorySearchHelper.escapeSqlLike(trimmed)
        val mimeAlias = TransferHistorySearchHelper.resolveMimeAliasForQuery(trimmed)
        val statusName = statusFilter?.name
        val baseFlow = if (bypassSqlTextFilter) {
            transferDao.queryRecords(direction = direction, query = "", mimeAlias = "", status = statusName)
        } else {
            transferDao.queryRecords(
                direction = direction,
                query = sqlQuery,
                mimeAlias = mimeAlias,
                status = statusName
            )
        }
        return baseFlow.map { records ->
            records.filter { record ->
                TransferHistorySearchHelper.matchesSearchAndType(
                    record = record,
                    rawQuery = trimmed,
                    typeFilter = fileTypeFilter
                )
            }
        }
    }

    suspend fun insert(record: TransferRecordEntity): Long = transferDao.insertRecord(record)

    suspend fun updateStatus(id: Long, status: TransferStatus) {
        transferDao.updateRecordStatus(id = id, status = status.name)
    }

    suspend fun updateOutcome(
        id: Long,
        status: TransferStatus,
        sha256Hash: String,
        averageSpeedBytesPerSec: Long,
        localUri: String? = null,
        timestamp: Long = System.currentTimeMillis()
    ) {
        transferDao.updateRecordOutcome(
            id = id,
            status = status.name,
            sha256Hash = sha256Hash,
            averageSpeedBytesPerSec = averageSpeedBytesPerSec,
            localUri = localUri,
            timestamp = timestamp
        )
    }

    suspend fun deleteById(id: Long) = transferDao.deleteRecordById(id)

    suspend fun clearAll() = transferDao.clearAll()
}
