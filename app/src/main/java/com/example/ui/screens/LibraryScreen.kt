package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.SavedVideoEntity
import com.example.data.model.VideoItem
import com.example.ui.components.CompactVideoRow

@Composable
fun LibraryScreen(
    savedVideos: List<SavedVideoEntity>,
    onPlayVideo: (VideoItem, List<VideoItem>) -> Unit,
    onRemoveSaved: (String) -> Unit,
    onClearSaved: () -> Unit,
    onGoDiscover: () -> Unit,
    modifier: Modifier = Modifier
) {
    val videoItems = savedVideos.map { entry ->
        VideoItem(
            videoId = entry.videoId,
            title = entry.title,
            channelName = entry.channelName,
            channelId = entry.channelId,
            channelAvatarUrl = entry.channelAvatarUrl,
            thumbnailUrl = entry.thumbnailUrl,
            durationSeconds = entry.durationSeconds,
            viewCount = entry.viewCount,
            publishedText = entry.publishedText,
            directStreamUrl = entry.directStreamUrl
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Saved Queue",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f)
            )
            if (savedVideos.isNotEmpty()) {
                TextButton(
                    onClick = onClearSaved,
                    modifier = Modifier.testTag("clear_saved_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteSweep,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Clear")
                }
            }
        }

        if (videoItems.isEmpty()) {
            EmptyStatePanel(
                title = "No Saved Videos",
                subtitle = "Tap the bookmark icon on any video to save it to your Watch Later queue for continuous playback.",
                actionLabel = "Explore Videos",
                onAction = onGoDiscover
            )
        } else {
            Button(
                onClick = { onPlayVideo(videoItems.first(), videoItems) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("play_saved_queue_button")
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Play Queue (${videoItems.size} videos)")
            }

            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(videoItems, key = { it.videoId }) { video ->
                    CompactVideoRow(
                        video = video,
                        onClick = { onPlayVideo(video, videoItems) },
                        onRemove = { onRemoveSaved(video.videoId) }
                    )
                }
            }
        }
    }
}
