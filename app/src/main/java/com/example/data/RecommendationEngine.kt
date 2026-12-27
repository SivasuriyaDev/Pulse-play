package com.example.data

import com.example.data.local.CachedVideoEntity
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
        "2024", "2025", "2026", "hd", "4k", "live", "watch", "today", "latest",
    )

    fun buildRankedFeed(
        cached: List<CachedVideoEntity>,
        categoryFilter: VideoCategory,
        subscribedIds: Set<String>,
        subscribedChannelTitles: Set<String> = emptySet(),
        likedIds: Set<String>,
        savedIds: Set<String>,
        watchedIds: Set<String>,
        dismissedIds: Set<String>,
        interests: Map<String, UserInterestEntity>,
        likedAndWatchedTitles: List<String>,
        recentHistory: List<WatchHistoryEntity> = emptyList(),
        nowMillis: Long = System.currentTimeMillis(),
    ): List<VideoItem> {
        val subscribedTitleKeys = subscribedChannelTitles.map { normalizeChannelKey(it) }
            .filter { it.isNotEmpty() }
            .toSet()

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
            var bestHistoryTitle: String? = null
            var bestHistoryWeight = 0f
            for ((historyTitle, historyTokens, weight) in recentHistoryTokens) {
                val overlapCount = videoTokens.count { it in historyTokens }
                val weightedOverlap = overlapCount * weight
                if (overlapCount >= 1 && weightedOverlap > bestHistoryWeight) {
                    bestHistoryWeight = weightedOverlap
                    bestHistoryTitle = historyTitle
                }
            }

            val categoryScore = (interest?.affinityScore ?: 0f).coerceIn(-5f, 12f)
            val subBoost = if (isSub) 6.5f else 0f
            val watchedChannelBoost = if (isFromWatchedChannel) 4.0f else 0f
            val tokenHits = videoTokens.count { it in tasteTokens }
            val keywordBoost = (tokenHits * 1.45f + bestHistoryWeight * 1.6f).coerceAtMost(6.5f)
            val popularityScore = if (entity.viewCount > 0L) {
                (ln(entity.viewCount.toDouble() + 1.0) * 0.35).toFloat().coerceAtMost(5.0f)
            } else {
                1.8f
            }
            val ageHours = ((nowMillis - entity.publishedAtMillis).coerceAtLeast(0L) / 3_600_000.0)
            val freshnessScore = (4.5 / (1.0 + ageHours / 48.0)).toFloat()
            val watchedPenalty = if (isWatched && categoryFilter == VideoCategory.FOR_YOU) -8.5f else 0f

            val finalScore = when (categoryFilter) {
                VideoCategory.TRENDING -> popularityScore * 1.8f + freshnessScore * 1.4f
                else -> categoryScore +
                    subBoost +
                    watchedChannelBoost +
                    keywordBoost +
                    popularityScore +
                    freshnessScore +
                    watchedPenalty
            }

            val reason = when {
                categoryFilter == VideoCategory.TRENDING && entity.viewCount >= 1_000_000L -> "Trending now"
                isSub -> "From your subscription"
                isFromWatchedChannel -> "More from ${entity.channelTitle}"
                bestHistoryTitle != null -> "Because you watched ${compactTitle(bestHistoryTitle)}"
                (interest?.affinityScore ?: 0f) >= 2.0f -> "Because you watch ${cat.label}"
                tokenHits >= 1 -> "Matches your watch history"
                ageHours <= 36.0 -> "Fresh upload"
                entity.viewCount >= 500_000L -> "Popular pick"
                else -> "Top pick for you"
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
                recommendationReason = reason,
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

        return enforceChannelDiversity(scored)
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
