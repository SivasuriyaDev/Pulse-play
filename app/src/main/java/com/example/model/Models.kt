package com.example.model

import androidx.compose.runtime.Immutable

enum class AppTab(val label: String) {
    HOME("Home"),
    SHORTS("Shorts"),
    SUBS("Subs"),
    YOU("You"),
}

enum class HomeMode {
    YOUTUBE_WEB,
    APP_FEED,
}

enum class SubFilter(val label: String) {
    ALL("All"),
    TODAY("Today"),
    VIDEOS("Videos"),
    SHORTS("Shorts"),
    UNWATCHED("Unwatched"),
}

enum class VideoCategory(val label: String) {
    FOR_YOU("For You"),
    TRENDING("Trending"),
    TAMIL("Tamil"),
    MUSIC("Music"),
    GAMING("Gaming"),
    TECH("Tech"),
    SCIENCE("Science"),
    CODING("Coding"),
    CINEMA("Movies"),
    COOKING("Cooking"),
    TRAVEL("Travel"),
}

@Immutable
data class ChannelInfo(
    val channelId: String,
    val title: String,
    val handle: String,
    val category: VideoCategory,
    val initials: String,
    val accentHex: Long,
    val description: String = "",
    val avatarUrl: String = "",
    val hasNewVideo: Boolean = false,
    val newVideoCount: Int = 0,
)

@Immutable
data class VideoItem(
    val videoId: String,
    val title: String,
    val channelId: String,
    val channelTitle: String,
    val description: String,
    val thumbnailUrl: String,
    val publishedAtMillis: Long,
    val publishedLabel: String,
    val viewCount: Long,
    val category: VideoCategory,
    val isShort: Boolean = false,
    val durationLabel: String = "",
    val recommendationScore: Float = 0f,
    val recommendationReason: String? = null,
    val isLiked: Boolean = false,
    val isSavedLater: Boolean = false,
    val isSubscribed: Boolean = false,
    val isWatched: Boolean = false,
    val resumePositionSeconds: Long = 0L,
    val durationSeconds: Long = 0L,
    val accentHex: Long = 0xFFFF0000,
    val channelInitials: String = "YT",
    val channelAvatarUrl: String = "",
    val source: VideoSource = VideoSource.RSS,
) {
    val watchedProgressFraction: Float
        get() = when {
            durationSeconds > 0L && resumePositionSeconds > 0L ->
                (resumePositionSeconds.toFloat() / durationSeconds.toFloat()).coerceIn(0.03f, 1f)
            isWatched -> 1f
            else -> 0f
        }
}

enum class VideoSource {
    RSS,
    YOUTUBE_API,
    OEMBED_IMPORT,
}

@Immutable
data class PlaylistInfo(
    val playlistId: Long,
    val name: String,
    val videoCount: Int,
    val coverThumbnailUrl: String?,
    val createdAt: Long,
)

@Immutable
data class UserStats(
    val videosWatched: Int = 0,
    val likedCount: Int = 0,
    val savedCount: Int = 0,
    val subscriptionCount: Int = 0,
    val feedAdsBlocked: Int = 0,
)

@Immutable
data class InterestTuning(
    val category: VideoCategory,
    val score: Float,
    val isMuted: Boolean,
)

@Immutable
data class NotificationItem(
    val video: VideoItem,
    val isUnread: Boolean = true,
)

@Immutable
sealed interface FeedUiState {
    data object Loading : FeedUiState
    data class Success(val videos: List<VideoItem>, val isRefreshing: Boolean = false) : FeedUiState
    data class Error(val message: String, val cachedVideos: List<VideoItem> = emptyList()) : FeedUiState
}
