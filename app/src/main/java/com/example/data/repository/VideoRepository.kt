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

    suspend fun fetchFeed(
        category: FeedCategory,
        settings: UserSettings
    ): Result<List<VideoItem>> = withContext(Dispatchers.IO) {
        val instances = orderedInstances(settings.instanceBaseUrl)
        var lastError: Throwable? = null

        for (instance in instances) {
            try {
                val rawItems = when (instance.type) {
                    InstanceType.INVIDIOUS -> {
                        val api = NetworkClient.invidiousApi(instance.baseUrl)
                        if (category == FeedCategory.TECH) {
                            api.search(query = "technology engineering science", type = "video")
                                .mapNotNull { it.toVideoItem(instance.baseUrl) }
                        } else {
                            api.getTrending(type = category.invidiousType)
                                .mapNotNull { it.toVideoItem(instance.baseUrl) }
                        }
                    }

                    InstanceType.PIPED -> {
                        val api = NetworkClient.pipedApi(instance.baseUrl)
                        if (category == FeedCategory.TRENDING) {
                            api.getTrending().mapNotNull { it.toVideoItem(instance.baseUrl) }
                        } else {
                            api.search(query = category.label, filter = "videos")
                                .items.orEmpty()
                                .mapNotNull { it.toVideoItem(instance.baseUrl) }
                        }
                    }
                }
                if (rawItems.isNotEmpty()) {
                    val filtered = applyShortsFilter(rawItems, settings.hideShorts)
                    val enriched = if (settings.deArrowEnabled) {
                        enrichTopWithDeArrow(filtered.take(10)) + filtered.drop(10)
                    } else {
                        filtered
                    }
                    return@withContext Result.success(enriched)
                }
            } catch (t: Throwable) {
                lastError = t
            }
        }
        Result.failure(lastError ?: IllegalStateException("Unable to reach any NewTube backend instance"))
    }

    suspend fun search(
        query: String,
        settings: UserSettings
    ): Result<Pair<List<VideoItem>, List<ChannelSearchResult>>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            return@withContext Result.success(emptyList<VideoItem>() to emptyList())
        }

        // Direct media URL support (MP4, HLS m3u8, DASH mpd)
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            val ytId = extractYouTubeVideoId(trimmed)
            if (ytId != null) {
                val detailResult = fetchVideoDetail(
                    fallbackItem = VideoItem(
                        videoId = ytId,
                        title = "YouTube Video ($ytId)",
                        channelName = "Loading channel...",
                        channelId = ""
                    ),
                    settings = settings
                )
                return@withContext detailResult.map { detail ->
                    listOf(detail.video) to emptyList()
                }
            }
            if (trimmed.contains(".mp4", true) ||
                trimmed.contains(".m3u8", true) ||
                trimmed.contains(".mpd", true) ||
                trimmed.contains(".webm", true)
            ) {
                val directItem = VideoItem(
                    videoId = "direct_${trimmed.hashCode()}",
                    title = trimmed.substringAfterLast('/').substringBefore('?').ifBlank { "Direct Stream" },
                    channelName = trimmed.substringAfter("://").substringBefore('/'),
                    channelId = "direct",
                    directStreamUrl = trimmed
                )
                return@withContext Result.success(listOf(directItem) to emptyList())
            }
        }

        val instances = orderedInstances(settings.instanceBaseUrl)
        var lastError: Throwable? = null

        for (instance in instances) {
            try {
                val (videos, channels) = when (instance.type) {
                    InstanceType.INVIDIOUS -> {
                        val results = NetworkClient.invidiousApi(instance.baseUrl)
                            .search(query = trimmed, type = "all")
                        val v = results.filter { it.type == "video" || it.videoId != null }
                            .mapNotNull { it.toVideoItem(instance.baseUrl) }
                        val c = results.filter { it.type == "channel" }
                            .mapNotNull { it.toChannelResult(instance.baseUrl) }
                        v to c
                    }

                    InstanceType.PIPED -> {
                        val results = NetworkClient.pipedApi(instance.baseUrl)
                            .search(query = trimmed, filter = "all")
                            .items.orEmpty()
                        val v = results.filter { it.type == "stream" || it.url?.contains("/watch?v=") == true }
                            .mapNotNull { it.toVideoItem(instance.baseUrl) }
                        val c = results.filter { it.type == "channel" || it.url?.startsWith("/channel/") == true }
                            .mapNotNull { it.toChannelResult(instance.baseUrl) }
                        v to c
                    }
                }
                val filteredVideos = applyShortsFilter(videos, settings.hideShorts)
                return@withContext Result.success(filteredVideos to channels)
            } catch (t: Throwable) {
                lastError = t
            }
        }
        Result.failure(lastError ?: IllegalStateException("Search failed on all instances"))
    }

    suspend fun fetchSubscriptionsFeed(
        subscriptions: List<SubscriptionEntity>,
        settings: UserSettings
    ): Result<List<VideoItem>> = withContext(Dispatchers.IO) {
        if (subscriptions.isEmpty()) return@withContext Result.success(emptyList())
        val instances = orderedInstances(settings.instanceBaseUrl)

        for (instance in instances) {
            try {
                val allVideos = coroutineScope {
                    subscriptions.take(10).map { sub ->
                        async {
                            runCatching {
                                when (instance.type) {
                                    InstanceType.INVIDIOUS -> {
                                        NetworkClient.invidiousApi(instance.baseUrl)
                                            .getChannelVideos(sub.channelId)
                                            .videos.orEmpty()
                                            .mapNotNull { dto ->
                                                dto.toVideoItem(instance.baseUrl)?.copy(
                                                    channelName = sub.channelName,
                                                    channelId = sub.channelId,
                                                    channelAvatarUrl = sub.avatarUrl
                                                )
                                            }
                                    }

                                    InstanceType.PIPED -> {
                                        val ch = NetworkClient.pipedApi(instance.baseUrl)
                                            .getChannel(sub.channelId)
                                        ch.relatedStreams.orEmpty().mapNotNull { dto ->
                                            dto.toVideoItem(instance.baseUrl)?.copy(
                                                channelName = sub.channelName,
                                                channelId = sub.channelId,
                                                channelAvatarUrl = sub.avatarUrl
                                            )
                                        }
                                    }
                                }
                            }.getOrDefault(emptyList())
                        }
                    }.awaitAll().flatten()
                }
                if (allVideos.isNotEmpty()) {
                    val filtered = applyShortsFilter(allVideos, settings.hideShorts)
                        .distinctBy { it.videoId }
                    return@withContext Result.success(filtered)
                }
            } catch (_: Throwable) {
                // try next instance
            }
        }
        Result.failure(IllegalStateException("Could not refresh subscription uploads right now."))
    }

    suspend fun fetchVideoDetail(
        fallbackItem: VideoItem,
        settings: UserSettings
    ): Result<VideoDetail> = withContext(Dispatchers.IO) {
        // Direct stream URL shortcut
        if (fallbackItem.directStreamUrl != null) {
            return@withContext Result.success(
                VideoDetail(
                    video = fallbackItem,
                    description = "Direct media stream: ${fallbackItem.directStreamUrl}",
                    streamOptions = listOf(
                        StreamOption(
                            label = "Direct Stream",
                            url = fallbackItem.directStreamUrl,
                            mimeType = "video/mp4",
                            isHls = fallbackItem.directStreamUrl.contains(".m3u8", true)
                        )
                    )
                )
            )
        }

        coroutineScope {
            val sponsorDeferred = async {
                if (settings.sponsorBlockEnabled) {
                    fetchSponsorSegments(fallbackItem.videoId, settings.enabledSponsorCategories)
                } else {
                    emptyList()
                }
            }
            val deArrowDeferred = async {
                if (settings.deArrowEnabled) fetchDeArrowTitle(fallbackItem.videoId) else null
            }
            val dislikeDeferred = async {
                if (settings.returnDislikeEnabled) fetchDislikeCount(fallbackItem.videoId) else null
            }

            val instances = orderedInstances(settings.instanceBaseUrl)
            var detail: VideoDetail? = null
            var lastError: Throwable? = null

            for (instance in instances) {
                try {
                    detail = when (instance.type) {
                        InstanceType.INVIDIOUS -> {
                            val dto = NetworkClient.invidiousApi(instance.baseUrl)
                                .getVideoDetail(fallbackItem.videoId)
                            val streamOptions = buildList {
                                dto.hlsUrl?.takeIf { it.isNotBlank() }?.let { hls ->
                                    add(
                                        StreamOption(
                                            label = "Auto (HLS)",
                                            url = absolutizeUrl(instance.baseUrl, hls),
                                            mimeType = "application/x-mpegURL",
                                            isHls = true
                                        )
                                    )
                                }
                                dto.formatStreams.orEmpty().forEach { stream ->
                                    val url = stream.url ?: return@forEach
                                    add(
                                        StreamOption(
                                            label = stream.qualityLabel ?: stream.quality ?: "MP4",
                                            url = absolutizeUrl(instance.baseUrl, url),
                                            mimeType = stream.type ?: "video/mp4"
                                        )
                                    )
                                }
                                dto.adaptiveFormats.orEmpty()
                                    .firstOrNull { it.audioQuality != null && it.url != null }
                                    ?.let { audio ->
                                        add(
                                            StreamOption(
                                                label = "Audio Only",
                                                url = absolutizeUrl(instance.baseUrl, audio.url!!),
                                                mimeType = audio.type ?: "audio/mp4",
                                                isAudioOnly = true
                                            )
                                        )
                                    }
                            }
                            if (streamOptions.isEmpty()) {
                                throw IllegalStateException("No playable streams from ${instance.name}")
                            }
                            val originalTitle = dto.title ?: fallbackItem.title
                            val thumb = dto.videoThumbnails.orEmpty()
                                .firstOrNull { it.quality == "maxresdefault" || it.quality == "high" }?.url
                                ?: dto.videoThumbnails.orEmpty().firstOrNull()?.url
                                ?: fallbackItem.thumbnailUrl
                            val avatar = dto.authorThumbnails.orEmpty().lastOrNull()?.url
                                ?: fallbackItem.channelAvatarUrl
                            val item = fallbackItem.copy(
                                title = originalTitle,
                                originalTitle = originalTitle,
                                channelName = dto.author ?: fallbackItem.channelName,
                                channelId = dto.authorId ?: fallbackItem.channelId,
                                channelAvatarUrl = absolutizeUrl(instance.baseUrl, avatar),
                                thumbnailUrl = absolutizeUrl(instance.baseUrl, thumb),
                                durationSeconds = dto.lengthSeconds ?: fallbackItem.durationSeconds,
                                viewCount = dto.viewCount ?: fallbackItem.viewCount,
                                publishedText = dto.publishedText ?: fallbackItem.publishedText
                            )
                            val related = applyShortsFilter(
                                dto.recommendedVideos.orEmpty().mapNotNull { it.toVideoItem(instance.baseUrl) },
                                settings.hideShorts
                            )
                            VideoDetail(
                                video = item,
                                description = dto.description.orEmpty(),
                                likeCount = dto.likeCount ?: 0L,
                                subscriberCountText = dto.subCountText.orEmpty(),
                                hlsUrl = dto.hlsUrl?.let { absolutizeUrl(instance.baseUrl, it) },
                                streamOptions = streamOptions,
                                relatedVideos = related
                            )
                        }

                        InstanceType.PIPED -> {
                            val dto = NetworkClient.pipedApi(instance.baseUrl)
                                .getStreamDetail(fallbackItem.videoId)
                            val streamOptions = buildList {
                                dto.hls?.takeIf { it.isNotBlank() }?.let { hls ->
                                    add(
                                        StreamOption(
                                            label = "Auto (HLS)",
                                            url = hls,
                                            mimeType = "application/x-mpegURL",
                                            isHls = true
                                        )
                                    )
                                }
                                dto.videoStreams.orEmpty()
                                    .filter { it.videoOnly != true && !it.url.isNullOrBlank() }
                                    .forEach { stream ->
                                        add(
                                            StreamOption(
                                                label = stream.quality ?: stream.format ?: "Video",
                                                url = stream.url!!,
                                                mimeType = stream.mimeType ?: "video/mp4"
                                            )
                                        )
                                    }
                                dto.audioStreams.orEmpty()
                                    .firstOrNull { !it.url.isNullOrBlank() }
                                    ?.let { audio ->
                                        add(
                                            StreamOption(
                                                label = "Audio Only (${audio.quality ?: "HQ"})",
                                                url = audio.url!!,
                                                mimeType = audio.mimeType ?: "audio/mp4",
                                                isAudioOnly = true
                                            )
                                        )
                                    }
                            }
                            if (streamOptions.isEmpty()) {
                                throw IllegalStateException("No playable streams from ${instance.name}")
                            }
                            val originalTitle = dto.title ?: fallbackItem.title
                            val item = fallbackItem.copy(
                                title = originalTitle,
                                originalTitle = originalTitle,
                                channelName = dto.uploader ?: fallbackItem.channelName,
                                channelId = dto.uploaderUrl?.substringAfterLast('/') ?: fallbackItem.channelId,
                                channelAvatarUrl = dto.uploaderAvatar ?: fallbackItem.channelAvatarUrl,
                                thumbnailUrl = dto.thumbnailUrl ?: fallbackItem.thumbnailUrl,
                                durationSeconds = dto.duration ?: fallbackItem.durationSeconds,
                                viewCount = dto.views ?: fallbackItem.viewCount,
                                publishedText = dto.uploadDate ?: fallbackItem.publishedText
                            )
                            val related = applyShortsFilter(
                                dto.relatedStreams.orEmpty().mapNotNull { it.toVideoItem(instance.baseUrl) },
                                settings.hideShorts
                            )
                            VideoDetail(
                                video = item,
                                description = dto.description.orEmpty(),
                                likeCount = dto.likes ?: 0L,
                                dislikeCount = dto.dislikes,
                                subscriberCountText = dto.uploaderSubscriberCount?.let { formatCompactCount(it) + " subscribers" }.orEmpty(),
                                hlsUrl = dto.hls,
                                streamOptions = streamOptions,
                                relatedVideos = related
                            )
                        }
                    }
                    break
                } catch (t: Throwable) {
                    lastError = t
                }
            }

            val segments = sponsorDeferred.await()
            val deArrowTitle = deArrowDeferred.await()
            val dislikeStats = dislikeDeferred.await()

            val resolvedDetail = detail
            if (resolvedDetail != null) {
                val updatedVideo = if (!deArrowTitle.isNullOrBlank()) {
                    resolvedDetail.video.copy(
                        title = deArrowTitle,
                        isDeArrowTitle = true
                    )
                } else {
                    resolvedDetail.video
                }
                Result.success(
                    resolvedDetail.copy(
                        video = updatedVideo,
                        sponsorSegments = segments,
                        deArrowTitle = deArrowTitle,
                        dislikeCount = dislikeStats?.dislikes ?: resolvedDetail.dislikeCount,
                        likeCount = if (resolvedDetail.likeCount > 0L) resolvedDetail.likeCount else (dislikeStats?.likes ?: 0L)
                    )
                )
            } else {
                Result.failure(lastError ?: IllegalStateException("Failed to load video stream"))
            }
        }
    }

    suspend fun testInstanceConnectivity(instanceUrl: String): Result<Int> = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            if (instanceUrl.contains("piped", ignoreCase = true)) {
                NetworkClient.pipedApi(instanceUrl).getTrending()
            } else {
                NetworkClient.invidiousApi(instanceUrl).getTrending()
            }
            Result.success((System.currentTimeMillis() - start).toInt())
        } catch (t: Throwable) {
            Result.failure(t)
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
