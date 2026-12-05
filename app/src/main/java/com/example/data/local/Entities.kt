package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "subscriptions")
data class SubscriptionEntity(
    @PrimaryKey val channelId: String,
    val channelName: String,
    val avatarUrl: String,
    val subscriberCountText: String = "",
    val subscribedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "watch_history")
data class WatchHistoryEntity(
    @PrimaryKey val videoId: String,
    val title: String,
    val channelName: String,
    val channelId: String,
    val channelAvatarUrl: String,
    val thumbnailUrl: String,
    val durationSeconds: Int,
    val viewCount: Long,
    val publishedText: String,
    val lastPositionMs: Long = 0L,
    val watchedAt: Long = System.currentTimeMillis(),
    val directStreamUrl: String? = null
)

@Entity(tableName = "saved_videos")
data class SavedVideoEntity(
    @PrimaryKey val videoId: String,
    val title: String,
    val channelName: String,
    val channelId: String,
    val channelAvatarUrl: String,
    val thumbnailUrl: String,
    val durationSeconds: Int,
    val viewCount: Long,
    val publishedText: String,
    val savedAt: Long = System.currentTimeMillis(),
    val isOfflinePreferred: Boolean = false,
    val directStreamUrl: String? = null
)
