package com.example

import com.example.data.RecommendationEngine
import com.example.data.local.CachedVideoEntity
import com.example.data.local.SubscriptionEntity
import com.example.data.local.WatchHistoryEntity
import com.example.model.VideoCategory
import com.example.model.VideoSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationEngineTest {

    private val engine = RecommendationEngine()

    @Test
    fun `for you feed prioritizes subscribed channels, their content type, and omits reason text`() {
        val now = 1_750_000_000_000L
        val cached = listOf(
            CachedVideoEntity(
                videoId = "unrelated001",
                title = "Random Gardening Vlog",
                channelId = "UC_other",
                channelTitle = "Garden World",
                description = "",
                thumbnailUrl = "https://i.ytimg.com/vi/unrelated001/hqdefault.jpg",
                publishedAtMillis = now - 3_600_000L,
                viewCount = 50_000L,
                categoryName = VideoCategory.TRAVEL.name,
                isShort = false,
                durationLabel = "10:00",
                sourceName = VideoSource.YOUTUBE_API.name,
                accentHex = 0xFF112233L,
                channelInitials = "GW",
            ),
            CachedVideoEntity(
                videoId = "subvid000002",
                title = "Pixel Camera Deep Dive",
                channelId = "UC_sub1",
                channelTitle = "A2D Channel",
                description = "",
                thumbnailUrl = "https://i.ytimg.com/vi/subvid000002/hqdefault.jpg",
                publishedAtMillis = now - 7_200_000L,
                viewCount = 120_000L,
                categoryName = VideoCategory.TECH.name,
                isShort = false,
                durationLabel = "14:20",
                sourceName = VideoSource.RSS.name,
                accentHex = 0xFFFF0000L,
                channelInitials = "A2",
            ),
            CachedVideoEntity(
                videoId = "subniche0004",
                title = "Smartphone Camera Comparison Test",
                channelId = "UC_other_tech",
                channelTitle = "Gadget Lab",
                description = "",
                thumbnailUrl = "https://i.ytimg.com/vi/subniche0004/hqdefault.jpg",
                publishedAtMillis = now - 7_200_000L,
                viewCount = 60_000L,
                categoryName = VideoCategory.TECH.name,
                isShort = false,
                durationLabel = "12:10",
                sourceName = VideoSource.YOUTUBE_API.name,
                accentHex = 0xFF445566L,
                channelInitials = "GL",
            ),
            CachedVideoEntity(
                videoId = "histvid00003",
                title = "Compose Performance Profiling Guide",
                channelId = "UC_dev",
                channelTitle = "Kotlin Talks",
                description = "",
                thumbnailUrl = "https://i.ytimg.com/vi/histvid00003/hqdefault.jpg",
                publishedAtMillis = now - 7_200_000L,
                viewCount = 45_000L,
                categoryName = VideoCategory.CODING.name,
                isShort = false,
                durationLabel = "18:05",
                sourceName = VideoSource.YOUTUBE_API.name,
                accentHex = 0xFF335577L,
                channelInitials = "KT",
            ),
        )

        val subs = listOf(
            SubscriptionEntity(
                channelId = "UC_sub1",
                channelTitle = "A2D Channel",
                handle = "@a2d",
                categoryName = VideoCategory.TECH.name,
                initials = "A2",
                accentHex = 0xFFFF0000L,
            ),
        )

        val history = listOf(
            WatchHistoryEntity(
                videoId = "watched00009",
                title = "Jetpack Compose Layout Performance Tips",
                channelId = "UC_android",
                channelTitle = "Android Builders",
                thumbnailUrl = "https://i.ytimg.com/vi/watched00009/hqdefault.jpg",
                categoryName = VideoCategory.CODING.name,
                viewCount = 80_000L,
                watchedAtMillis = now - 1_800_000L,
            ),
        )

        val ranked = engine.buildRankedFeed(
            cached = cached,
            categoryFilter = VideoCategory.FOR_YOU,
            subscribedIds = setOf("UC_sub1"),
            subscribedChannelTitles = setOf("A2D Channel"),
            subscribedChannels = subs,
            likedIds = emptySet(),
            savedIds = emptySet(),
            watchedIds = setOf("watched00009"),
            dismissedIds = emptySet(),
            interests = emptyMap(),
            likedAndWatchedTitles = history.map { it.title },
            recentHistory = history,
            nowMillis = now,
        )

        assertEquals(4, ranked.size)
        val subIdx = ranked.indexOfFirst { it.videoId == "subvid000002" }
        val subNicheIdx = ranked.indexOfFirst { it.videoId == "subniche0004" }
        val histIdx = ranked.indexOfFirst { it.videoId == "histvid00003" }
        val unrelatedIdx = ranked.indexOfFirst { it.videoId == "unrelated001" }

        assertTrue(ranked.all { it.recommendationReason == null })
        assertNull(ranked[subIdx].recommendationReason)
        assertTrue(subIdx < unrelatedIdx)
        assertTrue(subNicheIdx < unrelatedIdx)
        assertTrue(histIdx < unrelatedIdx)
    }

    @Test
    fun `content type queries and trending topics derive from subscriptions and top videos`() {
        val now = 1_750_000_000_000L
        val subs = listOf(
            SubscriptionEntity(
                channelId = "UC_sub_tech",
                channelTitle = "Tech Boss",
                handle = "@techboss",
                categoryName = VideoCategory.TECH.name,
                initials = "TB",
                accentHex = 0xFF1E88E5L,
            ),
        )
        val cached = listOf(
            CachedVideoEntity(
                videoId = "v1",
                title = "Pixel Review Camera Benchmark",
                channelId = "UC_sub_tech",
                channelTitle = "Tech Boss",
                description = "",
                thumbnailUrl = "https://i.ytimg.com/vi/v1/hqdefault.jpg",
                publishedAtMillis = now - 3_600_000L,
                viewCount = 900_000L,
                categoryName = VideoCategory.TECH.name,
                isShort = false,
                durationLabel = "12:00",
                sourceName = VideoSource.RSS.name,
                accentHex = 0xFF1E88E5L,
                channelInitials = "TB",
            ),
            CachedVideoEntity(
                videoId = "v2",
                title = "Pixel Camera Night Mode Test",
                channelId = "UC_sub_tech",
                channelTitle = "Tech Boss",
                description = "",
                thumbnailUrl = "https://i.ytimg.com/vi/v2/hqdefault.jpg",
                publishedAtMillis = now - 7_200_000L,
                viewCount = 1_200_000L,
                categoryName = VideoCategory.TECH.name,
                isShort = false,
                durationLabel = "09:45",
                sourceName = VideoSource.RSS.name,
                accentHex = 0xFF1E88E5L,
                channelInitials = "TB",
            ),
        )

        val queries = engine.buildContentTypeQueries(subs, cached, limit = 3)
        assertTrue(queries.isNotEmpty())
        assertTrue(queries.any { it.contains("pixel", ignoreCase = true) || it.contains("tech", ignoreCase = true) })

        val topics = engine.extractTrendingTopics(cached, limit = 5)
        assertTrue(topics.isNotEmpty())
        assertTrue(topics.any { it.equals("Pixel", ignoreCase = true) || it.equals("Camera", ignoreCase = true) })
    }

    @Test
    fun `search query extractor derives clean queries from watch history`() {
        val history = listOf(
            WatchHistoryEntity(
                videoId = "abc12345678",
                title = "Tamil Indie Music Mashup 2026 Official Video",
                channelId = "UC_music",
                channelTitle = "Think Music",
                thumbnailUrl = "https://i.ytimg.com/vi/abc12345678/hqdefault.jpg",
                categoryName = VideoCategory.MUSIC.name,
                viewCount = 100_000L,
            ),
        )

        val queries = engine.buildSearchQueriesFromHistory(history, limit = 3)
        assertTrue(queries.isNotEmpty())
        assertTrue(queries.first().contains("Tamil", ignoreCase = true))
    }

    @Test
    fun `resume position and progress fraction flow from watch history into ranked videos`() {
        val now = 1_750_000_000_000L
        val cached = listOf(
            CachedVideoEntity(
                videoId = "resume000001",
                title = "Android Architecture Walkthrough",
                channelId = "UC_arch",
                channelTitle = "Code Craft",
                description = "",
                thumbnailUrl = "https://i.ytimg.com/vi/resume000001/hqdefault.jpg",
                publishedAtMillis = now - 3_600_000L,
                viewCount = 15_000L,
                categoryName = VideoCategory.CODING.name,
                isShort = false,
                durationLabel = "10:00",
                sourceName = VideoSource.RSS.name,
                accentHex = 0xFF224466L,
                channelInitials = "CC",
            ),
        )
        val history = listOf(
            WatchHistoryEntity(
                videoId = "resume000001",
                title = "Android Architecture Walkthrough",
                channelId = "UC_arch",
                channelTitle = "Code Craft",
                thumbnailUrl = "https://i.ytimg.com/vi/resume000001/hqdefault.jpg",
                categoryName = VideoCategory.CODING.name,
                viewCount = 15_000L,
                watchedAtMillis = now - 60_000L,
                resumePositionSeconds = 180L,
                durationSeconds = 600L,
            ),
        )

        val ranked = engine.buildRankedFeed(
            cached = cached,
            categoryFilter = VideoCategory.FOR_YOU,
            subscribedIds = emptySet(),
            likedIds = emptySet(),
            savedIds = emptySet(),
            watchedIds = setOf("resume000001"),
            dismissedIds = emptySet(),
            interests = emptyMap(),
            likedAndWatchedTitles = listOf("Android Architecture Walkthrough"),
            recentHistory = history,
            nowMillis = now,
        )

        val item = ranked.first()
        assertEquals(180L, item.resumePositionSeconds)
        assertEquals(600L, item.durationSeconds)
        assertEquals(0.3f, item.watchedProgressFraction, 0.001f)
        assertEquals("3:00", com.example.data.FormatUtils.formatSeconds(180L))
        assertEquals("1:01:05", com.example.data.FormatUtils.formatSeconds(3665L))
    }
}
