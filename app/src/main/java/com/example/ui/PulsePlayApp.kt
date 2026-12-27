package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt
import com.example.R
import com.example.media.PlaybackForegroundService
import com.example.model.AppTab
import com.example.model.HomeMode
import com.example.ui.components.CreateActionSheet
import com.example.ui.components.ExploreSheet
import com.example.ui.components.FeedTunerSheet
import com.example.ui.components.MiniPlayerBar
import com.example.ui.components.NotificationsSheet
import com.example.ui.components.PasteLinkDialog
import com.example.ui.components.PlaylistPickerDialog
import com.example.ui.components.SettingsSheet
import com.example.ui.components.YouTubeCommentsSheet
import com.example.ui.components.YouTubeWebSupport
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.ShortsScreen
import com.example.ui.screens.SubscriptionsScreen
import java.net.URLEncoder

@Composable
fun PulsePlayApp(
    viewModel: PulsePlayViewModel,
    isInPipMode: Boolean = false,
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val feedData by viewModel.feedData.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var askedNotificationPermission by remember { mutableStateOf(false) }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ -> }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeSnackbar()
    }

    val activeVideoForService = feedData.activeVideo
    val isPlayerOverlayForService = activeVideoForService != null && (uiState.isPlayerExpanded || isInPipMode)
    val canKeepAudioForService = activeVideoForService != null &&
        !uiState.isPlayerExpanded &&
        !isInPipMode &&
        uiState.backgroundPlayEnabled &&
        uiState.selectedTab != AppTab.SHORTS
    val isPlayerMountedForService = isPlayerOverlayForService || canKeepAudioForService

    val shouldRunForegroundService = activeVideoForService != null &&
        (isInPipMode || (uiState.backgroundPlayEnabled && isPlayerMountedForService))

    LaunchedEffect(
        activeVideoForService?.videoId,
        activeVideoForService?.title,
        activeVideoForService?.thumbnailUrl,
        uiState.backgroundPlayEnabled,
        uiState.isPlaybackPaused,
        isPlayerMountedForService,
        isInPipMode,
    ) {
        if (shouldRunForegroundService && activeVideoForService != null) {
            val hasNotifPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
            if (!hasNotifPerm && !askedNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                askedNotificationPermission = true
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            PlaybackForegroundService.startOrUpdate(
                context = context,
                title = activeVideoForService.title.ifBlank { "YouTube Video" },
                channelTitle = activeVideoForService.channelTitle,
                artworkUrl = activeVideoForService.thumbnailUrl,
                isPaused = uiState.isPlaybackPaused,
            )
        } else {
            PlaybackForegroundService.stop(context)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            PlaybackForegroundService.stop(context)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        val isExpandedScreen = maxWidth >= 600.dp
        val activeVideo = feedData.activeVideo
        val isPlayerOverlayVisible = activeVideo != null && uiState.isPlayerExpanded && !isInPipMode
        val isInAppMiniPip = activeVideo != null &&
            !uiState.isPlayerExpanded &&
            !isInPipMode &&
            !uiState.audioOnlyMode &&
            uiState.selectedTab != AppTab.SHORTS
        val showAudioMiniBar = activeVideo != null &&
            !uiState.isPlayerExpanded &&
            !isInPipMode &&
            !isInAppMiniPip
        val canKeepMinimizedWatchAudio = activeVideo != null &&
            !uiState.isPlayerExpanded &&
            !isInPipMode &&
            uiState.backgroundPlayEnabled &&
            uiState.selectedTab != AppTab.SHORTS
        val isPlayerWebOccluded = !isPlayerOverlayVisible &&
            !isInPipMode &&
            !isInAppMiniPip &&
            !(uiState.audioOnlyMode && uiState.backgroundPlayEnabled && uiState.selectedTab != AppTab.SHORTS)
        val isHomeOrShortsOccluded = isPlayerOverlayVisible || isInPipMode || uiState.isSearchOpen || uiState.commentsVideo != null

        BackHandler(
            enabled = !uiState.isSearchOpen &&
                !isPlayerOverlayVisible &&
                uiState.commentsVideo == null &&
                uiState.selectedLibrarySection == null &&
                uiState.selectedPlaylistId == null &&
                !uiState.isExploreOpen &&
                !uiState.isCreateOpen &&
                !uiState.isNotificationsOpen &&
                !uiState.isSettingsOpen &&
                !uiState.isLinkDialogOpen &&
                !uiState.isFeedTunerOpen &&
                uiState.playlistPickerVideo == null &&
                !uiState.isCreatePlaylistDialogOpen &&
                (uiState.selectedTab != AppTab.HOME ||
                    uiState.selectedCategory != com.example.model.VideoCategory.FOR_YOU ||
                    uiState.selectedSubChannelId != null),
        ) {
            viewModel.navigateBackInApp()
        }

        Row(modifier = Modifier.fillMaxSize()) {
            if (isExpandedScreen && !isInPipMode) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxHeight()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .windowInsetsPadding(WindowInsets.navigationBars),
                ) {
                    Spacer(modifier = Modifier.weight(0.15f))
                    AppTab.entries.forEach { tab ->
                        val selected = uiState.selectedTab == tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { viewModel.selectTab(tab) },
                            icon = {
                                YtTabIcon(
                                    tab = tab,
                                    selected = selected,
                                    showDot = tab == AppTab.SUBS && feedData.hasAnyNewSubVideo,
                                )
                            },
                            label = { Text(tab.label, maxLines = 1) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onBackground,
                                selectedTextColor = MaterialTheme.colorScheme.onBackground,
                                indicatorColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            modifier = Modifier.testTag("nav_rail_${tab.name.lowercase()}"),
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    if (uiState.selectedTab != AppTab.SHORTS && !isInPipMode) {
                        YouTubeTopBar(
                            notificationCount = feedData.subscriptionsFeed.size.coerceAtMost(9),
                            onOpenLink = { viewModel.setLinkDialogOpen(true) },
                            onOpenNotifications = { viewModel.setNotificationsOpen(true) },
                            onOpenSearch = viewModel::openSearch,
                            onTapBrand = {
                                viewModel.selectTab(AppTab.HOME)
                                viewModel.selectCategory(com.example.model.VideoCategory.FOR_YOU)
                            },
                        )
                    }
                },
                bottomBar = {
                    if (!isInPipMode) {
                        val isShortsTab = uiState.selectedTab == AppTab.SHORTS
                        val bottomContainerColor = if (isShortsTab) Color(0xFF0F0F0F) else MaterialTheme.colorScheme.surface
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(bottomContainerColor)
                                .then(
                                    if (isExpandedScreen && ((activeVideo != null && !uiState.isPlayerExpanded) || uiState.isIncognito)) {
                                        Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                                    } else {
                                        Modifier
                                    },
                                ),
                        ) {
                            if (uiState.isIncognito) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color(0xFF212121))
                                        .clickable { viewModel.toggleIncognito() }
                                        .padding(horizontal = 14.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    Icon(
                                        Icons.Outlined.VisibilityOff,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "You're incognito · Tap to turn off",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                    )
                                }
                            }
                            if (showAudioMiniBar) {
                                MiniPlayerBar(
                                    video = activeVideo!!,
                                    onExpand = viewModel::expandPlayer,
                                    onClose = viewModel::closePlayer,
                                    isPaused = if (canKeepMinimizedWatchAudio) uiState.isPlaybackPaused else true,
                                    backgroundPlayActive = canKeepMinimizedWatchAudio && !uiState.isPlaybackPaused,
                                    hasNextInQueue = uiState.queueVideos.isNotEmpty(),
                                    onTogglePlayPause = {
                                        if (canKeepMinimizedWatchAudio) {
                                            viewModel.togglePlayPause()
                                        } else {
                                            viewModel.expandPlayer()
                                        }
                                    },
                                    onPlayNext = viewModel::playNextFromQueue,
                                )
                            }
                            if (!isExpandedScreen) {
                                YouTubeBottomBar(
                                    selectedTab = uiState.selectedTab,
                                    isDarkOverride = isShortsTab,
                                    hasNewSubVideos = feedData.hasAnyNewSubVideo,
                                    onSelectTab = viewModel::selectTab,
                                    onTapCreate = { viewModel.setCreateOpen(true) },
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .then(
                            if (uiState.selectedTab == AppTab.SHORTS) {
                                Modifier.windowInsetsPadding(WindowInsets.statusBars)
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    when (uiState.selectedTab) {
                        AppTab.HOME -> HomeScreen(
                            feedState = feedData.homeFeed,
                            homeMode = uiState.homeMode,
                            selectedCategory = uiState.selectedCategory,
                            isRefreshing = uiState.isRefreshing,
                            isExpandedScreen = isExpandedScreen,
                            shortsPreview = feedData.shortsFeed,
                            watchedCount = feedData.watchHistoryVideos.size,
                            subscribedChannels = feedData.subscribedChannels,
                            trendingTopics = feedData.trendingTopics,
                            youtubeWebUrl = uiState.youtubeTargetUrl,
                            onConsumeWebUrl = viewModel::consumeYouTubeTargetUrl,
                            onToggleHomeMode = viewModel::setHomeMode,
                            onOpenExplore = { viewModel.setExploreOpen(true) },
                            onOpenSearch = viewModel::openSearch,
                            onSelectTrendingTopic = viewModel::openTrendingTopic,
                            onOpenSubscribedChannel = { channelId ->
                                viewModel.selectSubChannel(channelId)
                                viewModel.selectTab(AppTab.SUBS)
                            },
                            onSelectCategory = viewModel::selectCategory,
                            onRefresh = { viewModel.refreshFeeds(isManual = true) },
                            onPlayVideo = viewModel::openVideo,
                            onOpenShort = { viewModel.selectTab(AppTab.SHORTS) },
                            onToggleLike = viewModel::toggleLike,
                            onToggleSave = viewModel::toggleSaveLater,
                            onAddToPlaylist = viewModel::openPlaylistPicker,
                            onDismissVideo = viewModel::dismissVideo,
                            onImportWebVideo = viewModel::importAndPlayLink,
                            onWatchVideoId = viewModel::openVideoById,
                            onOpenShortById = viewModel::openShortById,
                            onAddToQueue = viewModel::addToQueue,
                            onOpenVideoChannel = viewModel::openChannelForVideo,
                            scrollToTopTrigger = uiState.homeScrollToTopTrigger,
                            onScrollToTopHandled = viewModel::onHomeScrollToTopHandled,
                            isWebOccluded = isHomeOrShortsOccluded,
                        )

                        AppTab.SHORTS -> ShortsScreen(
                            videos = feedData.shortsFeed,
                            onToggleLike = viewModel::toggleLike,
                            onToggleSave = viewModel::toggleSaveLater,
                            onToggleSubscribe = viewModel::toggleSubscribe,
                            onOpenComments = viewModel::openComments,
                            onOpenFullPlayer = viewModel::openVideo,
                            onOpenInYouTubeWeb = { v ->
                                viewModel.openOriginalYouTube("https://m.youtube.com/shorts/${v.videoId}")
                            },
                            requestedShortsUrl = uiState.shortsTargetUrl,
                            onConsumeShortsUrl = viewModel::consumeShortsTargetUrl,
                            onOpenShortIdInPlayer = viewModel::openVideoById,
                            onSaveShortId = viewModel::saveShortById,
                            isAudioMuted = uiState.isAudioMuted,
                            onToggleMute = viewModel::toggleAudioMute,
                            onWebAudioMuteChanged = viewModel::onWebAudioMuteChanged,
                            isWebOccluded = isHomeOrShortsOccluded,
                        )

                        AppTab.SUBS -> SubscriptionsScreen(
                            subscribedChannels = feedData.subscribedChannels,
                            selectedChannelId = uiState.selectedSubChannelId,
                            selectedFilter = uiState.selectedSubFilter,
                            feedVideos = feedData.subscriptionsFeed,
                            isRefreshing = uiState.isRefreshing,
                            onRefresh = { viewModel.refreshFeeds(isManual = true) },
                            onSelectChannelFilter = viewModel::selectSubChannel,
                            onSelectSubFilter = viewModel::selectSubFilter,
                            onToggleSubscribeChannel = viewModel::toggleSubscribeChannel,
                            onSubscribeByInput = viewModel::subscribeChannelByInput,
                            onOpenChannelPage = viewModel::openChannelOnYouTube,
                            onBrowseHome = { viewModel.selectTab(AppTab.HOME) },
                            onPlayVideo = viewModel::openVideo,
                            onToggleLike = viewModel::toggleLike,
                            onToggleSave = viewModel::toggleSaveLater,
                            onAddToPlaylist = viewModel::openPlaylistPicker,
                            onDismissVideo = viewModel::dismissVideo,
                            onAddToQueue = viewModel::addToQueue,
                            onOpenVideoChannel = viewModel::openChannelForVideo,
                            scrollToTopTrigger = uiState.subsScrollToTopTrigger,
                        )

                        AppTab.YOU -> LibraryScreen(
                            stats = feedData.userStats,
                            watchHistory = feedData.watchHistoryVideos,
                            likedVideos = feedData.likedVideos,
                            watchLaterVideos = feedData.watchLaterVideos,
                            playlists = feedData.playlists,
                            playlistVideosMap = feedData.playlistVideosMap,
                            selectedSection = uiState.selectedLibrarySection,
                            selectedPlaylistId = uiState.selectedPlaylistId,
                            isIncognito = uiState.isIncognito,
                            sessionMinutes = uiState.sessionMinutes,
                            backgroundPlayEnabled = uiState.backgroundPlayEnabled,
                            autoPipEnabled = uiState.autoPipEnabled,
                            adBlockerEnabled = uiState.adBlockerEnabled,
                            onOpenSection = viewModel::openLibrarySection,
                            onOpenPlaylist = viewModel::openPlaylistDetail,
                            onCreatePlaylist = { name -> viewModel.createPlaylist(name, null) },
                            onDeletePlaylist = viewModel::deletePlaylist,
                            onClearHistory = viewModel::clearHistory,
                            onPlayVideo = viewModel::openVideo,
                            onOpenFeedTuner = { viewModel.setFeedTunerOpen(true) },
                            onToggleIncognito = viewModel::toggleIncognito,
                            onOpenYouTubeWeb = { viewModel.setSettingsOpen(true) },
                            onSignInToYouTube = { viewModel.showSnackbar("No sign-in needed — all data stays on your device") },
                            onOpenSettings = { viewModel.setSettingsOpen(true) },
                            onSyncSmartQueue = { viewModel.syncSmartQueue(showToast = true) },
                        )
                    }
                }
            }
        }

        // Full-Screen Search Overlay (strict single-WebView lifecycle without overlapping exit frames)
        if (uiState.isSearchOpen && !isInPipMode) {
            SearchScreen(
                query = uiState.searchQuery,
                isSearching = uiState.isSearching,
                hasGlobalApiKey = uiState.hasGlobalApiKey,
                searchHistory = feedData.searchHistory,
                suggestions = uiState.searchSuggestions,
                results = viewModel.getFilteredSearchResults(feedData.allVideos),
                onQueryChange = viewModel::updateSearchQuery,
                onSubmit = viewModel::submitSearch,
                onPlayLink = viewModel::importAndPlayLink,
                onDeleteHistoryItem = viewModel::deleteSearchHistoryItem,
                onSelectVideo = viewModel::openVideo,
                onOpenInOriginalYouTube = { queryText ->
                    val encoded = URLEncoder.encode(queryText.trim(), "UTF-8")
                    viewModel.openOriginalYouTube("https://m.youtube.com/results?search_query=$encoded")
                },
                onClose = viewModel::closeSearch,
                onWatchVideoId = viewModel::openVideoById,
                onOpenShortById = viewModel::openShortById,
                onShowMessage = viewModel::showSnackbar,
                isWebOccluded = isPlayerOverlayVisible,
            )
        }

        // Unified Watch Player: Full-screen Watch, Draggable In-App Floating PiP, System Home PiP, or Audio-Only container
        activeVideo?.let { video ->
            val density = LocalDensity.current
            val pipWidthDp = if (isExpandedScreen) 268.dp else 224.dp
            val pipHeightDp = pipWidthDp * 9f / 16f
            val edgePaddingPx = with(density) { 12.dp.toPx() }
            val topClearancePx = WindowInsets.statusBars.getTop(density).toFloat() + with(density) { 12.dp.toPx() }
            val bottomClearancePx = WindowInsets.navigationBars.getBottom(density).toFloat() +
                with(density) { (if (isExpandedScreen) 20.dp else 70.dp).toPx() }
            val pipWidthPx = with(density) { pipWidthDp.toPx() }
            val pipHeightPx = with(density) { pipHeightDp.toPx() }
            val maxOffsetX = (constraints.maxWidth.toFloat() - pipWidthPx - edgePaddingPx).coerceAtLeast(edgePaddingPx)
            val maxOffsetY = (constraints.maxHeight.toFloat() - pipHeightPx - bottomClearancePx).coerceAtLeast(topClearancePx)
            var pipOffsetX by remember(maxOffsetX) { mutableFloatStateOf(maxOffsetX) }
            var pipOffsetY by remember(maxOffsetY) { mutableFloatStateOf(maxOffsetY) }
            LaunchedEffect(maxOffsetX, maxOffsetY, topClearancePx) {
                pipOffsetX = pipOffsetX.coerceIn(edgePaddingPx, maxOffsetX)
                pipOffsetY = pipOffsetY.coerceIn(topClearancePx, maxOffsetY)
            }

            val playerContainerModifier = when {
                isPlayerOverlayVisible || isInPipMode -> Modifier.fillMaxSize()
                isInAppMiniPip -> Modifier
                    .offset { IntOffset(pipOffsetX.roundToInt(), pipOffsetY.roundToInt()) }
                    .width(pipWidthDp)
                    .height(pipHeightDp)
                    .background(Color.Black)
                    .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)))
                    .pointerInput(maxOffsetX, maxOffsetY, topClearancePx) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            pipOffsetX = (pipOffsetX + dragAmount.x).coerceIn(edgePaddingPx, maxOffsetX)
                            pipOffsetY = (pipOffsetY + dragAmount.y).coerceIn(topClearancePx, maxOffsetY)
                        }
                    }
                    .testTag("inapp_floating_pip_window")
                else -> Modifier.size(1.dp).alpha(0f)
            }

            Box(
                modifier = playerContainerModifier.background(if (isInAppMiniPip || isInPipMode) Color.Black else Color(0xFF0F0F0F)),
            ) {
                PlayerScreen(
                    video = video,
                    upNextVideos = feedData.upNextVideos,
                    autoplay = uiState.autoplayEnabled,
                    onMinimize = viewModel::minimizePlayer,
                    onClose = viewModel::closePlayer,
                    onSelectVideo = viewModel::openVideo,
                    onToggleLike = viewModel::toggleLike,
                    onToggleSave = viewModel::toggleSaveLater,
                    onToggleSubscribe = viewModel::toggleSubscribe,
                    onAddToPlaylist = viewModel::openPlaylistPicker,
                    onOpenComments = viewModel::openComments,
                    onOpenInYouTubeWeb = { v -> viewModel.openVideo(v) },
                    onSignInToYouTube = {
                        viewModel.showSnackbar("No sign-in needed — all data stays on your device")
                    },
                    onWatchVideoIdChanged = viewModel::switchActiveWatchVideoId,
                    onOpenShortById = viewModel::openShortById,
                    queueVideos = uiState.queueVideos,
                    sleepTimerMinutes = uiState.sleepTimerMinutes,
                    sleepTimerTriggerCount = uiState.sleepTimerTriggerCount,
                    onSetSleepTimer = viewModel::setSleepTimer,
                    onAddToQueue = viewModel::addToQueue,
                    onRemoveFromQueue = viewModel::removeFromQueue,
                    onPlayNextFromQueue = viewModel::playNextFromQueue,
                    onClearQueue = viewModel::clearQueue,
                    isInPipMode = isInPipMode,
                    isInAppMiniPip = isInAppMiniPip,
                    isWebOccluded = isPlayerWebOccluded,
                    isExpanded = isPlayerOverlayVisible,
                    backgroundPlayEnabled = uiState.backgroundPlayEnabled,
                    autoPipEnabled = uiState.autoPipEnabled,
                    audioOnlyMode = uiState.audioOnlyMode,
                    isScreenLocked = uiState.isScreenLocked,
                    playbackSpeed = uiState.playbackSpeed,
                    loopVideoEnabled = uiState.loopVideoEnabled,
                    isPlaybackPaused = uiState.isPlaybackPaused,
                    seekTrigger = uiState.seekTrigger,
                    seekDeltaSeconds = uiState.seekDeltaSeconds,
                    playPauseTrigger = uiState.playPauseTrigger,
                    desiredPausedCommand = uiState.desiredPausedCommand,
                    resumeAtSeconds = uiState.activeResumeAtSeconds,
                    deviceVolumePercent = uiState.deviceVolumePercent,
                    isAudioMuted = uiState.isAudioMuted,
                    onToggleBackgroundPlay = viewModel::toggleBackgroundPlay,
                    onToggleAudioOnly = viewModel::toggleAudioOnlyMode,
                    onToggleScreenLock = viewModel::toggleScreenLock,
                    onSelectPlaybackSpeed = viewModel::setPlaybackSpeed,
                    onToggleLoopVideo = viewModel::toggleLoopVideo,
                    onJumpSeconds = viewModel::jumpSeconds,
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onNativePlaybackStateChanged = viewModel::syncNativePlaybackPaused,
                    onPlaybackProgress = viewModel::onVideoProgress,
                    onRestartVideo = viewModel::restartActiveVideo,
                    onSetVolumePercent = viewModel::setAppVolumePercent,
                    onToggleMute = viewModel::toggleAudioMute,
                    onWebAudioMuteChanged = viewModel::onWebAudioMuteChanged,
                    onShuffleQueue = viewModel::shuffleQueue,
                    onPlayQueueItem = viewModel::playQueueItem,
                    onSyncSmartQueue = { viewModel.syncSmartQueue(showToast = true) },
                    onVideoEnded = viewModel::onVideoPlaybackEnded,
                    onExpandFromPip = viewModel::expandPlayer,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // Sheets & Dialogs
        if (uiState.isExploreOpen) {
            ExploreSheet(
                onSelectCategory = viewModel::selectCategory,
                onOpenYouTubeWebUrl = { url -> viewModel.openOriginalYouTube(url) },
                onDismiss = { viewModel.setExploreOpen(false) },
            )
        }

        if (uiState.isCreateOpen) {
            CreateActionSheet(
                onPasteLink = { viewModel.setLinkDialogOpen(true) },
                onCreatePlaylist = {
                    viewModel.setCreatePlaylistDialogOpen(true)
                },
                onOpenSearch = viewModel::openSearch,
                onOpenYouTubeStudioWeb = { viewModel.openOriginalYouTube("https://m.youtube.com/") },
                onDismiss = { viewModel.setCreateOpen(false) },
            )
        }

        if (uiState.isNotificationsOpen) {
            NotificationsSheet(
                items = feedData.subscriptionsFeed,
                onSelectVideo = viewModel::openVideo,
                onDismiss = { viewModel.setNotificationsOpen(false) },
            )
        }

        if (uiState.isSettingsOpen) {
            SettingsSheet(
                isDarkTheme = uiState.isDarkTheme,
                autoplayEnabled = uiState.autoplayEnabled,
                isIncognito = uiState.isIncognito,
                adBlockerEnabled = uiState.adBlockerEnabled,
                totalBlockedCount = uiState.totalBlockedCount,
                sleepTimerMinutes = uiState.sleepTimerMinutes,
                sessionMinutes = uiState.sessionMinutes,
                backgroundPlayEnabled = uiState.backgroundPlayEnabled,
                autoPipEnabled = uiState.autoPipEnabled,
                smartAutoQueueEnabled = uiState.smartAutoQueueEnabled,
                onToggleDarkTheme = viewModel::toggleDarkTheme,
                onToggleAutoplay = viewModel::toggleAutoplay,
                onToggleIncognito = viewModel::toggleIncognito,
                onToggleAdBlocker = viewModel::toggleAdBlocker,
                onToggleBackgroundPlay = viewModel::toggleBackgroundPlay,
                onToggleAutoPip = viewModel::toggleAutoPip,
                onToggleSmartAutoQueue = viewModel::toggleSmartAutoQueue,
                onClearCookies = viewModel::clearCookiesAndCache,
                onOpenFeedTuner = { viewModel.setFeedTunerOpen(true) },
                onOpenYouTubeWeb = { viewModel.setSettingsOpen(false) },
                onClearHistory = viewModel::clearHistory,
                onDismiss = { viewModel.setSettingsOpen(false) },
            )
        }

        if (uiState.isFeedTunerOpen) {
            FeedTunerSheet(
                interests = feedData.interestTuning,
                onBoostCategory = viewModel::boostCategory,
                onToggleMuteCategory = viewModel::toggleMuteCategory,
                onReset = viewModel::resetRecommendations,
                onDismiss = { viewModel.setFeedTunerOpen(false) },
            )
        }

        uiState.commentsVideo?.let { video ->
            YouTubeCommentsSheet(
                video = video,
                onDismiss = viewModel::closeComments,
            )
        }

        uiState.playlistPickerVideo?.let { video ->
            PlaylistPickerDialog(
                video = video,
                playlists = feedData.playlists,
                onAddToPlaylist = viewModel::addVideoToPlaylist,
                onCreateAndAdd = viewModel::createPlaylist,
                onDismiss = viewModel::closePlaylistPicker,
            )
        }

        if (uiState.isLinkDialogOpen) {
            PasteLinkDialog(
                onPlayLink = viewModel::importAndPlayLink,
                onDismiss = { viewModel.setLinkDialogOpen(false) },
            )
        }

        if (uiState.isCreatePlaylistDialogOpen) {
            var playlistName by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { viewModel.setCreatePlaylistDialogOpen(false) },
                title = { Text("New playlist") },
                text = {
                    OutlinedTextField(
                        value = playlistName,
                        onValueChange = { playlistName = it },
                        singleLine = true,
                        label = { Text("Playlist title") },
                        placeholder = { Text("Watch next, Music, Coding…") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("create_playlist_name_input"),
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val trimmed = playlistName.trim()
                            if (trimmed.isNotEmpty()) {
                                viewModel.createPlaylist(trimmed, null)
                                viewModel.setCreatePlaylistDialogOpen(false)
                                viewModel.selectTab(AppTab.YOU)
                            }
                        },
                        enabled = playlistName.isNotBlank(),
                        modifier = Modifier.testTag("create_playlist_confirm_button"),
                    ) {
                        Text("Create")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.setCreatePlaylistDialogOpen(false) }) {
                        Text("Cancel")
                    }
                },
            )
        }
    }
}

@Composable
private fun YouTubeTopBar(
    notificationCount: Int,
    onOpenLink: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenSearch: () -> Unit,
    onTapBrand: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onTapBrand)
                    .padding(end = 6.dp, top = 4.dp, bottom = 4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(30.dp)
                        .height(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.cd_brand_logo),
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.6).sp,
                        fontSize = 20.sp,
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box {
                    IconButton(
                        onClick = onOpenNotifications,
                        modifier = Modifier.testTag("topbar_notifications_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Notifications,
                            contentDescription = "Notifications",
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    if (notificationCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 8.dp, end = 7.dp)
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = notificationCount.toString(),
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onOpenSearch,
                    modifier = Modifier.testTag("topbar_search_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = stringResource(R.string.search_action),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
        }
    }
}

@Composable
private fun YouTubeBottomBar(
    selectedTab: AppTab,
    isDarkOverride: Boolean = false,
    hasNewSubVideos: Boolean = false,
    onSelectTab: (AppTab) -> Unit,
    onTapCreate: () -> Unit,
) {
    val bgColor = if (isDarkOverride) Color(0xFF0F0F0F) else MaterialTheme.colorScheme.surface
    val selectedColor = if (isDarkOverride) Color.White else MaterialTheme.colorScheme.onBackground
    val unselectedColor = if (isDarkOverride) Color.White.copy(alpha = 0.68f) else MaterialTheme.colorScheme.onSurfaceVariant
    val dividerColor = if (isDarkOverride) Color.White.copy(alpha = 0.14f) else MaterialTheme.colorScheme.outlineVariant

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(bgColor)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        HorizontalDivider(color = dividerColor, thickness = 0.5.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceAround,
        ) {
            YtBottomNavItem(
                tab = AppTab.HOME,
                selected = selectedTab == AppTab.HOME,
                selectedColor = selectedColor,
                unselectedColor = unselectedColor,
                onClick = { onSelectTab(AppTab.HOME) },
                modifier = Modifier.weight(1f),
            )
            YtBottomNavItem(
                tab = AppTab.SHORTS,
                selected = selectedTab == AppTab.SHORTS,
                selectedColor = selectedColor,
                unselectedColor = unselectedColor,
                onClick = { onSelectTab(AppTab.SHORTS) },
                modifier = Modifier.weight(1f),
            )
            // Authentic center circular '+' Create button
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(onClick = onTapCreate)
                    .testTag("nav_create_button"),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, selectedColor, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Create",
                        tint = selectedColor,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            YtBottomNavItem(
                tab = AppTab.SUBS,
                selected = selectedTab == AppTab.SUBS,
                selectedColor = selectedColor,
                unselectedColor = unselectedColor,
                showDot = hasNewSubVideos,
                onClick = { onSelectTab(AppTab.SUBS) },
                modifier = Modifier.weight(1f),
            )
            YtBottomNavItem(
                tab = AppTab.YOU,
                selected = selectedTab == AppTab.YOU,
                selectedColor = selectedColor,
                unselectedColor = unselectedColor,
                onClick = { onSelectTab(AppTab.YOU) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun YtBottomNavItem(
    tab: AppTab,
    selected: Boolean,
    selectedColor: Color,
    unselectedColor: Color,
    showDot: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = if (selected) selectedColor else unselectedColor

    Column(
        modifier = modifier
            .fillMaxHeight()
            .clickable(onClick = onClick)
            .testTag("nav_tab_${tab.name.lowercase()}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        YtTabIcon(tab = tab, selected = selected, tint = color, showDot = showDot)
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = tab.label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                fontSize = 10.sp,
            ),
            color = color,
            maxLines = 1,
        )
    }
}

@Composable
private fun YtTabIcon(
    tab: AppTab,
    selected: Boolean,
    tint: Color = MaterialTheme.colorScheme.onBackground,
    showDot: Boolean = false,
) {
    val icon = when (tab) {
        AppTab.HOME -> if (selected) Icons.Rounded.Home else Icons.Outlined.Home
        AppTab.SHORTS -> Icons.Rounded.Bolt
        AppTab.SUBS -> if (selected) Icons.Rounded.Subscriptions else Icons.Outlined.Subscriptions
        AppTab.YOU -> if (selected) Icons.Rounded.Person else Icons.Outlined.Person
    }
    Box {
        Icon(
            imageVector = icon,
            contentDescription = tab.label,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
        if (showDot) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .align(Alignment.TopEnd)
                    .offset(x = 2.dp, y = (-1).dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .testTag("nav_subs_unread_dot"),
            )
        }
    }
}
