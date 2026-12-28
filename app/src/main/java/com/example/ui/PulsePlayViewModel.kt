package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FormatUtils
import com.example.data.VideoRepository
import com.example.data.local.PreferencesManager
import com.example.data.local.PulsePlayDatabase
import com.example.model.AppTab
import com.example.model.ChannelInfo
import com.example.model.FeedUiState
import com.example.model.HomeMode
import com.example.model.InterestTuning
import com.example.model.PlaylistInfo
import com.example.model.SubFilter
import com.example.model.UserStats
import com.example.model.VideoCategory
import com.example.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PulsePlayUiState(
    val selectedTab: AppTab = AppTab.HOME,
    val tabBackStack: List<AppTab> = emptyList(),
    val homeMode: HomeMode = HomeMode.APP_FEED,
    val selectedCategory: VideoCategory = VideoCategory.FOR_YOU,
    val selectedSubChannelId: String? = null,
    val selectedSubFilter: SubFilter = SubFilter.ALL,
    val isRefreshing: Boolean = false,
    val hasLoadedOnce: Boolean = false,
    val freshVideoIds: Set<String> = emptySet(),
    val refreshSeed: Int = 0,
    val errorMessage: String? = null,
    val activeVideoId: String? = null,
    val activeVideoSnapshot: VideoItem? = null,
    val activeResumeAtSeconds: Long = 0L,
    val isPlayerExpanded: Boolean = false,
    val isSearchOpen: Boolean = false,
    val searchQuery: String = "",
    val isSearching: Boolean = false,
    val searchSuggestions: List<String> = emptyList(),
    val searchApiResults: List<VideoItem> = emptyList(),
    val isFeedTunerOpen: Boolean = false,
    val isExploreOpen: Boolean = false,
    val isCreateOpen: Boolean = false,
    val isNotificationsOpen: Boolean = false,
    val isSettingsOpen: Boolean = false,
    val isLinkDialogOpen: Boolean = false,
    val isCreatePlaylistDialogOpen: Boolean = false,
    val isIncognito: Boolean = false,
    val commentsVideo: VideoItem? = null,
    val playlistPickerVideo: VideoItem? = null,
    val selectedPlaylistId: Long? = null,
    val selectedLibrarySection: LibrarySection? = null,
    val isDarkTheme: Boolean = true,
    val autoplayEnabled: Boolean = true,
    val adBlockerEnabled: Boolean = true,
    val totalBlockedCount: Int = 0,
    val backgroundPlayEnabled: Boolean = true,
    val autoPipEnabled: Boolean = true,
    val smartAutoQueueEnabled: Boolean = true,
    val audioOnlyMode: Boolean = false,
    val isScreenLocked: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val loopVideoEnabled: Boolean = false,
    val seekTrigger: Int = 0,
    val seekDeltaSeconds: Int = 0,
    val playPauseTrigger: Int = 0,
    val desiredPausedCommand: Boolean? = null,
    val isPlaybackPaused: Boolean = false,
    val sleepTimerMinutes: Int? = null,
    val sleepTimerTriggerCount: Int = 0,
    val queueVideos: List<VideoItem> = emptyList(),
    val hasGlobalApiKey: Boolean = false,
    val youtubeTargetUrl: String? = null,
    val shortsTargetUrl: String? = null,
    val sessionMinutes: Int = 1,
    val deviceVolumePercent: Int = 70,
    val isAudioMuted: Boolean = false,
    val homeScrollToTopTrigger: Int = 0,
    val subsScrollToTopTrigger: Int = 0,
    val snackbarMessage: String? = null,
)

enum class LibrarySection(val title: String) {
    HISTORY("Watch history"),
    LIKED("Liked videos"),
    WATCH_LATER("Watch later"),
}

data class DerivedFeedData(
    val allVideos: List<VideoItem> = emptyList(),
    val homeFeed: FeedUiState = FeedUiState.Loading,
    val shortsFeed: List<VideoItem> = emptyList(),
    val subscriptionsFeed: List<VideoItem> = emptyList(),
    val subscribedChannels: List<ChannelInfo> = emptyList(),
    val subscribedIds: Set<String> = emptySet(),
    val likedVideos: List<VideoItem> = emptyList(),
    val watchLaterVideos: List<VideoItem> = emptyList(),
    val watchHistoryVideos: List<VideoItem> = emptyList(),
    val playlists: List<PlaylistInfo> = emptyList(),
    val playlistVideosMap: Map<Long, List<VideoItem>> = emptyMap(),
    val interestTuning: List<InterestTuning> = emptyList(),
    val searchHistory: List<String> = emptyList(),
    val userStats: UserStats = UserStats(),
    val activeVideo: VideoItem? = null,
    val upNextVideos: List<VideoItem> = emptyList(),
    val trendingTopics: List<String> = emptyList(),
    val hasAnyNewSubVideo: Boolean = false,
)

private data class LocalDbSnapshot(
    val cached: List<com.example.data.local.CachedVideoEntity>,
    val saved: List<com.example.data.local.SavedVideoEntity>,
    val subs: List<com.example.data.local.SubscriptionEntity>,
    val history: List<com.example.data.local.WatchHistoryEntity>,
    val interests: List<com.example.data.local.UserInterestEntity>,
    val dismissed: List<com.example.data.local.DismissedVideoEntity>,
)

private data class FeedUiKey(
    val selectedCategory: VideoCategory,
    val selectedSubChannelId: String?,
    val isRefreshing: Boolean,
    val hasLoadedOnce: Boolean,
    val freshVideoIds: Set<String>,
    val refreshSeed: Int,
    val errorMessage: String?,
    val activeVideoId: String?,
    val activeVideoSnapshot: VideoItem?,
)

@OptIn(FlowPreview::class)
class PulsePlayViewModel(application: Application) : AndroidViewModel(application) {
    private val database = PulsePlayDatabase.getInstance(application)
    private val preferences = PreferencesManager(application)
    private val repository = VideoRepository(database.dao(), preferences)
    private val deviceAudioSync = com.example.media.DeviceAudioSync(application)

    private val _uiState = MutableStateFlow(
        PulsePlayUiState(hasGlobalApiKey = repository.hasGlobalApiKey()),
    )
    val uiState: StateFlow<PulsePlayUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var suggestJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var watchSuggestJob: Job? = null
    private var backgroundSyncJob: Job? = null

    private val feedUiKeyFlow = _uiState
        .map {
            FeedUiKey(
                selectedCategory = it.selectedCategory,
                selectedSubChannelId = it.selectedSubChannelId,
                isRefreshing = it.isRefreshing,
                hasLoadedOnce = it.hasLoadedOnce,
                freshVideoIds = it.freshVideoIds,
                refreshSeed = it.refreshSeed,
                errorMessage = it.errorMessage,
                activeVideoId = it.activeVideoId,
                activeVideoSnapshot = it.activeVideoSnapshot,
            )
        }
        .distinctUntilChanged()

    private val dbSnapshotFlow = combine(
        repository.cachedVideosFlow,
        repository.savedVideosFlow,
        repository.subscriptionsFlow,
        repository.watchHistoryFlow,
        repository.interestsFlow,
    ) { cached, saved, subs, history, interests ->
        LocalDbSnapshot(cached, saved, subs, history, interests, emptyList())
    }.combine(repository.dismissedFlow) { snapshot, dismissed ->
        snapshot.copy(dismissed = dismissed)
    }.conflate().debounce(40L)

    val feedData: StateFlow<DerivedFeedData> = combine(
        dbSnapshotFlow,
        repository.playlistsFlow,
        repository.playlistRefsFlow,
        repository.searchHistoryFlow,
        combine(feedUiKeyFlow, preferences.feedAdsBlocked) { state, blocked -> state to blocked },
    ) { db, playlists, playlistRefs, searchHistory, (state, adsBlocked) ->
        val subscribedIds = db.subs.map { it.channelId }.toSet()
        val likedIds = db.saved.filter { it.isLiked }.map { it.videoId }.toSet()
        val savedIds = db.saved.filter { it.isSavedLater }.map { it.videoId }.toSet()
        val watchedIds = db.history.map { it.videoId }.toSet()
        val dismissedIds = db.dismissed.map { it.videoId }.toSet()
        val interestMap = db.interests.associateBy { it.categoryName }

        val tasteTitles = buildList {
            db.history.take(15).forEach { add(it.title) }
            db.cached.filter { it.videoId in likedIds }.take(15).forEach { add(it.title) }
        }

        val subscribedChannelTitles = db.subs.map { it.channelTitle }.toSet()

        val rankedSubs = repository.recommendationEngine.rankChannelsByWatchAffinity(
            subscriptions = db.subs,
            watchHistory = db.history,
            likedIds = likedIds,
            savedIds = savedIds,
            cached = db.cached,
        )

        val allRanked = repository.recommendationEngine.buildRankedFeed(
            cached = db.cached,
            categoryFilter = VideoCategory.FOR_YOU,
            subscribedIds = subscribedIds,
            subscribedChannelTitles = subscribedChannelTitles,
            subscribedChannels = rankedSubs,
            likedIds = likedIds,
            savedIds = savedIds,
            watchedIds = watchedIds,
            dismissedIds = dismissedIds,
            interests = emptyMap(),
            likedAndWatchedTitles = tasteTitles,
            recentHistory = db.history,
            prioritizedNewVideoIds = state.freshVideoIds,
            refreshSeed = state.refreshSeed,
        )

        val homeRanked = if (state.selectedCategory == VideoCategory.FOR_YOU && interestMap.isEmpty()) {
            allRanked
        } else {
            repository.recommendationEngine.buildRankedFeed(
                cached = db.cached,
                categoryFilter = state.selectedCategory,
                subscribedIds = subscribedIds,
                subscribedChannelTitles = subscribedChannelTitles,
                subscribedChannels = rankedSubs,
                likedIds = likedIds,
                savedIds = savedIds,
                watchedIds = watchedIds,
                dismissedIds = dismissedIds,
                interests = interestMap,
                likedAndWatchedTitles = tasteTitles,
                recentHistory = db.history,
                prioritizedNewVideoIds = state.freshVideoIds,
                refreshSeed = state.refreshSeed,
            )
        }

        val trendingTopics = repository.recommendationEngine.extractTrendingTopics(
            cached = db.cached,
            limit = 8,
        )

        val homeFeedState = when {
            homeRanked.isNotEmpty() -> FeedUiState.Success(homeRanked, isRefreshing = state.isRefreshing)
            state.isRefreshing || !state.hasLoadedOnce -> FeedUiState.Loading
            state.errorMessage != null -> FeedUiState.Error(state.errorMessage)
            else -> FeedUiState.Success(emptyList(), isRefreshing = false)
        }

        val byId = allRanked.associateBy { it.videoId }

        val shortCandidates = allRanked.filter { it.isShort }
        val shortsList = if (shortCandidates.size >= 6) {
            shortCandidates
        } else {
            (shortCandidates + allRanked.filter { !it.isShort }).distinctBy { it.videoId }.take(24)
        }

        val rawSubsFeed = allRanked.filter { video ->
            video.channelId in subscribedIds &&
                (state.selectedSubChannelId == null || video.channelId == state.selectedSubChannelId)
        }
        val subsFeed = if (state.selectedSubChannelId == null) {
            repository.recommendationEngine.sortSubscriptionsFeed(
                videos = rawSubsFeed,
                watchHistory = db.history,
                likedIds = likedIds,
                savedIds = savedIds,
                cached = db.cached,
            )
        } else {
            rawSubsFeed.sortedByDescending { it.publishedAtMillis }
        }

        val historyMap = db.history.associateBy { it.videoId }

        val historyVideos = db.history.map { h ->
            byId[h.videoId]?.copy(
                isWatched = true,
                resumePositionSeconds = h.resumePositionSeconds,
                durationSeconds = h.durationSeconds,
            ) ?: VideoItem(
                videoId = h.videoId,
                title = h.title,
                channelId = h.channelId,
                channelTitle = h.channelTitle,
                description = "",
                thumbnailUrl = h.thumbnailUrl,
                publishedAtMillis = h.watchedAtMillis,
                publishedLabel = FormatUtils.formatRelativeTime(h.watchedAtMillis),
                viewCount = h.viewCount,
                category = runCatching { VideoCategory.valueOf(h.categoryName) }
                    .getOrDefault(VideoCategory.TRENDING),
                isLiked = h.videoId in likedIds,
                isSavedLater = h.videoId in savedIds,
                isSubscribed = h.channelId in subscribedIds,
                isWatched = true,
                resumePositionSeconds = h.resumePositionSeconds,
                durationSeconds = h.durationSeconds,
                accentHex = h.accentHex,
                channelInitials = h.channelInitials,
            )
        }

        val likedVideos = db.saved.filter { it.isLiked }
            .sortedByDescending { it.updatedAtMillis }
            .mapNotNull { byId[it.videoId] }

        val watchLaterVideos = db.saved.filter { it.isSavedLater }
            .sortedByDescending { it.updatedAtMillis }
            .mapNotNull { byId[it.videoId] }

        val playlistVideosMap = playlistRefs.groupBy { it.playlistId }
            .mapValues { (_, refs) -> refs.mapNotNull { byId[it.videoId] } }

        val tuning = VideoCategory.entries
            .filter { it != VideoCategory.FOR_YOU && it != VideoCategory.TRENDING }
            .map { cat ->
                val entity = interestMap[cat.name]
                InterestTuning(
                    category = cat,
                    score = entity?.affinityScore ?: 0f,
                    isMuted = entity?.isMuted ?: false,
                )
            }

        val activeVideo = state.activeVideoId?.let { id ->
            val h = historyMap[id]
            val resolved = byId[id] ?: state.activeVideoSnapshot?.copy(
                isLiked = id in likedIds,
                isSavedLater = id in savedIds,
                isSubscribed = state.activeVideoSnapshot.channelId in subscribedIds,
            )
            if (resolved != null && h != null) {
                resolved.copy(
                    isWatched = true,
                    durationSeconds = h.durationSeconds.coerceAtLeast(resolved.durationSeconds),
                )
            } else {
                resolved
            }
        }

        val upNext = if (activeVideo != null) {
            repository.recommendationEngine.buildUpNext(activeVideo, allRanked, limit = 12)
        } else {
            emptyList()
        }

        val videosByChannelId = allRanked.groupBy { it.channelId }
        val nowMillis = System.currentTimeMillis()
        val subscribedChannelsList = rankedSubs.map { sub ->
            val chVideos = videosByChannelId[sub.channelId].orEmpty()
            val resolvedAvatar = sub.avatarUrl.ifBlank {
                chVideos.firstOrNull { it.channelAvatarUrl.isNotBlank() }?.channelAvatarUrl.orEmpty()
            }
            val newCount = repository.recommendationEngine.countNewVideosForChannel(
                subscription = sub,
                channelVideos = chVideos,
                nowMillis = nowMillis,
            )
            ChannelInfo(
                channelId = sub.channelId,
                title = sub.channelTitle,
                handle = sub.handle,
                category = runCatching { VideoCategory.valueOf(sub.categoryName) }
                    .getOrDefault(VideoCategory.TRENDING),
                initials = sub.initials,
                accentHex = sub.accentHex,
                avatarUrl = resolvedAvatar,
                hasNewVideo = newCount > 0,
                newVideoCount = newCount,
            )
        }
        val hasAnyNewSubVideo = subscribedChannelsList.any { it.hasNewVideo }

        DerivedFeedData(
            allVideos = allRanked,
            homeFeed = homeFeedState,
            shortsFeed = shortsList,
            subscriptionsFeed = subsFeed,
            subscribedChannels = subscribedChannelsList,
            subscribedIds = subscribedIds,
            likedVideos = likedVideos,
            watchLaterVideos = watchLaterVideos,
            watchHistoryVideos = historyVideos,
            playlists = playlists,
            playlistVideosMap = playlistVideosMap,
            interestTuning = tuning,
            searchHistory = searchHistory.map { it.query },
            userStats = UserStats(
                videosWatched = db.history.size,
                likedCount = likedVideos.size,
                savedCount = watchLaterVideos.size,
                subscriptionCount = subscribedIds.size,
                feedAdsBlocked = adsBlocked,
            ),
            activeVideo = activeVideo,
            upNextVideos = upNext,
            trendingTopics = trendingTopics,
            hasAnyNewSubVideo = hasAnyNewSubVideo,
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DerivedFeedData(),
    )

    init {
        viewModelScope.launch {
            repository.preferences.darkTheme.collect { dark ->
                _uiState.update { it.copy(isDarkTheme = dark) }
            }
        }
        viewModelScope.launch {
            repository.preferences.autoplayEnabled.collect { auto ->
                _uiState.update { it.copy(autoplayEnabled = auto) }
            }
        }
        viewModelScope.launch {
            repository.preferences.adBlockerEnabled.collect { enabled ->
                com.example.ui.components.YouTubeWebSupport.adBlockerEnabled = enabled
                _uiState.update { it.copy(adBlockerEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            repository.preferences.backgroundPlayEnabled.collect { enabled ->
                _uiState.update { it.copy(backgroundPlayEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            repository.preferences.autoPipEnabled.collect { enabled ->
                _uiState.update { it.copy(autoPipEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            repository.preferences.smartAutoQueueEnabled.collect { enabled ->
                _uiState.update { it.copy(smartAutoQueueEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            repository.preferences.playbackSpeed.collect { speed ->
                _uiState.update { it.copy(playbackSpeed = speed) }
            }
        }
        viewModelScope.launch {
            com.example.media.PlaybackControlBus.commands.collect { action ->
                when (action) {
                    com.example.media.MediaControlAction.PLAY -> setPlaybackPaused(false)
                    com.example.media.MediaControlAction.PAUSE -> setPlaybackPaused(true)
                    com.example.media.MediaControlAction.TOGGLE_PLAY_PAUSE -> togglePlayPause()
                    com.example.media.MediaControlAction.NEXT -> playNextFromQueue()
                    com.example.media.MediaControlAction.STOP -> closePlayer()
                }
            }
        }
        viewModelScope.launch {
            combine(
                repository.preferences.feedAdsBlocked,
                com.example.ui.components.YouTubeWebSupport.sessionBlockedFlow.sample(3_000L),
            ) { feedBlocked, sessionBlocked -> feedBlocked + sessionBlocked }
                .distinctUntilChanged()
                .collect { total ->
                    _uiState.update { it.copy(totalBlockedCount = total) }
                }
        }
        viewModelScope.launch(Dispatchers.IO) {
            com.example.ui.components.YouTubeWebSupport.warmUp(application)
            repository.warmUpNetwork()
        }
        viewModelScope.launch {
            repository.ensureDefaultSubscriptions()
            refreshFeeds()
        }
        // Session watch-time tracker for YouTube "Time watched"
        viewModelScope.launch {
            while (true) {
                delay(60_000L)
                _uiState.update { it.copy(sessionMinutes = it.sessionMinutes + 1) }
            }
        }
        deviceAudioSync.startObserving { audioState ->
            _uiState.update {
                if (it.deviceVolumePercent == audioState.volumePercent && it.isAudioMuted == audioState.isMuted) {
                    it
                } else {
                    it.copy(
                        deviceVolumePercent = audioState.volumePercent,
                        isAudioMuted = audioState.isMuted,
                    )
                }
            }
        }
    }

    override fun onCleared() {
        deviceAudioSync.stopObserving()
        super.onCleared()
    }

    fun refreshFeeds(isManual: Boolean = false) {
        if (_uiState.value.isRefreshing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
            val result = repository.refreshLiveFeeds()
            val newCount = result.newVideoIds.size
            _uiState.update {
                it.copy(
                    isRefreshing = false,
                    hasLoadedOnce = true,
                    freshVideoIds = if (result.newVideoIds.isNotEmpty()) result.newVideoIds else it.freshVideoIds,
                    refreshSeed = result.refreshSeed,
                    errorMessage = if (result.totalFetched == 0 && feedData.value.allVideos.isEmpty()) {
                        "Could not refresh feeds. Check your connection and tap Retry."
                    } else {
                        null
                    },
                    snackbarMessage = when {
                        result.totalFetched == 0 && feedData.value.allVideos.isNotEmpty() ->
                            "Offline mode: showing cached videos"
                        isManual && newCount > 0 ->
                            "Loaded $newCount new videos"
                        isManual && result.totalFetched > 0 ->
                            "Feed refreshed"
                        else -> it.snackbarMessage
                    },
                )
            }
            // Phase 2: fetch remaining subscriptions & backfill missing logos without blocking UI
            backgroundSyncJob?.cancel()
            backgroundSyncJob = viewModelScope.launch {
                runCatching {
                    repository.syncRemainingSubscriptionsAndAvatars(result.refreshSeed)
                }
            }
        }
    }

    fun selectTab(tab: AppTab) {
        val current = _uiState.value
        val wasOnSameTab = current.selectedTab == tab
        _uiState.update { state ->
            val nextStack = when {
                tab == state.selectedTab -> state.tabBackStack
                tab == AppTab.HOME -> emptyList()
                else -> (state.tabBackStack.filterNot { it == tab } + state.selectedTab)
                    .distinct()
                    .takeLast(6)
            }
            val resetHomeToFeed = tab == AppTab.HOME &&
                wasOnSameTab &&
                (state.homeMode != HomeMode.APP_FEED || state.selectedCategory != VideoCategory.FOR_YOU)
            state.copy(
                selectedTab = tab,
                tabBackStack = nextStack,
                selectedLibrarySection = null,
                selectedPlaylistId = null,
                homeMode = if (resetHomeToFeed) HomeMode.APP_FEED else state.homeMode,
                selectedCategory = if (resetHomeToFeed) VideoCategory.FOR_YOU else state.selectedCategory,
                youtubeTargetUrl = if (resetHomeToFeed) null else state.youtubeTargetUrl,
                homeScrollToTopTrigger = if (tab == AppTab.HOME && wasOnSameTab) {
                    state.homeScrollToTopTrigger + 1
                } else {
                    state.homeScrollToTopTrigger
                },
                subsScrollToTopTrigger = if (tab == AppTab.SUBS && wasOnSameTab) {
                    state.subsScrollToTopTrigger + 1
                } else {
                    state.subsScrollToTopTrigger
                },
            )
        }
    }

    fun onHomeScrollToTopHandled(shouldRefresh: Boolean) {
        if (shouldRefresh && !_uiState.value.isRefreshing) {
            refreshFeeds(isManual = true)
        }
    }

    fun navigateBackInApp(): Boolean {
        val state = _uiState.value
        if (state.selectedTab == AppTab.SUBS && state.selectedSubChannelId != null) {
            selectSubChannel(null)
            return true
        }
        if (state.selectedTab == AppTab.HOME &&
            (state.selectedCategory != VideoCategory.FOR_YOU || state.homeMode != HomeMode.APP_FEED)
        ) {
            selectCategory(VideoCategory.FOR_YOU)
            return true
        }
        if (state.selectedTab != AppTab.HOME) {
            val previousTab = state.tabBackStack.lastOrNull() ?: AppTab.HOME
            _uiState.update {
                it.copy(
                    selectedTab = previousTab,
                    tabBackStack = if (previousTab == AppTab.HOME) emptyList() else it.tabBackStack.dropLast(1),
                    selectedLibrarySection = null,
                    selectedPlaylistId = null,
                )
            }
            return true
        }
        return false
    }

    fun setHomeMode(mode: HomeMode) {
        _uiState.update {
            it.copy(
                selectedTab = AppTab.HOME,
                homeMode = mode,
                youtubeTargetUrl = if (mode == HomeMode.YOUTUBE_WEB) {
                    com.example.ui.components.YouTubeWebSupport.topicUrlFor(it.selectedCategory)
                } else {
                    null
                },
            )
        }
    }

    fun selectCategory(category: VideoCategory) {
        _uiState.update {
            if (category == VideoCategory.FOR_YOU) {
                it.copy(
                    selectedCategory = category,
                    homeMode = HomeMode.APP_FEED,
                    youtubeTargetUrl = null,
                )
            } else {
                it.copy(
                    selectedCategory = category,
                    homeMode = HomeMode.YOUTUBE_WEB,
                    youtubeTargetUrl = com.example.ui.components.YouTubeWebSupport.topicUrlFor(category),
                )
            }
        }
    }

    fun selectSubChannel(channelId: String?) {
        val prev = _uiState.value.selectedSubChannelId
        val next = if (prev == channelId) null else channelId
        _uiState.update {
            it.copy(selectedSubChannelId = next)
        }
        if (next != null) {
            viewModelScope.launch { repository.markChannelSeen(next) }
        }
    }

    fun openChannelForVideo(video: VideoItem) {
        if (video.isSubscribed || video.channelId in feedData.value.subscribedIds) {
            _uiState.update {
                it.copy(
                    selectedTab = AppTab.SUBS,
                    selectedSubChannelId = video.channelId,
                    isPlayerExpanded = false,
                )
            }
            viewModelScope.launch { repository.markChannelSeen(video.channelId) }
        } else if (video.channelId.startsWith("UC")) {
            openOriginalYouTube("https://m.youtube.com/channel/${video.channelId}")
        } else {
            val handle = "@${video.channelTitle.lowercase().replace(Regex("[^a-z0-9]"), "")}"
            openOriginalYouTube("https://m.youtube.com/$handle")
        }
    }

    fun selectSubFilter(filter: SubFilter) {
        _uiState.update { it.copy(selectedSubFilter = filter) }
    }

    fun openVideo(video: VideoItem) {
        val isIncognito = _uiState.value.isIncognito
        val cachedResume = if (isIncognito) {
            0L
        } else {
            video.resumePositionSeconds.takeIf { it >= 5L }
                ?: feedData.value.watchHistoryVideos.firstOrNull { it.videoId == video.videoId }?.resumePositionSeconds
                    ?.takeIf { it >= 5L }
                ?: 0L
        }
        _uiState.update {
            it.copy(
                activeVideoId = video.videoId,
                activeVideoSnapshot = video,
                activeResumeAtSeconds = cachedResume,
                isPlayerExpanded = true,
                isSearchOpen = false,
                isPlaybackPaused = false,
                desiredPausedCommand = false,
                isScreenLocked = false,
                snackbarMessage = if (cachedResume >= 5L) {
                    "Resuming from ${FormatUtils.formatSeconds(cachedResume)}"
                } else {
                    it.snackbarMessage
                },
            )
        }
        if (!isIncognito) {
            viewModelScope.launch {
                val persistedResume = repository.getResumePositionSeconds(video.videoId)
                if (persistedResume >= 5L &&
                    _uiState.value.activeVideoId == video.videoId &&
                    _uiState.value.activeResumeAtSeconds < 5L
                ) {
                    _uiState.update {
                        it.copy(
                            activeResumeAtSeconds = persistedResume,
                            snackbarMessage = "Resuming from ${FormatUtils.formatSeconds(persistedResume)}",
                        )
                    }
                }
                repository.recordWatch(video)
            }
            schedulePersonalizedSuggestionsFor(video)
        }
    }

    fun openVideoById(videoId: String) {
        val cleanId = videoId.trim()
        if (cleanId.isBlank()) return
        val existing = feedData.value.allVideos.firstOrNull { it.videoId == cleanId }
        val isIncognito = _uiState.value.isIncognito
        val cachedResume = if (isIncognito) {
            0L
        } else {
            existing?.resumePositionSeconds?.takeIf { it >= 5L }
                ?: feedData.value.watchHistoryVideos.firstOrNull { it.videoId == cleanId }?.resumePositionSeconds
                    ?.takeIf { it >= 5L }
                ?: 0L
        }
        val initial = existing ?: VideoItem(
            videoId = cleanId,
            title = "Loading video…",
            channelId = "yt_$cleanId",
            channelTitle = "YouTube",
            description = "",
            thumbnailUrl = "https://i.ytimg.com/vi/$cleanId/hqdefault.jpg",
            publishedAtMillis = System.currentTimeMillis(),
            publishedLabel = "Live",
            viewCount = 0L,
            category = VideoCategory.TRENDING,
            accentHex = 0xFFFF0000L,
            channelInitials = "YT",
        )
        _uiState.update {
            it.copy(
                activeVideoId = cleanId,
                activeVideoSnapshot = initial,
                activeResumeAtSeconds = cachedResume,
                isPlayerExpanded = true,
                isSearchOpen = false,
                isPlaybackPaused = false,
                desiredPausedCommand = false,
                isScreenLocked = false,
                snackbarMessage = if (cachedResume >= 5L) {
                    "Resuming from ${FormatUtils.formatSeconds(cachedResume)}"
                } else {
                    it.snackbarMessage
                },
            )
        }
        resolveAndRecordVideoId(cleanId, existing)
    }

    fun switchActiveWatchVideoId(videoId: String) {
        val cleanId = videoId.trim()
        if (cleanId.isBlank() || cleanId == _uiState.value.activeVideoId) return
        val existing = feedData.value.allVideos.firstOrNull { it.videoId == cleanId }
        val isIncognito = _uiState.value.isIncognito
        val cachedResume = if (isIncognito) {
            0L
        } else {
            existing?.resumePositionSeconds?.takeIf { it >= 5L }
                ?: feedData.value.watchHistoryVideos.firstOrNull { it.videoId == cleanId }?.resumePositionSeconds
                    ?.takeIf { it >= 5L }
                ?: 0L
        }
        val initial = existing ?: VideoItem(
            videoId = cleanId,
            title = "YouTube Video",
            channelId = "yt_$cleanId",
            channelTitle = "YouTube",
            description = "",
            thumbnailUrl = "https://i.ytimg.com/vi/$cleanId/hqdefault.jpg",
            publishedAtMillis = System.currentTimeMillis(),
            publishedLabel = "Live",
            viewCount = 0L,
            category = VideoCategory.TRENDING,
            accentHex = 0xFFFF0000L,
            channelInitials = "YT",
        )
        _uiState.update {
            it.copy(
                activeVideoId = cleanId,
                activeVideoSnapshot = initial,
                activeResumeAtSeconds = cachedResume,
                isPlaybackPaused = false,
                desiredPausedCommand = false,
            )
        }
        resolveAndRecordVideoId(cleanId, existing)
    }

    private fun resolveAndRecordVideoId(cleanId: String, existing: VideoItem?) {
        viewModelScope.launch {
            val isIncognito = _uiState.value.isIncognito
            val persistedResume = if (!isIncognito) repository.getResumePositionSeconds(cleanId) else 0L
            if (persistedResume >= 5L &&
                _uiState.value.activeVideoId == cleanId &&
                _uiState.value.activeResumeAtSeconds < 5L
            ) {
                _uiState.update {
                    it.copy(
                        activeResumeAtSeconds = persistedResume,
                        snackbarMessage = "Resuming from ${FormatUtils.formatSeconds(persistedResume)}",
                    )
                }
            }
            val resolved = existing ?: repository.importVideoByUrl("https://www.youtube.com/watch?v=$cleanId")
            if (resolved != null) {
                if (_uiState.value.activeVideoId == cleanId) {
                    _uiState.update { it.copy(activeVideoSnapshot = resolved) }
                }
                if (!isIncognito) {
                    repository.recordWatch(resolved)
                    schedulePersonalizedSuggestionsFor(resolved)
                }
            }
        }
    }

    fun onVideoProgress(videoId: String, positionSeconds: Long, durationSeconds: Long) {
        if (_uiState.value.isIncognito) return
        val cleanId = videoId.trim()
        if (cleanId.isBlank() || durationSeconds <= 10L) return
        val targetVideo = feedData.value.activeVideo?.takeIf { it.videoId == cleanId }
            ?: feedData.value.allVideos.firstOrNull { it.videoId == cleanId }
            ?: _uiState.value.activeVideoSnapshot?.takeIf { it.videoId == cleanId }
            ?: return
        viewModelScope.launch {
            repository.savePlaybackProgress(
                video = targetVideo,
                positionSeconds = positionSeconds,
                durationSeconds = durationSeconds,
            )
        }
    }

    fun restartActiveVideo() {
        val current = feedData.value.activeVideo ?: _uiState.value.activeVideoSnapshot
        _uiState.update {
            it.copy(
                activeResumeAtSeconds = 0L,
                snackbarMessage = "Restarting from 0:00",
            )
        }
        if (current != null && !_uiState.value.isIncognito) {
            viewModelScope.launch {
                repository.savePlaybackProgress(
                    video = current,
                    positionSeconds = 0L,
                    durationSeconds = current.durationSeconds.coerceAtLeast(16L),
                )
            }
        }
    }

    private fun schedulePersonalizedSuggestionsFor(video: VideoItem) {
        watchSuggestJob?.cancel()
        watchSuggestJob = viewModelScope.launch {
            delay(450L)
            repository.refreshSuggestionsForVideo(video)
        }
    }

    fun openShortById(shortId: String?) {
        val url = if (!shortId.isNullOrBlank()) {
            "https://m.youtube.com/shorts/$shortId"
        } else {
            com.example.ui.components.YouTubeWebSupport.YOUTUBE_SHORTS_HOME
        }
        _uiState.update {
            it.copy(
                selectedTab = AppTab.SHORTS,
                isPlayerExpanded = false,
                isSearchOpen = false,
                shortsTargetUrl = url,
            )
        }
    }

    fun consumeShortsTargetUrl() {
        _uiState.update { it.copy(shortsTargetUrl = null) }
    }

    fun saveShortById(shortId: String) {
        viewModelScope.launch {
            val item = repository.importVideoByUrl("https://www.youtube.com/shorts/$shortId") ?: return@launch
            repository.toggleSaveLater(item)
            showSnackbar("Saved Short to Watch later")
        }
    }

    fun subscribeChannelByInput(rawInput: String) {
        viewModelScope.launch {
            showSnackbar("Finding channel…")
            val entity = repository.subscribeChannelByInput(rawInput)
            if (entity != null) {
                showSnackbar("Subscribed to ${entity.channelTitle}")
            } else {
                showSnackbar("Couldn't find YouTube channel")
            }
        }
    }

    fun openChannelOnYouTube(channel: ChannelInfo) {
        val url = if (channel.channelId.startsWith("UC")) {
            "https://m.youtube.com/channel/${channel.channelId}"
        } else {
            "https://m.youtube.com/${channel.handle}"
        }
        openOriginalYouTube(url)
    }

    fun minimizePlayer() {
        _uiState.update { it.copy(isPlayerExpanded = false) }
    }

    fun expandPlayer() {
        if (_uiState.value.activeVideoId != null) {
            _uiState.update { it.copy(isPlayerExpanded = true) }
        }
    }

    fun closePlayer() {
        com.example.media.PlaybackForegroundService.stop(getApplication())
        _uiState.update {
            it.copy(
                activeVideoId = null,
                activeVideoSnapshot = null,
                activeResumeAtSeconds = 0L,
                isPlayerExpanded = false,
                isPlaybackPaused = true,
                desiredPausedCommand = true,
                isScreenLocked = false,
                audioOnlyMode = false,
                loopVideoEnabled = false,
            )
        }
    }

    fun openComments(video: VideoItem) {
        _uiState.update { it.copy(commentsVideo = video) }
    }

    fun closeComments() {
        _uiState.update { it.copy(commentsVideo = null) }
    }

    fun toggleLike(video: VideoItem) {
        viewModelScope.launch {
            repository.toggleLike(video)
            showSnackbar(if (video.isLiked) "Removed from Liked" else "Added to Liked videos")
        }
    }

    fun toggleSaveLater(video: VideoItem) {
        viewModelScope.launch {
            repository.toggleSaveLater(video)
            showSnackbar(if (video.isSavedLater) "Removed from Watch later" else "Saved to Watch later")
        }
    }

    fun toggleSubscribe(video: VideoItem) {
        viewModelScope.launch {
            repository.toggleSubscribe(
                channelId = video.channelId,
                channelTitle = video.channelTitle,
                category = video.category,
                initials = video.channelInitials,
                accentHex = video.accentHex,
                currentlySubscribed = video.isSubscribed,
                avatarUrl = video.channelAvatarUrl,
            )
            showSnackbar(
                if (video.isSubscribed) "Unsubscribed from ${video.channelTitle}"
                else "Subscribed to ${video.channelTitle}",
            )
        }
    }

    fun toggleSubscribeChannel(channel: ChannelInfo, currentlySubscribed: Boolean) {
        viewModelScope.launch {
            repository.subscribeChannelInfo(channel, currentlySubscribed)
            showSnackbar(
                if (currentlySubscribed) "Unsubscribed from ${channel.title}"
                else "Subscribed to ${channel.title}",
            )
        }
    }

    fun dismissVideo(video: VideoItem) {
        viewModelScope.launch {
            repository.dismissVideo(video)
            showSnackbar("Video hidden from Home feed")
        }
    }

    // Search & Direct Link / Web routing
    fun openSearch() {
        _uiState.update { it.copy(isSearchOpen = true) }
    }

    fun openTrendingTopic(topic: String) {
        val clean = topic.trim()
        if (clean.isEmpty()) return
        _uiState.update {
            it.copy(
                isSearchOpen = true,
                searchQuery = clean,
                isSearching = true,
            )
        }
        submitSearch(clean)
    }

    fun closeSearch() {
        searchJob?.cancel()
        suggestJob?.cancel()
        _uiState.update {
            it.copy(
                isSearchOpen = false,
                searchQuery = "",
                isSearching = false,
                searchSuggestions = emptyList(),
                searchApiResults = emptyList(),
            )
        }
    }

    fun openOriginalYouTube(url: String? = null) {
        _uiState.update {
            it.copy(
                selectedTab = AppTab.HOME,
                homeMode = HomeMode.YOUTUBE_WEB,
                isSearchOpen = false,
                isPlayerExpanded = false,
                youtubeTargetUrl = url ?: "https://m.youtube.com/",
            )
        }
    }

    fun consumeYouTubeTargetUrl() {
        _uiState.update { it.copy(youtubeTargetUrl = null) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        suggestJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length >= 2 && FormatUtils.extractYouTubeVideoId(query) == null) {
            suggestJob = viewModelScope.launch {
                delay(160L)
                val suggestions = repository.fetchSearchSuggestions(trimmed)
                if (_uiState.value.searchQuery.trim() == trimmed) {
                    _uiState.update { it.copy(searchSuggestions = suggestions) }
                }
            }
            searchJob = viewModelScope.launch {
                delay(380L)
                _uiState.update { it.copy(isSearching = true) }
                val apiEntities = repository.searchGlobalApi(trimmed)
                val mapped = apiEntities.map { e ->
                    VideoItem(
                        videoId = e.videoId,
                        title = e.title,
                        channelId = e.channelId,
                        channelTitle = e.channelTitle,
                        description = e.description,
                        thumbnailUrl = e.thumbnailUrl,
                        publishedAtMillis = e.publishedAtMillis,
                        publishedLabel = FormatUtils.formatRelativeTime(e.publishedAtMillis),
                        viewCount = e.viewCount,
                        category = runCatching { VideoCategory.valueOf(e.categoryName) }
                            .getOrDefault(VideoCategory.TRENDING),
                        isShort = e.isShort,
                        durationLabel = e.durationLabel,
                        recommendationReason = null,
                        accentHex = e.accentHex,
                        channelInitials = e.channelInitials,
                    )
                }
                _uiState.update { it.copy(isSearching = false, searchApiResults = mapped) }
            }
        } else {
            _uiState.update {
                it.copy(
                    isSearching = false,
                    searchSuggestions = emptyList(),
                    searchApiResults = emptyList(),
                )
            }
        }
    }

    fun submitSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        if (FormatUtils.extractYouTubeVideoId(trimmed) != null) {
            importAndPlayLink(trimmed)
            return
        }
        viewModelScope.launch {
            if (!_uiState.value.isIncognito) {
                repository.saveSearchQuery(trimmed)
            }
            _uiState.update { it.copy(isSearching = true) }
            val apiEntities = repository.searchGlobalApi(trimmed)
            val mapped = apiEntities.map { e ->
                VideoItem(
                    videoId = e.videoId,
                    title = e.title,
                    channelId = e.channelId,
                    channelTitle = e.channelTitle,
                    description = e.description,
                    thumbnailUrl = e.thumbnailUrl,
                    publishedAtMillis = e.publishedAtMillis,
                    publishedLabel = FormatUtils.formatRelativeTime(e.publishedAtMillis),
                    viewCount = e.viewCount,
                    category = runCatching { VideoCategory.valueOf(e.categoryName) }
                        .getOrDefault(VideoCategory.TRENDING),
                    isShort = e.isShort,
                    durationLabel = e.durationLabel,
                    recommendationReason = null,
                    accentHex = e.accentHex,
                    channelInitials = e.channelInitials,
                )
            }
            _uiState.update { it.copy(isSearching = false, searchApiResults = mapped) }
        }
    }

    fun deleteSearchHistoryItem(query: String) {
        viewModelScope.launch { repository.deleteSearchQuery(query) }
    }

    fun setLinkDialogOpen(open: Boolean) {
        _uiState.update { it.copy(isLinkDialogOpen = open) }
    }

    fun setCreatePlaylistDialogOpen(open: Boolean) {
        _uiState.update { it.copy(isCreatePlaylistDialogOpen = open) }
    }

    fun setExploreOpen(open: Boolean) {
        _uiState.update { it.copy(isExploreOpen = open) }
    }

    fun setCreateOpen(open: Boolean) {
        _uiState.update { it.copy(isCreateOpen = open) }
    }

    fun setNotificationsOpen(open: Boolean) {
        _uiState.update { it.copy(isNotificationsOpen = open) }
    }

    fun setSettingsOpen(open: Boolean) {
        _uiState.update { it.copy(isSettingsOpen = open) }
    }

    fun toggleIncognito() {
        val next = !_uiState.value.isIncognito
        _uiState.update { it.copy(isIncognito = next) }
        showSnackbar(if (next) "Incognito on • History paused" else "Incognito turned off")
    }

    fun importAndPlayLink(rawUrl: String) {
        if (FormatUtils.extractYouTubeVideoId(rawUrl) == null) {
            showSnackbar("Paste a valid YouTube URL or 11-character video ID.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true, isLinkDialogOpen = false) }
            val imported = repository.importVideoByUrl(rawUrl)
            _uiState.update { it.copy(isSearching = false) }
            if (imported != null) {
                openVideo(imported)
            } else {
                showSnackbar("Could not load that YouTube video.")
            }
        }
    }

    // Feed Tuner & Preferences
    fun setFeedTunerOpen(open: Boolean) {
        _uiState.update { it.copy(isFeedTunerOpen = open) }
    }

    fun boostCategory(category: VideoCategory) {
        viewModelScope.launch { repository.adjustInterest(category, 2.5f) }
    }

    fun toggleMuteCategory(category: VideoCategory) {
        viewModelScope.launch { repository.toggleMuteCategory(category) }
    }

    fun resetRecommendations() {
        viewModelScope.launch {
            repository.resetRecommendations()
            showSnackbar("Recommendation engine reset")
        }
    }

    fun toggleDarkTheme() {
        viewModelScope.launch {
            repository.preferences.setDarkTheme(!_uiState.value.isDarkTheme)
        }
    }

    fun toggleAutoplay() {
        viewModelScope.launch {
            repository.preferences.setAutoplayEnabled(!_uiState.value.autoplayEnabled)
        }
    }

    fun toggleAdBlocker() {
        val next = !_uiState.value.adBlockerEnabled
        com.example.ui.components.YouTubeWebSupport.adBlockerEnabled = next
        viewModelScope.launch {
            repository.preferences.setAdBlockerEnabled(next)
            showSnackbar(
                if (next) "Ad & tracker blocker enabled"
                else "Ad & tracker blocker paused",
            )
        }
    }

    fun toggleBackgroundPlay() {
        val next = !_uiState.value.backgroundPlayEnabled
        viewModelScope.launch {
            repository.preferences.setBackgroundPlayEnabled(next)
            showSnackbar(if (next) "Background Play enabled" else "Background Play paused")
        }
    }

    fun toggleAutoPip() {
        val next = !_uiState.value.autoPipEnabled
        viewModelScope.launch {
            repository.preferences.setAutoPipEnabled(next)
            showSnackbar(if (next) "Auto Picture-in-Picture enabled" else "Auto Picture-in-Picture off")
        }
    }

    fun toggleSmartAutoQueue() {
        val next = !_uiState.value.smartAutoQueueEnabled
        viewModelScope.launch {
            repository.preferences.setSmartAutoQueueEnabled(next)
            if (next) syncSmartQueue(showToast = false)
            showSnackbar(if (next) "Smart Auto-Queue enabled" else "Smart Auto-Queue off")
        }
    }

    fun toggleAudioOnlyMode() {
        val next = !_uiState.value.audioOnlyMode
        _uiState.update { it.copy(audioOnlyMode = next) }
        showSnackbar(if (next) "Audio-only mode on" else "Video view restored")
    }

    fun toggleScreenLock() {
        val next = !_uiState.value.isScreenLocked
        _uiState.update { it.copy(isScreenLocked = next) }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 4.0f)
        viewModelScope.launch {
            repository.preferences.setPlaybackSpeed(clamped)
            showSnackbar("Speed set to ${if (clamped % 1f == 0f) clamped.toInt() else clamped}x")
        }
    }

    fun toggleLoopVideo() {
        val next = !_uiState.value.loopVideoEnabled
        _uiState.update { it.copy(loopVideoEnabled = next) }
        showSnackbar(if (next) "Looping video" else "Loop turned off")
    }

    fun jumpSeconds(deltaSeconds: Int) {
        _uiState.update {
            it.copy(
                seekTrigger = it.seekTrigger + 1,
                seekDeltaSeconds = deltaSeconds,
            )
        }
    }

    fun togglePlayPause() {
        _uiState.update {
            val nextPaused = !it.isPlaybackPaused
            it.copy(
                playPauseTrigger = it.playPauseTrigger + 1,
                desiredPausedCommand = nextPaused,
                isPlaybackPaused = nextPaused,
            )
        }
    }

    fun setPlaybackPaused(paused: Boolean) {
        _uiState.update {
            it.copy(
                playPauseTrigger = it.playPauseTrigger + 1,
                desiredPausedCommand = paused,
                isPlaybackPaused = paused,
            )
        }
    }

    fun syncNativePlaybackPaused(paused: Boolean) {
        _uiState.update { state ->
            val nextDesired = if (paused) true else state.desiredPausedCommand
            if (state.isPlaybackPaused == paused && state.desiredPausedCommand == nextDesired) {
                state
            } else {
                state.copy(
                    isPlaybackPaused = paused,
                    desiredPausedCommand = nextDesired,
                )
            }
        }
    }

    fun pausePlayback() {
        _uiState.update {
            it.copy(
                sleepTimerTriggerCount = it.sleepTimerTriggerCount + 1,
                desiredPausedCommand = true,
                isPlaybackPaused = true,
            )
        }
    }

    fun onVideoPlaybackEnded() {
        if (!_uiState.value.loopVideoEnabled && _uiState.value.queueVideos.isNotEmpty()) {
            playNextFromQueue()
        }
    }

    fun setAppVolumePercent(percent: Int) {
        val updated = deviceAudioSync.setVolumePercent(percent, showSystemUi = false)
        _uiState.update {
            it.copy(
                deviceVolumePercent = updated.volumePercent,
                isAudioMuted = updated.isMuted,
            )
        }
    }

    fun toggleAudioMute() {
        val updated = deviceAudioSync.toggleMute(showSystemUi = true)
        _uiState.update {
            it.copy(
                deviceVolumePercent = updated.volumePercent,
                isAudioMuted = updated.isMuted,
                snackbarMessage = if (updated.isMuted) "Sound muted" else "Sound ${updated.volumePercent}%",
            )
        }
    }

    fun onWebAudioMuteChanged(muted: Boolean) {
        val current = deviceAudioSync.readState()
        if (current.isMuted == muted) return
        val updated = deviceAudioSync.setMuted(muted, showSystemUi = false)
        _uiState.update {
            it.copy(
                deviceVolumePercent = updated.volumePercent,
                isAudioMuted = updated.isMuted,
            )
        }
    }

    fun clearCookiesAndCache() {
        com.example.ui.components.YouTubeWebSupport.clearAllCookiesAndCache(getApplication())
        showSnackbar("All tracking cookies & cache cleared")
    }

    // Account-free Local Video Queue & Smart Auto-Queue ("Play next")
    fun addToQueue(video: VideoItem) {
        _uiState.update { state ->
            if (state.queueVideos.any { it.videoId == video.videoId }) {
                state.copy(snackbarMessage = "Already in queue")
            } else {
                state.copy(
                    queueVideos = state.queueVideos + video,
                    snackbarMessage = "Added to Play next queue",
                )
            }
        }
    }

    fun syncSmartQueue(showToast: Boolean = true) {
        val candidates = (feedData.value.subscriptionsFeed + feedData.value.watchLaterVideos)
            .filter { !it.isWatched && it.videoId != _uiState.value.activeVideoId }
            .distinctBy { it.videoId }
            .take(8)
        if (candidates.isEmpty()) {
            if (showToast) showSnackbar("Subscribe or save videos to fill Smart Queue")
            return
        }
        _uiState.update { state ->
            val merged = (state.queueVideos + candidates).distinctBy { it.videoId }
            state.copy(
                queueVideos = merged,
                snackbarMessage = if (showToast) "Smart Queue updated (${merged.size} videos)" else state.snackbarMessage,
            )
        }
    }

    fun shuffleQueue() {
        _uiState.update { state ->
            state.copy(
                queueVideos = state.queueVideos.shuffled(),
                snackbarMessage = "Queue shuffled",
            )
        }
    }

    fun playQueueItem(video: VideoItem) {
        _uiState.update { state ->
            state.copy(queueVideos = state.queueVideos.filterNot { it.videoId == video.videoId })
        }
        openVideo(video)
    }

    fun removeFromQueue(videoId: String) {
        _uiState.update { state ->
            state.copy(queueVideos = state.queueVideos.filterNot { it.videoId == videoId })
        }
    }

    fun clearQueue() {
        _uiState.update { it.copy(queueVideos = emptyList(), snackbarMessage = "Queue cleared") }
    }

    fun playNextFromQueue() {
        val next = _uiState.value.queueVideos.firstOrNull() ?: return
        _uiState.update {
            it.copy(
                queueVideos = it.queueVideos.drop(1),
                isPlaybackPaused = false,
                desiredPausedCommand = false,
            )
        }
        openVideo(next)
    }

    // Account-free Sleep Timer (auto-pauses playback after selected duration)
    fun setSleepTimer(minutes: Int?) {
        sleepTimerJob?.cancel()
        if (minutes == null || minutes <= 0) {
            _uiState.update { it.copy(sleepTimerMinutes = null) }
            showSnackbar("Sleep timer turned off")
            return
        }
        _uiState.update { it.copy(sleepTimerMinutes = minutes) }
        showSnackbar("Sleep timer set for $minutes min")
        sleepTimerJob = viewModelScope.launch {
            var remaining = minutes
            while (remaining > 0) {
                delay(60_000L)
                remaining -= 1
                _uiState.update { it.copy(sleepTimerMinutes = if (remaining > 0) remaining else null) }
            }
            _uiState.update {
                it.copy(
                    sleepTimerMinutes = null,
                    sleepTimerTriggerCount = it.sleepTimerTriggerCount + 1,
                    snackbarMessage = "Sleep timer paused playback",
                )
            }
        }
    }

    // Playlists & Library
    fun openPlaylistPicker(video: VideoItem) {
        _uiState.update { it.copy(playlistPickerVideo = video) }
    }

    fun closePlaylistPicker() {
        _uiState.update { it.copy(playlistPickerVideo = null) }
    }

    fun createPlaylist(name: String, attachVideo: VideoItem? = null) {
        viewModelScope.launch {
            val id = repository.createPlaylist(name, attachVideo?.videoId)
            if (id > 0L) {
                showSnackbar("Created playlist \"$name\"")
            }
            _uiState.update { it.copy(playlistPickerVideo = null) }
        }
    }

    fun addVideoToPlaylist(playlistId: Long, video: VideoItem) {
        viewModelScope.launch {
            repository.addVideoToPlaylist(playlistId, video.videoId)
            _uiState.update { it.copy(playlistPickerVideo = null) }
            showSnackbar("Added to playlist")
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
            _uiState.update { it.copy(selectedPlaylistId = null) }
            showSnackbar("Playlist deleted")
        }
    }

    fun openPlaylistDetail(playlistId: Long?) {
        _uiState.update { it.copy(selectedPlaylistId = playlistId, selectedLibrarySection = null) }
    }

    fun openLibrarySection(section: LibrarySection?) {
        _uiState.update { it.copy(selectedLibrarySection = section, selectedPlaylistId = null) }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearWatchHistory()
            showSnackbar("Watch history cleared")
        }
    }

    fun showSnackbar(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun getFilteredSearchResults(allVideos: List<VideoItem>): List<VideoItem> {
        val q = _uiState.value.searchQuery.trim().lowercase()
        val api = _uiState.value.searchApiResults
        if (q.isEmpty()) return emptyList()
        val localMatches = allVideos.filter {
            it.title.lowercase().contains(q) ||
                it.channelTitle.lowercase().contains(q) ||
                it.category.label.lowercase().contains(q) ||
                it.description.lowercase().contains(q)
        }
        return (api + localMatches).distinctBy { it.videoId }
    }
}
