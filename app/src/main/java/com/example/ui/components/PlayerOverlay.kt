package com.example.ui.components

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.example.data.model.VideoItem
import com.example.data.repository.formatCompactCount
import com.example.data.repository.formatDuration
import com.example.ui.PlayerUiState
import com.example.ui.theme.DeArrowGold
import com.example.ui.theme.SponsorEmerald

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerOverlay(
    player: Player,
    playerState: PlayerUiState,
    isSubscribed: Boolean,
    isSaved: Boolean,
    onMinimize: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectStream: (Int) -> Unit,
    onToggleFullscreen: () -> Unit,
    onEnterPip: () -> Unit,
    onUnskipSegment: () -> Unit,
    onToggleOriginalTitle: () -> Unit,
    onToggleSubscribe: () -> Unit,
    onToggleSave: () -> Unit,
    onPlayRelated: (VideoItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val video = playerState.detail?.video ?: playerState.currentVideo ?: return

    BackHandler {
        if (playerState.isFullscreen) {
            onToggleFullscreen()
        } else {
            onMinimize()
        }
    }

    if (playerState.isInPipMode || playerState.isFullscreen) {
        PlayerSurfaceBox(
            player = player,
            playerState = playerState,
            onMinimize = onMinimize,
            onTogglePlayPause = onTogglePlayPause,
            onSeekTo = onSeekTo,
            onSeekBy = onSeekBy,
            onSelectSpeed = onSelectSpeed,
            onSelectStream = onSelectStream,
            onToggleFullscreen = onToggleFullscreen,
            onEnterPip = onEnterPip,
            onUnskipSegment = onUnskipSegment,
            modifier = modifier.fillMaxSize()
        )
        return
    }

    var descriptionExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        PlayerSurfaceBox(
            player = player,
            playerState = playerState,
            onMinimize = {
                if (playerState.isFullscreen) onToggleFullscreen() else onMinimize()
            },
            onTogglePlayPause = onTogglePlayPause,
            onSeekTo = onSeekTo,
            onSeekBy = onSeekBy,
            onSelectSpeed = onSelectSpeed,
            onSelectStream = onSelectStream,
            onToggleFullscreen = onToggleFullscreen,
            onEnterPip = onEnterPip,
            onUnskipSegment = onUnskipSegment
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                val hasDeArrow = !playerState.detail?.deArrowTitle.isNullOrBlank() &&
                    playerState.detail?.deArrowTitle != video.originalTitle
                val displayTitle = if (playerState.showOriginalTitle && hasDeArrow) {
                    video.originalTitle
                } else {
                    video.title
                }

                Column {
                    if (hasDeArrow) {
                        Surface(
                            modifier = Modifier
                                .padding(bottom = 8.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onToggleOriginalTitle)
                                .testTag("dearrow_toggle_chip"),
                            color = DeArrowGold.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = DeArrowGold,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = if (playerState.showOriginalTitle) {
                                        "Showing Original Title · Tap for DeArrow"
                                    } else {
                                        "DeArrow Clean Title · Tap for Original"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DeArrowGold
                                )
                            }
                        }
                    }

                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    val meta = buildList {
                        if (video.viewCount > 0L) add("${formatCompactCount(video.viewCount)} views")
                        if (video.publishedText.isNotBlank()) add(video.publishedText)
                        if (playerState.detail?.sponsorSegments?.isNotEmpty() == true) {
                            add("${playerState.detail.sponsorSegments.size} SponsorBlock segments")
                        }
                    }
                    if (meta.isNotEmpty()) {
                        Text(
                            text = meta.joinToString(" · "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Like / Return YouTube Dislike Ratio & Actions
            item {
                val detail = playerState.detail
                val likes = detail?.likeCount ?: 0L
                val dislikes = detail?.dislikeCount

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (likes > 0L || (dislikes != null && dislikes >= 0L)) {
                        val totalVotes = (likes + (dislikes ?: 0L)).coerceAtLeast(1L)
                        val likeRatio = (likes.toFloat() / totalVotes.toFloat()).coerceIn(0f, 1f)
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ThumbUp,
                                            contentDescription = "Likes",
                                            tint = SponsorEmerald,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = formatCompactCount(likes),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    if (dislikes != null) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "${formatCompactCount(dislikes)} dislikes (RYD)",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Icon(
                                                imageVector = Icons.Outlined.ThumbDown,
                                                contentDescription = "Return YouTube Dislike count",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                                if (dislikes != null) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    LinearProgressIndicator(
                                        progress = { likeRatio },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp)),
                                        color = SponsorEmerald,
                                        trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onToggleSave,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("watch_save_button")
                        ) {
                            Icon(
                                imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isSaved) "Saved" else "Save")
                        }

                        val audioIndex = playerState.detail?.streamOptions?.indexOfFirst { it.isAudioOnly } ?: -1
                        if (audioIndex >= 0) {
                            val isAudioActive = playerState.selectedStreamIndex == audioIndex
                            FilledTonalButton(
                                onClick = {
                                    onSelectStream(if (isAudioActive) 0 else audioIndex)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("audio_only_toggle")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Headphones,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isAudioActive) "Video" else "Audio")
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                val shareUrl = video.directStreamUrl
                                    ?: "https://www.youtube.com/watch?v=${video.videoId}"
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, video.title)
                                    putExtra(Intent.EXTRA_TEXT, "${video.title}\n$shareUrl")
                                }
                                context.startActivity(Intent.createChooser(intent, "Share video"))
                            },
                            modifier = Modifier.testTag("watch_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = "Share video",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Channel Row
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ChannelAvatar(
                            avatarUrl = video.channelAvatarUrl,
                            channelName = video.channelName,
                            size = 44.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = video.channelName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subText = playerState.detail?.subscriberCountText.orEmpty()
                            if (subText.isNotBlank()) {
                                Text(
                                    text = subText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (video.channelId.isNotBlank() && video.channelId != "direct") {
                            Button(
                                onClick = onToggleSubscribe,
                                colors = if (isSubscribed) {
                                    ButtonDefaults.filledTonalButtonColors()
                                } else {
                                    ButtonDefaults.buttonColors()
                                },
                                modifier = Modifier.testTag("watch_subscribe_button")
                            ) {
                                Icon(
                                    imageVector = if (isSubscribed) {
                                        Icons.Rounded.NotificationsActive
                                    } else {
                                        Icons.Rounded.NotificationsNone
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isSubscribed) "Subscribed" else "Subscribe")
                            }
                        }
                    }
                }
            }

            // SponsorBlock Segments Jump Chips
            val segments = playerState.detail?.sponsorSegments.orEmpty()
            if (segments.isNotEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = SponsorEmerald,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "SponsorBlock Segments (${segments.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                segments.forEach { seg ->
                                    Surface(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { onSeekTo(seg.endMs) },
                                        color = seg.category.color.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = "${seg.category.displayName} ${formatDuration(seg.startSeconds.toInt())}–${formatDuration(seg.endSeconds.toInt())}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = seg.category.color,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Description
            val description = playerState.detail?.description.orEmpty()
            if (description.isNotBlank()) {
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { descriptionExpanded = !descriptionExpanded },
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Description",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Icon(
                                    imageVector = if (descriptionExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (descriptionExpanded) "Collapse description" else "Expand description",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = if (descriptionExpanded) Int.MAX_VALUE else 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Up Next Queue
            if (playerState.upNextQueue.isNotEmpty()) {
                item {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Up Next",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                items(playerState.upNextQueue, key = { it.videoId }) { related ->
                    CompactVideoRow(
                        video = related,
                        onClick = { onPlayRelated(related) }
                    )
                }
            }
        }
    }
}
