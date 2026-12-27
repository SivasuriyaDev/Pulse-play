package com.example.data.remote

import com.example.data.FormatUtils
import com.example.data.local.CachedVideoEntity
import com.example.model.VideoCategory
import com.example.model.VideoSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Fetches live original YouTube videos from YouTube's public InnerTube endpoints
 * (home/trending browse and global search) without requiring an API key.
 */
class YouTubeInnerTubeClient(
    private val client: OkHttpClient,
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val userAgent =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    suspend fun fetchHomeAndTrending(
        regionCode: String = "IN",
        refreshSeed: Int = 0,
    ): List<CachedVideoEntity> =
        withContext(Dispatchers.IO) {
            coroutineScope {
                val trendingDeferred = async {
                    runCatching { browseFeed("FEtrending", regionCode, VideoCategory.TRENDING, maxResults = 24) }
                        .getOrDefault(emptyList())
                }
                val homeDeferred = async {
                    runCatching { browseFeed("FEwhat_to_watch", regionCode, VideoCategory.TRENDING, maxResults = 24) }
                        .getOrDefault(emptyList())
                }
                val discoveryPool = listOf(
                    "latest trending videos today",
                    "new tamil songs latest hits",
                    "tech review latest 2026",
                    "trending comedy clips new",
                    "gaming highlights new today",
                    "new movie trailers official",
                    "science space discoveries latest",
                    "cooking easy recipes latest",
                    "travel vlog new places",
                    "music hits trending now",
                    "coding android kotlin latest",
                    "sports highlights latest today",
                )
                val start = (refreshSeed.coerceAtLeast(0) * 2) % discoveryPool.size
                val freshQueries = listOf(
                    discoveryPool[start],
                    discoveryPool[(start + 1) % discoveryPool.size],
                )
                val freshDeferred = freshQueries.map { q ->
                    async {
                        runCatching { search(q, regionCode, maxResults = 10) }.getOrDefault(emptyList())
                    }
                }
                val combined = (freshDeferred.awaitAll().flatten() + trendingDeferred.await() + homeDeferred.await())
                    .distinctBy { it.videoId }
                if (combined.isNotEmpty()) return@coroutineScope combined

                val fallbackQueries = listOf("trending music videos", "tamil latest songs", "tech review 2026")
                fallbackQueries.map { q ->
                    async { runCatching { search(q, regionCode, maxResults = 10) }.getOrDefault(emptyList()) }
                }.awaitAll().flatten().distinctBy { it.videoId }
            }
        }

    suspend fun search(
        query: String,
        regionCode: String = "IN",
        maxResults: Int = 25,
    ): List<CachedVideoEntity> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val payload = JSONObject().apply {
            put("context", buildContext(regionCode))
            put("query", query.trim())
        }
        val body = payload.toString().toRequestBody(jsonMediaType)
        val request = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/search?prettyPrint=false")
            .header("User-Agent", userAgent)
            .header("Origin", "https://www.youtube.com")
            .header("Referer", "https://www.youtube.com/")
            .post(body)
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@withContext emptyList()
            val text = response.body?.string() ?: return@withContext emptyList()
            val results = mutableListOf<CachedVideoEntity>()
            val seen = mutableSetOf<String>()
            extractVideosRecursive(
                node = JSONObject(text),
                defaultCategory = inferCategoryFromQuery(query),
                out = results,
                seen = seen,
                limit = maxResults,
            )
            results
        }
    }

    suspend fun fetchVideoMetadata(
        videoId: String,
        regionCode: String = "IN",
    ): CachedVideoEntity? = withContext(Dispatchers.IO) {
        val cleanId = videoId.trim()
        if (cleanId.length != 11) return@withContext null
        val payload = JSONObject().apply {
            put("context", buildContext(regionCode))
            put("videoId", cleanId)
        }
        val body = payload.toString().toRequestBody(jsonMediaType)
        val request = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/next?prettyPrint=false")
            .header("User-Agent", userAgent)
            .header("Origin", "https://www.youtube.com")
            .header("Referer", "https://www.youtube.com/watch?v=$cleanId")
            .post(body)
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@withContext null
            val text = response.body?.string() ?: return@withContext null
            val root = JSONObject(text)
            val resultsArray = root
                .optJSONObject("contents")
                ?.optJSONObject("twoColumnWatchNextResults")
                ?.optJSONObject("results")
                ?.optJSONObject("results")
                ?.optJSONArray("contents")
                ?: return@withContext null

            var title = ""
            var viewCount = 0L
            var channelTitle = ""
            var channelId = ""
            var channelAvatarUrl = ""

            for (i in 0 until resultsArray.length()) {
                val item = resultsArray.optJSONObject(i) ?: continue
                item.optJSONObject("videoPrimaryInfoRenderer")?.let { primary ->
                    if (title.isBlank()) title = readText(primary.optJSONObject("title")).trim()
                    val viewText = readText(
                        primary.optJSONObject("viewCount")
                            ?.optJSONObject("videoViewCountRenderer")
                            ?.optJSONObject("viewCount"),
                    )
                    if (viewText.isNotBlank()) viewCount = parseViewCountText(viewText)
                }
                item.optJSONObject("videoSecondaryInfoRenderer")?.let { secondary ->
                    val ownerRenderer = secondary.optJSONObject("owner")?.optJSONObject("videoOwnerRenderer")
                    if (ownerRenderer != null) {
                        val ownerTitle = readText(ownerRenderer.optJSONObject("title")).trim()
                        if (ownerTitle.isNotBlank()) channelTitle = ownerTitle
                        val browseId = ownerRenderer.optJSONObject("navigationEndpoint")
                            ?.optJSONObject("browseEndpoint")
                            ?.optString("browseId")
                            .orEmpty()
                        if (browseId.isNotBlank()) channelId = browseId
                        val avatar = pickLargestThumbnailUrl(ownerRenderer.optJSONObject("thumbnail"))
                        if (avatar.isNotBlank()) channelAvatarUrl = avatar
                    }
                }
            }

            if (title.isBlank()) return@withContext null
            val resolvedChannel = channelTitle.ifBlank { "YouTube Creator" }
            val resolvedChannelId = channelId.ifBlank {
                "yt_${resolvedChannel.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")}"
            }
            CachedVideoEntity(
                videoId = cleanId,
                title = title,
                channelId = resolvedChannelId,
                channelTitle = resolvedChannel,
                description = "",
                thumbnailUrl = "https://i.ytimg.com/vi/$cleanId/hqdefault.jpg",
                publishedAtMillis = System.currentTimeMillis(),
                viewCount = viewCount,
                categoryName = inferCategoryFromTitle(title, VideoCategory.TRENDING).name,
                isShort = title.contains("#short", ignoreCase = true),
                durationLabel = if (title.contains("#short", ignoreCase = true)) "SHORT" else "",
                sourceName = VideoSource.YOUTUBE_API.name,
                accentHex = FormatUtils.accentFromName(resolvedChannel),
                channelInitials = FormatUtils.extractInitials(resolvedChannel),
                channelAvatarUrl = channelAvatarUrl,
            )
        }
    }

    suspend fun fetchChannelAvatarUrl(
        channelId: String,
        regionCode: String = "IN",
    ): String? = withContext(Dispatchers.IO) {
        val cleanId = channelId.trim()
        if (!cleanId.startsWith("UC") || cleanId.length < 20) return@withContext null
        val payload = JSONObject().apply {
            put("context", buildContext(regionCode))
            put("browseId", cleanId)
        }
        val body = payload.toString().toRequestBody(jsonMediaType)
        val request = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/browse?prettyPrint=false")
            .header("User-Agent", userAgent)
            .header("Origin", "https://www.youtube.com")
            .header("Referer", "https://www.youtube.com/")
            .post(body)
            .build()

        runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val text = response.body?.string() ?: return@withContext null
                extractChannelAvatarFromBrowseJson(JSONObject(text))
            }
        }.getOrNull()
    }

    internal fun extractChannelAvatarFromBrowseJson(root: JSONObject): String? {
        val fromMetadata = pickLargestThumbnailUrl(
            root.optJSONObject("metadata")
                ?.optJSONObject("channelMetadataRenderer")
                ?.optJSONObject("avatar"),
        )
        if (fromMetadata.isNotBlank()) return fromMetadata

        val header = root.optJSONObject("header") ?: return null
        val fromTabbed = pickLargestThumbnailUrl(
            header.optJSONObject("c4TabbedHeaderRenderer")
                ?.optJSONObject("avatar"),
        )
        if (fromTabbed.isNotBlank()) return fromTabbed

        val pageHeaderSources = header.optJSONObject("pageHeaderRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("pageHeaderViewModel")
            ?.optJSONObject("image")
            ?.optJSONObject("decoratedAvatarViewModel")
            ?.optJSONObject("avatar")
            ?.optJSONObject("avatarViewModel")
            ?.optJSONObject("image")
            ?.optJSONArray("sources")
        if (pageHeaderSources != null && pageHeaderSources.length() > 0) {
            val url = pageHeaderSources.optJSONObject(pageHeaderSources.length() - 1)
                ?.optString("url")
                .orEmpty()
            if (url.isNotBlank()) return normalizeHttpsUrl(url)
        }
        return null
    }

    private fun browseFeed(
        browseId: String,
        regionCode: String,
        defaultCategory: VideoCategory,
        maxResults: Int = 24,
    ): List<CachedVideoEntity> {
        val payload = JSONObject().apply {
            put("context", buildContext(regionCode))
            put("browseId", browseId)
        }
        val body = payload.toString().toRequestBody(jsonMediaType)
        val request = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/browse?prettyPrint=false")
            .header("User-Agent", userAgent)
            .header("Origin", "https://www.youtube.com")
            .header("Referer", "https://www.youtube.com/")
            .post(body)
            .build()

        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            val text = response.body?.string() ?: return emptyList()
            val results = mutableListOf<CachedVideoEntity>()
            val seen = mutableSetOf<String>()
            extractVideosRecursive(
                node = JSONObject(text),
                defaultCategory = defaultCategory,
                out = results,
                seen = seen,
                limit = maxResults,
            )
            results
        }
    }

    private fun buildContext(regionCode: String): JSONObject {
        return JSONObject().apply {
            put(
                "client",
                JSONObject().apply {
                    put("clientName", "WEB")
                    put("clientVersion", "2.20250115.01.00")
                    put("hl", "en")
                    put("gl", regionCode)
                },
            )
        }
    }

    private fun extractVideosRecursive(
        node: Any?,
        defaultCategory: VideoCategory,
        out: MutableList<CachedVideoEntity>,
        seen: MutableSet<String>,
        limit: Int,
    ) {
        if (out.size >= limit || node == null) return
        when (node) {
            is JSONObject -> {
                val vr = node.optJSONObject("videoRenderer")
                if (vr != null) {
                    parseVideoRenderer(vr, defaultCategory)?.let { entity ->
                        if (seen.add(entity.videoId)) {
                            out.add(entity)
                        }
                    }
                    return
                }
                val sr = node.optJSONObject("reelItemRenderer")
                if (sr != null) {
                    parseReelRenderer(sr, defaultCategory)?.let { entity ->
                        if (seen.add(entity.videoId)) {
                            out.add(entity)
                        }
                    }
                    return
                }
                val keys = node.keys()
                while (keys.hasNext() && out.size < limit) {
                    val key = keys.next()
                    // Skip ads / promoted renderers explicitly
                    if (key.contains("ad", ignoreCase = true) ||
                        key.contains("promoted", ignoreCase = true) ||
                        key.contains("sponsor", ignoreCase = true)
                    ) {
                        continue
                    }
                    extractVideosRecursive(node.opt(key), defaultCategory, out, seen, limit)
                }
            }

            is JSONArray -> {
                for (i in 0 until node.length()) {
                    if (out.size >= limit) break
                    extractVideosRecursive(node.opt(i), defaultCategory, out, seen, limit)
                }
            }
        }
    }

    private fun parseVideoRenderer(
        obj: JSONObject,
        defaultCategory: VideoCategory,
    ): CachedVideoEntity? {
        val videoId = obj.optString("videoId").trim()
        if (videoId.length != 11) return null
        val title = readText(obj.optJSONObject("title")).trim()
        if (title.isEmpty()) return null

        val ownerObj = obj.optJSONObject("ownerText") ?: obj.optJSONObject("shortBylineText")
        val channelTitle = readText(ownerObj).ifBlank { "YouTube Creator" }
        val channelId = extractBrowseId(ownerObj)
            .ifBlank { "yt_${channelTitle.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")}" }

        val viewCountText = readText(obj.optJSONObject("viewCountText"))
            .ifBlank { readText(obj.optJSONObject("shortViewCountText")) }
        val viewCount = parseViewCountText(viewCountText)

        val publishedText = readText(obj.optJSONObject("publishedTimeText"))
        val publishedMillis = estimateMillisFromRelative(publishedText)

        val durationLabel = readText(obj.optJSONObject("lengthText")).trim()
        val isShort = title.contains("#short", ignoreCase = true) ||
            durationLabel.matches(Regex("^0:[0-5]\\d$"))

        val description = readText(obj.optJSONObject("descriptionSnippet"))
            .ifBlank {
                obj.optJSONArray("detailedMetadataSnippets")
                    ?.optJSONObject(0)
                    ?.optJSONObject("snippetText")
                    ?.let { readText(it) }
                    .orEmpty()
            }

        val thumbUrl = pickLargestThumbnailUrl(obj.optJSONObject("thumbnail"))
            .ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" }

        val channelAvatarUrl = pickLargestThumbnailUrl(
            obj.optJSONObject("channelThumbnailSupportedRenderers")
                ?.optJSONObject("channelThumbnailWithLinkRenderer")
                ?.optJSONObject("thumbnail"),
        ).ifBlank {
            pickLargestThumbnailUrl(obj.optJSONObject("channelThumbnail"))
        }

        return CachedVideoEntity(
            videoId = videoId,
            title = title,
            channelId = channelId,
            channelTitle = channelTitle,
            description = description.take(1200),
            thumbnailUrl = thumbUrl,
            publishedAtMillis = publishedMillis,
            viewCount = viewCount,
            categoryName = inferCategoryFromTitle(title, defaultCategory).name,
            isShort = isShort,
            durationLabel = if (isShort && durationLabel.isEmpty()) "SHORT" else durationLabel,
            sourceName = VideoSource.YOUTUBE_API.name,
            accentHex = FormatUtils.accentFromName(channelTitle),
            channelInitials = FormatUtils.extractInitials(channelTitle),
            channelAvatarUrl = channelAvatarUrl,
        )
    }

    private fun pickLargestThumbnailUrl(thumbnailObj: JSONObject?): String {
        val arr = thumbnailObj?.optJSONArray("thumbnails") ?: return ""
        if (arr.length() == 0) return ""
        val url = arr.optJSONObject(arr.length() - 1)?.optString("url").orEmpty()
        return if (url.isBlank()) "" else normalizeHttpsUrl(url)
    }

    private fun normalizeHttpsUrl(raw: String): String {
        val trimmed = raw.trim()
        return when {
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("http://") -> trimmed.replaceFirst("http://", "https://")
            else -> trimmed
        }
    }

    private fun parseReelRenderer(
        obj: JSONObject,
        defaultCategory: VideoCategory,
    ): CachedVideoEntity? {
        val videoId = obj.optString("videoId").trim()
        if (videoId.length != 11) return null
        val title = readText(obj.optJSONObject("headline")).trim()
        if (title.isEmpty()) return null
        val viewsText = readText(obj.optJSONObject("viewCountText"))
        return CachedVideoEntity(
            videoId = videoId,
            title = title,
            channelId = "yt_shorts",
            channelTitle = "YouTube Shorts",
            description = "",
            thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
            publishedAtMillis = System.currentTimeMillis(),
            viewCount = parseViewCountText(viewsText),
            categoryName = defaultCategory.name,
            isShort = true,
            durationLabel = "SHORT",
            sourceName = VideoSource.YOUTUBE_API.name,
            accentHex = 0xFFFF4557L,
            channelInitials = "YS",
        )
    }

    private fun readText(obj: JSONObject?): String {
        if (obj == null) return ""
        val simple = obj.optString("simpleText")
        if (simple.isNotEmpty()) return simple
        val runs = obj.optJSONArray("runs") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            sb.append(runs.optJSONObject(i)?.optString("text").orEmpty())
        }
        return sb.toString()
    }

    private fun extractBrowseId(ownerObj: JSONObject?): String {
        return ownerObj?.optJSONArray("runs")
            ?.optJSONObject(0)
            ?.optJSONObject("navigationEndpoint")
            ?.optJSONObject("browseEndpoint")
            ?.optString("browseId")
            .orEmpty()
    }

    private fun parseViewCountText(raw: String): Long {
        if (raw.isBlank()) return 0L
        val lower = raw.lowercase(Locale.US).replace(",", "")
        val numberMatch = Regex("([0-9]+(?:\\.[0-9]+)?)\\s*([kmb])?").find(lower) ?: return 0L
        val value = numberMatch.groupValues[1].toDoubleOrNull() ?: return 0L
        val multiplier = when (numberMatch.groupValues[2]) {
            "b" -> 1_000_000_000.0
            "m" -> 1_000_000.0
            "k" -> 1_000.0
            else -> 1.0
        }
        return (value * multiplier).toLong()
    }

    private fun estimateMillisFromRelative(raw: String): Long {
        val now = System.currentTimeMillis()
        if (raw.isBlank()) return now
        val lower = raw.lowercase(Locale.US)
        val num = Regex("(\\d+)").find(lower)?.groupValues?.get(1)?.toLongOrNull() ?: return now
        val unitMs = when {
            lower.contains("minute") -> 60_000L
            lower.contains("hour") -> 3_600_000L
            lower.contains("day") -> 86_400_000L
            lower.contains("week") -> 7L * 86_400_000L
            lower.contains("month") -> 30L * 86_400_000L
            lower.contains("year") -> 365L * 86_400_000L
            else -> 3_600_000L
        }
        return (now - num * unitMs).coerceAtLeast(0L)
    }

    private fun inferCategoryFromQuery(query: String): VideoCategory {
        val q = query.lowercase(Locale.US)
        return when {
            q.contains("tamil") || q.contains("kollywood") -> VideoCategory.TAMIL
            q.contains("song") || q.contains("music") || q.contains("audio") || q.contains("album") -> VideoCategory.MUSIC
            q.contains("code") || q.contains("coding") || q.contains("python") || q.contains("kotlin") || q.contains("programming") || q.contains("android") -> VideoCategory.CODING
            q.contains("game") || q.contains("gaming") || q.contains("gta") || q.contains("valorant") || q.contains("minecraft") || q.contains("bgmi") -> VideoCategory.GAMING
            q.contains("tech") || q.contains("phone") || q.contains("review") || q.contains("laptop") || q.contains("unboxing") || q.contains("gadget") -> VideoCategory.TECH
            q.contains("science") || q.contains("space") || q.contains("physics") || q.contains("isro") || q.contains("nasa") -> VideoCategory.SCIENCE
            q.contains("movie") || q.contains("trailer") || q.contains("cinema") || q.contains("teaser") -> VideoCategory.CINEMA
            q.contains("cook") || q.contains("recipe") || q.contains("food") || q.contains("biryani") -> VideoCategory.COOKING
            q.contains("travel") || q.contains("vlog") || q.contains("tour") || q.contains("trip") -> VideoCategory.TRAVEL
            else -> VideoCategory.TRENDING
        }
    }

    private fun inferCategoryFromTitle(title: String, fallback: VideoCategory): VideoCategory {
        val inferred = inferCategoryFromQuery(title)
        return if (inferred != VideoCategory.TRENDING) inferred else fallback
    }
}
