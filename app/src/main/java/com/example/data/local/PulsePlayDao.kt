package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PulsePlayDao {
    // Cached videos
    @Query("SELECT * FROM cached_videos ORDER BY publishedAtMillis DESC LIMIT 300")
    fun observeCachedVideos(): Flow<List<CachedVideoEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCachedVideos(videos: List<CachedVideoEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCachedVideo(video: CachedVideoEntity)

    @Query("SELECT * FROM cached_videos WHERE videoId = :videoId LIMIT 1")
    suspend fun getCachedVideo(videoId: String): CachedVideoEntity?

    @Query("SELECT * FROM cached_videos ORDER BY publishedAtMillis DESC LIMIT 120")
    suspend fun getCachedVideosSnapshot(): List<CachedVideoEntity>

    @Query("SELECT videoId FROM cached_videos")
    suspend fun getAllCachedVideoIds(): List<String>

    @Query("UPDATE cached_videos SET channelAvatarUrl = :avatarUrl WHERE channelId = :channelId")
    suspend fun updateCachedChannelAvatar(channelId: String, avatarUrl: String)

    // Watch history
    @Query("SELECT * FROM watch_history ORDER BY watchedAtMillis DESC LIMIT 60")
    fun observeWatchHistory(): Flow<List<WatchHistoryEntity>>

    @Query("SELECT * FROM watch_history ORDER BY watchedAtMillis DESC LIMIT 30")
    suspend fun getWatchHistorySnapshot(): List<WatchHistoryEntity>

    @Query("SELECT * FROM watch_history WHERE videoId = :videoId LIMIT 1")
    suspend fun getWatchHistoryEntry(videoId: String): WatchHistoryEntity?

    @Query(
        "UPDATE watch_history SET resumePositionSeconds = :positionSeconds, durationSeconds = :durationSeconds, watchedAtMillis = :watchedAtMillis WHERE videoId = :videoId",
    )
    suspend fun updateWatchProgress(
        videoId: String,
        positionSeconds: Long,
        durationSeconds: Long,
        watchedAtMillis: Long = System.currentTimeMillis(),
    )

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWatchHistory(entry: WatchHistoryEntity)

    @Query("DELETE FROM watch_history")
    suspend fun clearWatchHistory()

    // Liked / Watch Later
    @Query("SELECT * FROM saved_videos")
    fun observeSavedVideos(): Flow<List<SavedVideoEntity>>

    @Query("SELECT * FROM saved_videos WHERE videoId = :videoId LIMIT 1")
    suspend fun getSavedVideo(videoId: String): SavedVideoEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSavedVideo(entity: SavedVideoEntity)

    // Subscriptions
    @Query("SELECT * FROM subscriptions ORDER BY subscribedAtMillis DESC")
    fun observeSubscriptions(): Flow<List<SubscriptionEntity>>

    @Query("SELECT * FROM subscriptions ORDER BY subscribedAtMillis DESC")
    suspend fun getSubscriptionsSnapshot(): List<SubscriptionEntity>

    @Query("SELECT COUNT(*) FROM subscriptions")
    suspend fun getSubscriptionCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubscription(entity: SubscriptionEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSubscriptionsIgnore(entities: List<SubscriptionEntity>)

    @Query("DELETE FROM subscriptions WHERE channelId = :channelId")
    suspend fun deleteSubscription(channelId: String)

    @Query("UPDATE subscriptions SET avatarUrl = :avatarUrl WHERE channelId = :channelId")
    suspend fun updateSubscriptionAvatar(channelId: String, avatarUrl: String)

    @Query("UPDATE subscriptions SET lastSeenAtMillis = :seenAtMillis WHERE channelId = :channelId")
    suspend fun markSubscriptionSeen(channelId: String, seenAtMillis: Long = System.currentTimeMillis())

    @androidx.room.Transaction
    suspend fun updateAvatarsBatch(avatarsByChannelId: Map<String, String>) {
        avatarsByChannelId.forEach { (channelId, avatarUrl) ->
            if (channelId.isNotBlank() && avatarUrl.isNotBlank()) {
                updateSubscriptionAvatar(channelId, avatarUrl)
                updateCachedChannelAvatar(channelId, avatarUrl)
            }
        }
    }

    // Playlists
    @Query("SELECT * FROM playlists ORDER BY createdAtMillis DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("DELETE FROM playlists WHERE playlistId = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Query("SELECT * FROM playlist_videos ORDER BY addedAtMillis DESC")
    fun observePlaylistRefs(): Flow<List<PlaylistVideoRef>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addVideoToPlaylist(ref: PlaylistVideoRef)

    @Query("DELETE FROM playlist_videos WHERE playlistId = :playlistId AND videoId = :videoId")
    suspend fun removeVideoFromPlaylist(playlistId: Long, videoId: String)

    // User Interests / Recommendation Engine Tuning
    @Query("SELECT * FROM user_interests")
    fun observeInterests(): Flow<List<UserInterestEntity>>

    @Query("SELECT * FROM user_interests WHERE categoryName = :categoryName LIMIT 1")
    suspend fun getInterest(categoryName: String): UserInterestEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInterest(entity: UserInterestEntity)

    @Query("DELETE FROM user_interests")
    suspend fun clearInterests()

    // Dismissed videos ("Not interested")
    @Query("SELECT * FROM dismissed_videos")
    fun observeDismissed(): Flow<List<DismissedVideoEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDismissed(entity: DismissedVideoEntity)

    @Query("DELETE FROM dismissed_videos")
    suspend fun clearDismissed()

    // Search history
    @Query("SELECT * FROM search_history ORDER BY searchedAtMillis DESC LIMIT 12")
    fun observeSearchHistory(): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSearchQuery(entity: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE query = :query")
    suspend fun deleteSearchQuery(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clearSearchHistory()
}
