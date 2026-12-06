package com.example.data.repository

import com.example.data.local.NewTubeDatabase
import com.example.data.local.SavedVideoEntity
import com.example.data.local.SubscriptionEntity
import com.example.data.local.UserSettings
import com.example.data.local.WatchHistoryEntity
import com.example.data.model.BackendInstance
import com.example.data.model.CURATED_INSTANCES
import com.example.data.model.ChannelSearchResult
import com.example.data.model.FeedCategory
import com.example.data.model.InstanceType
import com.example.data.model.SponsorCategory
import com.example.data.model.SponsorSegment
import com.example.data.model.StreamOption
import com.example.data.model.VideoDetail
import com.example.data.model.VideoItem
import com.example.data.remote.InnerTubeApi
import com.example.data.remote.InvidiousVideoItemDto
import com.example.data.remote.NetworkClient
import com.example.data.remote.PipedStreamItemDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import retrofit2.HttpException

class VideoRepository(private val database: NewTubeDatabase) {

    private val subscriptionDao = database.subscriptionDao()
    private val historyDao = database.watchHistoryDao()
    private val savedDao = database.savedVideoDao()

    val subscriptionsFlow: Flow<List<SubscriptionEntity>> = subscriptionDao.observeAll()
    val historyFlow: Flow<List<WatchHistoryEntity>> = historyDao.observeAll()
    val savedVideosFlow: Flow<List<SavedVideoEntity>> = savedDao.observeAll()

    fun observeIsSubscribed(channelId: String): Flow<Boolean> =
        subscriptionDao.observeIsSubscribed(channelId)

    fun observeIsSaved(videoId: String): Flow<Boolean> =
        savedDao.observeIsSaved(videoId)

    suspend fun toggleSubscription(
        channelId: String,
        channelName: String,
        avatarUrl: String,
        subscriberCountText: String = "",
        currentlySubscribed: Boolean
    ) {
        if (currentlySubscribed) {
            subscriptionDao.deleteByChannelId(channelId)
        } else {
            subscriptionDao.insert(
                SubscriptionEntity(
                    channelId = channelId,
                    channelName = channelName,
                    avatarUrl = avatarUrl,
                    subscriberCountText = subscriberCountText
                )
            )
        }
    }

    suspend fun recordHistory(video: VideoItem, positionMs: Long = 0L) {
        historyDao.upsert(
            WatchHistoryEntity(
                videoId = video.videoId,
                title = video.title,
                channelName = video.channelName,
                channelId = video.channelId,
                channelAvatarUrl = video.channelAvatarUrl,
                thumbnailUrl = video.thumbnailUrl,
                durationSeconds = video.durationSeconds,
                viewCount = video.viewCount,
                publishedText = video.publishedText,
                lastPositionMs = positionMs,
                watchedAt = System.currentTimeMillis(),
                directStreamUrl = video.directStreamUrl
            )
        )
    }

    suspend fun updateHistoryProgress(videoId: String, positionMs: Long) {
        historyDao.updateProgress(videoId, positionMs, System.currentTimeMillis())
    }

    suspend fun getResumePositionMs(videoId: String): Long =
        historyDao.getLastPositionMs(videoId) ?: 0L

    suspend fun removeHistoryItem(videoId: String) = historyDao.deleteByVideoId(videoId)

    suspend fun clearHistory() = historyDao.clearAll()

    suspend fun toggleSavedVideo(video: VideoItem, currentlySaved: Boolean) {
        if (currentlySaved) {
            savedDao.deleteByVideoId(video.videoId)
        } else {
            savedDao.insert(
                SavedVideoEntity(
                    videoId = video.videoId,
                    title = video.title,
                    channelName = video.channelName,
                    channelId = video.channelId,
                    channelAvatarUrl = video.channelAvatarUrl,
                    thumbnailUrl = video.thumbnailUrl,
                    durationSeconds = video.durationSeconds,
                    viewCount = video.viewCount,
                    publishedText = video.publishedText,
                    directStreamUrl = video.directStreamUrl
                )
            )
        }
    }

    suspend fun removeSavedVideo(videoId: String) = savedDao.deleteByVideoId(videoId)

    suspend fun clearSavedVideos() = savedDao.clearAll()

    private fun orderedInstances(primaryUrl: String): List<BackendInstance> {
        val normalizedPrimary = if (primaryUrl.endsWith("/")) primaryUrl else "$primaryUrl/"
        val matchingCurated = CURATED_INSTANCES.firstOrNull {
            it.baseUrl.equals(normalizedPrimary, ignoreCase = true)
        }
        val primary = matchingCurated ?: BackendInstance(
            name = "Custom Instance",
            baseUrl = normalizedPrimary,
            type = if (normalizedPrimary.contains("piped", ignoreCase = true)) {
                InstanceType.PIPED
            } else {
                InstanceType.INVIDIOUS
            }
        )
        return listOf(primary) + CURATED_INSTANCES.filterNot {
            it.baseUrl.equals(primary.baseUrl, ignoreCase = true)
        }
    }

    suspend fun fetchFeed(category: FeedCategory, settings: UserSettings): Result<List<VideoItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val items = try {
                    InnerTubeApi.feed(category.label)
                } catch (innerTubeError: Exception) {
                    try {
                        fetchCommunityFeed(category, settings.instanceBaseUrl)
                    } catch (fallbackError: Exception) {
                        throw java.io.IOException(
                            "YouTube feed failed (${innerTubeError.message ?: "HTTP error"}); " +
                                "backup instances also failed (${fallbackError.message ?: "connection error"}).",
                            fallbackError
                        )
                    }
                }
                val filtered = applyShortsFilter(items, settings.hideShorts)
                if (settings.deArrowEnabled) enrichTopWithDeArrow(filtered.take(10)) + filtered.drop(10) else filtered
            }
        }

    private suspend fun fetchCommunityFeed(category: FeedCategory, primaryUrl: String): List<VideoItem> {
        var lastError: Exception? = null
        for (instance in orderedInstances(primaryUrl)) {
            try {
                val items = when (instance.type) {
                    InstanceType.INVIDIOUS -> {
                        val type = when (category) {
                            FeedCategory.HOME, FeedCategory.TRENDING -> "default"
                            FeedCategory.TECH -> "news"
                            FeedCategory.MUSIC -> "music"
                            FeedCategory.GAMING -> "gaming"
                            FeedCategory.MOVIES -> "movies"
                        }
                        val api = NetworkClient.invidiousApi(instance.baseUrl)
                        if (category == FeedCategory.TECH) {
                            api.search("science technology", type = "video").mapNotNull { it.toVideoItem(instance.baseUrl) }
                        } else {
                            api.getTrending(type = type).mapNotNull { it.toVideoItem(instance.baseUrl) }
                        }
                    }
                    InstanceType.PIPED -> {
                        val api = NetworkClient.pipedApi(instance.baseUrl)
                        if (category == FeedCategory.HOME || category == FeedCategory.TRENDING) {
                            api.getTrending().mapNotNull { it.toVideoItem(instance.baseUrl) }
                        } else {
                            val query = when (category) {
                                FeedCategory.TECH -> "science technology"
                                FeedCategory.MUSIC -> "music"
                                FeedCategory.GAMING -> "gaming"
                                FeedCategory.MOVIES -> "movie trailers"
                                else -> "popular videos"
                            }
                            api.search(query).items.orEmpty().mapNotNull { it.toVideoItem(instance.baseUrl) }
                        }
                    }
                }
                if (items.isNotEmpty()) return items.distinctBy { it.videoId }
                lastError = java.io.IOException("${instance.name} returned an empty feed.")
            } catch (error: Exception) {
                lastError = error
            }
        }
        throw lastError ?: java.io.IOException("No community backend returned videos.")
    }

    suspend fun search(query: String, settings: UserSettings): Result<Pair<List<VideoItem>, List<ChannelSearchResult>>> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isBlank()) return@withContext Result.success(emptyList<VideoItem>() to emptyList())
            if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                val ytId = extractYouTubeVideoId(trimmed)
                if (ytId != null) {
                    val result = fetchVideoDetail(VideoItem(videoId = ytId, title = "YouTube Video", channelName = "Loading...", channelId = ""), settings)
                    return@withContext result.map { listOf(it.video) to emptyList() }
                }
                if (listOf(".mp4", ".m3u8", ".mpd", ".webm").any { trimmed.contains(it, true) }) {
                    val item = VideoItem(videoId = "direct_${trimmed.hashCode()}", title = trimmed.substringAfterLast('/').substringBefore('?').ifBlank { "Direct Stream" }, channelName = trimmed.substringAfter("://").substringBefore('/'), channelId = "direct", directStreamUrl = trimmed)
                    return@withContext Result.success(listOf(item) to emptyList())
                }
            }
            runCatching {
                val (videos, channels) = InnerTubeApi.search(trimmed)
                applyShortsFilter(videos, settings.hideShorts) to channels
            }
        }

    suspend fun fetchSubscriptionsFeed(subscriptions: List<SubscriptionEntity>, settings: UserSettings): Result<List<VideoItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val accountFeed = if (com.example.data.auth.DeviceCodeAuthManager.currentAccessToken() != null) {
                    runCatching { InnerTubeApi.subscriptionsFeed() }.getOrDefault(emptyList())
                } else emptyList()
                val items = if (accountFeed.isNotEmpty()) {
                    accountFeed
                } else if (subscriptions.isNotEmpty()) {
                    coroutineScope {
                        subscriptions.take(20).map { sub ->
                            async {
                                runCatching {
                                    InnerTubeApi.channelVideos(sub.channelId).map { item ->
                                        item.copy(
                                            channelName = item.channelName.ifBlank { sub.channelName },
                                            channelId = item.channelId.ifBlank { sub.channelId },
                                            channelAvatarUrl = item.channelAvatarUrl.ifBlank { sub.avatarUrl }
                                        )
                                    }
                                }.getOrDefault(emptyList())
                            }
                        }.awaitAll().flatten().distinctBy { it.videoId }
                    }
                } else emptyList()
                applyShortsFilter(items, settings.hideShorts)
            }
        }

    suspend fun fetchVideoDetail(fallbackItem: VideoItem, settings: UserSettings): Result<VideoDetail> =
        withContext(Dispatchers.IO) {
            if (fallbackItem.directStreamUrl != null) {
                return@withContext Result.success(VideoDetail(
                    video = fallbackItem,
                    description = "Direct media stream: ${fallbackItem.directStreamUrl}",
                    streamOptions = listOf(StreamOption(
                        label = "Direct Stream", url = fallbackItem.directStreamUrl,
                        mimeType = if (fallbackItem.directStreamUrl.contains(".m3u8", true)) "application/x-mpegURL" else "video/mp4",
                        isHls = fallbackItem.directStreamUrl.contains(".m3u8", true)
                    ))
                ))
            }
            coroutineScope {
                val sponsorDeferred = async { if (settings.sponsorBlockEnabled) fetchSponsorSegments(fallbackItem.videoId, settings.enabledSponsorCategories) else emptyList() }
                val deArrowDeferred = async { if (settings.deArrowEnabled) fetchDeArrowTitle(fallbackItem.videoId) else null }
                val dislikeDeferred = async { if (settings.returnDislikeEnabled) fetchDislikeCount(fallbackItem.videoId) else null }
                val extracted = runCatching { InnerTubeApi.video(fallbackItem.videoId) }
                val segments = sponsorDeferred.await()
                val cleanTitle = deArrowDeferred.await()
                val dislikes = dislikeDeferred.await()
                extracted.map { detail ->
                    detail.copy(
                        video = detail.video.copy(
                            channelAvatarUrl = fallbackItem.channelAvatarUrl.ifBlank { detail.video.channelAvatarUrl },
                            title = cleanTitle?.takeIf { it.isNotBlank() } ?: detail.video.title,
                            isDeArrowTitle = !cleanTitle.isNullOrBlank()
                        ),
                        sponsorSegments = segments,
                        deArrowTitle = cleanTitle,
                        dislikeCount = dislikes?.dislikes ?: detail.dislikeCount,
                        likeCount = if (detail.likeCount > 0L) detail.likeCount else (dislikes?.likes ?: 0L)
                    )
                }
            }
        }

    suspend fun testInstanceConnectivity(instanceUrl: String): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val normalized = if (instanceUrl.endsWith("/")) instanceUrl else "${instanceUrl}/"
                val known = CURATED_INSTANCES.firstOrNull { it.baseUrl.equals(normalized, true) }
                val type = known?.type ?: if (normalized.contains("piped", true)) InstanceType.PIPED else InstanceType.INVIDIOUS
                val started = System.currentTimeMillis()
                val count = when (type) {
                    InstanceType.PIPED -> NetworkClient.pipedApi(normalized).getTrending().size
                    InstanceType.INVIDIOUS -> NetworkClient.invidiousApi(normalized).getTrending().size
                }
                if (count == 0) throw java.io.IOException("The selected instance returned no videos.")
                (System.currentTimeMillis() - started).toInt()
            }
        }

    private suspend fun enrichTopWithDeArrow(items: List<VideoItem>): List<VideoItem> = coroutineScope {
        items.map { item ->
            async {
                val clean = fetchDeArrowTitle(item.videoId)
                if (!clean.isNullOrBlank()) {
                    item.copy(title = clean, isDeArrowTitle = true)
                } else {
                    item
                }
            }
        }.awaitAll()
    }

    private suspend fun fetchSponsorSegments(
        videoId: String,
        categories: Set<SponsorCategory>
    ): List<SponsorSegment> {
        if (categories.isEmpty()) return emptyList()
        val categoriesJson = categories.joinToString(prefix = "[", postfix = "]") { "\"${it.apiKey}\"" }
        return try {
            NetworkClient.sponsorBlockApi.getSkipSegments(videoId, categoriesJson)
                .mapNotNull { dto ->
                    val seg = dto.segment ?: return@mapNotNull null
                    if (seg.size < 2) return@mapNotNull null
                    val cat = dto.category?.let { SponsorCategory.fromApiKey(it) } ?: return@mapNotNull null
                    SponsorSegment(
                        uuid = dto.UUID ?: "${seg[0]}-${seg[1]}",
                        startSeconds = seg[0],
                        endSeconds = seg[1],
                        category = cat
                    )
                }
                .sortedBy { it.startSeconds }
        } catch (_: HttpException) {
            emptyList()
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private suspend fun fetchDeArrowTitle(videoId: String): String? {
        return try {
            val response = NetworkClient.sponsorBlockApi.getDeArrowBranding(videoId)
            response.titles.orEmpty()
                .filter { it.original != true && !it.title.isNullOrBlank() }
                .maxByOrNull { it.votes ?: 0 }
                ?.title
        } catch (_: Throwable) {
            null
        }
    }

    private suspend fun fetchDislikeCount(videoId: String) = try {
        NetworkClient.returnDislikeApi.getVotes(videoId)
    } catch (_: Throwable) {
        null
    }

    private fun applyShortsFilter(items: List<VideoItem>, hideShorts: Boolean): List<VideoItem> {
        if (!hideShorts) return items
        return items.filterNot { item ->
            item.isShort ||
                (item.durationSeconds in 1..60 && item.title.contains("#short", ignoreCase = true))
        }
    }

    private fun extractYouTubeVideoId(url: String): String? {
        val patterns = listOf(
            Regex("""[?&]v=([a-zA-Z0-9_-]{11})"""),
            Regex("""youtu\.be/([a-zA-Z0-9_-]{11})"""),
            Regex("""youtube\.com/shorts/([a-zA-Z0-9_-]{11})"""),
            Regex("""youtube\.com/embed/([a-zA-Z0-9_-]{11})""")
        )
        return patterns.firstNotNullOfOrNull { it.find(url)?.groupValues?.getOrNull(1) }
    }

    private fun InvidiousVideoItemDto.toVideoItem(baseUrl: String): VideoItem? {
        val id = videoId ?: return null
        val thumb = videoThumbnails.orEmpty()
            .firstOrNull { it.quality == "medium" || it.quality == "high" }?.url
            ?: videoThumbnails.orEmpty().firstOrNull()?.url
            ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg"
        val avatar = authorThumbnails.orEmpty().lastOrNull()?.url.orEmpty()
        val rawTitle = title ?: "Untitled Video"
        return VideoItem(
            videoId = id,
            title = rawTitle,
            originalTitle = rawTitle,
            channelName = author ?: "Unknown Channel",
            channelId = authorId.orEmpty(),
            channelAvatarUrl = absolutizeUrl(baseUrl, avatar),
            thumbnailUrl = absolutizeUrl(baseUrl, thumb),
            durationSeconds = lengthSeconds ?: 0,
            viewCount = viewCount ?: 0L,
            publishedText = publishedText.orEmpty(),
            isLive = liveNow == true,
            isShort = isShort == true
        )
    }

    private fun InvidiousVideoItemDto.toChannelResult(baseUrl: String): ChannelSearchResult? {
        val id = authorId ?: return null
        val avatar = authorThumbnails.orEmpty().lastOrNull()?.url.orEmpty()
        return ChannelSearchResult(
            channelId = id,
            name = author ?: "Channel",
            avatarUrl = absolutizeUrl(baseUrl, avatar),
            subscriberCountText = subCount?.let { "${formatCompactCount(it)} subscribers" }.orEmpty(),
            description = description.orEmpty()
        )
    }

    private fun PipedStreamItemDto.toVideoItem(baseUrl: String): VideoItem? {
        val rawUrl = url ?: return null
        val id = rawUrl.substringAfter("v=", "").substringBefore('&')
            .ifBlank { rawUrl.substringAfterLast('/') }
        if (id.isBlank()) return null
        val rawTitle = title ?: "Untitled Video"
        return VideoItem(
            videoId = id,
            title = rawTitle,
            originalTitle = rawTitle,
            channelName = uploaderName ?: "Unknown Channel",
            channelId = uploaderUrl?.substringAfterLast('/').orEmpty(),
            channelAvatarUrl = uploaderAvatar.orEmpty(),
            thumbnailUrl = thumbnail ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg",
            durationSeconds = duration ?: 0,
            viewCount = views ?: 0L,
            publishedText = uploadedDate.orEmpty(),
            isLive = (duration ?: 0) <= 0,
            isShort = isShort == true || rawUrl.contains("/shorts/")
        )
    }

    private fun PipedStreamItemDto.toChannelResult(baseUrl: String): ChannelSearchResult? {
        val id = url?.substringAfterLast('/') ?: return null
        return ChannelSearchResult(
            channelId = id,
            name = name ?: uploaderName ?: "Channel",
            avatarUrl = thumbnail ?: uploaderAvatar.orEmpty(),
            subscriberCountText = subscribers?.let { "${formatCompactCount(it)} subscribers" }.orEmpty(),
            description = description.orEmpty()
        )
    }

    private fun absolutizeUrl(baseUrl: String, url: String): String {
        if (url.isBlank()) return ""
        if (url.startsWith("http://") || url.startsWith("https://")) return url
        if (url.startsWith("//")) return "https:$url"
        val cleanBase = baseUrl.trimEnd('/')
        val cleanPath = if (url.startsWith("/")) url else "/$url"
        return "$cleanBase$cleanPath"
    }
}

fun formatCompactCount(count: Long): String {
    return when {
        count >= 1_000_000_000 -> String.format("%.1fB", count / 1_000_000_000.0)
        count >= 1_000_000 -> String.format("%.1fM", count / 1_000_000.0)
        count >= 1_000 -> String.format("%.1fK", count / 1_000.0)
        else -> count.toString()
    }
}

fun formatDuration(seconds: Int): String {
    if (seconds <= 0) return "LIVE"
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) {
        String.format("%d:%02d:%02d", h, m, s)
    } else {
        String.format("%d:%02d", m, s)
    }
}

fun formatDurationMs(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L).toInt()
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return if (h > 0) {
        String.format("%d:%02d:%02d", h, m, s)
    } else {
        String.format("%d:%02d", m, s)
    }
}
