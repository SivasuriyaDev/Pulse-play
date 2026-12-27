package com.example.data.remote

import com.squareup.moshi.JsonClass
import retrofit2.http.GET
import retrofit2.http.Query

@JsonClass(generateAdapter = true)
data class YtSearchResponse(
    val items: List<YtSearchItem> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class YtSearchItem(
    val id: YtSearchId? = null,
    val snippet: YtSnippet? = null,
)

@JsonClass(generateAdapter = true)
data class YtSearchId(
    val videoId: String? = null,
)

@JsonClass(generateAdapter = true)
data class YtVideosResponse(
    val items: List<YtVideoDetail> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class YtVideoDetail(
    val id: String? = null,
    val snippet: YtSnippet? = null,
    val statistics: YtStatistics? = null,
    val contentDetails: YtContentDetails? = null,
)

@JsonClass(generateAdapter = true)
data class YtSnippet(
    val title: String? = null,
    val description: String? = null,
    val channelId: String? = null,
    val channelTitle: String? = null,
    val publishedAt: String? = null,
    val thumbnails: YtThumbnails? = null,
)

@JsonClass(generateAdapter = true)
data class YtThumbnails(
    val high: YtThumbnail? = null,
    val medium: YtThumbnail? = null,
    val default: YtThumbnail? = null,
)

@JsonClass(generateAdapter = true)
data class YtThumbnail(
    val url: String? = null,
)

@JsonClass(generateAdapter = true)
data class YtStatistics(
    val viewCount: String? = null,
)

@JsonClass(generateAdapter = true)
data class YtContentDetails(
    val duration: String? = null,
)

interface YouTubeDataApi {
    @GET("youtube/v3/search")
    suspend fun searchVideos(
        @Query("part") part: String = "snippet",
        @Query("type") type: String = "video",
        @Query("maxResults") maxResults: Int = 25,
        @Query("q") query: String,
        @Query("key") apiKey: String,
    ): YtSearchResponse

    @GET("youtube/v3/videos")
    suspend fun getPopularVideos(
        @Query("part") part: String = "snippet,statistics,contentDetails",
        @Query("chart") chart: String = "mostPopular",
        @Query("regionCode") regionCode: String = "US",
        @Query("maxResults") maxResults: Int = 25,
        @Query("key") apiKey: String,
    ): YtVideosResponse

    @GET("youtube/v3/videos")
    suspend fun getVideosByIds(
        @Query("part") part: String = "statistics,contentDetails",
        @Query("id") ids: String,
        @Query("key") apiKey: String,
    ): YtVideosResponse
}

fun parseIsoDurationLabel(iso: String?): Pair<String, Boolean> {
    if (iso.isNullOrBlank()) return "" to false
    val match = Regex("PT(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?").matchEntire(iso)
        ?: return "" to false
    val hours = match.groupValues[1].toIntOrNull() ?: 0
    val mins = match.groupValues[2].toIntOrNull() ?: 0
    val secs = match.groupValues[3].toIntOrNull() ?: 0
    val totalSeconds = hours * 3600 + mins * 60 + secs
    val isShort = totalSeconds in 1..65
    val label = if (hours > 0) {
        String.format("%d:%02d:%02d", hours, mins, secs)
    } else {
        String.format("%d:%02d", mins, secs)
    }
    return label to isShort
}
