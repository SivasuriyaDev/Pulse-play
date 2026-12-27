package com.example.data

import com.example.data.local.CachedVideoEntity
import com.example.data.local.SubscriptionEntity
import com.example.data.local.UserInterestEntity
import com.example.data.local.WatchHistoryEntity
import com.example.model.VideoCategory
import com.example.model.VideoItem
import com.example.model.VideoSource
import java.util.Locale
import kotlin.math.ln

class RecommendationEngine {

    private val stopWords = setOf(
        "the", "and", "for", "with", "that", "this", "from", "your", "about", "what",
        "when", "where", "how", "why", "into", "over", "just", "more", "than", "they",
        "will", "have", "been", "were", "made", "make", "best", "new", "video", "full",
        "official", "audio", "lyric", "lyrics", "shorts", "short", "part", "episode",
        "2024", "2025", "2026", "2027", "hd", "4k", "live", "watch", "today", "latest",
        "youtube", "channel", "ft", "feat", "vs", "top", "big", "day", "one", "out",
        "all", "now", "you", "are", "was", "not", "can", "get", "our", "who", "her",
        "his", "its", "like", "very", "free", "real", "first", "time", "only", "must",
        "most", "ever", "here", "there", "some", "also", "back", "after", "good",
        "song", "songs", "status", "whatsapp", "trending", "viral",
    )

    fun buildRankedFeed(
        cached: List<CachedVideoEntity>,
        categoryFilter: VideoCategory,
        subscribedIds: Set<String>,
        subscribedChannelTitles: Set<String> = emptySet(),
        subscribedChannels: List<SubscriptionEntity> = emptyList(),
        likedIds: Set<String>,
        savedIds: Set<String>,
        watchedIds: Set<String>,
        dismissedIds: Set<String>,
        interests: Map<String, UserInterestEntity>,
        likedAndWatchedTitles: List<String>,
        recentHistory: List<WatchHistoryEntity> = emptyList(),
        prioritizedNewVideoIds: Set<String> = emptySet(),
        refreshSeed: Int = 0,
        nowMillis: Long = System.currentTimeMillis(),
    ): List<VideoItem> {
        val allSubTitles = subscribedChannelTitles + subscribedChannels.map { it.channelTitle }
        val subscribedTitleKeys = allSubTitles.map { normalizeChannelKey(it) }
            .filter { it.isNotEmpty() }
            .toSet()
        val subAvatarById = subscribedChannels
            .filter { it.avatarUrl.isNotBlank() }
            .associate { it.channelId to it.avatarUrl }
        val subAvatarByKey = subscribedChannels
            .filter { it.avatarUrl.isNotBlank() }
            .associate { normalizeChannelKey(it.channelTitle) to it.avatarUrl }
        val cachedAvatarById = cached
            .filter { it.channelAvatarUrl.isNotBlank() }
            .associate { it.channelId to it.channelAvatarUrl }

        // Infer content-type profile (dominant categories + niche topic tokens) from subscribed channels
        val subCategoryWeights = mutableMapOf<VideoCategory, Float>()
        val subTopicFrequency = mutableMapOf<String, Int>()
        subscribedChannels.forEach { sub ->
            val cat = safeCategory(sub.categoryName)
            if (cat != VideoCategory.FOR_YOU && cat != VideoCategory.TRENDING) {
                subCategoryWeights[cat] = (subCategoryWeights[cat] ?: 0f) + 2.5f
            }
            extractKeywords(listOf(sub.channelTitle)).forEach { tok ->
                subTopicFrequency[tok] = (subTopicFrequency[tok] ?: 0) + 1
            }
        }
        val subscribedUploads = cached.filter { entity ->
            val chKey = normalizeChannelKey(entity.channelTitle)
            entity.channelId in subscribedIds || (chKey.isNotEmpty() && chKey in subscribedTitleKeys)
        }
        subscribedUploads.forEach { upload ->
            val cat = safeCategory(upload.categoryName)
            if (cat != VideoCategory.FOR_YOU && cat != VideoCategory.TRENDING) {
                subCategoryWeights[cat] = (subCategoryWeights[cat] ?: 0f) + 1.4f
            }
            extractKeywords(listOf(upload.title)).forEach { tok ->
                subTopicFrequency[tok] = (subTopicFrequency[tok] ?: 0) + 1
            }
        }
        val subContentKeywords: Map<String, Float> = subTopicFrequency
            .entries
            .sortedByDescending { it.value }
            .take(40)
            .associate { (k, v) -> k to (1.0f + (v - 1).coerceAtMost(4) * 0.45f) }

        val recentHistoryTokens = recentHistory.take(18).mapIndexed { index, entry ->
            val recencyWeight = ((18 - index).toFloat() / 18f).coerceIn(0.25f, 1.0f)
            Triple(entry.title, extractKeywords(listOf(entry.title)), recencyWeight)
        }
        val channelAffinity = computeChannelWatchAffinity(
            watchHistory = recentHistory,
            likedIds = likedIds,
            savedIds = savedIds,
            cached = cached,
            nowMillis = nowMillis,
        )
        val watchedChannelIds = recentHistory.take(24).map { it.channelId }.toSet()
        val watchedChannelKeys = recentHistory.take(24)
            .map { normalizeChannelKey(it.channelTitle) }
            .filter { it.isNotEmpty() }
            .toSet()
        val historyByVideoId = recentHistory.associateBy { it.videoId }
        val tasteTokens = extractKeywords(likedAndWatchedTitles)

        val candidates = cached.filter { entity ->
            if (entity.videoId in dismissedIds) return@filter false
            val cat = safeCategory(entity.categoryName)
            val interest = interests[cat.name]
            if (categoryFilter == VideoCategory.FOR_YOU && interest?.isMuted == true) {
                return@filter false
            }
            when (categoryFilter) {
                VideoCategory.FOR_YOU -> true
                VideoCategory.TRENDING -> true
                else -> cat == categoryFilter
            }
        }

        val scored = candidates.map { entity ->
            val cat = safeCategory(entity.categoryName)
            val channelKey = normalizeChannelKey(entity.channelTitle)
            val isSub = entity.channelId in subscribedIds ||
                (channelKey.isNotEmpty() && channelKey in subscribedTitleKeys)
            val isFromWatchedChannel = !isSub && (
                entity.channelId in watchedChannelIds ||
                    (channelKey.isNotEmpty() && channelKey in watchedChannelKeys)
                )
            val isLiked = entity.videoId in likedIds
            val isSaved = entity.videoId in savedIds
            val isWatched = entity.videoId in watchedIds
            val interest = interests[cat.name]

            val videoTokens = extractKeywords(listOf(entity.title))
            var bestHistoryWeight = 0f
            for ((_, historyTokens, weight) in recentHistoryTokens) {
                val overlapCount = videoTokens.count { it in historyTokens }
                val weightedOverlap = overlapCount * weight
                if (overlapCount >= 1 && weightedOverlap > bestHistoryWeight) {
                    bestHistoryWeight = weightedOverlap
                }
            }

            // Subscribed channel content-type affinity (category + recurring upload keywords)
            val subCatMatchBoost = if (!isSub) {
                (subCategoryWeights[cat] ?: 0f).coerceAtMost(5.5f)
            } else {
                0f
            }
            val subTopicBoost = if (!isSub && subContentKeywords.isNotEmpty()) {
                videoTokens.sumOf { (subContentKeywords[it] ?: 0f).toDouble() }
                    .toFloat()
                    .coerceAtMost(5.8f)
            } else {
                0f
            }

            val categoryScore = (interest?.affinityScore ?: 0f).coerceIn(-5f, 12f)
            val subBoost = if (isSub) 7.0f else 0f
            val channelAffinityScore = maxOf(
                channelAffinity[entity.channelId] ?: 0f,
                if (channelKey.isNotEmpty()) channelAffinity[channelKey] ?: 0f else 0f,
            ).coerceAtMost(8.0f)
            val watchedChannelBoost = if (isFromWatchedChannel) (2.5f + channelAffinityScore * 0.55f).coerceAtMost(6.5f) else 0f
            val subAffinityBonus = if (isSub) (channelAffinityScore * 0.65f).coerceAtMost(5.0f) else 0f
            val tokenHits = videoTokens.count { it in tasteTokens }
            val keywordBoost = (tokenHits * 1.4f + bestHistoryWeight * 1.5f).coerceAtMost(6.5f)
            val popularityScore = if (entity.viewCount > 0L) {
                (ln(entity.viewCount.toDouble() + 1.0) * 0.35).toFloat().coerceAtMost(5.2f)
            } else {
                1.8f
            }
            val ageHours = ((nowMillis - entity.publishedAtMillis).coerceAtLeast(0L) / 3_600_000.0)
            val freshnessScore = (4.6 / (1.0 + ageHours / 48.0)).toFloat()
            val trendingBoost = if (cat == VideoCategory.TRENDING && entity.viewCount >= 500_000L && ageHours <= 120.0) {
                2.4f
            } else if (entity.viewCount >= 1_500_000L && ageHours <= 96.0) {
                2.0f
            } else {
                0f
            }
            val isFreshPullItem = entity.videoId in prioritizedNewVideoIds && !isWatched
            val freshRefreshBoost = if (isFreshPullItem && categoryFilter == VideoCategory.FOR_YOU) 6.5f else 0f
            val refreshTieBreak = if (refreshSeed > 0 && categoryFilter == VideoCategory.FOR_YOU && !isWatched) {
                val hash = (entity.videoId.hashCode() xor (refreshSeed * 2_654_435_761.toInt())) and 0x7FFF
                (hash % 100) / 100f * 1.85f
            } else {
                0f
            }
            val watchedPenalty = if (isWatched && categoryFilter == VideoCategory.FOR_YOU) -9.5f else 0f

            val finalScore = when (categoryFilter) {
                VideoCategory.TRENDING -> popularityScore * 1.9f + freshnessScore * 1.5f + trendingBoost + refreshTieBreak
                else -> categoryScore +
                    subBoost +
                    subAffinityBonus +
                    subCatMatchBoost +
                    subTopicBoost +
                    watchedChannelBoost +
                    keywordBoost +
                    popularityScore +
                    freshnessScore +
                    trendingBoost +
                    freshRefreshBoost +
                    refreshTieBreak +
                    watchedPenalty
            }

            val historyEntry = historyByVideoId[entity.videoId]
            VideoItem(
                videoId = entity.videoId,
                title = entity.title,
                channelId = entity.channelId,
                channelTitle = entity.channelTitle,
                description = entity.description,
                thumbnailUrl = entity.thumbnailUrl,
                publishedAtMillis = entity.publishedAtMillis,
                publishedLabel = FormatUtils.formatRelativeTime(entity.publishedAtMillis, nowMillis),
                viewCount = entity.viewCount,
                category = cat,
                isShort = entity.isShort,
                durationLabel = entity.durationLabel,
                recommendationScore = finalScore,
                recommendationReason = null,
                isLiked = isLiked,
                isSavedLater = isSaved,
                isSubscribed = isSub,
                isWatched = isWatched,
                resumePositionSeconds = historyEntry?.resumePositionSeconds ?: 0L,
                durationSeconds = historyEntry?.durationSeconds ?: 0L,
                accentHex = entity.accentHex,
                channelInitials = entity.channelInitials,
                channelAvatarUrl = entity.channelAvatarUrl
                    .ifBlank { subAvatarById[entity.channelId].orEmpty() }
                    .ifBlank { subAvatarByKey[channelKey].orEmpty() }
                    .ifBlank { cachedAvatarById[entity.channelId].orEmpty() },
                source = safeSource(entity.sourceName),
            )
        }.sortedByDescending { it.recommendationScore }

        return if (categoryFilter == VideoCategory.FOR_YOU) {
            blendForYouWithTrending(enforceChannelDiversity(scored))
        } else {
            enforceChannelDiversity(scored)
        }
    }

    /**
     * Counts genuinely new unwatched videos for a subscribed channel so the Subscriptions
     * avatar strip and bottom nav bar show the blue dot only when fresh uploads exist.
     */
    fun countNewVideosForChannel(
        subscription: SubscriptionEntity,
        channelVideos: List<VideoItem>,
        nowMillis: Long = System.currentTimeMillis(),
    ): Int {
        if (channelVideos.isEmpty()) return 0
        val defaultWindowMillis = 72L * 3_600_000L
        return channelVideos.count { video ->
            if (video.isWatched) return@count false
            if (subscription.lastSeenAtMillis > 0L) {
                video.publishedAtMillis > subscription.lastSeenAtMillis
            } else {
                (nowMillis - video.publishedAtMillis) <= defaultWindowMillis
            }
        }
    }

    /**
     * Computes watch-affinity scores per channelId (and normalized channelTitle key) using
     * total watch frequency, recency decay, completion/progress fraction, likes, and saves.
     */
    fun computeChannelWatchAffinity(
        watchHistory: List<WatchHistoryEntity>,
        likedIds: Set<String> = emptySet(),
        savedIds: Set<String> = emptySet(),
        cached: List<CachedVideoEntity> = emptyList(),
        nowMillis: Long = System.currentTimeMillis(),
    ): Map<String, Float> {
        val scores = mutableMapOf<String, Float>()
        fun addScore(channelId: String, channelTitle: String, delta: Float) {
            if (delta <= 0f) return
            if (channelId.isNotBlank()) {
                scores[channelId] = (scores[channelId] ?: 0f) + delta
            }
            val key = normalizeChannelKey(channelTitle)
            if (key.isNotEmpty()) {
                scores[key] = (scores[key] ?: 0f) + delta
            }
        }

        watchHistory.forEach { entry ->
            val ageHours = ((nowMillis - entry.watchedAtMillis).coerceAtLeast(0L) / 3_600_000.0)
            val recencyWeight = (1.0 / (1.0 + ageHours / 168.0)).toFloat().coerceIn(0.25f, 1.0f)
            val completionBonus = if (entry.durationSeconds > 0L && entry.resumePositionSeconds > 0L) {
                (entry.resumePositionSeconds.toFloat() / entry.durationSeconds.toFloat()).coerceIn(0f, 1f) * 1.2f
            } else {
                0.35f
            }
            val interactionBonus = (if (entry.videoId in likedIds) 1.5f else 0f) +
                (if (entry.videoId in savedIds) 0.9f else 0f)
            addScore(entry.channelId, entry.channelTitle, (2.2f * recencyWeight) + completionBonus + interactionBonus)
        }

        val historyVideoIds = watchHistory.map { it.videoId }.toSet()
        cached.forEach { entity ->
            if (entity.videoId !in historyVideoIds) {
                val bonus = (if (entity.videoId in likedIds) 2.4f else 0f) +
                    (if (entity.videoId in savedIds) 1.2f else 0f)
                if (bonus > 0f) addScore(entity.channelId, entity.channelTitle, bonus)
            }
        }
        return scores
    }

    /**
     * Orders subscribed channels so the user's most-watched & most-engaged channels appear
     * FIRST on the Subscriptions page (just like YouTube).
     */
    fun rankChannelsByWatchAffinity(
        subscriptions: List<SubscriptionEntity>,
        watchHistory: List<WatchHistoryEntity>,
        likedIds: Set<String> = emptySet(),
        savedIds: Set<String> = emptySet(),
        cached: List<CachedVideoEntity> = emptyList(),
        nowMillis: Long = System.currentTimeMillis(),
    ): List<SubscriptionEntity> {
        if (subscriptions.size <= 1) return subscriptions
        val affinity = computeChannelWatchAffinity(watchHistory, likedIds, savedIds, cached, nowMillis)
        val latestWatchByChannel = mutableMapOf<String, Long>()
        watchHistory.forEach { entry ->
            if (entry.channelId.isNotBlank()) {
                latestWatchByChannel[entry.channelId] = maxOf(
                    latestWatchByChannel[entry.channelId] ?: 0L,
                    entry.watchedAtMillis,
                )
            }
            val key = normalizeChannelKey(entry.channelTitle)
            if (key.isNotEmpty()) {
                latestWatchByChannel[key] = maxOf(
                    latestWatchByChannel[key] ?: 0L,
                    entry.watchedAtMillis,
                )
            }
        }

        return subscriptions.sortedWith(
            compareByDescending<SubscriptionEntity> { sub ->
                val chKey = normalizeChannelKey(sub.channelTitle)
                maxOf(affinity[sub.channelId] ?: 0f, if (chKey.isNotEmpty()) affinity[chKey] ?: 0f else 0f)
            }.thenByDescending { sub ->
                val chKey = normalizeChannelKey(sub.channelTitle)
                maxOf(
                    latestWatchByChannel[sub.channelId] ?: 0L,
                    if (chKey.isNotEmpty()) latestWatchByChannel[chKey] ?: 0L else 0L,
                )
            }.thenByDescending { it.subscribedAtMillis },
        )
    }

    /**
     * Ranks the Subscriptions feed by balancing freshness with channel watch affinity so
     * recent uploads from most-watched creators surface at the top without hiding brand-new videos.
     */
    fun sortSubscriptionsFeed(
        videos: List<VideoItem>,
        watchHistory: List<WatchHistoryEntity>,
        likedIds: Set<String> = emptySet(),
        savedIds: Set<String> = emptySet(),
        cached: List<CachedVideoEntity> = emptyList(),
        nowMillis: Long = System.currentTimeMillis(),
    ): List<VideoItem> {
        if (videos.size <= 1) return videos
        val affinity = computeChannelWatchAffinity(watchHistory, likedIds, savedIds, cached, nowMillis)
        return videos.sortedByDescending { video ->
            val ageHours = ((nowMillis - video.publishedAtMillis).coerceAtLeast(0L) / 3_600_000.0)
            val recencyScore = (12.0 / (1.0 + ageHours / 36.0)).toFloat()
            val chKey = normalizeChannelKey(video.channelTitle)
            val chAffinity = maxOf(
                affinity[video.channelId] ?: 0f,
                if (chKey.isNotEmpty()) affinity[chKey] ?: 0f else 0f,
            ).coerceAtMost(10f)
            val unwatchedBoost = if (!video.isWatched) 2.2f else -2.0f
            recencyScore + chAffinity * 0.85f + unwatchedBoost
        }
    }

    /**
     * Generates YouTube discovery search queries matching the content types (categories &
     * dominant topics) of the user's subscribed channels so Home suggests similar creators.
     */
    fun buildContentTypeQueries(
        subscriptions: List<SubscriptionEntity>,
        cached: List<CachedVideoEntity>,
        limit: Int = 4,
        refreshSeed: Int = 0,
    ): List<String> {
        if (subscriptions.isEmpty()) return emptyList()
        val subIds = subscriptions.map { it.channelId }.toSet()
        val subKeys = subscriptions.map { normalizeChannelKey(it.channelTitle) }
            .filter { it.isNotEmpty() }
            .toSet()

        val catCounts = mutableMapOf<VideoCategory, Int>()
        val tokenCounts = mutableMapOf<String, Int>()

        subscriptions.forEach { sub ->
            val cat = safeCategory(sub.categoryName)
            if (cat != VideoCategory.FOR_YOU && cat != VideoCategory.TRENDING) {
                catCounts[cat] = (catCounts[cat] ?: 0) + 2
            }
        }
        cached.filter { entity ->
            val key = normalizeChannelKey(entity.channelTitle)
            entity.channelId in subIds || (key.isNotEmpty() && key in subKeys)
        }.forEach { upload ->
            val cat = safeCategory(upload.categoryName)
            if (cat != VideoCategory.FOR_YOU && cat != VideoCategory.TRENDING) {
                catCounts[cat] = (catCounts[cat] ?: 0) + 1
            }
            extractKeywords(listOf(upload.title)).forEach { token ->
                tokenCounts[token] = (tokenCounts[token] ?: 0) + 1
            }
        }

        val qualifiers = listOf("latest", "new videos", "trending today", "popular 2026", "best new")
        val qualifier = qualifiers[refreshSeed.coerceAtLeast(0) % qualifiers.size]

        val queries = linkedSetOf<String>()
        val topTokens = tokenCounts.entries
            .filter { it.value >= 2 }
            .sortedByDescending { it.value }
            .map { it.key }
        val rotatedTokens = if (topTokens.size > 1 && refreshSeed > 0) {
            val shift = refreshSeed % topTokens.size
            topTokens.drop(shift) + topTokens.take(shift)
        } else {
            topTokens
        }
        if (rotatedTokens.size >= 2) {
            queries.add("${rotatedTokens[0]} ${rotatedTokens[1]} $qualifier")
        }
        rotatedTokens.take(limit).forEach { tok ->
            if (queries.size < limit) queries.add("$tok $qualifier")
        }

        val sortedCats = catCounts.entries.sortedByDescending { it.value }.map { it.key }
        val rotatedCats = if (sortedCats.size > 1 && refreshSeed > 0) {
            val shift = refreshSeed % sortedCats.size
            sortedCats.drop(shift) + sortedCats.take(shift)
        } else {
            sortedCats
        }
        rotatedCats.forEach { cat ->
            if (queries.size < limit) {
                queries.add("${cat.label.lowercase(Locale.US)} $qualifier")
            }
        }

        return queries.take(limit)
    }

    /**
     * Infers the dominant content-type [VideoCategory] for a channel from its recent uploads.
     */
    fun inferChannelCategory(
        uploads: List<CachedVideoEntity>,
        fallback: VideoCategory = VideoCategory.TRENDING,
    ): VideoCategory {
        if (uploads.isEmpty()) return fallback
        val counts = mutableMapOf<VideoCategory, Int>()
        uploads.forEach { upload ->
            val cat = safeCategory(upload.categoryName)
            if (cat != VideoCategory.FOR_YOU && cat != VideoCategory.TRENDING) {
                counts[cat] = (counts[cat] ?: 0) + 1
            }
        }
        return counts.maxByOrNull { it.value }?.key ?: fallback
    }

    /**
     * Extracts clean, real trending topic labels from high-view/fresh cached videos.
     */
    fun extractTrendingTopics(
        cached: List<CachedVideoEntity>,
        limit: Int = 8,
    ): List<String> {
        if (cached.isEmpty()) return emptyList()
        val now = System.currentTimeMillis()
        val scoredPool = cached
            .sortedByDescending { entity ->
                val views = ln(entity.viewCount.toDouble() + 1.0)
                val ageHours = ((now - entity.publishedAtMillis).coerceAtLeast(0L) / 3_600_000.0)
                val fresh = 3.0 / (1.0 + ageHours / 48.0)
                views + fresh
            }
            .take(40)

        val freq = mutableMapOf<String, Double>()
        scoredPool.forEachIndexed { idx, entity ->
            val weight = (1.5 - idx * 0.025).coerceAtLeast(0.4)
            val seenInTitle = mutableSetOf<String>()
            entity.title
                .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
                .split(Regex("\\s+"))
                .forEach { raw ->
                    val word = raw.trim()
                    val lower = word.lowercase(Locale.US)
                    if (word.length in 3..16 && lower !in stopWords && !lower.all { it.isDigit() }) {
                        if (seenInTitle.add(lower)) {
                            freq[lower] = (freq[lower] ?: 0.0) + weight
                        }
                    }
                }
        }

        val topics = linkedSetOf<String>()
        freq.entries
            .sortedByDescending { it.value }
            .forEach { (word, score) ->
                if (topics.size < limit && score >= 1.2) {
                    topics.add(word.replaceFirstChar { it.uppercaseChar() })
                }
            }

        // Fill remaining slots with active trending categories present in the pool
        if (topics.size < limit) {
            scoredPool
                .map { safeCategory(it.categoryName) }
                .filter { it != VideoCategory.FOR_YOU && it != VideoCategory.TRENDING }
                .groupingBy { it }
                .eachCount()
                .entries
                .sortedByDescending { it.value }
                .forEach { (cat, _) ->
                    if (topics.size < limit) topics.add(cat.label)
                }
        }
        return topics.take(limit)
    }

    /**
     * Interleaves high-velocity trending picks cleanly into the personalized feed so the
     * user always sees fresh trending topics alongside subscribed-niche recommendations.
     */
    private fun blendForYouWithTrending(ranked: List<VideoItem>): List<VideoItem> {
        if (ranked.size < 8) return ranked
        val trendingPool = ranked
            .filter { it.category == VideoCategory.TRENDING || it.viewCount >= 1_000_000L }
            .sortedByDescending { it.viewCount }
            .toMutableList()
        if (trendingPool.isEmpty()) return ranked

        val result = mutableListOf<VideoItem>()
        val used = mutableSetOf<String>()
        val primaryQueue = ranked.toMutableList()

        var index = 0
        while (primaryQueue.isNotEmpty() || trendingPool.isNotEmpty()) {
            val pickTrending = index > 0 && index % 4 == 3
            val chosen = if (pickTrending) {
                trendingPool.firstOrNull { it.videoId !in used }
                    ?.also { trendingPool.remove(it) }
            } else {
                primaryQueue.firstOrNull { it.videoId !in used }
                    ?.also { primaryQueue.remove(it) }
            } ?: primaryQueue.firstOrNull { it.videoId !in used }
                ?.also { primaryQueue.remove(it) }
                ?: trendingPool.firstOrNull { it.videoId !in used }
                    ?.also { trendingPool.remove(it) }
            if (chosen == null) break
            if (used.add(chosen.videoId)) {
                result.add(chosen)
            }
            index++
        }
        return result
    }

    fun buildSearchQueriesFromHistory(
        recentHistory: List<WatchHistoryEntity>,
        limit: Int = 4,
        refreshSeed: Int = 0,
    ): List<String> {
        if (recentHistory.isEmpty()) return emptyList()
        val queries = linkedSetOf<String>()
        val qualifiers = listOf("", "new", "latest", "today", "2026")
        val qualifier = qualifiers[refreshSeed.coerceAtLeast(0) % qualifiers.size]

        val historyWindow = recentHistory.take(16)
        val rotatedHistory = if (historyWindow.size > limit && refreshSeed > 0) {
            val shift = (refreshSeed * 2) % historyWindow.size
            historyWindow.drop(shift) + historyWindow.take(shift)
        } else {
            historyWindow
        }

        // 1) Extract topic phrases from rotated recent watched titles
        for (entry in rotatedHistory) {
            val words = entry.title
                .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
                .trim()
                .split(Regex("\\s+"))
                .filter { word ->
                    word.length >= 3 && word.lowercase(Locale.US) !in stopWords
                }
            if (words.isNotEmpty()) {
                val base = words.take(3).joinToString(" ")
                val query = if (qualifier.isNotEmpty()) "$base $qualifier" else base
                if (base.length >= 4) {
                    queries.add(query)
                }
            }
            if (queries.size >= limit) break
        }

        // 2) Add top recent channel names if slots remain
        if (queries.size < limit) {
            val rotatedChannels = historyWindow
                .map { it.channelTitle.trim() }
                .filter { channel ->
                    channel.isNotBlank() &&
                        !channel.equals("YouTube", ignoreCase = true) &&
                        !channel.equals("YouTube Creator", ignoreCase = true) &&
                        !channel.equals("YouTube Shorts", ignoreCase = true)
                }
                .distinct()
            val shiftedChannels = if (rotatedChannels.size > 1 && refreshSeed > 0) {
                val shift = refreshSeed % rotatedChannels.size
                rotatedChannels.drop(shift) + rotatedChannels.take(shift)
            } else {
                rotatedChannels
            }
            for (channel in shiftedChannels) {
                queries.add(if (qualifier.isNotEmpty()) "$channel $qualifier" else channel)
                if (queries.size >= limit) break
            }
        }

        return queries.take(limit)
    }

    fun buildQueryForSingleVideo(video: VideoItem): String? {
        val words = video.title
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .trim()
            .split(Regex("\\s+"))
            .filter { word ->
                word.length >= 3 && word.lowercase(Locale.US) !in stopWords
            }
        return when {
            words.size >= 2 -> words.take(3).joinToString(" ")
            video.channelTitle.isNotBlank() &&
                !video.channelTitle.equals("YouTube", ignoreCase = true) &&
                !video.channelTitle.equals("YouTube Creator", ignoreCase = true) -> video.channelTitle
            words.isNotEmpty() -> words.first()
            else -> null
        }
    }

    fun buildUpNext(
        current: VideoItem,
        allVideos: List<VideoItem>,
        limit: Int = 12,
    ): List<VideoItem> {
        val currentTokens = extractKeywords(listOf(current.title))
        return allVideos
            .filter { it.videoId != current.videoId }
            .sortedByDescending { candidate ->
                var score = candidate.recommendationScore * 0.5f
                if (candidate.category == current.category) score += 4.5f
                if (candidate.channelId == current.channelId) score += 2.2f
                val overlap = extractKeywords(listOf(candidate.title)).count { it in currentTokens }
                score += overlap * 1.6f
                if (candidate.isSubscribed) score += 1.5f
                score
            }
            .take(limit)
    }

    private fun enforceChannelDiversity(sorted: List<VideoItem>): List<VideoItem> {
        if (sorted.size <= 3) return sorted
        val remaining = sorted.toMutableList()
        val result = mutableListOf<VideoItem>()

        while (remaining.isNotEmpty()) {
            val lastChannel = result.lastOrNull()?.channelId
            val secondLastChannel = result.getOrNull(result.size - 2)?.channelId
            val nextIdx = if (lastChannel != null && lastChannel == secondLastChannel) {
                remaining.indexOfFirst { it.channelId != lastChannel }.takeIf { it >= 0 } ?: 0
            } else {
                0
            }
            result.add(remaining.removeAt(nextIdx))
        }
        return result
    }

    private fun extractKeywords(titles: List<String>): Set<String> {
        return titles.flatMap { title ->
            title.lowercase(Locale.US)
                .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
                .split(Regex("\\s+"))
                .filter { it.length >= 3 && it !in stopWords }
        }.toSet()
    }

    private fun normalizeChannelKey(name: String): String {
        return name.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")
    }

    private fun compactTitle(title: String): String {
        val clean = title.trim()
        return if (clean.length <= 24) clean else "${clean.take(23).trimEnd()}…"
    }

    private fun safeCategory(name: String): VideoCategory {
        return runCatching { VideoCategory.valueOf(name) }.getOrDefault(VideoCategory.TRENDING)
    }

    private fun safeSource(name: String): VideoSource {
        return runCatching { VideoSource.valueOf(name) }.getOrDefault(VideoSource.RSS)
    }
}
