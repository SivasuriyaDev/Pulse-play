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
        nowMillis: Long = System.currentTimeMillis(),
    ): List<VideoItem> {
        val allSubTitles = subscribedChannelTitles + subscribedChannels.map { it.channelTitle }
        val subscribedTitleKeys = allSubTitles.map { normalizeChannelKey(it) }
            .filter { it.isNotEmpty() }
            .toSet()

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

        val recentHistoryTokens = recentHistory.take(16).mapIndexed { index, entry ->
            val recencyWeight = ((16 - index).toFloat() / 16f).coerceIn(0.25f, 1.0f)
            Triple(entry.title, extractKeywords(listOf(entry.title)), recencyWeight)
        }
        val watchedChannelIds = recentHistory.take(20).map { it.channelId }.toSet()
        val watchedChannelKeys = recentHistory.take(20)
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
            val watchedChannelBoost = if (isFromWatchedChannel) 3.8f else 0f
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
            val watchedPenalty = if (isWatched && categoryFilter == VideoCategory.FOR_YOU) -8.5f else 0f

            val finalScore = when (categoryFilter) {
                VideoCategory.TRENDING -> popularityScore * 1.9f + freshnessScore * 1.5f + trendingBoost
                else -> categoryScore +
                    subBoost +
                    subCatMatchBoost +
                    subTopicBoost +
                    watchedChannelBoost +
                    keywordBoost +
                    popularityScore +
                    freshnessScore +
                    trendingBoost +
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
     * Generates YouTube discovery search queries matching the content types (categories &
     * dominant topics) of the user's subscribed channels so Home suggests similar creators.
     */
    fun buildContentTypeQueries(
        subscriptions: List<SubscriptionEntity>,
        cached: List<CachedVideoEntity>,
        limit: Int = 4,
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

        val queries = linkedSetOf<String>()
        // Top recurring content-type topics from subscribed channels
        val topTokens = tokenCounts.entries
            .filter { it.value >= 2 }
            .sortedByDescending { it.value }
            .map { it.key }
        if (topTokens.size >= 2) {
            queries.add("${topTokens[0]} ${topTokens[1]}")
        }
        topTokens.take(limit).forEach { tok ->
            if (queries.size < limit) queries.add("$tok latest")
        }

        // Category-level discovery queries for subscribed niches
        catCounts.entries
            .sortedByDescending { it.value }
            .forEach { (cat, _) ->
                if (queries.size < limit) {
                    queries.add("${cat.label.lowercase(Locale.US)} trending videos")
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
    ): List<String> {
        if (recentHistory.isEmpty()) return emptyList()
        val queries = linkedSetOf<String>()

        // 1) Extract topic phrases from top recent watched titles
        for (entry in recentHistory.take(8)) {
            val words = entry.title
                .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
                .trim()
                .split(Regex("\\s+"))
                .filter { word ->
                    word.length >= 3 && word.lowercase(Locale.US) !in stopWords
                }
            if (words.isNotEmpty()) {
                val query = words.take(3).joinToString(" ")
                if (query.length >= 4) {
                    queries.add(query)
                }
            }
            if (queries.size >= limit) break
        }

        // 2) Add top recent channel names if slots remain
        if (queries.size < limit) {
            for (entry in recentHistory.take(6)) {
                val channel = entry.channelTitle.trim()
                if (channel.isNotBlank() &&
                    !channel.equals("YouTube", ignoreCase = true) &&
                    !channel.equals("YouTube Creator", ignoreCase = true) &&
                    !channel.equals("YouTube Shorts", ignoreCase = true)
                ) {
                    queries.add(channel)
                }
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
