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

    @Test
    fun `rankChannelsByWatchAffinity puts most-watched channels first on subscriptions page`() {
        val now = 1_750_000_000_000L
        val subs = listOf(
            SubscriptionEntity(
                channelId = "UC_rare",
                channelTitle = "Occasional Channel",
                handle = "@occasional",
                categoryName = VideoCategory.TECH.name,
                initials = "OC",
                accentHex = 0xFF111111L,
                subscribedAtMillis = now - 10_000L,
            ),
            SubscriptionEntity(
                channelId = "UC_fav",
                channelTitle = "Favorite Creator",
                handle = "@fav",
                categoryName = VideoCategory.GAMING.name,
                initials = "FC",
                accentHex = 0xFF222222L,
                subscribedAtMillis = now - 500_000L,
            ),
            SubscriptionEntity(
                channelId = "UC_mid",
                channelTitle = "Mid Creator",
                handle = "@mid",
                categoryName = VideoCategory.MUSIC.name,
                initials = "MC",
                accentHex = 0xFF333333L,
                subscribedAtMillis = now - 200_000L,
            ),
        )
        val history = listOf(
            WatchHistoryEntity("v1", "Game 1", "UC_fav", "Favorite Creator", "", VideoCategory.GAMING.name, 100L, now - 1_000L, 500L, 600L),
            WatchHistoryEntity("v2", "Game 2", "UC_fav", "Favorite Creator", "", VideoCategory.GAMING.name, 100L, now - 5_000L, 400L, 600L),
            WatchHistoryEntity("v3", "Game 3", "UC_fav", "Favorite Creator", "", VideoCategory.GAMING.name, 100L, now - 9_000L, 300L, 600L),
            WatchHistoryEntity("v4", "Song 1", "UC_mid", "Mid Creator", "", VideoCategory.MUSIC.name, 100L, now - 30_000L, 200L, 300L),
        )

        val ranked = engine.rankChannelsByWatchAffinity(
            subscriptions = subs,
            watchHistory = history,
            nowMillis = now,
        )
        assertEquals(listOf("UC_fav", "UC_mid", "UC_rare"), ranked.map { it.channelId })
    }

    @Test
    fun `fresh videos from refresh are prioritized and queries rotate across refresh cycles`() {
        val now = 1_750_000_000_000L
        val cached = listOf(
            CachedVideoEntity(
                videoId = "old_vid_0001",
                title = "Old General Video",
                channelId = "UC_old",
                channelTitle = "Old Channel",
                description = "",
                thumbnailUrl = "https://i.ytimg.com/vi/old_vid_0001/hqdefault.jpg",
                publishedAtMillis = now - 48L * 3_600_000L,
                viewCount = 200_000L,
                categoryName = VideoCategory.TRENDING.name,
                isShort = false,
                durationLabel = "08:00",
                sourceName = VideoSource.YOUTUBE_API.name,
                accentHex = 0xFF444444L,
                channelInitials = "OC",
            ),
            CachedVideoEntity(
                videoId = "new_vid_0002",
                title = "Fresh Uploaded Highlight",
                channelId = "UC_new",
                channelTitle = "New Channel",
                description = "",
                thumbnailUrl = "https://i.ytimg.com/vi/new_vid_0002/hqdefault.jpg",
                publishedAtMillis = now - 2L * 3_600_000L,
                viewCount = 50_000L,
                categoryName = VideoCategory.TECH.name,
                isShort = false,
                durationLabel = "11:00",
                sourceName = VideoSource.YOUTUBE_API.name,
                accentHex = 0xFF555555L,
                channelInitials = "NC",
            ),
        )

        val ranked = engine.buildRankedFeed(
            cached = cached,
            categoryFilter = VideoCategory.FOR_YOU,
            subscribedIds = emptySet(),
            likedIds = emptySet(),
            savedIds = emptySet(),
            watchedIds = emptySet(),
            dismissedIds = emptySet(),
            interests = emptyMap(),
            likedAndWatchedTitles = emptyList(),
            prioritizedNewVideoIds = setOf("new_vid_0002"),
            refreshSeed = 2,
            nowMillis = now,
        )
        assertEquals("new_vid_0002", ranked.first().videoId)
        assertTrue(ranked.all { it.recommendationReason == null })

        val subs = listOf(
            SubscriptionEntity("UC_t", "Tech Daily", "@techdaily", VideoCategory.TECH.name, "TD", 0xFF112233L),
            SubscriptionEntity("UC_m", "Music World", "@musicworld", VideoCategory.MUSIC.name, "MW", 0xFF445566L),
        )
        val q0 = engine.buildContentTypeQueries(subs, cached, limit = 3, refreshSeed = 0)
        val q1 = engine.buildContentTypeQueries(subs, cached, limit = 3, refreshSeed = 1)
        assertTrue(q0 != q1)

        val history = listOf(
            WatchHistoryEntity("h1", "Kotlin Compose Animation Guide", "UC_1", "Dev One", "", VideoCategory.CODING.name, 1000L),
            WatchHistoryEntity("h2", "Tamil Latest Acoustic Hits", "UC_2", "Music Two", "", VideoCategory.MUSIC.name, 2000L),
            WatchHistoryEntity("h3", "Pixel Night Photography Review", "UC_3", "Tech Three", "", VideoCategory.TECH.name, 3000L),
        )
        val hq0 = engine.buildSearchQueriesFromHistory(history, limit = 3, refreshSeed = 0)
        val hq1 = engine.buildSearchQueriesFromHistory(history, limit = 3, refreshSeed = 1)
        assertTrue(hq0 != hq1)
    }

    @Test
    fun `countNewVideosForChannel tracks unseen uploads and clears after lastSeenAtMillis`() {
        val now = 1_750_000_000_000L
        val cached = listOf(
            CachedVideoEntity(
                videoId = "recent_unwatched",
                title = "Fresh Upload",
                channelId = "UC_logo",
                channelTitle = "Logo Channel",
                description = "",
                thumbnailUrl = "https://i.ytimg.com/vi/recent_unwatched/hqdefault.jpg",
                publishedAtMillis = now - 6L * 3_600_000L,
                viewCount = 12_000L,
                categoryName = VideoCategory.TECH.name,
                isShort = false,
                durationLabel = "09:10",
                sourceName = VideoSource.RSS.name,
                accentHex = 0xFF1E88E5L,
                channelInitials = "LC",
            ),
            CachedVideoEntity(
                videoId = "recent_watched",
                title = "Already Watched Upload",
                channelId = "UC_logo",
                channelTitle = "Logo Channel",
                description = "",
                thumbnailUrl = "https://i.ytimg.com/vi/recent_watched/hqdefault.jpg",
                publishedAtMillis = now - 2L * 3_600_000L,
                viewCount = 25_000L,
                categoryName = VideoCategory.TECH.name,
                isShort = false,
                durationLabel = "07:05",
                sourceName = VideoSource.RSS.name,
                accentHex = 0xFF1E88E5L,
                channelInitials = "LC",
            ),
            CachedVideoEntity(
                videoId = "old_unwatched",
                title = "Older Upload",
                channelId = "UC_logo",
                channelTitle = "Logo Channel",
                description = "",
                thumbnailUrl = "https://i.ytimg.com/vi/old_unwatched/hqdefault.jpg",
                publishedAtMillis = now - 120L * 3_600_000L,
                viewCount = 40_000L,
                categoryName = VideoCategory.TECH.name,
                isShort = false,
                durationLabel = "15:00",
                sourceName = VideoSource.RSS.name,
                accentHex = 0xFF1E88E5L,
                channelInitials = "LC",
            ),
        )
        val expectedAvatar = "https://yt3.ggpht.com/real-channel-logo=s176-c-k-c0x00ffffff-no-rj"
        val unseenSub = SubscriptionEntity(
            channelId = "UC_logo",
            channelTitle = "Logo Channel",
            handle = "@logochannel",
            categoryName = VideoCategory.TECH.name,
            initials = "LC",
            accentHex = 0xFF1E88E5L,
            avatarUrl = expectedAvatar,
            lastSeenAtMillis = 0L,
        )

        val videos = engine.buildRankedFeed(
            cached = cached,
            categoryFilter = VideoCategory.FOR_YOU,
            subscribedIds = setOf("UC_logo"),
            subscribedChannelTitles = setOf("Logo Channel"),
            subscribedChannels = listOf(unseenSub),
            likedIds = emptySet(),
            savedIds = emptySet(),
            watchedIds = setOf("recent_watched"),
            dismissedIds = emptySet(),
            interests = emptyMap(),
            likedAndWatchedTitles = emptyList(),
            nowMillis = now,
        )

        // Subscription avatar propagates onto videos missing their own channelAvatarUrl
        assertTrue(videos.all { it.channelAvatarUrl == expectedAvatar })

        // Default 72h window counts only recent unwatched upload
        assertEquals(1, engine.countNewVideosForChannel(unseenSub, videos, nowMillis = now))

        // After opening the channel at `now`, new count drops to zero
        val seenNowSub = unseenSub.copy(lastSeenAtMillis = now)
        assertEquals(0, engine.countNewVideosForChannel(seenNowSub, videos, nowMillis = now))

        // If channel was seen 10h ago, the 6h-old unwatched upload still counts as new
        val seenEarlierSub = unseenSub.copy(lastSeenAtMillis = now - 10L * 3_600_000L)
        assertEquals(1, engine.countNewVideosForChannel(seenEarlierSub, videos, nowMillis = now))
    }
}

