package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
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

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("shorts_pager"),
    ) {
        if (!isWebOccluded) {
            val incomingShortsUrl = requestedShortsUrl?.takeIf { it.isNotBlank() }
            LaunchedEffect(incomingShortsUrl) {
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
    }
}
