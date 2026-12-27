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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
    isExpanded: Boolean = true,
    backgroundPlayEnabled: Boolean = true,
    audioOnlyMode: Boolean = false,
    isScreenLocked: Boolean = false,
    playbackSpeed: Float = 1.0f,
    loopVideoEnabled: Boolean = false,
    isPlaybackPaused: Boolean = false,
    seekTrigger: Int = 0,
    seekDeltaSeconds: Int = 0,
    playPauseTrigger: Int = 0,
    onToggleBackgroundPlay: () -> Unit = {},
    onToggleAudioOnly: () -> Unit = {},
    onToggleScreenLock: () -> Unit = {},
    onSelectPlaybackSpeed: (Float) -> Unit = {},
    onToggleLoopVideo: () -> Unit = {},
    onJumpSeconds: (Int) -> Unit = {},
    onTogglePlayPause: () -> Unit = {},
    onShuffleQueue: () -> Unit = {},
    onPlayQueueItem: (VideoItem) -> Unit = {},
    onSyncSmartQueue: () -> Unit = {},
    onVideoEnded: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    BackHandler(enabled = isExpanded && !isInPipMode) {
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
    var queueSheetOpen by remember { mutableStateOf(false) }
    var scrollCommentsTrigger by remember { mutableIntStateOf(0) }
    var requestedWatchUrl by remember { mutableStateOf<String?>(null) }
    var loadedWatchVideoId by remember { mutableStateOf(video.videoId) }

    LaunchedEffect(video.videoId) {
        if (video.videoId != loadedWatchVideoId) {
            loadedWatchVideoId = video.videoId
            requestedWatchUrl = "https://m.youtube.com/watch?v=${video.videoId}"
        }
    }

    fun enterPip() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
            runCatching {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                activity.enterPictureInPictureMode(params)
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
            .background(Color(0xFF0F0F0F))
            .then(
                if (isInPipMode || !isExpanded) Modifier
                else Modifier
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars),
            )
            .testTag("player_screen"),
    ) {
        if (isExpanded && !isInPipMode) {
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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            OriginalYouTubeScreen(
                requestedUrl = requestedWatchUrl,
                initialUrl = "https://m.youtube.com/watch?v=${video.videoId}",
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
                interceptWatchNavigation = false,
                interceptShortsNavigation = true,
                backEnabled = isExpanded && !isInPipMode && !isScreenLocked,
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
                scrollCommentsTrigger = scrollCommentsTrigger,
                playbackSpeed = playbackSpeed,
                loopEnabled = loopVideoEnabled,
                seekTrigger = seekTrigger,
                seekDeltaSeconds = seekDeltaSeconds,
                onVideoEnded = onVideoEnded,
                modifier = Modifier.fillMaxSize(),
            )

            // Premium Audio-Only Mode Card Overlay (keeps live stream running while hiding video viewport)
            if (audioOnlyMode && !isInPipMode) {
                AudioOnlyOverlay(
                    video = video,
                    isPaused = isPlaybackPaused,
                    speedLabel = speedLabel,
                    loopEnabled = loopVideoEnabled,
                    hasNextInQueue = queueVideos.isNotEmpty(),
                    onTogglePlayPause = onTogglePlayPause,
                    onJumpBack = { onJumpSeconds(-10) },
                    onJumpAhead = { onJumpSeconds(30) },
                    onNext = onPlayNextFromQueue,
                    onToggleLoop = onToggleLoopVideo,
                    onSwitchToVideo = onToggleAudioOnly,
                )
            }

            // Premium Touch Screen Lock Overlay
            if (isScreenLocked && !isInPipMode) {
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
}

@Composable
private fun AudioOnlyOverlay(
    video: VideoItem,
    isPaused: Boolean,
    speedLabel: String,
    loopEnabled: Boolean,
    hasNextInQueue: Boolean,
    onTogglePlayPause: () -> Unit,
    onJumpBack: () -> Unit,
    onJumpAhead: () -> Unit,
    onNext: () -> Unit,
    onToggleLoop: () -> Unit,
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
        Spacer(modifier = Modifier.height(24.dp))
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
