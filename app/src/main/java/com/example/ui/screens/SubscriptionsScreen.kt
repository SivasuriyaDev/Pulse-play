package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ChannelInfo
import com.example.model.SubFilter
import com.example.model.VideoItem
import com.example.ui.components.ChannelAvatar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionsScreen(
    subscribedChannels: List<ChannelInfo>,
    selectedChannelId: String?,
    selectedFilter: SubFilter,
    feedVideos: List<VideoItem>,
    onSelectChannelFilter: (String?) -> Unit,
    onSelectSubFilter: (SubFilter) -> Unit,
    onToggleSubscribeChannel: (ChannelInfo, Boolean) -> Unit,
    onSubscribeByInput: (String) -> Unit,
    onOpenChannelPage: (ChannelInfo) -> Unit,
    onBrowseHome: () -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onToggleLike: (VideoItem) -> Unit,
    onToggleSave: (VideoItem) -> Unit,
    onAddToPlaylist: (VideoItem) -> Unit,
    onDismissVideo: (VideoItem) -> Unit,
    onAddToQueue: (VideoItem) -> Unit = {},
    onOpenVideoChannel: (VideoItem) -> Unit = {},
    scrollToTopTrigger: Int = 0,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var showAddChannelDialog by remember { mutableStateOf(false) }
    var showAllChannelsSheet by remember { mutableStateOf(false) }
    var channelInput by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(scrollToTopTrigger) {
        if (scrollToTopTrigger > 0 && subscribedChannels.isNotEmpty()) {
            listState.animateScrollToItem(0)
        }
    }

    val selectedChannel = remember(subscribedChannels, selectedChannelId) {
        subscribedChannels.firstOrNull { it.channelId == selectedChannelId }
    }
    val filteredVideos = remember(feedVideos, selectedFilter) {
        val nowMillis = System.currentTimeMillis()
        when (selectedFilter) {
            SubFilter.ALL -> feedVideos
            SubFilter.TODAY -> feedVideos.filter { (nowMillis - it.publishedAtMillis) <= 48L * 3_600_000L }
            SubFilter.VIDEOS -> feedVideos.filter { !it.isShort }
            SubFilter.SHORTS -> feedVideos.filter { it.isShort }
            SubFilter.UNWATCHED -> feedVideos.filter { !it.isWatched }
        }
    }

    if (subscribedChannels.isEmpty()) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(32.dp)
                .testTag("subscriptions_empty"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Subscriptions,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp),
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Your local subscriptions",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Subscribe on any video or add a YouTube @handle — updates stay on your device with zero sign-in.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { showAddChannelDialog = true },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.onBackground,
                        contentColor = MaterialTheme.colorScheme.background,
                    ),
                    modifier = Modifier.height(48.dp),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add channel")
                }
                OutlinedButton(
                    onClick = onBrowseHome,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.height(48.dp),
                ) {
                    Text("Browse YouTube")
                }
            }
        }
    } else {
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("subscriptions_list"),
                contentPadding = PaddingValues(top = 6.dp, bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Horizontal subscribed channels strip (ranked most-watched first) + Add + All
                item(key = "subs_channel_strip", contentType = "channel_strip") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LazyRow(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(start = 12.dp, end = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            item(key = "subs_add_channel", contentType = "add_channel") {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .width(62.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { showAddChannelDialog = true }
                                        .padding(vertical = 4.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Add,
                                            contentDescription = "Add channel",
                                            tint = MaterialTheme.colorScheme.onBackground,
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(5.dp))
                                    Text(
                                        text = "Add",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                            }
                            items(
                                items = subscribedChannels,
                                key = { it.channelId },
                                contentType = { "channel_avatar" },
                            ) { channel ->
                            val isSelected = selectedChannelId == channel.channelId
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(64.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectChannelFilter(channel.channelId) }
                                    .padding(vertical = 4.dp),
                            ) {
                                Box {
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(CircleShape)
                                            .border(
                                                width = if (isSelected) 2.dp else 0.dp,
                                                color = if (isSelected) MaterialTheme.colorScheme.secondary
                                                else Color.Transparent,
                                                shape = CircleShape,
                                            )
                                            .padding(2.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        ChannelAvatar(
                                            initials = channel.initials,
                                            accentHex = channel.accentHex,
                                            size = 50.dp,
                                            avatarUrl = channel.avatarUrl,
                                        )
                                    }
                                    if (channel.hasNewVideo) {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .align(Alignment.BottomEnd)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.background)
                                                .padding(2.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.secondary)
                                                .testTag("sub_new_dot_${channel.channelId}"),
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(5.dp))
                                Text(
                                    text = channel.title.substringBefore(" "),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (channel.hasNewVideo || isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    ),
                                    color = when {
                                        isSelected -> MaterialTheme.colorScheme.secondary
                                        channel.hasNewVideo -> MaterialTheme.colorScheme.onBackground
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Text(
                        text = "All",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showAllChannelsSheet = true }
                            .padding(horizontal = 14.dp, vertical = 14.dp)
                            .testTag("subs_all_channels_button"),
                    )
                }
            }

            // Selected channel banner with direct link to their live YouTube channel page + Unsubscribe
            if (selectedChannel != null) {
                item(key = "subs_selected_banner", contentType = "channel_banner") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ChannelAvatar(
                                initials = selectedChannel.initials,
                                accentHex = selectedChannel.accentHex,
                                size = 40.dp,
                                avatarUrl = selectedChannel.avatarUrl,
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = selectedChannel.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                )
                                Text(
                                    text = selectedChannel.handle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                            TextButton(onClick = { onOpenChannelPage(selectedChannel) }) {
                                Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Channel")
                            }
                            TextButton(
                                onClick = {
                                    onSelectChannelFilter(null)
                                    onToggleSubscribeChannel(selectedChannel, true)
                                },
                            ) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = "Unsubscribe",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Authentic YouTube Subscriptions sub-filter pills
            item(key = "subs_filter_row", contentType = "filter_row") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(
                        items = SubFilter.entries,
                        key = { it.name },
                        contentType = { "sub_filter_chip" },
                    ) { filter ->
                        val selected = filter == selectedFilter
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) MaterialTheme.colorScheme.onBackground
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSelectSubFilter(filter) },
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = filter.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) MaterialTheme.colorScheme.background
                                    else MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            if (filteredVideos.isNotEmpty()) {
                items(
                    items = filteredVideos,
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
            } else {
                item(key = "subs_empty_filtered", contentType = "empty_text") {
                    Text(
                        text = "No matching uploads yet. Tap a channel avatar -> Channel to browse live uploads.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }
            }
        }
    }

    if (showAddChannelDialog) {
        AlertDialog(
            onDismissRequest = {
                showAddChannelDialog = false
                channelInput = ""
            },
            title = { Text("Add YouTube channel") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enter a YouTube @handle or channel link to follow locally without signing in.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = channelInput,
                        onValueChange = { channelInput = it },
                        placeholder = { Text("@mkbhd or youtube.com/@...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (channelInput.isNotBlank()) {
                            onSubscribeByInput(channelInput.trim())
                            channelInput = ""
                            showAddChannelDialog = false
                        }
                    },
                    enabled = channelInput.isNotBlank(),
                ) {
                    Text("Subscribe")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showAddChannelDialog = false
                        channelInput = ""
                    },
                ) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showAllChannelsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showAllChannelsSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "All subscriptions",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "${subscribedChannels.size} channels · Ordered by most watched",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (selectedChannelId != null) {
                            TextButton(
                                onClick = {
                                    onSelectChannelFilter(null)
                                    showAllChannelsSheet = false
                                },
                            ) {
                                Text("Show feed")
                            }
                        }
                        IconButton(onClick = { showAllChannelsSheet = false }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close")
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 8.dp),
                ) {
                    items(
                        items = subscribedChannels,
                        key = { "sheet_${it.channelId}" },
                        contentType = { "all_sub_row" },
                    ) { channel ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectChannelFilter(channel.channelId)
                                    showAllChannelsSheet = false
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box {
                                ChannelAvatar(
                                    initials = channel.initials,
                                    accentHex = channel.accentHex,
                                    size = 44.dp,
                                    avatarUrl = channel.avatarUrl,
                                )
                                if (channel.hasNewVideo) {
                                    Box(
                                        modifier = Modifier
                                            .size(11.dp)
                                            .align(Alignment.BottomEnd)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                            .padding(2.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.secondary),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = channel.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = buildString {
                                        append(channel.handle)
                                        if (channel.newVideoCount > 0) {
                                            append(" · ${channel.newVideoCount} new")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (channel.hasNewVideo) MaterialTheme.colorScheme.secondary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(
                                onClick = {
                                    showAllChannelsSheet = false
                                    onOpenChannelPage(channel)
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.OpenInNew,
                                    contentDescription = "Open YouTube channel",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (selectedChannelId == channel.channelId) {
                                        onSelectChannelFilter(null)
                                    }
                                    onToggleSubscribeChannel(channel, true)
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Unsubscribe",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
