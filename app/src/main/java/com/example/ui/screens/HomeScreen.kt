package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.DoNotDisturbOn
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.QueuePlayNext
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.CircleShape
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.FormatUtils
import com.example.model.ChannelInfo
import com.example.model.FeedUiState
import com.example.model.HomeMode
import com.example.model.VideoCategory
import com.example.model.VideoItem
import com.example.ui.components.ChannelAvatar
import com.example.ui.components.ShimmerVideoPlaceholder
import com.example.ui.components.YouTubeWebSupport

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    feedState: FeedUiState,
    homeMode: HomeMode,
    selectedCategory: VideoCategory,
    isRefreshing: Boolean,
    isExpandedScreen: Boolean,
    shortsPreview: List<VideoItem>,
    watchedCount: Int = 0,
    subscribedChannels: List<ChannelInfo> = emptyList(),
    trendingTopics: List<String> = emptyList(),
    youtubeWebUrl: String?,
    onConsumeWebUrl: () -> Unit,
    onToggleHomeMode: (HomeMode) -> Unit,
    onOpenExplore: () -> Unit,
    onOpenSearch: () -> Unit = {},
    onSelectTrendingTopic: (String) -> Unit = {},
    onOpenSubscribedChannel: (String) -> Unit = {},
    onSelectCategory: (VideoCategory) -> Unit,
    onRefresh: () -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onOpenShort: (VideoItem) -> Unit,
    onToggleLike: (VideoItem) -> Unit,
    onToggleSave: (VideoItem) -> Unit,
    onAddToPlaylist: (VideoItem) -> Unit,
    onDismissVideo: (VideoItem) -> Unit,
    onImportWebVideo: (String) -> Unit,
    onWatchVideoId: (String) -> Unit = {},
    onOpenShortById: (String?) -> Unit = {},
    onAddToQueue: (VideoItem) -> Unit = {},
    onOpenVideoChannel: (VideoItem) -> Unit = {},
    scrollToTopTrigger: Int = 0,
    onScrollToTopHandled: (shouldRefresh: Boolean) -> Unit = {},
    isWebOccluded: Boolean = false,
    modifier: Modifier = Modifier,
) {
    var lastHomeUrl by remember {
        mutableStateOf(YouTubeWebSupport.topicUrlFor(selectedCategory))
    }
    val gridState = rememberLazyGridState()
    val coroutineScope = rememberCoroutineScope()
    val showScrollToTop by remember {
        derivedStateOf {
            gridState.firstVisibleItemIndex >= 2
        }
    }
    LaunchedEffect(scrollToTopTrigger) {
        if (scrollToTopTrigger > 0 && homeMode == HomeMode.APP_FEED) {
            val alreadyNearTop = gridState.firstVisibleItemIndex == 0 &&
                gridState.firstVisibleItemScrollOffset < 80
            if (!alreadyNearTop) {
                gridState.animateScrollToItem(0)
                onScrollToTopHandled(false)
            } else {
                onScrollToTopHandled(true)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Horizontal filter chip strip: For You (Personalized Watch History + Subscriptions) & Live Topic Pages
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 6.dp),
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item(key = "home_explore", contentType = "explore_chip") {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenExplore)
                        .testTag("home_explore_chip"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Explore,
                            contentDescription = "Explore",
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            items(
                items = VideoCategory.entries,
                key = { it.name },
                contentType = { "category_chip" },
            ) { category ->
                val selected = category == selectedCategory
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (selected) MaterialTheme.colorScheme.onBackground
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            onSelectCategory(category)
                        }
                        .testTag("category_chip_${category.name.lowercase()}"),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = category.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = if (selected) MaterialTheme.colorScheme.background
                            else MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)

        if (homeMode == HomeMode.APP_FEED) {
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("personalized_home_feed"),
            ) {
                when (feedState) {
                    is FeedUiState.Loading -> {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = if (isExpandedScreen) 310.dp else 360.dp),
                            contentPadding = PaddingValues(top = 12.dp, bottom = 112.dp, start = 12.dp, end = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(4) {
                                ShimmerVideoPlaceholder()
                            }
                        }
                    }

                    is FeedUiState.Error -> {
                        EmptyOrErrorYtFeed(
                            title = "Could not load your feed",
                            body = feedState.message,
                            primaryLabel = "Search YouTube",
                            onPrimary = onOpenSearch,
                            secondaryLabel = "Retry",
                            onSecondary = onRefresh,
                        )
                    }

                    is FeedUiState.Success -> {
                        val videos = feedState.videos
                        if (videos.isEmpty()) {
                            EmptyOrErrorYtFeed(
                                title = "Build your For You feed",
                                body = "Watch a video or subscribe to channels in PulsePlay — your personalized Home feed will update live.",
                                primaryLabel = "Search videos",
                                onPrimary = onOpenSearch,
                                secondaryLabel = "Refresh",
                                onSecondary = onRefresh,
                            )
                        } else {
                            val topBatch = remember(videos) { videos.take(3) }
                            val remainingBatch = remember(videos) { videos.drop(3) }

                            Box(modifier = Modifier.fillMaxSize()) {
                                LazyVerticalGrid(
                                    state = gridState,
                                    columns = GridCells.Adaptive(minSize = if (isExpandedScreen) 310.dp else 360.dp),
                                    contentPadding = PaddingValues(bottom = 116.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(20.dp),
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    item(
                                        key = "home_discovery_header",
                                        span = { GridItemSpan(maxLineSpan) },
                                        contentType = "discovery_header",
                                    ) {
                                        HomeDiscoveryHeader(
                                            subscribedChannels = subscribedChannels,
                                            trendingTopics = trendingTopics,
                                            isRefreshing = isRefreshing,
                                            onRefresh = onRefresh,
                                            onSwitchToWeb = { onToggleHomeMode(HomeMode.YOUTUBE_WEB) },
                                            onOpenSubscribedChannel = onOpenSubscribedChannel,
                                            onSelectTrendingTopic = onSelectTrendingTopic,
                                        )
                                    }

                                    items(
                                        items = topBatch,
                                        key = { it.videoId },
                                        contentType = { "video_card" },
                                    ) { video ->
                                        YouTubeStyleVideoCard(
                                            video = video,
                                            onPlay = { onPlayVideo(video) },
                                            onToggleLike = { onToggleLike(video) },
                                            onToggleSave = { onToggleSave(video) },
                                            onAddToPlaylist = { onAddToPlaylist(video) },
                                            onAddToQueue = { onAddToQueue(video) },
                                            onDismiss = { onDismissVideo(video) },
                                            onOpenChannel = { onOpenVideoChannel(video) },
                                        )
                                    }

                                    if (shortsPreview.isNotEmpty()) {
                                        item(
                                            key = "home_shorts_shelf",
                                            span = { GridItemSpan(maxLineSpan) },
                                            contentType = "shorts_shelf",
                                        ) {
                                            YouTubeShortsShelf(
                                                shorts = shortsPreview.take(10),
                                                onSelectShort = { item ->
                                                    onOpenShortById(item.videoId)
                                                },
                                                onViewAll = {
                                                    shortsPreview.firstOrNull()?.let(onOpenShort)
                                                },
                                            )
                                        }
                                    }

                                    items(
                                        items = remainingBatch,
                                        key = { it.videoId },
                                        contentType = { "video_card" },
                                    ) { video ->
                                        YouTubeStyleVideoCard(
                                            video = video,
                                            onPlay = { onPlayVideo(video) },
                                            onToggleLike = { onToggleLike(video) },
                                            onToggleSave = { onToggleSave(video) },
                                            onAddToPlaylist = { onAddToPlaylist(video) },
                                            onAddToQueue = { onAddToQueue(video) },
                                            onDismiss = { onDismissVideo(video) },
                                            onOpenChannel = { onOpenVideoChannel(video) },
                                        )
                                    }
                                }

                                if (showScrollToTop) {
                                    Surface(
                                        onClick = {
                                            coroutineScope.launch { gridState.animateScrollToItem(0) }
                                        },
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.92f),
                                        contentColor = MaterialTheme.colorScheme.background,
                                        shadowElevation = 6.dp,
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .padding(top = 10.dp)
                                            .minimumInteractiveComponentSize()
                                            .testTag("home_scroll_to_top_pill"),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.KeyboardArrowUp,
                                                contentDescription = "Back to top",
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Text(
                                                text = "Top",
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                ),
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Single active WebView discipline: unmount heavy WebView when occluded by Player/Search
            if (!isWebOccluded) {
                val incomingUrl = youtubeWebUrl?.takeIf { it.isNotBlank() }
                LaunchedEffect(incomingUrl) {
                    if (incomingUrl != null) {
                        lastHomeUrl = incomingUrl
                    }
                }
                OriginalYouTubeScreen(
                    requestedUrl = incomingUrl,
                    initialUrl = lastHomeUrl,
                    onConsumeRequestedUrl = onConsumeWebUrl,
                    onImportToCleanPlayer = onImportWebVideo,
                    hidePivotBar = true,
                    hideTopBar = true,
                    autoplayAllowed = false,
                    isOccluded = false,
                    interceptWatchNavigation = true,
                    interceptShortsNavigation = true,
                    redirectSignedOutEmptyHome = true,
                    onWatchVideoDetected = { videoId, _ -> onWatchVideoId(videoId) },
                    onShortsDetected = { shortId, _ -> onOpenShortById(shortId) },
                    onCurrentUrlChanged = { url ->
                        if (!YouTubeWebSupport.isWatchPageUrl(url) &&
                            !YouTubeWebSupport.isShortsPageUrl(url)
                        ) {
                            val normalized = url.trimEnd('/')
                            if (normalized != "https://m.youtube.com" && normalized != "https://www.youtube.com") {
                                lastHomeUrl = url
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                )
            }
        }
    }
}

@Composable
private fun HomeDiscoveryHeader(
    subscribedChannels: List<ChannelInfo>,
    trendingTopics: List<String>,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onSwitchToWeb: () -> Unit,
    onOpenSubscribedChannel: (String) -> Unit,
    onSelectTrendingTopic: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (trendingTopics.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.TrendingUp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Trending topics",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    val spinAngle = if (isRefreshing) {
                        val infiniteTransition = rememberInfiniteTransition(label = "refresh_spin")
                        infiniteTransition.animateFloat(
                            initialValue = 0f,
                            targetValue = 360f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(durationMillis = 800, easing = LinearEasing),
                                repeatMode = RepeatMode.Restart,
                            ),
                            label = "refresh_angle",
                        ).value
                    } else {
                        0f
                    }
                    IconButton(
                        onClick = onRefresh,
                        enabled = !isRefreshing,
                        modifier = Modifier.testTag("home_refresh_feed_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh feed",
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier
                                .size(19.dp)
                                .graphicsLayer { rotationZ = spinAngle },
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onSwitchToWeb)
                            .testTag("home_mode_switch_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Language,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "Web",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.testTag("home_trending_topics_row"),
            ) {
                items(
                    items = trendingTopics,
                    key = { "trend_topic_$it" },
                    contentType = { "trending_topic_chip" },
                ) { topic ->
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(34.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable { onSelectTrendingTopic(topic) }
                            .testTag("trending_topic_chip_${topic.lowercase().replace(' ', '_')}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.TrendingUp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = topic,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        if (subscribedChannels.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(
                    items = subscribedChannels,
                    key = { "home_sub_${it.channelId}" },
                    contentType = { "home_sub_chip" },
                ) { channel ->
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(36.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable { onOpenSubscribedChannel(channel.channelId) }
                            .testTag("home_sub_chip_${channel.channelId}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 6.dp, end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box {
                                ChannelAvatar(
                                    initials = channel.initials,
                                    accentHex = channel.accentHex,
                                    size = 24.dp,
                                    avatarUrl = channel.avatarUrl,
                                )
                                if (channel.hasNewVideo) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .align(Alignment.BottomEnd)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                            .padding(1.5.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.secondary),
                                    )
                                }
                            }
                            Text(
                                text = channel.title,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun YouTubeStyleVideoCard(
    video: VideoItem,
    onPlay: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleSave: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onDismiss: () -> Unit,
    onAddToQueue: (() -> Unit)? = null,
    onOpenChannel: (() -> Unit)? = null,
    showReasonBadge: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }

    val metaLine = remember(video.channelTitle, video.viewCount, video.publishedLabel) {
        buildList {
            add(video.channelTitle)
            val views = FormatUtils.formatViewCount(video.viewCount)
            if (views.isNotEmpty()) add(views)
            add(video.publishedLabel)
        }.joinToString(" · ")
    }
    val imageRequest = remember(video.thumbnailUrl, context) {
        ImageRequest.Builder(context)
            .data(video.thumbnailUrl)
            .crossfade(160)
            .build()
    }
    val badgeText = remember(video.durationLabel, video.isShort, video.category) {
        when {
            video.durationLabel.isNotBlank() -> video.durationLabel
            video.isShort -> "SHORTS"
            else -> video.category.label.uppercase()
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
            .testTag("video_card_${video.videoId}"),
    ) {
        // Full-bleed edge-to-edge 16:9 YouTube thumbnail
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(MaterialTheme.colorScheme.surfaceContainer),
        ) {
            AsyncImage(
                model = imageRequest,
                contentDescription = stringResource(R.string.cd_video_thumbnail),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            // Classic dark duration badge bottom-right
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = if (video.isShort) MaterialTheme.colorScheme.primary
                else Color.Black.copy(alpha = 0.82f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp),
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            if (video.resumePositionSeconds >= 5L) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = Color.Black.copy(alpha = 0.82f),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp),
                ) {
                    Text(
                        text = "Resume ${FormatUtils.formatSeconds(video.resumePositionSeconds)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            val progressFraction = video.watchedProgressFraction
            if (progressFraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.5.dp)
                        .align(Alignment.BottomStart)
                        .background(Color.White.copy(alpha = 0.28f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progressFraction)
                            .height(3.5.dp)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            ChannelAvatar(
                initials = video.channelInitials,
                accentHex = video.accentHex,
                size = 38.dp,
                avatarUrl = video.channelAvatarUrl,
                modifier = if (onOpenChannel != null) {
                    Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable(onClick = onOpenChannel)
                } else {
                    Modifier
                },
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("video_menu_${video.videoId}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.cd_more_options),
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(20.dp),
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(if (video.isSavedLater) "Remove from Watch later" else "Save to Watch later") },
                        leadingIcon = {
                            Icon(
                                if (video.isSavedLater) Icons.Rounded.BookmarkAdded else Icons.Outlined.BookmarkAdd,
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onToggleSave()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Save to playlist") },
                        leadingIcon = { Icon(Icons.Outlined.PlaylistAdd, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onAddToPlaylist()
                        },
                    )
                    if (onAddToQueue != null) {
                        DropdownMenuItem(
                            text = { Text("Play next in queue") },
                            leadingIcon = { Icon(Icons.Outlined.QueuePlayNext, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onAddToQueue()
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(if (video.isLiked) "Remove like" else "Like") },
                        leadingIcon = {
                            Icon(
                                if (video.isLiked) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUp,
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onToggleLike()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Share") },
                        leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(
                                    android.content.Intent.EXTRA_TEXT,
                                    "https://www.youtube.com/watch?v=${video.videoId}",
                                )
                            }
                            context.startActivity(android.content.Intent.createChooser(sendIntent, "Share video"))
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Not interested") },
                        leadingIcon = { Icon(Icons.Outlined.DoNotDisturbOn, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onDismiss()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun YouTubeShortsShelf(
    shorts: List<VideoItem>,
    onSelectShort: (VideoItem) -> Unit,
    onViewAll: () -> Unit = { shorts.firstOrNull()?.let(onSelectShort) },
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onViewAll)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = "Shorts",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
            Text(
                text = "View all",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.secondary,
            )
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(
                items = shorts,
                key = { "shelf_${it.videoId}" },
                contentType = { "short_shelf_card" },
            ) { item ->
                val context = LocalContext.current
                val shortThumbRequest = remember(item.thumbnailUrl, context) {
                    ImageRequest.Builder(context)
                        .data(item.thumbnailUrl)
                        .crossfade(140)
                        .build()
                }
                Box(
                    modifier = Modifier
                        .width(154.dp)
                        .aspectRatio(9f / 15f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .clickable { onSelectShort(item) },
                ) {
                    AsyncImage(
                        model = shortThumbRequest,
                        contentDescription = stringResource(R.string.cd_video_thumbnail),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.5f to Color.Transparent,
                                    1.0f to Color.Black.copy(alpha = 0.88f),
                                ),
                            ),
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp),
                    ) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val views = FormatUtils.formatViewCount(item.viewCount)
                        if (views.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = views,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.8f),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyOrErrorYtFeed(
    title: String,
    body: String,
    primaryLabel: String,
    onPrimary: () -> Unit,
    secondaryLabel: String,
    onSecondary: () -> Unit,
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_state_1798382210737)
    } else {
        null
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AsyncImage(
            model = R.drawable.img_empty_state_1798382210737,
            contentDescription = stringResource(R.string.cd_empty_illustration),
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth(0.65f)
                .aspectRatio(4f / 3f)
                .clip(RoundedCornerShape(16.dp)),
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onPrimary,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                ),
                modifier = Modifier.height(48.dp),
            ) {
                Text(primaryLabel)
            }
            Button(
                onClick = onSecondary,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                ),
                modifier = Modifier.height(48.dp),
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(secondaryLabel)
            }
        }
    }
}
