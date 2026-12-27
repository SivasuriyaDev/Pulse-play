package com.example.ui.screens

import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.RepeatOneOn
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.FormatUtils
import com.example.model.VideoItem
import com.example.ui.components.YouTubeWebSupport

private tailrec fun Context.findComponentActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findComponentActivity()
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    video: VideoItem,
    upNextVideos: List<VideoItem>,
    autoplay: Boolean,
    onMinimize: () -> Unit,
    onClose: () -> Unit,
    onSelectVideo: (VideoItem) -> Unit,
    onToggleLike: (VideoItem) -> Unit,
    onToggleSave: (VideoItem) -> Unit,
    onToggleSubscribe: (VideoItem) -> Unit,
    onAddToPlaylist: (VideoItem) -> Unit,
    onOpenComments: (VideoItem) -> Unit,
    onOpenInYouTubeWeb: (VideoItem) -> Unit,
    onSignInToYouTube: () -> Unit,
    onWatchVideoIdChanged: (String) -> Unit = {},
    onOpenShortById: (String?) -> Unit = {},
    queueVideos: List<VideoItem> = emptyList(),
    sleepTimerMinutes: Int? = null,
    sleepTimerTriggerCount: Int = 0,
    onSetSleepTimer: (Int?) -> Unit = {},
    onAddToQueue: (VideoItem) -> Unit = {},
    onRemoveFromQueue: (String) -> Unit = {},
    onPlayNextFromQueue: () -> Unit = {},
    onClearQueue: () -> Unit = {},
    isInPipMode: Boolean = false,
    isInAppMiniPip: Boolean = false,
    isWebOccluded: Boolean = false,
    isExpanded: Boolean = true,
    backgroundPlayEnabled: Boolean = true,
    autoPipEnabled: Boolean = true,
    audioOnlyMode: Boolean = false,
    isScreenLocked: Boolean = false,
    playbackSpeed: Float = 1.0f,
    loopVideoEnabled: Boolean = false,
    isPlaybackPaused: Boolean = false,
    seekTrigger: Int = 0,
    seekDeltaSeconds: Int = 0,
    playPauseTrigger: Int = 0,
    desiredPausedCommand: Boolean? = null,
    resumeAtSeconds: Long = 0L,
    deviceVolumePercent: Int = 70,
    isAudioMuted: Boolean = false,
    onToggleBackgroundPlay: () -> Unit = {},
    onToggleAudioOnly: () -> Unit = {},
    onToggleScreenLock: () -> Unit = {},
    onSelectPlaybackSpeed: (Float) -> Unit = {},
    onToggleLoopVideo: () -> Unit = {},
    onJumpSeconds: (Int) -> Unit = {},
    onTogglePlayPause: () -> Unit = {},
    onNativePlaybackStateChanged: (Boolean) -> Unit = {},
    onPlaybackProgress: (videoId: String, positionSeconds: Long, durationSeconds: Long) -> Unit = { _, _, _ -> },
    onRestartVideo: () -> Unit = {},
    onSetVolumePercent: (Int) -> Unit = {},
    onToggleMute: () -> Unit = {},
    onWebAudioMuteChanged: (Boolean) -> Unit = {},
    onShuffleQueue: () -> Unit = {},
    onPlayQueueItem: (VideoItem) -> Unit = {},
    onSyncSmartQueue: () -> Unit = {},
    onVideoEnded: () -> Unit = {},
    onExpandFromPip: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val isCompactPip = isInPipMode || isInAppMiniPip

    BackHandler(enabled = isExpanded && !isCompactPip) {
        if (isScreenLocked) {
            onToggleScreenLock()
        } else {
            onMinimize()
        }
    }

    val context = LocalContext.current
    val activity = remember(context) { context.findComponentActivity() }
    var sleepMenuExpanded by remember { mutableStateOf(false) }
    var speedMenuExpanded by remember { mutableStateOf(false) }
    var soundSheetOpen by remember { mutableStateOf(false) }
    var queueSheetOpen by remember { mutableStateOf(false) }
    var zoomToFitEnabled by remember { mutableStateOf(false) }
    var fullWebWidthPx by remember { mutableIntStateOf(0) }
    var fullWebHeightPx by remember { mutableIntStateOf(0) }
    var scrollCommentsTrigger by remember { mutableIntStateOf(0) }
    var requestedWatchUrl by remember { mutableStateOf<String?>(null) }
    var loadedWatchVideoId by remember { mutableStateOf(video.videoId) }
    val latestLoadedWatchVideoId by rememberUpdatedState(loadedWatchVideoId)
    val latestResumeAtSeconds by rememberUpdatedState(resumeAtSeconds)

    fun watchUrlFor(videoId: String, startSeconds: Long): String {
        return if (startSeconds >= 5L) {
            "https://m.youtube.com/watch?v=$videoId&t=${startSeconds}s"
        } else {
            "https://m.youtube.com/watch?v=$videoId"
        }
    }

    LaunchedEffect(video.videoId) {
        if (video.videoId != loadedWatchVideoId) {
            loadedWatchVideoId = video.videoId
            requestedWatchUrl = watchUrlFor(video.videoId, latestResumeAtSeconds)
        }
    }

    fun enterPip() {
        val mainActivity = activity as? com.example.MainActivity
        if (mainActivity != null) {
            mainActivity.enterSystemPip()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
            runCatching {
                val builder = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    builder.setSeamlessResizeEnabled(false)
                }
                activity.enterPictureInPictureMode(builder.build())
            }
        }
    }

    val speedLabel = if (playbackSpeed % 1f == 0f) {
        "${playbackSpeed.toInt()}x"
    } else {
        "${playbackSpeed}x"
    }

    Column(
        modifier = modifier
            .background(if (isCompactPip) Color.Black else Color(0xFF0F0F0F))
            .then(
                if (isCompactPip || !isExpanded) Modifier
                else Modifier
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars),
            )
            .testTag("player_screen"),
    ) {
        if (isExpanded && !isCompactPip) {
            // Slim YouTube Watch header with Premium Controls: Audio Only, Screen Lock, Sleep Timer, PiP & Close
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = onMinimize,
                    enabled = !isScreenLocked,
                    modifier = Modifier.testTag("player_minimize_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.cd_minimize_player),
                        tint = Color.White,
                    )
                }
                Text(
                    text = video.title.ifBlank { video.channelTitle },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleAudioOnly,
                        enabled = !isScreenLocked,
                        modifier = Modifier.testTag("player_audio_only_button"),
                    ) {
                        Icon(
                            imageVector = if (audioOnlyMode) Icons.Rounded.Headphones else Icons.Outlined.Headphones,
                            contentDescription = "Audio only mode",
                            tint = if (audioOnlyMode) MaterialTheme.colorScheme.primary else Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = onToggleScreenLock,
                        modifier = Modifier.testTag("player_lock_button"),
                    ) {
                        Icon(
                            imageVector = if (isScreenLocked) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                            contentDescription = if (isScreenLocked) "Unlock screen" else "Lock screen",
                            tint = if (isScreenLocked) MaterialTheme.colorScheme.primary else Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { sleepMenuExpanded = true },
                            enabled = !isScreenLocked,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Bedtime,
                                contentDescription = "Sleep timer",
                                tint = if (sleepTimerMinutes != null) MaterialTheme.colorScheme.primary else Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = sleepMenuExpanded,
                            onDismissRequest = { sleepMenuExpanded = false },
                        ) {
                            listOf(null to "Off", 15 to "15 min", 30 to "30 min", 45 to "45 min", 60 to "60 min")
                                .forEach { (mins, label) ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (mins == sleepTimerMinutes && mins != null) "$label (active)" else label,
                                                fontWeight = if (mins == sleepTimerMinutes) FontWeight.Bold else FontWeight.Normal,
                                            )
                                        },
                                        onClick = {
                                            onSetSleepTimer(mins)
                                            sleepMenuExpanded = false
                                        },
                                    )
                                }
                        }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        IconButton(
                            onClick = { enterPip() },
                            enabled = !isScreenLocked,
                            modifier = Modifier.testTag("player_pip_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PictureInPictureAlt,
                                contentDescription = "Picture in picture",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = onClose,
                        enabled = !isScreenLocked,
                        modifier = Modifier.testTag("player_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = Color.White,
                        )
                    }
                }
            }

            // Premium Action Strip (Subscribe, Like, Save, Playlist, Speed 4x, Jump +30s, Loop, Background, Queue, Comments, Share)
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF141414)),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                item {
                    YtWatchPill(
                        icon = if (video.isSubscribed) Icons.Outlined.NotificationsActive else null,
                        label = if (video.isSubscribed) "Subscribed" else "Subscribe",
                        active = video.isSubscribed,
                        highlightPrimary = !video.isSubscribed,
                        onClick = { onToggleSubscribe(video) },
                        testTag = "player_subscribe_button",
                    )
                }
                item {
                    YtWatchPill(
                        icon = if (video.isLiked) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUp,
                        label = if (video.isLiked) "Liked" else "Like",
                        active = video.isLiked,
                        onClick = { onToggleLike(video) },
                        testTag = "player_like_button",
                    )
                }
                item {
                    YtWatchPill(
                        icon = if (video.isSavedLater) Icons.Rounded.BookmarkAdded else Icons.Outlined.BookmarkAdd,
                        label = if (video.isSavedLater) "Saved" else "Save",
                        active = video.isSavedLater,
                        onClick = { onToggleSave(video) },
                        testTag = "player_save_button",
                    )
                }
                item {
                    Box {
                        YtWatchPill(
                            icon = Icons.Outlined.Speed,
                            label = "Speed $speedLabel",
                            active = playbackSpeed != 1.0f,
                            onClick = { speedMenuExpanded = true },
                            testTag = "player_speed_pill",
                        )
                        DropdownMenu(
                            expanded = speedMenuExpanded,
                            onDismissRequest = { speedMenuExpanded = false },
                        ) {
                            listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f, 4.0f).forEach { speed ->
                                val itemLabel = if (speed % 1f == 0f) "${speed.toInt()}x" else "${speed}x"
                                val suffix = if (speed >= 3.0f) " · Premium" else ""
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "$itemLabel$suffix",
                                            fontWeight = if (speed == playbackSpeed) FontWeight.Bold else FontWeight.Normal,
                                        )
                                    },
                                    onClick = {
                                        onSelectPlaybackSpeed(speed)
                                        speedMenuExpanded = false
                                    },
                                )
                            }
                        }
                    }
                }
                item {
                    val soundIcon = when {
                        isAudioMuted || deviceVolumePercent == 0 -> Icons.AutoMirrored.Rounded.VolumeOff
                        deviceVolumePercent < 50 -> Icons.AutoMirrored.Rounded.VolumeDown
                        else -> Icons.AutoMirrored.Rounded.VolumeUp
                    }
                    val soundLabel = if (isAudioMuted || deviceVolumePercent == 0) {
                        "Muted"
                    } else {
                        "Sound $deviceVolumePercent%"
                    }
                    YtWatchPill(
                        icon = soundIcon,
                        label = soundLabel,
                        active = isAudioMuted || deviceVolumePercent == 0,
                        onClick = { soundSheetOpen = true },
                        testTag = "player_sound_pill",
                    )
                }
                item {
                    YtWatchPill(
                        icon = Icons.Outlined.FastForward,
                        label = "Jump +30s",
                        onClick = { onJumpSeconds(30) },
                        testTag = "player_jump_ahead_pill",
                    )
                }
                item {
                    YtWatchPill(
                        icon = if (loopVideoEnabled) Icons.Rounded.RepeatOneOn else Icons.Rounded.RepeatOne,
                        label = if (loopVideoEnabled) "Looping" else "Loop",
                        active = loopVideoEnabled,
                        onClick = onToggleLoopVideo,
                        testTag = "player_loop_pill",
                    )
                }
                item {
                    YtWatchPill(
                        icon = Icons.Outlined.Headphones,
                        label = if (backgroundPlayEnabled) "Bg Play On" else "Bg Play Off",
                        active = backgroundPlayEnabled,
                        onClick = onToggleBackgroundPlay,
                        testTag = "player_bg_play_pill",
                    )
                }
                item {
                    YtWatchPill(
                        icon = Icons.Outlined.PlaylistAdd,
                        label = "Playlist",
                        onClick = { onAddToPlaylist(video) },
                    )
                }
                item {
                    YtWatchPill(
                        icon = Icons.Outlined.QueueMusic,
                        label = if (queueVideos.isNotEmpty()) "Queue (${queueVideos.size})" else "Queue",
                        active = queueVideos.isNotEmpty(),
                        onClick = { queueSheetOpen = true },
                        testTag = "player_queue_pill",
                    )
                }
                if (resumeAtSeconds >= 5L) {
                    item {
                        YtWatchPill(
                            icon = Icons.Outlined.Replay,
                            label = "Resumed ${FormatUtils.formatSeconds(resumeAtSeconds)} · Restart",
                            active = true,
                            onClick = {
                                onRestartVideo()
                                onJumpSeconds(-100_000)
                            },
                            testTag = "player_restart_pill",
                        )
                    }
                }
                if (queueVideos.isNotEmpty()) {
                    item {
                        YtWatchPill(
                            icon = Icons.Outlined.SkipNext,
                            label = "Play next",
                            active = true,
                            onClick = onPlayNextFromQueue,
                        )
                    }
                }
                item {
                    YtWatchPill(
                        icon = Icons.Outlined.ChatBubbleOutline,
                        label = "Comments",
                        onClick = { scrollCommentsTrigger += 1 },
                        testTag = "player_comments_pill",
                    )
                }
                item {
                    YtWatchPill(
                        icon = Icons.Outlined.Share,
                        label = "Share",
                        onClick = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "https://www.youtube.com/watch?v=${video.videoId}")
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Share video"))
                        },
                    )
                }
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.5.dp)
        }

        // Main Watch Viewport (Original YouTube Player + Comments + Audio-Only Mode + Touch Lock)
        BoxWithConstraints(
            contentAlignment = Alignment.TopStart,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clipToBounds(),
        ) {
            val density = LocalDensity.current
            val minPlayerHeightPx = with(density) { 180.dp.toPx() }
            val hasFullViewport = fullWebWidthPx >= 200 && fullWebHeightPx >= 200
            val pipWebModifier = if (isCompactPip && hasFullViewport) {
                val playerHeightPx = (fullWebWidthPx * 9f / 16f)
                    .coerceAtMost(fullWebHeightPx * 0.45f)
                    .coerceAtLeast(minPlayerHeightPx)
                val targetW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val targetH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                val scale = minOf(
                    targetW / fullWebWidthPx.toFloat(),
                    targetH / playerHeightPx,
                ).coerceIn(0.1f, 1.5f)
                val scaledVideoW = fullWebWidthPx * scale
                val scaledVideoH = playerHeightPx * scale
                val offsetX = ((targetW - scaledVideoW) * 0.5f).coerceAtLeast(0f)
                val offsetY = ((targetH - scaledVideoH) * 0.5f).coerceAtLeast(0f)
                Modifier
                    .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                    .size(
                        width = with(density) { fullWebWidthPx.toDp() },
                        height = with(density) { fullWebHeightPx.toDp() },
                    )
                    .graphicsLayer {
                        translationX = offsetX
                        translationY = offsetY
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0f, 0f)
                    }
            } else {
                Modifier
                    .fillMaxSize()
                    .onSizeChanged { size ->
                        if (!isCompactPip && isExpanded && size.width >= 200 && size.height >= 200) {
                            fullWebWidthPx = size.width
                            fullWebHeightPx = size.height
                        }
                    }
            }

            OriginalYouTubeScreen(
                requestedUrl = requestedWatchUrl,
                initialUrl = remember(video.videoId) { watchUrlFor(video.videoId, resumeAtSeconds) },
                onConsumeRequestedUrl = { requestedWatchUrl = null },
                onImportToCleanPlayer = { url ->
                    FormatUtils.extractYouTubeVideoId(url)?.let { id ->
                        if (id != loadedWatchVideoId) {
                            loadedWatchVideoId = id
                            onWatchVideoIdChanged(id)
                        }
                    }
                },
                hidePivotBar = true,
                hideTopBar = true,
                autoplayAllowed = autoplay,
                allowBackgroundPlay = backgroundPlayEnabled,
                allowAutoPip = autoPipEnabled,
                autoUnmute = true,
                compactPipMode = isCompactPip,
                isOccluded = isWebOccluded,
                interceptWatchNavigation = false,
                interceptShortsNavigation = true,
                backEnabled = isExpanded && !isCompactPip && !isScreenLocked,
                onShortsDetected = { shortId, _ -> onOpenShortById(shortId) },
                onCurrentUrlChanged = { url ->
                    if (YouTubeWebSupport.isWatchPageUrl(url)) {
                        val newId = FormatUtils.extractYouTubeVideoId(url)
                        if (newId != null && newId != loadedWatchVideoId) {
                            loadedWatchVideoId = newId
                            onWatchVideoIdChanged(newId)
                        }
                    }
                },
                pauseTrigger = sleepTimerTriggerCount,
                playPauseTrigger = playPauseTrigger,
                desiredPaused = desiredPausedCommand,
                scrollCommentsTrigger = scrollCommentsTrigger,
                playbackSpeed = playbackSpeed,
                loopEnabled = loopVideoEnabled,
                seekTrigger = seekTrigger,
                seekDeltaSeconds = seekDeltaSeconds,
                resumeAtSeconds = resumeAtSeconds,
                isAudioMuted = isAudioMuted,
                zoomToFit = zoomToFitEnabled,
                onToggleZoomToFit = { zoomToFitEnabled = !zoomToFitEnabled },
                onVideoEnded = onVideoEnded,
                onPlaybackStateChanged = onNativePlaybackStateChanged,
                onPlaybackProgress = { pos, dur ->
                    onPlaybackProgress(latestLoadedWatchVideoId, pos, dur)
                },
                onWebAudioMuteChanged = onWebAudioMuteChanged,
                modifier = pipWebModifier,
            )

            // In-App Floating PiP overlay controls (Play/Pause, Expand, Close)
            if (isInAppMiniPip) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = 0.24f),
                                0.26f to Color.Transparent,
                                0.74f to Color.Transparent,
                                1.0f to Color.Black.copy(alpha = 0.45f),
                            ),
                        )
                        .pointerInput(onExpandFromPip) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = true)
                                var totalDrag = 0f
                                var cancelled = false
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (change.isConsumed) {
                                        cancelled = true
                                        break
                                    }
                                    if (!change.pressed) {
                                        if (!cancelled && totalDrag < viewConfiguration.touchSlop) {
                                            onExpandFromPip()
                                        }
                                        break
                                    }
                                    totalDrag += change.positionChange().getDistance()
                                    if (totalDrag >= viewConfiguration.touchSlop) {
                                        cancelled = true
                                    }
                                }
                            }
                        },
                ) {
                    IconButton(
                        onClick = onTogglePlayPause,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .testTag("inapp_pip_play_pause"),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.56f)),
                        ) {
                            Icon(
                                imageVector = if (isPlaybackPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = if (isPlaybackPaused) "Play" else "Pause",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.align(Alignment.TopEnd),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onExpandFromPip,
                            modifier = Modifier.testTag("inapp_pip_expand"),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.56f)),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.OpenInFull,
                                    contentDescription = "Expand player",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("inapp_pip_close"),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.56f)),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.action_close),
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = video.title,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = Color.White.copy(alpha = 0.92f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            // Premium Audio-Only Mode Card Overlay (keeps live stream running while hiding video viewport)
            if (audioOnlyMode && !isCompactPip) {
                AudioOnlyOverlay(
                    video = video,
                    isPaused = isPlaybackPaused,
                    speedLabel = speedLabel,
                    loopEnabled = loopVideoEnabled,
                    hasNextInQueue = queueVideos.isNotEmpty(),
                    deviceVolumePercent = deviceVolumePercent,
                    isAudioMuted = isAudioMuted,
                    onTogglePlayPause = onTogglePlayPause,
                    onJumpBack = { onJumpSeconds(-10) },
                    onJumpAhead = { onJumpSeconds(30) },
                    onNext = onPlayNextFromQueue,
                    onToggleLoop = onToggleLoopVideo,
                    onSetVolumePercent = onSetVolumePercent,
                    onToggleMute = onToggleMute,
                    onSwitchToVideo = onToggleAudioOnly,
                )
            }

            // Premium Touch Screen Lock Overlay
            if (isScreenLocked && !isCompactPip) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.25f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Surface(
                        onClick = onToggleScreenLock,
                        shape = RoundedCornerShape(50),
                        color = Color.Black.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                        modifier = Modifier
                            .padding(bottom = 28.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("player_unlock_pill"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LockOpen,
                                contentDescription = "Unlock screen",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Screen locked · Tap to unlock",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }
    }

    if (queueSheetOpen) {
        ModalBottomSheet(
            onDismissRequest = { queueSheetOpen = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "Play Queue",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "${queueVideos.size} videos queued",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = onSyncSmartQueue,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.height(48.dp),
                        ) {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Smart Fill")
                        }
                        if (queueVideos.size >= 2) {
                            IconButton(onClick = onShuffleQueue) {
                                Icon(Icons.Outlined.Shuffle, contentDescription = "Shuffle queue")
                            }
                        }
                        if (queueVideos.isNotEmpty()) {
                            TextButton(onClick = onClearQueue) {
                                Text("Clear")
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            onAddToQueue(video)
                            queueSheetOpen = false
                        },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.height(48.dp),
                    ) {
                        Text("Queue current")
                    }
                    if (queueVideos.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                queueSheetOpen = false
                                onPlayNextFromQueue()
                            },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.height(48.dp),
                        ) {
                            Icon(Icons.Outlined.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Play next")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                if (queueVideos.isEmpty()) {
                    Text(
                        text = "Your queue is empty. Tap Smart Fill to add fresh uploads from your Subscriptions & Watch later.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 18.dp),
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        items(queueVideos, key = { "q_${it.videoId}" }) { qVideo ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        queueSheetOpen = false
                                        onPlayQueueItem(qVideo)
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AsyncImage(
                                    model = qVideo.thumbnailUrl,
                                    contentDescription = qVideo.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .width(96.dp)
                                        .aspectRatio(16f / 9f)
                                        .clip(RoundedCornerShape(8.dp)),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = qVideo.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = qVideo.channelTitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                                IconButton(onClick = { onRemoveFromQueue(qVideo.videoId) }) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Remove from queue",
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (soundSheetOpen) {
        ModalBottomSheet(
            onDismissRequest = { soundSheetOpen = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            val effectivePercent = if (isAudioMuted) 0 else deviceVolumePercent
            var sliderValue by remember(effectivePercent) { mutableFloatStateOf(effectivePercent.toFloat()) }
            val volumeIcon = when {
                isAudioMuted || effectivePercent == 0 -> Icons.AutoMirrored.Rounded.VolumeOff
                effectivePercent < 50 -> Icons.AutoMirrored.Rounded.VolumeDown
                else -> Icons.AutoMirrored.Rounded.VolumeUp
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 32.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = volumeIcon,
                            contentDescription = "Sound level",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp),
                        )
                        Column {
                            Text(
                                text = "Device & App Sound",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = if (isAudioMuted || effectivePercent == 0) {
                                    "Muted · Synced with device media volume"
                                } else {
                                    "${effectivePercent}% · Synced with device media volume"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onToggleMute,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("sound_sheet_mute_button"),
                    ) {
                        Text(if (isAudioMuted || effectivePercent == 0) "Unmute" else "Mute")
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Slider(
                    value = sliderValue,
                    onValueChange = { next ->
                        sliderValue = next
                        onSetVolumePercent(next.toInt())
                    },
                    valueRange = 0f..100f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sound_sheet_slider"),
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(25, 50, 75, 100).forEach { preset ->
                        val selected = !isAudioMuted && kotlin.math.abs(effectivePercent - preset) <= 4
                        Surface(
                            onClick = { onSetVolumePercent(preset) },
                            shape = RoundedCornerShape(50),
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "$preset%",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onBackground,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioOnlyOverlay(
    video: VideoItem,
    isPaused: Boolean,
    speedLabel: String,
    loopEnabled: Boolean,
    hasNextInQueue: Boolean,
    deviceVolumePercent: Int,
    isAudioMuted: Boolean,
    onTogglePlayPause: () -> Unit,
    onJumpBack: () -> Unit,
    onJumpAhead: () -> Unit,
    onNext: () -> Unit,
    onToggleLoop: () -> Unit,
    onSetVolumePercent: (Int) -> Unit,
    onToggleMute: () -> Unit,
    onSwitchToVideo: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF1A1416), Color(0xFF0E0E10), Color(0xFF0A0A0C)),
                ),
            )
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Headphones,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Audio-Only Mode · Speed $speedLabel",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                )
            }
        }
        Spacer(modifier = Modifier.height(22.dp))
        AsyncImage(
            model = video.thumbnailUrl,
            contentDescription = video.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth(0.78f)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF202024)),
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = video.title.ifBlank { "YouTube Audio" },
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = video.channelTitle,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.68f),
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(0.86f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(onClick = onToggleMute) {
                Icon(
                    imageVector = when {
                        isAudioMuted || deviceVolumePercent == 0 -> Icons.AutoMirrored.Rounded.VolumeOff
                        deviceVolumePercent < 50 -> Icons.AutoMirrored.Rounded.VolumeDown
                        else -> Icons.AutoMirrored.Rounded.VolumeUp
                    },
                    contentDescription = if (isAudioMuted) "Unmute" else "Mute",
                    tint = Color.White,
                )
            }
            Slider(
                value = (if (isAudioMuted) 0 else deviceVolumePercent).toFloat(),
                onValueChange = { onSetVolumePercent(it.toInt()) },
                valueRange = 0f..100f,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (isAudioMuted) "Mute" else "$deviceVolumePercent%",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.85f),
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onToggleLoop) {
                Icon(
                    imageVector = if (loopEnabled) Icons.Rounded.RepeatOneOn else Icons.Rounded.RepeatOne,
                    contentDescription = "Loop",
                    tint = if (loopEnabled) MaterialTheme.colorScheme.primary else Color.White,
                )
            }
            IconButton(onClick = onJumpBack) {
                Icon(
                    imageVector = Icons.Outlined.Replay10,
                    contentDescription = "Back 10 seconds",
                    tint = Color.White,
                    modifier = Modifier.size(30.dp),
                )
            }
            FilledIconButton(
                onClick = onTogglePlayPause,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = Color.White,
                    contentColor = Color.Black,
                ),
                modifier = Modifier
                    .size(62.dp)
                    .clip(CircleShape),
            ) {
                Icon(
                    imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    contentDescription = if (isPaused) "Play" else "Pause",
                    modifier = Modifier.size(34.dp),
                )
            }
            IconButton(onClick = onJumpAhead) {
                Icon(
                    imageVector = Icons.Outlined.Forward10,
                    contentDescription = "Jump ahead 30 seconds",
                    tint = Color.White,
                    modifier = Modifier.size(30.dp),
                )
            }
            IconButton(
                onClick = onNext,
                enabled = hasNextInQueue,
            ) {
                Icon(
                    imageVector = Icons.Outlined.SkipNext,
                    contentDescription = "Next in queue",
                    tint = if (hasNextInQueue) Color.White else Color.White.copy(alpha = 0.3f),
                )
            }
        }
        Spacer(modifier = Modifier.height(22.dp))
        Button(
            onClick = onSwitchToVideo,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.White.copy(alpha = 0.14f),
                contentColor = Color.White,
            ),
            modifier = Modifier.height(48.dp),
        ) {
            Icon(Icons.Rounded.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Switch back to Video")
        }
    }
}

@Composable
private fun YtWatchPill(
    icon: ImageVector?,
    label: String,
    onClick: () -> Unit,
    active: Boolean = false,
    highlightPrimary: Boolean = false,
    testTag: String? = null,
) {
    val containerColor = when {
        highlightPrimary -> Color.White
        active -> Color.White.copy(alpha = 0.22f)
        else -> Color.White.copy(alpha = 0.11f)
    }
    val contentColor = if (highlightPrimary) Color.Black else Color.White

    Surface(
        shape = RoundedCornerShape(50),
        color = containerColor,
        border = BorderStroke(0.5.dp, Color.White.copy(alpha = if (highlightPrimary) 0f else 0.12f)),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(34.dp)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = contentColor,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (highlightPrimary || active) FontWeight.Bold else FontWeight.Medium,
                ),
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}
