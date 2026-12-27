package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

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
    version = 1,
    exportSchema = false,
)
abstract class PulsePlayDatabase : RoomDatabase() {
    abstract fun dao(): PulsePlayDao

    companion object {
        @Volatile
        private var INSTANCE: PulsePlayDatabase? = null

        fun getInstance(context: Context): PulsePlayDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PulsePlayDatabase::class.java,
                    "pulseplay.db",
                ).fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
