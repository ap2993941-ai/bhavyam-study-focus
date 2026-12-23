package com.bhavyam.assistant.memory

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TaskRecord::class,
        MemoryRecord::class,
        AuditRecord::class,
        CreatorVideoRecord::class,
        SponsorRecord::class,
        ResearchIdeaRecord::class,
        WorkflowRecord::class,
        PronunciationEntry::class,
        SyncOutboxRecord::class,
        LatencySampleRecord::class,
        FocusUsageEventEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class BhavyamDatabase : RoomDatabase() {
    abstract fun dao(): BhavyamDao

    companion object {
        @Volatile
        private var INSTANCE: BhavyamDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `focus_usage_events` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `dateIso` TEXT NOT NULL,
                        `eventType` TEXT NOT NULL,
                        `packageName` TEXT NOT NULL,
                        `label` TEXT NOT NULL,
                        `durationSeconds` INTEGER NOT NULL,
                        `timestampMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): BhavyamDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BhavyamDatabase::class.java,
                    "bhavyam.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
