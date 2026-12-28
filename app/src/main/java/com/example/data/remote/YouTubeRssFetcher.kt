package com.example.data.remote

import com.example.data.CuratedChannels
import com.example.data.FormatUtils
import com.example.data.local.CachedVideoEntity
import com.example.model.ChannelInfo
import com.example.model.VideoCategory
import com.example.model.VideoSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.util.Locale

class YouTubeRssFetcher(
    private val client: OkHttpClient,
) {
    suspend fun fetchAllChannels(
        channels: List<ChannelInfo> = CuratedChannels.all,
        maxPerChannel: Int = 8,
    ): List<CachedVideoEntity> = coroutineScope {
        val semaphore = Semaphore(permits = 10)
        channels.map { channel ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    runCatching { fetchChannelFeed(channel, maxPerChannel) }
                        .getOrDefault(emptyList())
                }
            }
        }.awaitAll()
            .flatten()
            .distinctBy { it.videoId }
            .sortedByDescending { it.publishedAtMillis }
    }

    suspend fun fetchChannelFeed(
        channel: ChannelInfo,
        maxItems: Int = 10,
    ): List<CachedVideoEntity> = withContext(Dispatchers.IO) {
        val url = "https://www.youtube.com/feeds/videos.xml?channel_id=${channel.channelId}"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "PulsePlayAndroid/1.0")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@withContext emptyList()
            val body = response.body?.string() ?: return@withContext emptyList()
            parseAtomFeed(body, channel, maxItems)
        }
    }

    private fun parseAtomFeed(
        xml: String,
        channel: ChannelInfo,
        maxItems: Int,
    ): List<CachedVideoEntity> {
        val results = mutableListOf<CachedVideoEntity>()
        val factory = XmlPullParserFactory.newInstance().apply {
            isNamespaceAware = false
        }
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))

        var inEntry = false
        var currentTag = ""
        var videoId = ""
        var title = ""
        var authorName = channel.title
        var channelId = channel.channelId
        var published = ""
        var description = ""
        var thumbnailUrl = ""
        var viewCount = 0L
        var linkHref = ""

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT && results.size < maxItems) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    currentTag = parser.name ?: ""
                    if (currentTag == "entry") {
                        inEntry = true
                        videoId = ""
                        title = ""
                        authorName = channel.title
                        channelId = channel.channelId
                        published = ""
                        description = ""
                        thumbnailUrl = ""
                        viewCount = 0L
                        linkHref = ""
                    } else if (inEntry) {
                        when (currentTag) {
                            "media:thumbnail" -> {
                                val thumbAttr = parser.getAttributeValue(null, "url")
                                if (!thumbAttr.isNullOrBlank()) {
                                    thumbnailUrl = thumbAttr
                                }
                            }
                            "media:statistics" -> {
                                val viewsAttr = parser.getAttributeValue(null, "views")
                                viewCount = viewsAttr?.toLongOrNull() ?: 0L
                            }
                            "link" -> {
                                val href = parser.getAttributeValue(null, "href")
                                if (!href.isNullOrBlank()) {
                                    linkHref = href
                                }
                            }
                        }
                    }
                }

                XmlPullParser.TEXT -> {
                    if (inEntry) {
                        val text = parser.text ?: ""
                        when (currentTag) {
                            "yt:videoId" -> videoId += text
                            "yt:channelId" -> channelId = if (text.isNotBlank()) text.trim() else channelId
                            "title" -> title += text
                            "name" -> if (text.isNotBlank()) authorName = text.trim()
                            "published" -> published += text
                            "media:description" -> description += text
                        }
                    }
                }

                XmlPullParser.END_TAG -> {
                    val endTag = parser.name ?: ""
                    if (endTag == "entry" && inEntry) {
                        val cleanId = videoId.trim()
                        val cleanTitle = title.trim().replace(Regex("\\s+"), " ")
                        if (cleanId.isNotEmpty() && cleanTitle.isNotEmpty()) {
                            val lowerTitle = cleanTitle.lowercase(Locale.US)
                            val lowerDesc = description.lowercase(Locale.US)
                            val isShort = linkHref.contains("/shorts/", ignoreCase = true) ||
                                lowerTitle.contains("#short") ||
                                lowerDesc.contains("#shorts") ||
                                lowerTitle.contains("in 100 seconds")

                            val resolvedThumb = if (thumbnailUrl.isNotBlank()) {
                                thumbnailUrl.replace("http://", "https://")
                            } else {
                                "https://i.ytimg.com/vi/$cleanId/hqdefault.jpg"
                            }

                            results.add(
                                CachedVideoEntity(
                                    videoId = cleanId,
                                    title = cleanTitle,
                                    channelId = channelId.trim(),
                                    channelTitle = authorName.ifBlank { channel.title },
                                    description = description.trim().take(1200),
                                    thumbnailUrl = resolvedThumb,
                                    publishedAtMillis = FormatUtils.parseIsoToMillis(published),
                                    viewCount = viewCount,
                                    categoryName = inferCategory(cleanTitle, channel.category).name,
                                    isShort = isShort,
                                    durationLabel = if (isShort) "SHORT" else "",
                                    sourceName = VideoSource.RSS.name,
                                    accentHex = channel.accentHex,
                                    channelInitials = channel.initials,
                                ),
                            )
                        }
                        inEntry = false
                    }
                    currentTag = ""
                }
            }
            eventType = parser.next()
        }
        return results
    }

    private fun inferCategory(title: String, defaultCategory: VideoCategory): VideoCategory {
        val lower = title.lowercase(Locale.US)
        return when {
            lower.contains("coding") || lower.contains("python") || lower.contains("javascript") ||
                lower.contains("kotlin") || lower.contains("programming") -> VideoCategory.CODING
            lower.contains("recipe") || lower.contains("cooking") || lower.contains("pasta") ||
                lower.contains("steak") -> VideoCategory.COOKING
            lower.contains("trailer") || lower.contains("gameplay") || lower.contains("review: ") &&
                defaultCategory == VideoCategory.GAMING -> VideoCategory.GAMING
            else -> defaultCategory
        }
    }
}
