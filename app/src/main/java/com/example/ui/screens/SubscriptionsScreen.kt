package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.SavedVideoEntity
import com.example.data.local.SubscriptionEntity
import com.example.data.model.VideoItem
import com.example.ui.SubscriptionsUiState
import com.example.ui.components.ChannelAvatar
import com.example.ui.components.VideoFeedCard

@Composable
fun SubscriptionsScreen(
    subscriptions: List<SubscriptionEntity>,
    uiState: SubscriptionsUiState,
    savedVideos: List<SavedVideoEntity>,
    onRefresh: () -> Unit,
    onFilterChannel: (String?) -> Unit,
    onUnsubscribe: (String) -> Unit,
    onPlayVideo: (VideoItem, List<VideoItem>) -> Unit,
    onToggleSave: (VideoItem, Boolean) -> Unit,
    onGoDiscover: () -> Unit,
    modifier: Modifier = Modifier
) {
    val savedIds = savedVideos.map { it.videoId }.toSet()

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Subscriptions",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f)
            )
            if (subscriptions.isNotEmpty()) {
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("subs_refresh_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh subscriptions")
                }
            }
        }

        if (subscriptions.isEmpty() && uiState.feedVideos.isEmpty() && !uiState.isLoading) {
            EmptyStatePanel(
                title = "No Subscription Videos Yet",
                subtitle = "Sign in with your YouTube account to load your subscriptions, or discover channels and subscribe.",
                actionLabel = "Discover Channels",
                onAction = onGoDiscover
            )
            return
        }

        // Channel Filter Strip
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(bottom = 10.dp)
        ) {
            items(subscriptions, key = { it.channelId }) { sub ->
                val isSelected = uiState.selectedChannelId == sub.channelId
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(68.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onFilterChannel(sub.channelId) }
                        .padding(vertical = 4.dp)
                ) {
                    ChannelAvatar(
                        avatarUrl = sub.avatarUrl,
                        channelName = sub.channelName,
                        size = 52.dp,
                        modifier = if (isSelected) {
                            Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                        } else {
                            Modifier
                        }
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = sub.channelName,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (uiState.selectedChannelId != null) {
            val activeSub = subscriptions.firstOrNull { it.channelId == uiState.selectedChannelId }
            if (activeSub != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Showing ${activeSub.channelName}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = { onUnsubscribe(activeSub.channelId) },
                        modifier = Modifier.testTag("unsubscribe_selected_channel")
                    ) {
                        Text("Unsubscribe")
                    }
                }
            }
        }

        if (uiState.isLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (uiState.error != null) {
            Text(
                text = uiState.error,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        val visibleVideos = if (uiState.selectedChannelId != null) {
            uiState.feedVideos.filter { it.channelId == uiState.selectedChannelId }
        } else {
            uiState.feedVideos
        }

        if (!uiState.isLoading && visibleVideos.isEmpty()) {
            EmptyStatePanel(
                title = "Tap Refresh for Latest Uploads",
                subtitle = "Pull the latest videos from your ${subscriptions.size} subscribed channels.",
                actionLabel = "Refresh Feed",
                onAction = onRefresh
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(visibleVideos, key = { it.videoId }) { video ->
                    VideoFeedCard(
                        video = video,
                        isSaved = savedIds.contains(video.videoId),
                        onClick = { onPlayVideo(video, visibleVideos) },
                        onToggleSave = { onToggleSave(video, savedIds.contains(video.videoId)) }
                    )
                }
            }
        }
    }
}

@Composable
fun EmptyStatePanel(
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_empty_cinema_1796511378847),
            contentDescription = title,
            modifier = Modifier
                .fillMaxWidth(0.72f)
                .clip(RoundedCornerShape(20.dp)),
            contentScale = ContentScale.Crop
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = onAction,
                modifier = Modifier.testTag("empty_state_action_button")
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(actionLabel)
            }
        }
    }
}
