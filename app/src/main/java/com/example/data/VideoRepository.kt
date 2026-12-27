package com.example.data

import com.example.BuildConfig
import com.example.data.local.CachedVideoEntity
import com.example.data.local.DismissedVideoEntity
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistVideoRef
import com.example.data.local.PreferencesManager
import com.example.data.local.PulsePlayDao
import com.example.data.local.SavedVideoEntity
import com.example.data.local.SearchHistoryEntity
import com.example.data.local.SubscriptionEntity
import com.example.data.local.UserInterestEntity
import com.example.data.local.WatchHistoryEntity
import com.example.data.remote.YouTubeDataApi
import com.example.data.remote.YouTubeInnerTubeClient
import com.example.data.remote.YouTubeOEmbedClient
import com.example.data.remote.YouTubeRssFetcher
import com.example.data.remote.YouTubeSuggestClient
import com.example.data.remote.parseIsoDurationLabel
import com.example.model.ChannelInfo
import com.example.model.PlaylistInfo
import com.example.model.VideoCategory
import com.example.model.VideoItem
import com.example.model.VideoSource
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

data class FeedRefreshResult(
    val totalFetched: Int,
    val newVideoIds: Set<String>,
    val refreshSeed: Int,
)

class VideoRepository(
    private val dao: PulsePlayDao,
    val preferences: PreferencesManager,
    val recommendationEngine: RecommendationEngine = RecommendationEngine(),
) {
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val rssFetcher = YouTubeRssFetcher(okHttpClient)
    private val innerTubeClient = YouTubeInnerTubeClient(okHttpClient)
    private val oEmbedClient = YouTubeOEmbedClient(okHttpClient)
    private val suggestClient = YouTubeSuggestClient(okHttpClient)
    private val refreshCycle = AtomicInteger(0)

    private val youTubeApi: YouTubeDataApi by lazy {
        val moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
        Retrofit.Builder()
            .baseUrl("https://www.googleapis.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(YouTubeDataApi::class.java)
    }

    val cachedVideosFlow: Flow<List<CachedVideoEntity>> = dao.observeCachedVideos()
    val watchHistoryFlow: Flow<List<WatchHistoryEntity>> = dao.observeWatchHistory()
    val savedVideosFlow: Flow<List<SavedVideoEntity>> = dao.observeSavedVideos()
    val subscriptionsFlow: Flow<List<SubscriptionEntity>> = dao.observeSubscriptions()
    val interestsFlow: Flow<List<UserInterestEntity>> = dao.observeInterests()
    val dismissedFlow: Flow<List<DismissedVideoEntity>> = dao.observeDismissed()
    val searchHistoryFlow: Flow<List<SearchHistoryEntity>> = dao.observeSearchHistory()
    val playlistRefsFlow: Flow<List<PlaylistVideoRef>> = dao.observePlaylistRefs()

    val playlistsFlow: Flow<List<PlaylistInfo>> = combine(
        dao.observePlaylists(),
        dao.observePlaylistRefs(),
        dao.observeCachedVideos(),
    ) { playlists, refs, cached ->
        val cachedMap = cached.associateBy { it.videoId }
        playlists.map { playlist ->
            val items = refs.filter { it.playlistId == playlist.playlistId }
            val cover = items.firstOrNull()?.let { cachedMap[it.videoId]?.thumbnailUrl }
            PlaylistInfo(
                playlistId = playlist.playlistId,
                name = playlist.name,
                videoCount = items.size,
                coverThumbnailUrl = cover,
                createdAt = playlist.createdAtMillis,
            )
        }
    }

    fun hasGlobalApiKey(): Boolean {
        val key = runCatching { BuildConfig.YOUTUBE_API_KEY }.getOrDefault("")
        return key.isNotBlank() &&
            !key.startsWith("YOUR_", ignoreCase = true) &&
            !key.startsWith("MY_", ignoreCase = true)
    }

    suspend fun ensureDefaultSubscriptions() {
        // Account-free mode: start with user's genuine local subscriptions (no forced curated channels)
    }

    suspend fun refreshLiveFeeds(): FeedRefreshResult = withContext(Dispatchers.IO) {
        val cycle = refreshCycle.getAndIncrement()
        val existingIds = dao.getAllCachedVideoIds().toSet()
        coroutineScope {
            val subscribedEntities = dao.getSubscriptionsSnapshot()
            val recentHistory = dao.getWatchHistorySnapshot()
            val cachedSnapshot = dao.getCachedVideosSnapshot()
            val rankedSubs = recommendationEngine.rankChannelsByWatchAffinity(
                subscriptions = subscribedEntities,
                watchHistory = recentHistory,
                cached = cachedSnapshot,
            )

            val apiDeferred = async {
                if (hasGlobalApiKey()) fetchPopularFromApi() else emptyList()
            }
            val innerTubeDeferred = async {
                runCatching {
                    innerTubeClient.fetchHomeAndTrending(regionCode = "IN", refreshSeed = cycle)
                }.getOrDefault(emptyList())
            }
            val ucChannels = rankedSubs
                .filter { it.channelId.startsWith("UC") }
                .map { sub ->
                    ChannelInfo(
                        channelId = sub.channelId,
                        title = sub.channelTitle,
                        handle = sub.handle,
                        category = runCatching { VideoCategory.valueOf(sub.categoryName) }
                            .getOrDefault(VideoCategory.TRENDING),
                        initials = sub.initials,
                        accentHex = sub.accentHex,
                    )
                }
            val nonUcSubscribedTitles = rankedSubs
                .filterNot { it.channelId.startsWith("UC") }
                .map { it.channelTitle }
                .filter { it.isNotBlank() && !it.equals("YouTube", ignoreCase = true) }
                .distinct()
                .take(5)

            val rssDeferred = async {
                if (ucChannels.isEmpty()) {
                    emptyList()
                } else {
                    runCatching { rssFetcher.fetchAllChannels(ucChannels, maxPerChannel = 8) }
                        .getOrDefault(emptyList())
                }
            }
            val subSearchDeferred = nonUcSubscribedTitles.map { channelTitle ->
                async {
                    runCatching { innerTubeClient.search(channelTitle, regionCode = "IN", maxResults = 8) }
                        .getOrDefault(emptyList())
                }
            }
            val historyQueries = recommendationEngine.buildSearchQueriesFromHistory(
                recentHistory = recentHistory,
                limit = 4,
                refreshSeed = cycle,
            )
            val contentTypeQueries = recommendationEngine.buildContentTypeQueries(
                subscriptions = rankedSubs,
                cached = cachedSnapshot,
                limit = 4,
                refreshSeed = cycle,
            ).filterNot { q -> historyQueries.any { it.equals(q, ignoreCase = true) } }
            val historySuggestionsDeferred = historyQueries.map { query ->
                async {
                    runCatching { innerTubeClient.search(query, regionCode = "IN", maxResults = 10) }
                        .getOrDefault(emptyList())
                }
            }
            val contentTypeDeferred = contentTypeQueries.map { query ->
                async {
                    runCatching { innerTubeClient.search(query, regionCode = "IN", maxResults = 10) }
                        .getOrDefault(emptyList())
                }
            }

            val collected = rssDeferred.await() +
                subSearchDeferred.awaitAll().flatten() +
                contentTypeDeferred.awaitAll().flatten() +
                historySuggestionsDeferred.awaitAll().flatten() +
                apiDeferred.await() +
                innerTubeDeferred.await()
            val unique = collected.distinctBy { it.videoId }
            val existingAvatarByChannel = buildMap<String, String> {
                cachedSnapshot.forEach { entity ->
                    if (entity.channelAvatarUrl.isNotBlank()) {
                        put(entity.channelId, entity.channelAvatarUrl)
                    }
                }
                rankedSubs.forEach { sub ->
                    if (sub.avatarUrl.isNotBlank()) {
                        put(sub.channelId, sub.avatarUrl)
                    }
                }
                unique.forEach { entity ->
                    if (entity.channelAvatarUrl.isNotBlank()) {
                        put(entity.channelId, entity.channelAvatarUrl)
                    }
                }
            }
            val enrichedUnique = unique.map { entity ->
                if (entity.channelAvatarUrl.isNotBlank()) {
                    entity
                } else {
                    val knownAvatar = existingAvatarByChannel[entity.channelId].orEmpty()
                    if (knownAvatar.isNotBlank()) entity.copy(channelAvatarUrl = knownAvatar) else entity
                }
            }
            val newIds = enrichedUnique.asSequence()
                .map { it.videoId }
                .filter { it !in existingIds }
                .toSet()
            if (enrichedUnique.isNotEmpty()) {
                dao.upsertCachedVideos(enrichedUnique)
            }

            // Backfill missing real channel logos for subscribed channels in parallel
            val missingAvatarSubs = rankedSubs.filter { it.avatarUrl.isBlank() }
            if (missingAvatarSubs.isNotEmpty()) {
                missingAvatarSubs.map { sub ->
                    async {
                        val known = existingAvatarByChannel[sub.channelId].orEmpty()
                        val resolvedUrl = known.ifBlank {
                            if (sub.channelId.startsWith("UC")) {
                                runCatching { innerTubeClient.fetchChannelAvatarUrl(sub.channelId) }
                                    .getOrNull()
                                    .orEmpty()
                            } else {
                                runCatching { oEmbedClient.resolveChannelWithAvatar(sub.handle)?.avatarUrl }
                                    .getOrNull()
                                    .orEmpty()
                            }
                        }
                        if (resolvedUrl.isNotBlank()) {
                            dao.updateSubscriptionAvatar(sub.channelId, resolvedUrl)
                            dao.updateCachedChannelAvatar(sub.channelId, resolvedUrl)
                        }
                    }
                }.awaitAll()
            }

            FeedRefreshResult(
                totalFetched = enrichedUnique.size,
                newVideoIds = newIds,
                refreshSeed = cycle,
            )
        }
    }

    suspend fun refreshSuggestionsForVideo(video: VideoItem): Int = withContext(Dispatchers.IO) {
        val query = recommendationEngine.buildQueryForSingleVideo(video) ?: return@withContext 0
        val related = runCatching {
            innerTubeClient.search(query, regionCode = "IN", maxResults = 12)
        }.getOrDefault(emptyList())
        if (related.isNotEmpty()) {
            dao.upsertCachedVideos(related)
        }
        related.size
    }

    suspend fun subscribeChannelByInput(rawInput: String): SubscriptionEntity? = withContext(Dispatchers.IO) {
        val resolved = oEmbedClient.resolveChannelWithAvatar(rawInput) ?: return@withContext null
        val channelId = resolved.channelId
        val title = resolved.title
        val resolvedAvatar = resolved.avatarUrl.ifBlank {
            runCatching { innerTubeClient.fetchChannelAvatarUrl(channelId) }.getOrNull().orEmpty()
        }
        val handle = "@${title.lowercase().replace(Regex("[^a-z0-9]"), "")}"
        val initials = FormatUtils.extractInitials(title)
        val accentHex = FormatUtils.accentFromName(title)
        val entity = SubscriptionEntity(
            channelId = channelId,
            channelTitle = title,
            handle = handle,
            categoryName = VideoCategory.TRENDING.name,
            initials = initials,
            accentHex = accentHex,
            avatarUrl = resolvedAvatar,
        )
        dao.upsertSubscription(entity)
        val uploads = runCatching {
            rssFetcher.fetchChannelFeed(
                ChannelInfo(
                    channelId = channelId,
                    title = title,
                    handle = handle,
                    category = VideoCategory.TRENDING,
                    initials = initials,
                    accentHex = accentHex,
                    avatarUrl = resolvedAvatar,
                ),
                maxItems = 10,
            )
        }.getOrDefault(emptyList()).map { upload ->
            if (resolvedAvatar.isNotBlank() && upload.channelAvatarUrl.isBlank()) {
                upload.copy(channelAvatarUrl = resolvedAvatar)
            } else {
                upload
            }
        }
        if (uploads.isNotEmpty()) {
            dao.upsertCachedVideos(uploads)
            val inferredCategory = recommendationEngine.inferChannelCategory(uploads)
            if (inferredCategory != VideoCategory.TRENDING) {
                val updatedEntity = entity.copy(categoryName = inferredCategory.name)
                dao.upsertSubscription(updatedEntity)
                return@withContext updatedEntity
            }
        }
        entity
    }

    private suspend fun fetchPopularFromApi(): List<CachedVideoEntity> {
        return runCatching {
            val key = BuildConfig.YOUTUBE_API_KEY
            val response = youTubeApi.getPopularVideos(apiKey = key)
            response.items.mapNotNull { detail ->
                val id = detail.id ?: return@mapNotNull null
                val snippet = detail.snippet ?: return@mapNotNull null
                val title = snippet.title ?: return@mapNotNull null
                val channelTitle = snippet.channelTitle ?: "YouTube"
                val (durationLabel, isShort) = parseIsoDurationLabel(detail.contentDetails?.duration)
                val thumb = snippet.thumbnails?.high?.url
                    ?: snippet.thumbnails?.medium?.url
                    ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg"
                CachedVideoEntity(
                    videoId = id,
                    title = title,
                    channelId = snippet.channelId ?: "yt_popular",
                    channelTitle = channelTitle,
                    description = snippet.description?.take(1200) ?: "",
                    thumbnailUrl = thumb.replace("http://", "https://"),
                    publishedAtMillis = FormatUtils.parseIsoToMillis(snippet.publishedAt),
                    viewCount = detail.statistics?.viewCount?.toLongOrNull() ?: 0L,
                    categoryName = VideoCategory.TRENDING.name,
                    isShort = isShort,
                    durationLabel = if (isShort) "SHORT" else durationLabel,
                    sourceName = VideoSource.YOUTUBE_API.name,
                    accentHex = FormatUtils.accentFromName(channelTitle),
                    channelInitials = FormatUtils.extractInitials(channelTitle),
                )
            }
        }.getOrDefault(emptyList())
    }

    suspend fun searchGlobalApi(query: String): List<CachedVideoEntity> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext emptyList()

        val apiResults = if (hasGlobalApiKey()) {
            runCatching {
                val key = BuildConfig.YOUTUBE_API_KEY
                val searchResp = youTubeApi.searchVideos(query = trimmed, apiKey = key)
                val ids = searchResp.items.mapNotNull { it.id?.videoId }.distinct()
                if (ids.isEmpty()) {
                    emptyList()
                } else {
                    val detailsMap = runCatching {
                        youTubeApi.getVideosByIds(ids = ids.joinToString(","), apiKey = key)
                            .items.associateBy { it.id }
                    }.getOrDefault(emptyMap())

                    searchResp.items.mapNotNull { item ->
                        val id = item.id?.videoId ?: return@mapNotNull null
                        val snippet = item.snippet ?: return@mapNotNull null
                        val detail = detailsMap[id]
                        val (durationLabel, isShort) = parseIsoDurationLabel(detail?.contentDetails?.duration)
                        val channelTitle = snippet.channelTitle ?: "YouTube"
                        val thumb = snippet.thumbnails?.high?.url
                            ?: snippet.thumbnails?.medium?.url
                            ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg"
                        CachedVideoEntity(
                            videoId = id,
                            title = snippet.title ?: "YouTube Video",
                            channelId = snippet.channelId ?: "yt_search",
                            channelTitle = channelTitle,
                            description = snippet.description?.take(1200) ?: "",
                            thumbnailUrl = thumb.replace("http://", "https://"),
                            publishedAtMillis = FormatUtils.parseIsoToMillis(snippet.publishedAt),
                            viewCount = detail?.statistics?.viewCount?.toLongOrNull() ?: 0L,
                            categoryName = VideoCategory.TRENDING.name,
                            isShort = isShort,
                            durationLabel = if (isShort) "SHORT" else durationLabel,
                            sourceName = VideoSource.YOUTUBE_API.name,
                            accentHex = FormatUtils.accentFromName(channelTitle),
                            channelInitials = FormatUtils.extractInitials(channelTitle),
                        )
                    }
                }
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val resolved = if (apiResults.isNotEmpty()) {
            apiResults
        } else {
            runCatching { innerTubeClient.search(trimmed, regionCode = "IN", maxResults = 25) }
                .getOrDefault(emptyList())
        }

        if (resolved.isNotEmpty()) {
            dao.upsertCachedVideos(resolved)
        }
        resolved
    }

    suspend fun fetchSearchSuggestions(query: String): List<String> {
        return suggestClient.fetchSuggestions(query)
    }

    suspend fun importVideoByUrl(rawInput: String): VideoItem? = withContext(Dispatchers.IO) {
        val videoId = FormatUtils.extractYouTubeVideoId(rawInput) ?: return@withContext null
        val cached = dao.getCachedVideo(videoId)
        val entity = if (cached != null && cached.channelId.startsWith("UC")) {
            cached
        } else {
            runCatching { innerTubeClient.fetchVideoMetadata(videoId) }.getOrNull()
                ?: oEmbedClient.resolveVideo(rawInput)
                ?: return@withContext null
        }
        dao.upsertCachedVideo(entity)
        VideoItem(
            videoId = entity.videoId,
            title = entity.title,
            channelId = entity.channelId,
            channelTitle = entity.channelTitle,
            description = entity.description,
            thumbnailUrl = entity.thumbnailUrl,
            publishedAtMillis = entity.publishedAtMillis,
            publishedLabel = "Live",
            viewCount = entity.viewCount,
            category = runCatching { VideoCategory.valueOf(entity.categoryName) }
                .getOrDefault(VideoCategory.TRENDING),
            isShort = entity.isShort || rawInput.contains("/shorts/", ignoreCase = true),
            durationLabel = entity.durationLabel,
            recommendationReason = null,
            accentHex = entity.accentHex,
            channelInitials = entity.channelInitials,
            source = VideoSource.YOUTUBE_API,
        )
    }

    suspend fun recordWatch(video: VideoItem) {
        val existing = dao.getWatchHistoryEntry(video.videoId)
        val preservedResume = existing?.resumePositionSeconds ?: video.resumePositionSeconds
        val preservedDuration = existing?.durationSeconds ?: video.durationSeconds
        dao.upsertWatchHistory(
            WatchHistoryEntity(
                videoId = video.videoId,
                title = video.title,
                channelId = video.channelId,
                channelTitle = video.channelTitle,
                thumbnailUrl = video.thumbnailUrl,
                categoryName = video.category.name,
                viewCount = video.viewCount,
                resumePositionSeconds = preservedResume,
                durationSeconds = preservedDuration,
                accentHex = video.accentHex,
                channelInitials = video.channelInitials,
            ),
        )
        adjustInterest(video.category, delta = 1.2f)
    }

    suspend fun getResumePositionSeconds(videoId: String): Long {
        return dao.getWatchHistoryEntry(videoId)?.resumePositionSeconds ?: 0L
    }

    suspend fun savePlaybackProgress(
        video: VideoItem,
        positionSeconds: Long,
        durationSeconds: Long,
    ) {
        if (positionSeconds <= 0L && durationSeconds <= 0L) return
        val safePos = positionSeconds.coerceAtLeast(0L)
        val safeDuration = durationSeconds.coerceAtLeast(0L)
        val isNearEnd = safeDuration > 15L &&
            (safePos >= safeDuration - 8L || safePos >= (safeDuration * 0.96).toLong())
        val normalizedResume = when {
            isNearEnd -> 0L
            safePos < 4L -> 0L
            else -> safePos
        }
        val existing = dao.getWatchHistoryEntry(video.videoId)
        if (existing != null) {
            dao.updateWatchProgress(
                videoId = video.videoId,
                positionSeconds = normalizedResume,
                durationSeconds = if (safeDuration > 0L) safeDuration else existing.durationSeconds,
            )
        } else {
            dao.upsertWatchHistory(
                WatchHistoryEntity(
                    videoId = video.videoId,
                    title = video.title,
                    channelId = video.channelId,
                    channelTitle = video.channelTitle,
                    thumbnailUrl = video.thumbnailUrl,
                    categoryName = video.category.name,
                    viewCount = video.viewCount,
                    resumePositionSeconds = normalizedResume,
                    durationSeconds = safeDuration,
                    accentHex = video.accentHex,
                    channelInitials = video.channelInitials,
                ),
            )
        }
    }

    suspend fun toggleLike(video: VideoItem) {
        val current = dao.getSavedVideo(video.videoId)
        val nextLiked = !(current?.isLiked ?: false)
        dao.upsertSavedVideo(
            SavedVideoEntity(
                videoId = video.videoId,
                isLiked = nextLiked,
                isSavedLater = current?.isSavedLater ?: false,
            ),
        )
        adjustInterest(video.category, delta = if (nextLiked) 2.2f else -1.0f)
    }

    suspend fun toggleSaveLater(video: VideoItem) {
        val current = dao.getSavedVideo(video.videoId)
        val nextSaved = !(current?.isSavedLater ?: false)
        dao.upsertSavedVideo(
            SavedVideoEntity(
                videoId = video.videoId,
                isLiked = current?.isLiked ?: false,
                isSavedLater = nextSaved,
            ),
        )
        if (nextSaved) {
            adjustInterest(video.category, delta = 1.5f)
        }
    }

    suspend fun toggleSubscribe(
        channelId: String,
        channelTitle: String,
        category: VideoCategory,
        initials: String,
        accentHex: Long,
        currentlySubscribed: Boolean,
        avatarUrl: String = "",
    ) {
        if (currentlySubscribed) {
            dao.deleteSubscription(channelId)
        } else {
            val handle = "@${channelTitle.lowercase().replace(Regex("[^a-z0-9]"), "")}"
            val resolvedAvatar = avatarUrl.ifBlank {
                dao.getCachedVideosSnapshot()
                    .firstOrNull { it.channelId == channelId && it.channelAvatarUrl.isNotBlank() }
                    ?.channelAvatarUrl
                    .orEmpty()
            }
            dao.upsertSubscription(
                SubscriptionEntity(
                    channelId = channelId,
                    channelTitle = channelTitle,
                    handle = handle,
                    categoryName = category.name,
                    initials = initials,
                    accentHex = accentHex,
                    avatarUrl = resolvedAvatar,
                ),
            )
            adjustInterest(category, delta = 2.0f)
            withContext(Dispatchers.IO) {
                val fetchedAvatar = resolvedAvatar.ifBlank {
                    if (channelId.startsWith("UC")) {
                        runCatching { innerTubeClient.fetchChannelAvatarUrl(channelId) }.getOrNull().orEmpty()
                    } else {
                        runCatching { oEmbedClient.resolveChannelWithAvatar(handle)?.avatarUrl }.getOrNull().orEmpty()
                    }
                }
                if (fetchedAvatar.isNotBlank()) {
                    dao.updateSubscriptionAvatar(channelId, fetchedAvatar)
                    dao.updateCachedChannelAvatar(channelId, fetchedAvatar)
                }
                if (channelId.startsWith("UC")) {
                    val uploads = runCatching {
                        rssFetcher.fetchChannelFeed(
                            ChannelInfo(
                                channelId = channelId,
                                title = channelTitle,
                                handle = handle,
                                category = category,
                                initials = initials,
                                accentHex = accentHex,
                                avatarUrl = fetchedAvatar,
                            ),
                            maxItems = 8,
                        )
                    }.getOrDefault(emptyList()).map { upload ->
                        if (fetchedAvatar.isNotBlank() && upload.channelAvatarUrl.isBlank()) {
                            upload.copy(channelAvatarUrl = fetchedAvatar)
                        } else {
                            upload
                        }
                    }
                    if (uploads.isNotEmpty()) {
                        dao.upsertCachedVideos(uploads)
                    } else if (channelTitle.isNotBlank() && !channelTitle.equals("YouTube", ignoreCase = true)) {
                        val fallback = runCatching {
                            innerTubeClient.search(channelTitle, regionCode = "IN", maxResults = 8)
                        }.getOrDefault(emptyList())
                        if (fallback.isNotEmpty()) {
                            dao.upsertCachedVideos(fallback)
                        }
                    }
                } else if (channelTitle.isNotBlank() && !channelTitle.equals("YouTube", ignoreCase = true)) {
                    val uploads = runCatching {
                        innerTubeClient.search(channelTitle, regionCode = "IN", maxResults = 8)
                    }.getOrDefault(emptyList())
                    if (uploads.isNotEmpty()) {
                        dao.upsertCachedVideos(uploads)
                    }
                }
            }
        }
    }

    suspend fun markChannelSeen(channelId: String) {
        if (channelId.isNotBlank()) {
            dao.markSubscriptionSeen(channelId)
        }
    }

    suspend fun subscribeChannelInfo(channel: ChannelInfo, currentlySubscribed: Boolean) {
        toggleSubscribe(
            channelId = channel.channelId,
            channelTitle = channel.title,
            category = channel.category,
            initials = channel.initials,
            accentHex = channel.accentHex,
            currentlySubscribed = currentlySubscribed,
            avatarUrl = channel.avatarUrl,
        )
    }

    suspend fun dismissVideo(video: VideoItem) {
        dao.insertDismissed(DismissedVideoEntity(videoId = video.videoId))
        adjustInterest(video.category, delta = -0.8f)
    }

    suspend fun adjustInterest(category: VideoCategory, delta: Float) {
        val existing = dao.getInterest(category.name)
        val nextScore = ((existing?.affinityScore ?: 0f) + delta).coerceIn(-5f, 12f)
        dao.upsertInterest(
            UserInterestEntity(
                categoryName = category.name,
                affinityScore = nextScore,
                isMuted = existing?.isMuted ?: false,
            ),
        )
    }

    suspend fun toggleMuteCategory(category: VideoCategory) {
        val existing = dao.getInterest(category.name)
        dao.upsertInterest(
            UserInterestEntity(
                categoryName = category.name,
                affinityScore = existing?.affinityScore ?: 0f,
                isMuted = !(existing?.isMuted ?: false),
            ),
        )
    }

    suspend fun resetRecommendations() {
        dao.clearInterests()
        dao.clearDismissed()
    }

    suspend fun clearWatchHistory() {
        dao.clearWatchHistory()
    }

    suspend fun createPlaylist(name: String, initialVideoId: String? = null): Long {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return -1L
        val id = dao.insertPlaylist(PlaylistEntity(name = trimmed))
        if (initialVideoId != null) {
            dao.addVideoToPlaylist(PlaylistVideoRef(playlistId = id, videoId = initialVideoId))
        }
        return id
    }

    suspend fun addVideoToPlaylist(playlistId: Long, videoId: String) {
        dao.addVideoToPlaylist(PlaylistVideoRef(playlistId = playlistId, videoId = videoId))
    }

    suspend fun deletePlaylist(playlistId: Long) {
        dao.deletePlaylist(playlistId)
    }

    suspend fun saveSearchQuery(query: String) {
        val trimmed = query.trim()
        if (trimmed.isNotEmpty()) {
            dao.upsertSearchQuery(SearchHistoryEntity(query = trimmed))
        }
    }

    suspend fun deleteSearchQuery(query: String) {
        dao.deleteSearchQuery(query)
    }
}
