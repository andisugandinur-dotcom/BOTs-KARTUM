package com.example

import com.example.data.local.TransferDao
import com.example.data.local.TransferDirection
import com.example.data.local.TransferRecordEntity
import com.example.data.local.TransferStatus
import com.example.data.repository.HistoryFileTypeFilter
import com.example.data.repository.TransferHistoryRepository
import com.example.data.repository.TransferHistorySearchHelper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

private class InMemoryTransferDao : TransferDao {
    private val store = MutableStateFlow<List<TransferRecordEntity>>(emptyList())
    private var nextId = 1L

    override fun getAllRecords(): Flow<List<TransferRecordEntity>> =
        store.map { list -> list.sortedByDescending { it.timestamp } }

    override fun getRecordsByDirection(direction: String): Flow<List<TransferRecordEntity>> =
        store.map { list ->
            list.filter { it.direction == direction }.sortedByDescending { it.timestamp }
        }

    override fun getRecordsByStatus(status: String): Flow<List<TransferRecordEntity>> =
        store.map { list ->
            list.filter { it.status == status }.sortedByDescending { it.timestamp }
        }

    override fun searchRecords(query: String): Flow<List<TransferRecordEntity>> =
        store.map { list ->
            val unescaped = query.replace("\\%", "%").replace("\\_", "_").replace("\\\\", "\\")
            list.filter {
                it.fileName.contains(unescaped, ignoreCase = true) ||
                    it.mimeType.contains(unescaped, ignoreCase = true) ||
                    it.peerDeviceName.contains(unescaped, ignoreCase = true) ||
                    it.status.contains(unescaped, ignoreCase = true)
            }.sortedByDescending { it.timestamp }
        }

    override fun queryRecords(
        direction: String?,
        query: String,
        mimeAlias: String,
        status: String?
    ): Flow<List<TransferRecordEntity>> =
        store.map { list ->
            val unescapedQuery = query.replace("\\%", "%").replace("\\_", "_").replace("\\\\", "\\")
            val unescapedAlias = mimeAlias.replace("\\%", "%").replace("\\_", "_").replace("\\\\", "\\")
            list.filter { record ->
                val directionMatch = direction == null || record.direction == direction
                val statusMatch = status == null || record.status == status
                val queryMatch = unescapedQuery.isEmpty() ||
                    record.fileName.contains(unescapedQuery, ignoreCase = true) ||
                    record.mimeType.contains(unescapedQuery, ignoreCase = true) ||
                    record.peerDeviceName.contains(unescapedQuery, ignoreCase = true) ||
                    record.status.contains(unescapedQuery, ignoreCase = true) ||
                    (unescapedAlias.isNotEmpty() && (
                        record.mimeType.contains(unescapedAlias, ignoreCase = true) ||
                            record.fileName.contains(unescapedAlias, ignoreCase = true)
                        ))
                directionMatch && statusMatch && queryMatch
            }.sortedByDescending { it.timestamp }
        }

    override suspend fun insertRecord(record: TransferRecordEntity): Long {
        val assigned = if (record.id == 0L) nextId++ else record.id
        val saved = record.copy(id = assigned)
        store.value = store.value.filterNot { it.id == assigned } + saved
        return assigned
    }

    override suspend fun updateRecordStatus(id: Long, status: String) {
        store.value = store.value.map { record ->
            if (record.id == id) record.copy(status = status) else record
        }
    }

    override suspend fun updateRecordOutcome(
        id: Long,
        status: String,
        sha256Hash: String,
        averageSpeedBytesPerSec: Long,
        localUri: String?,
        timestamp: Long
    ) {
        store.value = store.value.map { record ->
            if (record.id == id) {
                record.copy(
                    status = status,
                    sha256Hash = sha256Hash,
                    averageSpeedBytesPerSec = averageSpeedBytesPerSec,
                    localUri = localUri ?: record.localUri,
                    timestamp = timestamp
                )
            } else {
                record
            }
        }
    }

    override suspend fun deleteRecordById(id: Long) {
        store.value = store.value.filterNot { it.id == id }
    }

    override suspend fun clearAll() {
        store.value = emptyList()
    }
}

class TransferHistoryRepositoryTest {

    @Test
    fun `repository inserts searches filters and deletes records cleanly`() = runTest {
        val repo = TransferHistoryRepository(InMemoryTransferDao())

        val id1 = repo.insert(
            TransferRecordEntity(
                fileName = "invoice_2026.pdf",
                fileSizeBytes = 500_000L,
                mimeType = "application/pdf",
                direction = TransferDirection.SENT.name,
                peerDeviceName = "Galaxy S25",
                status = TransferStatus.COMPLETED.name,
                sha256Hash = "1234567890abcdef",
                averageSpeedBytesPerSec = 30_000_000L,
                timestamp = 1000L
            )
        )
        repo.insert(
            TransferRecordEntity(
                fileName = "liburan.mp4",
                fileSizeBytes = 42_000_000L,
                mimeType = "video/mp4",
                direction = TransferDirection.RECEIVED.name,
                peerDeviceName = "Pixel 9",
                status = TransferStatus.COMPLETED.name,
                sha256Hash = "fedcba0987654321",
                averageSpeedBytesPerSec = 55_000_000L,
                timestamp = 2000L
            )
        )
        repo.insert(
            TransferRecordEntity(
                fileName = "pemandangan.jpg",
                fileSizeBytes = 3_200_000L,
                mimeType = "image/jpeg",
                direction = TransferDirection.RECEIVED.name,
                peerDeviceName = "Xiaomi 15",
                status = TransferStatus.COMPLETED.name,
                sha256Hash = "aabbccddeeff0011",
                averageSpeedBytesPerSec = 40_000_000L,
                timestamp = 3000L
            )
        )

        val all = repo.allRecords.first()
        assertEquals(3, all.size)
        assertEquals("pemandangan.jpg", all.first().fileName)

        val sentOnly = repo.getByDirection(TransferDirection.SENT.name).first()
        assertEquals(1, sentOnly.size)
        assertEquals("invoice_2026.pdf", sentOnly.first().fileName)

        val searchedByName = repo.queryHistory(null, "invoice").first()
        assertEquals(1, searchedByName.size)
        assertEquals("invoice_2026.pdf", searchedByName.first().fileName)

        val searchedByMime = repo.search("pdf").first()
        assertEquals(1, searchedByMime.size)
        assertEquals("invoice_2026.pdf", searchedByMime.first().fileName)

        val searchedByIndonesianType = repo.queryHistory(null, "gambar").first()
        assertEquals(1, searchedByIndonesianType.size)
        assertEquals("pemandangan.jpg", searchedByIndonesianType.first().fileName)

        val filteredByVideoType = repo.queryHistory(
            direction = TransferDirection.RECEIVED.name,
            rawQuery = "",
            fileTypeFilter = HistoryFileTypeFilter.VIDEO
        ).first()
        assertEquals(1, filteredByVideoType.size)
        assertEquals("liburan.mp4", filteredByVideoType.first().fileName)

        repo.deleteById(id1)
        assertEquals(2, repo.allRecords.first().size)

        repo.clearAll()
        assertEquals(0, repo.allRecords.first().size)
    }

    @Test
    fun `repository tracks pending to completed and failed status transitions and filters by status`() = runTest {
        val repo = TransferHistoryRepository(InMemoryTransferDao())

        val pendingId = repo.insert(
            TransferRecordEntity(
                fileName = "backup_data.zip",
                fileSizeBytes = 12_000_000L,
                mimeType = "application/zip",
                direction = TransferDirection.SENT.name,
                peerDeviceName = "Pixel 9",
                timestamp = 1000L
            )
        )
        val failedId = repo.insert(
            TransferRecordEntity(
                fileName = "presentasi.pptx",
                fileSizeBytes = 4_500_000L,
                mimeType = "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                direction = TransferDirection.SENT.name,
                peerDeviceName = "Galaxy Tab",
                status = TransferStatus.PENDING.name,
                timestamp = 2000L
            )
        )

        assertEquals(2, repo.getByStatus(TransferStatus.PENDING).first().size)

        repo.updateOutcome(
            id = pendingId,
            status = TransferStatus.COMPLETED,
            sha256Hash = "deadbeef1234",
            averageSpeedBytesPerSec = 25_000_000L,
            localUri = "content://downloads/backup_data.zip",
            timestamp = 3000L
        )
        repo.updateStatus(failedId, TransferStatus.FAILED)

        val completed = repo.queryHistory(
            direction = null,
            rawQuery = "",
            statusFilter = TransferStatus.COMPLETED
        ).first()
        assertEquals(1, completed.size)
        assertEquals("backup_data.zip", completed.first().fileName)
        assertEquals("deadbeef1234", completed.first().sha256Hash)

        val failed = repo.queryHistory(
            direction = null,
            rawQuery = "",
            statusFilter = TransferStatus.FAILED
        ).first()
        assertEquals(1, failed.size)
        assertEquals("presentasi.pptx", failed.first().fileName)

        val searchedByLabel = repo.queryHistory(null, "gagal").first()
        assertEquals(1, searchedByLabel.size)
        assertEquals("presentasi.pptx", searchedByLabel.first().fileName)
    }

    @Test
    fun `escapeSqlLike escapes SQLite wildcard characters safely`() {
        assertEquals("100\\%\\_test\\\\file", TransferHistorySearchHelper.escapeSqlLike("100%_test\\file"))
    }
}
