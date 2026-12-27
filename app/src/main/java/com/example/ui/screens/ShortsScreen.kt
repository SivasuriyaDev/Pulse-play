package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.FormatUtils
import com.example.model.VideoItem
import com.example.ui.components.YouTubeWebSupport

@Composable
fun ShortsScreen(
    videos: List<VideoItem>,
    onToggleLike: (VideoItem) -> Unit,
    onToggleSave: (VideoItem) -> Unit,
    onToggleSubscribe: (VideoItem) -> Unit,
    onOpenComments: (VideoItem) -> Unit,
    onOpenFullPlayer: (VideoItem) -> Unit,
    onOpenInYouTubeWeb: (VideoItem) -> Unit,
    requestedShortsUrl: String? = null,
    onConsumeShortsUrl: () -> Unit = {},
    onOpenShortIdInPlayer: (String) -> Unit = {},
    onSaveShortId: (String) -> Unit = {},
    isAudioMuted: Boolean = false,
    onToggleMute: () -> Unit = {},
    onWebAudioMuteChanged: (Boolean) -> Unit = {},
    isWebOccluded: Boolean = false,
    modifier: Modifier = Modifier,
) {
    var lastShortsUrl by remember {
        mutableStateOf(YouTubeWebSupport.YOUTUBE_SHORTS_HOME)
    }
    val currentShortId = remember(lastShortsUrl) { FormatUtils.extractYouTubeVideoId(lastShortsUrl) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("shorts_pager"),
    ) {
        if (!isWebOccluded) {
            val incomingShortsUrl = requestedShortsUrl?.takeIf { it.isNotBlank() }
            androidx.compose.runtime.LaunchedEffect(incomingShortsUrl) {
                if (incomingShortsUrl != null) {
                    lastShortsUrl = incomingShortsUrl
                }
            }
            OriginalYouTubeScreen(
                requestedUrl = incomingShortsUrl,
                initialUrl = lastShortsUrl,
                onConsumeRequestedUrl = onConsumeShortsUrl,
                onImportToCleanPlayer = { url ->
                    FormatUtils.extractYouTubeVideoId(url)?.let(onOpenShortIdInPlayer)
                },
                hidePivotBar = true,
                hideTopBar = true,
                isOccluded = false,
                interceptWatchNavigation = true,
                isAudioMuted = isAudioMuted,
                onWebAudioMuteChanged = onWebAudioMuteChanged,
                onWatchVideoDetected = { videoId, _ -> onOpenShortIdInPlayer(videoId) },
                onCurrentUrlChanged = { url ->
                    if (YouTubeWebSupport.isShortsPageUrl(url)) {
                        lastShortsUrl = url
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Sleek unobtrusive account-free pills to control synced sound, save Short, or open full Watch mode
        if (currentShortId != null && !isWebOccluded) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 10.dp, end = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    onClick = onToggleMute,
                    shape = RoundedCornerShape(50),
                    color = if (isAudioMuted) Color(0xFFB71C1C).copy(alpha = 0.78f) else Color.Black.copy(alpha = 0.62f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("shorts_sound_pill"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = if (isAudioMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = if (isAudioMuted) "Unmute Shorts and device" else "Mute Shorts and device",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (isAudioMuted) "Muted" else "Sound",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                        )
                    }
                }
                Surface(
                    onClick = { onSaveShortId(currentShortId) },
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.62f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BookmarkAdd,
                            contentDescription = "Save Short",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Save",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                        )
                    }
                }
                Surface(
                    onClick = { onOpenShortIdInPlayer(currentShortId) },
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.62f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInFull,
                            contentDescription = "Open full watch view",
                            tint = Color.White,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = "Full",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }
}
