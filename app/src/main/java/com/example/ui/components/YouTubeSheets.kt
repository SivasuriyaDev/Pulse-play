package com.example.ui.components

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.ByteArrayInputStream
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.model.VideoCategory
import com.example.model.VideoItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreSheet(
    onSelectCategory: (VideoCategory) -> Unit,
    onOpenYouTubeWebUrl: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        val itemsList = listOf(
            Triple(Icons.Outlined.LocalFireDepartment, "Trending", VideoCategory.TRENDING),
            Triple(Icons.Outlined.MusicNote, "Music", VideoCategory.MUSIC),
            Triple(Icons.Outlined.Bolt, "Tamil", VideoCategory.TAMIL),
            Triple(Icons.Outlined.SportsEsports, "Gaming", VideoCategory.GAMING),
            Triple(Icons.Rounded.Devices, "Tech", VideoCategory.TECH),
            Triple(Icons.Outlined.Science, "Science", VideoCategory.SCIENCE),
            Triple(Icons.Outlined.Code, "Coding", VideoCategory.CODING),
            Triple(Icons.Outlined.Movie, "Movies", VideoCategory.CINEMA),
            Triple(Icons.Outlined.Restaurant, "Cooking", VideoCategory.COOKING),
            Triple(Icons.Outlined.TravelExplore, "Travel", VideoCategory.TRAVEL),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(
                text = "Explore",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            itemsList.forEach { (icon, title, category) ->
                SheetRowItem(
                    icon = icon,
                    title = title,
                    onClick = {
                        onSelectCategory(category)
                        onDismiss()
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateActionSheet(
    onPasteLink: () -> Unit,
    onCreatePlaylist: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenYouTubeStudioWeb: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(
                text = "Create",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            SheetRowItem(
                icon = Icons.Outlined.Link,
                title = "Play YouTube link",
                subtitle = "Paste any video, Short, or channel link",
                onClick = {
                    onDismiss()
                    onPasteLink()
                },
            )
            SheetRowItem(
                icon = Icons.Outlined.PlaylistAdd,
                title = "Create playlist",
                subtitle = "Organize saved videos & music mixes",
                onClick = {
                    onDismiss()
                    onCreatePlaylist()
                },
            )
            SheetRowItem(
                icon = Icons.Outlined.Search,
                title = "Search videos",
                subtitle = "Voice or text search",
                onClick = {
                    onDismiss()
                    onOpenSearch()
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsSheet(
    items: List<VideoItem>,
    onSelectVideo: (VideoItem) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = "Notifications",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            if (items.isEmpty()) {
                Text(
                    text = "Subscribe to creators to see their latest uploads here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(items.take(15), key = { "notif_${it.videoId}" }) { video ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onDismiss()
                                    onSelectVideo(video)
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            ChannelAvatar(
                                initials = video.channelInitials,
                                accentHex = video.accentHex,
                                size = 36.dp,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${video.channelTitle} uploaded: ${video.title}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = video.publishedLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            AsyncImage(
                                model = video.thumbnailUrl,
                                contentDescription = video.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .width(84.dp)
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(8.dp)),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    isDarkTheme: Boolean,
    autoplayEnabled: Boolean,
    isIncognito: Boolean,
    adBlockerEnabled: Boolean,
    totalBlockedCount: Int,
    sleepTimerMinutes: Int?,
    sessionMinutes: Int,
    backgroundPlayEnabled: Boolean = true,
    autoPipEnabled: Boolean = true,
    smartAutoQueueEnabled: Boolean = true,
    onToggleDarkTheme: () -> Unit,
    onToggleAutoplay: () -> Unit,
    onToggleIncognito: () -> Unit,
    onToggleAdBlocker: () -> Unit,
    onToggleBackgroundPlay: () -> Unit = {},
    onToggleAutoPip: () -> Unit = {},
    onToggleSmartAutoQueue: () -> Unit = {},
    onClearCookies: () -> Unit,
    onOpenFeedTuner: () -> Unit,
    onOpenYouTubeWeb: () -> Unit,
    onClearHistory: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "Settings & Premium Perks",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            SettingsToggleRow(
                icon = Icons.Outlined.Bolt,
                title = "Ad-free & auto-skipper",
                subtitle = "$totalBlockedCount blocked · Zero sign-in privacy lock",
                checked = adBlockerEnabled,
                onCheckedChange = onToggleAdBlocker,
            )
            SettingsToggleRow(
                icon = Icons.Outlined.Headphones,
                title = "Background play",
                subtitle = "Keep audio playing with screen off or minimized",
                checked = backgroundPlayEnabled,
                onCheckedChange = onToggleBackgroundPlay,
            )
            SettingsToggleRow(
                icon = Icons.Rounded.PictureInPictureAlt,
                title = "Auto Picture-in-Picture",
                subtitle = "Shrink video into floating window on Home press",
                checked = autoPipEnabled,
                onCheckedChange = onToggleAutoPip,
            )
            SettingsToggleRow(
                icon = Icons.Outlined.AutoAwesome,
                title = "Smart Auto-Queue",
                subtitle = "Auto-fill queue from Subscriptions & Watch later",
                checked = smartAutoQueueEnabled,
                onCheckedChange = onToggleSmartAutoQueue,
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
            SettingsToggleRow(
                icon = Icons.Outlined.DarkMode,
                title = "Dark theme",
                subtitle = "Reduce glare & improve night viewing",
                checked = isDarkTheme,
                onCheckedChange = onToggleDarkTheme,
            )
            SettingsToggleRow(
                icon = Icons.Outlined.Bolt,
                title = "Autoplay",
                subtitle = "Automatically play selected videos",
                checked = autoplayEnabled,
                onCheckedChange = onToggleAutoplay,
            )
            SettingsToggleRow(
                icon = Icons.Outlined.VisibilityOff,
                title = "Incognito mode",
                subtitle = "Pause watch & search history",
                checked = isIncognito,
                onCheckedChange = onToggleIncognito,
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
            SheetRowItem(
                icon = Icons.Rounded.Timer,
                title = "Time watched",
                subtitle = if (sleepTimerMinutes != null) {
                    "$sessionMinutes min today · Sleep timer: ${sleepTimerMinutes}m"
                } else {
                    "$sessionMinutes min today"
                },
                onClick = null,
            )
            SheetRowItem(
                icon = Icons.Outlined.Tune,
                title = "Recommendations",
                subtitle = "Customize your local Home feed topics",
                onClick = {
                    onDismiss()
                    onOpenFeedTuner()
                },
            )
            SheetRowItem(
                icon = Icons.Outlined.DeleteOutline,
                title = "Clear cookies & cache",
                subtitle = "Removes all tracking cookies & temp data",
                onClick = {
                    onClearCookies()
                    onDismiss()
                },
            )
            SheetRowItem(
                icon = Icons.Outlined.DeleteOutline,
                title = "Clear watch history",
                subtitle = "Removes local viewing history",
                onClick = {
                    onClearHistory()
                    onDismiss()
                },
            )
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YouTubeCommentsSheet(
    video: VideoItem,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var commentsWebViewKey by remember { mutableIntStateOf(0) }
    var commentsCrashCount by remember(video.videoId) { mutableIntStateOf(0) }
    var showCommentsFallback by remember(video.videoId) { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.76f),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Comments",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close comments")
                }
            }
            if (showCommentsFallback) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Comments couldn't load. Close and reopen to retry.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                key(commentsWebViewKey) {
                    AndroidView(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("comments_webview"),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                setBackgroundColor(android.graphics.Color.parseColor("#0F0F0F"))
                                YouTubeWebSupport.configurePrivacyCookies(this)
                                YouTubeWebSupport.applyStandardWebSettings(
                                    this,
                                    autoplayAllowed = false,
                                    useSoftwareLayer = commentsCrashCount > 0,
                                )
                                webViewClient = object : WebViewClient() {
                                    override fun shouldInterceptRequest(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                    ): WebResourceResponse? {
                                        if (YouTubeWebSupport.shouldBlockRequest(request?.url)) {
                                            return YouTubeWebSupport.emptyAdResponse()
                                        }
                                        return super.shouldInterceptRequest(view, request)
                                    }

                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                    ): Boolean {
                                        val uri = request?.url ?: return true
                                        val scheme = uri.scheme?.lowercase() ?: return true
                                        if (scheme != "https" && scheme != "http") return true
                                        return !YouTubeWebSupport.isAllowedYouTubeHost(uri.host)
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        view?.evaluateJavascript(
                                            YouTubeWebSupport.buildCleanupJs(
                                                hidePivotBar = true,
                                                hideTopBar = true,
                                                pauseVideos = true,
                                                scrollToComments = true,
                                                disableInlinePreviews = true,
                                            ),
                                            null,
                                        )
                                    }

                                    override fun onRenderProcessGone(
                                        view: WebView?,
                                        detail: RenderProcessGoneDetail?,
                                    ): Boolean {
                                        if (view != null) {
                                            YouTubeWebSupport.safeDestroyWebView(
                                                view,
                                                rendererAlreadyDead = true,
                                            )
                                        }
                                        val shouldRetry = commentsCrashCount < 2
                                        commentsCrashCount += 1
                                        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                                            {
                                                if (shouldRetry) {
                                                    commentsWebViewKey += 1
                                                } else {
                                                    showCommentsFallback = true
                                                }
                                            },
                                            150L,
                                        )
                                        return true
                                    }
                                }
                                loadUrl("https://m.youtube.com/watch?v=${video.videoId}")
                            }
                        },
                        onRelease = { webView ->
                            YouTubeWebSupport.safeDestroyWebView(webView)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SheetRowItem(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(21.dp),
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onBackground,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f),
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onBackground)
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = { onCheckedChange() })
    }
}
