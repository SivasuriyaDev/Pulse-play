package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "cached_videos")
data class CachedVideoEntity(
    @PrimaryKey val videoId: String,
    val title: String,
    val channelId: String,
    val channelTitle: String,
    val description: String,
    val thumbnailUrl: String,
    val publishedAtMillis: Long,
    val viewCount: Long,
    val categoryName: String,
    val isShort: Boolean,
    val durationLabel: String,
    val sourceName: String,
    val accentHex: Long,
    val channelInitials: String,
    val cachedAtMillis: Long = System.currentTimeMillis(),
    val channelAvatarUrl: String = "",
)

@Entity(tableName = "watch_history")
data class WatchHistoryEntity(
    @PrimaryKey val videoId: String,
    val title: String,
    val channelId: String,
    val channelTitle: String,
    val thumbnailUrl: String,
    val categoryName: String,
    val viewCount: Long,
    val watchedAtMillis: Long = System.currentTimeMillis(),
    val resumePositionSeconds: Long = 0L,
    val durationSeconds: Long = 0L,
    val accentHex: Long = 0xFFFF4557,
    val channelInitials: String = "PP",
)

@Entity(tableName = "saved_videos")
data class SavedVideoEntity(
    @PrimaryKey val videoId: String,
    val isLiked: Boolean = false,
    val isSavedLater: Boolean = false,
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "subscriptions")
data class SubscriptionEntity(
    @PrimaryKey val channelId: String,
    val channelTitle: String,
    val handle: String,
    val categoryName: String,
    val initials: String,
    val accentHex: Long,
    val subscribedAtMillis: Long = System.currentTimeMillis(),
    val avatarUrl: String = "",
    val lastSeenAtMillis: Long = 0L,
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val playlistId: Long = 0,
    val name: String,
    val createdAtMillis: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "playlist_videos",
    primaryKeys = ["playlistId", "videoId"],
)
data class PlaylistVideoRef(
    val playlistId: Long,
    val videoId: String,
    val addedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "user_interests")
data class UserInterestEntity(
    @PrimaryKey val categoryName: String,
    val affinityScore: Float = 0f,
    val isMuted: Boolean = false,
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "dismissed_videos")
data class DismissedVideoEntity(
    @PrimaryKey val videoId: String,
    val dismissedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val searchedAtMillis: Long = System.currentTimeMillis(),
)
