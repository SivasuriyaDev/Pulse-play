package com.example.data.remote

import com.example.data.FormatUtils
import com.example.data.local.CachedVideoEntity
import com.example.model.VideoCategory
import com.example.model.VideoSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder

class YouTubeOEmbedClient(
    private val client: OkHttpClient,
) {
    suspend fun resolveVideo(rawInput: String): CachedVideoEntity? = withContext(Dispatchers.IO) {
        val videoId = FormatUtils.extractYouTubeVideoId(rawInput) ?: return@withContext null
        val watchUrl = "https://www.youtube.com/watch?v=$videoId"
        val encoded = URLEncoder.encode(watchUrl, "UTF-8")
        val endpoint = "https://www.youtube.com/oembed?url=$encoded&format=json"

        val request = Request.Builder()
            .url(endpoint)
            .header("User-Agent", "PulsePlayAndroid/1.0")
            .get()
            .build()

        runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext fallbackEntity(videoId)
                }
                val jsonString = response.body?.string() ?: return@withContext fallbackEntity(videoId)
                val obj = JSONObject(jsonString)
                val title = obj.optString("title").ifBlank { "YouTube Video ($videoId)" }
                val authorName = obj.optString("author_name").ifBlank { "YouTube Creator" }
                val authorUrl = obj.optString("author_url")
                val thumb = obj.optString("thumbnail_url")
                    .ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" }
                val isShort = rawInput.contains("/shorts/", ignoreCase = true) ||
                    title.contains("#short", ignoreCase = true)
                val resolvedChannelId = resolveChannelIdFromUrl(authorUrl)
                    ?: "oembed_${authorName.lowercase().replace(Regex("[^a-z0-9]"), "")}"

                CachedVideoEntity(
                    videoId = videoId,
                    title = title,
                    channelId = resolvedChannelId,
                    channelTitle = authorName,
                    description = "",
                    thumbnailUrl = thumb.replace("http://", "https://"),
                    publishedAtMillis = System.currentTimeMillis(),
                    viewCount = 0L,
                    categoryName = VideoCategory.TRENDING.name,
                    isShort = isShort,
                    durationLabel = if (isShort) "SHORT" else "",
                    sourceName = VideoSource.OEMBED_IMPORT.name,
                    accentHex = FormatUtils.accentFromName(authorName),
                    channelInitials = FormatUtils.extractInitials(authorName),
                )
            }
        }.getOrElse { fallbackEntity(videoId) }
    }

    data class ResolvedChannel(
        val channelId: String,
        val title: String,
        val avatarUrl: String = "",
    )

    suspend fun resolveChannel(rawInput: String): Pair<String, String>? {
        val resolved = resolveChannelWithAvatar(rawInput) ?: return null
        return resolved.channelId to resolved.title
    }

    suspend fun resolveChannelWithAvatar(rawInput: String): ResolvedChannel? = withContext(Dispatchers.IO) {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return@withContext null
        val targetUrl = when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.startsWith("@") -> "https://www.youtube.com/$trimmed"
            trimmed.startsWith("UC") && trimmed.length >= 20 -> "https://www.youtube.com/channel/$trimmed"
            else -> "https://www.youtube.com/@${trimmed.removePrefix("@").replace(" ", "")}"
        }
        runCatching {
            val req = Request.Builder()
                .url(targetUrl)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36",
                )
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val html = resp.body?.string().orEmpty()
                val ucId = Regex("""(?:itemprop="identifier"\s+content="|channel_id=|/channel/)(UC[a-zA-Z0-9_-]{20,})""")
                    .find(html)?.groupValues?.getOrNull(1)
                    ?: return@withContext null
                val rawTitle = Regex("""<meta\s+property="og:title"\s+content="([^"]+)"""")
                    .find(html)?.groupValues?.getOrNull(1)
                    ?.trim()
                    ?: trimmed.removePrefix("@")
                val rawAvatar = Regex("""<meta\s+property="og:image"\s+content="([^"]+)"""")
                    .find(html)?.groupValues?.getOrNull(1)
                    ?.trim()
                    .orEmpty()
                    .let { url ->
                        when {
                            url.startsWith("//") -> "https:$url"
                            url.startsWith("http://") -> url.replaceFirst("http://", "https://")
                            else -> url
                        }
                    }
                ResolvedChannel(
                    channelId = ucId,
                    title = rawTitle,
                    avatarUrl = rawAvatar,
                )
            }
        }.getOrNull()
    }

    private fun resolveChannelIdFromUrl(authorUrl: String): String? {
        if (authorUrl.isBlank()) return null
        val directUc = Regex("""/channel/(UC[a-zA-Z0-9_-]{20,})""").find(authorUrl)?.groupValues?.getOrNull(1)
        if (directUc != null) return directUc
        return runCatching {
            val req = Request.Builder()
                .url(authorUrl)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36",
                )
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val html = resp.body?.string().orEmpty()
                Regex("""(?:itemprop="identifier"\s+content="|channel_id=|/channel/)(UC[a-zA-Z0-9_-]{20,})""")
                    .find(html)?.groupValues?.getOrNull(1)
            }
        }.getOrNull()
    }

    private fun fallbackEntity(videoId: String): CachedVideoEntity {
        return CachedVideoEntity(
            videoId = videoId,
            title = "YouTube Video",
            channelId = "oembed_external",
            channelTitle = "YouTube",
            description = "",
            thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
            publishedAtMillis = System.currentTimeMillis(),
            viewCount = 0L,
            categoryName = VideoCategory.TRENDING.name,
            isShort = false,
            durationLabel = "",
            sourceName = VideoSource.OEMBED_IMPORT.name,
            accentHex = 0xFFFF0000L,
            channelInitials = "YT",
        )
    }
}
