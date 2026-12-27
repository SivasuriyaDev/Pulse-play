package com.example.data

import com.example.data.local.CachedVideoEntity
import com.example.data.local.UserInterestEntity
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
    )

    fun buildRankedFeed(
        cached: List<CachedVideoEntity>,
        categoryFilter: VideoCategory,
        subscribedIds: Set<String>,
        likedIds: Set<String>,
        savedIds: Set<String>,
        watchedIds: Set<String>,
        dismissedIds: Set<String>,
        interests: Map<String, UserInterestEntity>,
        likedAndWatchedTitles: List<String>,
        nowMillis: Long = System.currentTimeMillis(),
    ): List<VideoItem> {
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
            val isSub = entity.channelId in subscribedIds
            val isLiked = entity.videoId in likedIds
            val isSaved = entity.videoId in savedIds
            val isWatched = entity.videoId in watchedIds
            val interest = interests[cat.name]

            val categoryScore = (interest?.affinityScore ?: 0f).coerceIn(-5f, 12f)
            val subBoost = if (isSub) 4.2f else 0f
            val tokenHits = extractKeywords(listOf(entity.title)).count { it in tasteTokens }
            val keywordBoost = (tokenHits * 1.15f).coerceAtMost(4.5f)
            val popularityScore = if (entity.viewCount > 0L) {
                (ln(entity.viewCount.toDouble() + 1.0) * 0.35).toFloat().coerceAtMost(5.5f)
            } else {
                1.8f
            }
            val ageHours = ((nowMillis - entity.publishedAtMillis).coerceAtLeast(0L) / 3_600_000.0)
            val freshnessScore = (4.5 / (1.0 + ageHours / 48.0)).toFloat()
            val watchedPenalty = if (isWatched && categoryFilter == VideoCategory.FOR_YOU) -3.2f else 0f

            val finalScore = when (categoryFilter) {
                VideoCategory.TRENDING -> popularityScore * 1.8f + freshnessScore * 1.4f
                else -> categoryScore + subBoost + keywordBoost + popularityScore + freshnessScore + watchedPenalty
            }

            val reason = when {
                categoryFilter == VideoCategory.TRENDING && entity.viewCount >= 1_000_000L -> "Trending now"
                isSub -> "From your subs"
                (interest?.affinityScore ?: 0f) >= 2.0f -> "Because you watch ${cat.label}"
                tokenHits >= 1 -> "Matches your taste"
                ageHours <= 36.0 -> "Fresh upload"
                entity.viewCount >= 500_000L -> "Popular pick"
                else -> "Top pick for you"
            }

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
                accentHex = entity.accentHex,
                channelInitials = entity.channelInitials,
                source = safeSource(entity.sourceName),
            )
        }.sortedByDescending { it.recommendationScore }

        return enforceChannelDiversity(scored)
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
                .replace(Regex("[^a-z0-9\\s]"), " ")
                .split(Regex("\\s+"))
                .filter { it.length >= 4 && it !in stopWords }
        }.toSet()
    }

    private fun safeCategory(name: String): VideoCategory {
        return runCatching { VideoCategory.valueOf(name) }.getOrDefault(VideoCategory.TRENDING)
    }

    private fun safeSource(name: String): VideoSource {
        return runCatching { VideoSource.valueOf(name) }.getOrDefault(VideoSource.RSS)
    }
}
