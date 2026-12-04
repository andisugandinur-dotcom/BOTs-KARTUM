package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [TransferRecordEntity::class, CloudFileEntity::class, CloudSessionEntity::class],
    version = 3,
    exportSchema = false
)
abstract class TransferDatabase : RoomDatabase() {
    abstract fun transferDao(): TransferDao
    abstract fun cloudDao(): CloudDao

    companion object {
        @Volatile
        private var INSTANCE: TransferDatabase? = null

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "UPDATE transfer_records SET status = 'PENDING' WHERE status IS NULL OR status = ''"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_transfer_records_status ON transfer_records(status)"
                )
            }
        }

        fun getInstance(context: Context): TransferDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    TransferDatabase::class.java,
                    "kilatdrop_history.db"
                )
                    .addMigrations(MIGRATION_2_3)
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
