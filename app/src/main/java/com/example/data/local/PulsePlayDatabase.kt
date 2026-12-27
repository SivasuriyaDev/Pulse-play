package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CachedVideoEntity::class,
        WatchHistoryEntity::class,
        SavedVideoEntity::class,
        SubscriptionEntity::class,
        PlaylistEntity::class,
        PlaylistVideoRef::class,
        UserInterestEntity::class,
        DismissedVideoEntity::class,
        SearchHistoryEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class PulsePlayDatabase : RoomDatabase() {
    abstract fun dao(): PulsePlayDao

    companion object {
        @Volatile
        private var INSTANCE: PulsePlayDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE watch_history ADD COLUMN resumePositionSeconds INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE watch_history ADD COLUMN durationSeconds INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getInstance(context: Context): PulsePlayDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PulsePlayDatabase::class.java,
                    "pulseplay.db",
                ).addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
