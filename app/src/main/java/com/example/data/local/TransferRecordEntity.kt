package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class TransferDirection {
    SENT,
    RECEIVED
}

enum class TransferStatus(val label: String) {
    PENDING("Tertunda"),
    COMPLETED("Berhasil"),
    FAILED("Gagal"),
    CANCELLED("Dibatalkan");

    companion object {
        fun fromRaw(raw: String?): TransferStatus {
            return when (raw?.trim()?.uppercase()) {
                "PENDING", "MENUNGGU", "TERTUNDA", "IN_PROGRESS" -> PENDING
                "COMPLETED", "SUCCESS", "BERHASIL", "SELESAI" -> COMPLETED
                "CANCELLED", "CANCELED", "DIBATALKAN" -> CANCELLED
                "FAILED", "ERROR", "GAGAL" -> FAILED
                else -> PENDING
            }
        }
    }
}

@Entity(
    tableName = "transfer_records",
    indices = [Index(value = ["status"])]
)
data class TransferRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    val fileSizeBytes: Long,
    val mimeType: String,
    val direction: String,
    val peerDeviceName: String,
    @ColumnInfo(name = "status", defaultValue = "PENDING")
    val status: String = TransferStatus.PENDING.name,
    val sha256Hash: String = "-",
    val encryptionCipher: String = "ECDH-P256 + AES-256-GCM",
    val averageSpeedBytesPerSec: Long = 0L,
    val localUri: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)
