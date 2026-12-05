package com.example.ui

import android.app.Activity
import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import com.example.data.auth.GoogleAuthManager
import com.example.data.auth.GoogleAccountState
import com.example.data.local.NewTubeDatabase
import com.example.data.local.SavedVideoEntity
import com.example.data.local.SettingsDataStore
import com.example.data.local.SubscriptionEntity
import com.example.data.local.UserSettings
import com.example.data.local.WatchHistoryEntity
import com.example.data.model.AppTab
import com.example.data.model.ChannelSearchResult
import com.example.data.model.FeedCategory
import com.example.data.model.SponsorCategory
import com.example.data.model.SponsorSegment
import com.example.data.model.StreamOption
import com.example.data.model.VideoDetail
import com.example.data.model.VideoItem
import com.example.data.repository.VideoRepository
import com.example.player.PlaybackService
import com.example.player.PlayerHolder
import com.example.ui.theme.ThemePreference
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface FeedUiState {
    data object Loading : FeedUiState
    data class Success(val videos: List<VideoItem>) : FeedUiState
    data class Error(val message: String) : FeedUiState
}

data class SearchUiState(
    val isActive: Boolean = false,
    val query: String = "",
    val isLoading: Boolean = false,
    val videos: List<VideoItem> = emptyList(),
    val channels: List<ChannelSearchResult> = emptyList(),
    val error: String? = null
)

data class PlayerUiState(
    val currentVideo: VideoItem? = null,
    val detail: VideoDetail? = null,
    val isLoadingStream: Boolean = false,
    val streamError: String? = null,
    val isPlayerExpanded: Boolean = false,
    val isFullscreen: Boolean = false,
    val isInPipMode: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val selectedStreamIndex: Int = 0,
    val showOriginalTitle: Boolean = false,
    val lastSkippedToast: SkipToastInfo? = null,
    val upNextQueue: List<VideoItem> = emptyList()
)

data class SkipToastInfo(
    val segment: SponsorSegment,
    val resumeFromMs: Long,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class SubscriptionsUiState(
    val isLoading: Boolean = false,
    val selectedChannelId: String? = null,
    val feedVideos: List<VideoItem> = emptyList(),
    val error: String? = null
)

class NewTubeViewModel(application: Application) : AndroidViewModel(application) {

    private val database = NewTubeDatabase.getInstance(application)
    private val repository = VideoRepository(database)
    private val settingsStore = SettingsDataStore(application)
    private val googleAuthManager = GoogleAuthManager(application)
    val googleAccountState: StateFlow<GoogleAccountState> = googleAuthManager.state

    val player = PlayerHolder.getOrCreate(application)

    val settings: StateFlow<UserSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserSettings())

    val subscriptions: StateFlow<List<SubscriptionEntity>> = repository.subscriptionsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val watchHistory: StateFlow<List<WatchHistoryEntity>> = repository.historyFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedVideos: StateFlow<List<SavedVideoEntity>> = repository.savedVideosFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedTab = MutableStateFlow(AppTab.HOME)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _selectedCategory = MutableStateFlow(FeedCategory.HOME)
    val selectedCategory: StateFlow<FeedCategory> = _selectedCategory.asStateFlow()

    private val _feedState = MutableStateFlow<FeedUiState>(FeedUiState.Loading)
    val feedState: StateFlow<FeedUiState> = _feedState.asStateFlow()

    private val _searchState = MutableStateFlow(SearchUiState())
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()

    private val _subscriptionsUiState = MutableStateFlow(SubscriptionsUiState())
    val subscriptionsUiState: StateFlow<SubscriptionsUiState> = _subscriptionsUiState.asStateFlow()

    private val _playerState = MutableStateFlow(PlayerUiState())
    val playerState: StateFlow<PlayerUiState> = _playerState.asStateFlow()

    private val _instanceTestStatus = MutableStateFlow<String?>(null)
    val instanceTestStatus: StateFlow<String?> = _instanceTestStatus.asStateFlow()

    val isCurrentChannelSubscribed: StateFlow<Boolean> = combine(
        _playerState,
        subscriptions
    ) { pState, subs ->
        val channelId = pState.detail?.video?.channelId ?: pState.currentVideo?.channelId
        !channelId.isNullOrBlank() && subs.any { it.channelId == channelId }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val isCurrentVideoSaved: StateFlow<Boolean> = combine(
        _playerState,
        savedVideos
    ) { pState, saved ->
        val videoId = pState.currentVideo?.videoId
        !videoId.isNullOrBlank() && saved.any { it.videoId == videoId }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val skippedSegmentIdsThisPlay = mutableSetOf<String>()
    private var lastSavedProgressMs = -1L

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _playerState.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _playerState.update {
                it.copy(
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    durationMs = player.duration.coerceAtLeast(0L)
                )
            }
            if (playbackState == Player.STATE_ENDED && settings.value.autoplayNext) {
                playNextInQueue()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            _playerState.update {
                it.copy(
                    streamError = error.localizedMessage ?: "Playback error occurred. Try switching stream quality or backend instance.",
                    isBuffering = false
                )
            }
        }
    }

    init {
        player.addListener(playerListener)
        loadHomeFeed()
        startPlaybackProgressLoop()
    }

    fun signInWithGoogle(activity: Activity) {
        viewModelScope.launch { googleAuthManager.signIn(activity) }
    }

    fun signOutFromGoogle(activity: Activity) {
        viewModelScope.launch { googleAuthManager.signOut(activity) }
    }

    private fun startPlaybackProgressLoop() {
        viewModelScope.launch {
            while (true) {
                delay(400L)
                val currentVideo = _playerState.value.currentVideo ?: continue
                val posMs = player.currentPosition.coerceAtLeast(0L)
                val durMs = player.duration.coerceAtLeast(0L)

                _playerState.update { state ->
                    val expiredToast = state.lastSkippedToast?.let { toast ->
                        if (System.currentTimeMillis() - toast.createdAtMs > 5000L) null else toast
                    }
                    state.copy(
                        currentPositionMs = posMs,
                        durationMs = if (durMs > 0L) durMs else (currentVideo.durationSeconds * 1000L),
                        lastSkippedToast = expiredToast
                    )
                }

                // SponsorBlock Auto-Skip Check
                val activeSettings = settings.value
                if (activeSettings.sponsorBlockEnabled && player.isPlaying) {
                    val segments = _playerState.value.detail?.sponsorSegments.orEmpty()
                    val matchingSegment = segments.firstOrNull { seg ->
                        seg.category in activeSettings.enabledSponsorCategories &&
                            !skippedSegmentIdsThisPlay.contains(seg.uuid) &&
                            posMs in seg.startMs until seg.endMs
                    }
                    if (matchingSegment != null) {
                        skippedSegmentIdsThisPlay.add(matchingSegment.uuid)
                        val targetMs = matchingSegment.endMs.coerceAtLeast(posMs + 500L)
                        player.seekTo(targetMs)
                        _playerState.update {
                            it.copy(
                                lastSkippedToast = SkipToastInfo(
                                    segment = matchingSegment,
                                    resumeFromMs = posMs
                                )
                            )
                        }
                        settingsStore.recordSkippedSegment(
                            matchingSegment.endSeconds - matchingSegment.startSeconds
                        )
                    }
                }

                // Periodically persist watch history progress
                if (player.isPlaying && kotlin.math.abs(posMs - lastSavedProgressMs) >= 4000L) {
                    lastSavedProgressMs = posMs
                    repository.updateHistoryProgress(currentVideo.videoId, posMs)
                }
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
        if (tab == AppTab.SUBSCRIPTIONS && _subscriptionsUiState.value.feedVideos.isEmpty()) {
            refreshSubscriptionsFeed()
        }
    }

    fun selectCategory(category: FeedCategory) {
        _selectedCategory.value = category
        loadHomeFeed(category)
    }

    fun loadHomeFeed(category: FeedCategory = _selectedCategory.value) {
        viewModelScope.launch {
            _feedState.value = FeedUiState.Loading
            val activeSettings = settingsStore.settingsFlow.first()
            repository.fetchFeed(category, activeSettings)
                .onSuccess { videos ->
                    _feedState.value = FeedUiState.Success(videos)
                }
                .onFailure { err ->
                    _feedState.value = FeedUiState.Error(
                        err.localizedMessage ?: "Could not load video feed. Check your network or switch backend instance in You > Settings."
                    )
                }
        }
    }

    fun setSearchActive(active: Boolean) {
        _searchState.update {
            it.copy(
                isActive = active,
                error = if (!active) null else it.error
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _searchState.update { it.copy(query = query) }
    }

    fun submitSearch(query: String = _searchState.value.query) {
        if (query.isBlank()) return
        viewModelScope.launch {
            _searchState.update { it.copy(isLoading = true, error = null) }
            repository.search(query, settings.value)
                .onSuccess { (videos, channels) ->
                    _searchState.update {
                        it.copy(
                            isLoading = false,
                            videos = videos,
                            channels = channels,
                            error = if (videos.isEmpty() && channels.isEmpty()) "No results found for \"$query\"" else null
                        )
                    }
                }
                .onFailure { err ->
                    _searchState.update {
                        it.copy(
                            isLoading = false,
                            error = err.localizedMessage ?: "Search failed. Try switching instances in Settings."
                        )
                    }
                }
        }
    }

    fun refreshSubscriptionsFeed() {
        viewModelScope.launch {
            val subs = subscriptions.value
            if (subs.isEmpty()) {
                _subscriptionsUiState.update { it.copy(isLoading = false, feedVideos = emptyList(), error = null) }
                return@launch
            }
            _subscriptionsUiState.update { it.copy(isLoading = true, error = null) }
            repository.fetchSubscriptionsFeed(subs, settings.value)
                .onSuccess { videos ->
                    _subscriptionsUiState.update { it.copy(isLoading = false, feedVideos = videos) }
                }
                .onFailure { err ->
                    _subscriptionsUiState.update {
                        it.copy(
                            isLoading = false,
                            error = err.localizedMessage ?: "Could not load subscription uploads."
                        )
                    }
                }
        }
    }

    fun filterSubscriptionsByChannel(channelId: String?) {
        _subscriptionsUiState.update {
            it.copy(selectedChannelId = if (it.selectedChannelId == channelId) null else channelId)
        }
    }

    fun playVideo(video: VideoItem, queue: List<VideoItem> = emptyList(), resumeIfAvailable: Boolean = true) {
        skippedSegmentIdsThisPlay.clear()
        lastSavedProgressMs = -1L

        val initialQueue = queue.filterNot { it.videoId == video.videoId }
        _playerState.update {
            it.copy(
                currentVideo = video,
                detail = null,
                isLoadingStream = true,
                streamError = null,
                isPlayerExpanded = true,
                isFullscreen = false,
                selectedStreamIndex = 0,
                showOriginalTitle = false,
                lastSkippedToast = null,
                upNextQueue = initialQueue
            )
        }

        viewModelScope.launch {
            val resumeMs = if (resumeIfAvailable) repository.getResumePositionMs(video.videoId) else 0L
            repository.recordHistory(video, resumeMs)

            repository.fetchVideoDetail(video, settings.value)
                .onSuccess { detail ->
                    val mergedQueue = if (initialQueue.isNotEmpty()) {
                        initialQueue
                    } else {
                        detail.relatedVideos
                    }
                    _playerState.update {
                        it.copy(
                            currentVideo = detail.video,
                            detail = detail,
                            isLoadingStream = false,
                            upNextQueue = mergedQueue
                        )
                    }
                    repository.recordHistory(detail.video, resumeMs)

                    val defaultOption = detail.streamOptions.firstOrNull()
                    if (defaultOption != null) {
                        startExoPlayerWithOption(detail.video, defaultOption, resumeMs)
                    } else {
                        _playerState.update {
                            it.copy(streamError = "No playable video streams available from this instance.")
                        }
                    }
                }
                .onFailure { err ->
                    _playerState.update {
                        it.copy(
                            isLoadingStream = false,
                            streamError = err.localizedMessage ?: "Failed to load stream. Try another backend instance."
                        )
                    }
                }
        }
    }

    private fun startExoPlayerWithOption(video: VideoItem, option: StreamOption, startPositionMs: Long) {
        val context = getApplication<Application>()
        PlaybackService.ensureStarted(context)

        val mediaItem = MediaItem.Builder()
            .setMediaId(video.videoId)
            .setUri(Uri.parse(option.url))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(video.title)
                    .setArtist(video.channelName)
                    .setArtworkUri(video.thumbnailUrl.takeIf { it.isNotBlank() }?.let { Uri.parse(it) })
                    .build()
            )
            .build()

        val speed = settings.value.defaultPlaybackSpeed
        player.setMediaItem(mediaItem)
        player.setPlaybackSpeed(speed)
        if (startPositionMs > 2000L) {
            player.seekTo(startPositionMs)
        }
        player.prepare()
        player.playWhenReady = true
        _playerState.update { it.copy(playbackSpeed = speed, streamError = null) }
    }

    fun selectStreamOption(index: Int) {
        val detail = _playerState.value.detail ?: return
        val option = detail.streamOptions.getOrNull(index) ?: return
        val currentPos = player.currentPosition.coerceAtLeast(0L)
        _playerState.update { it.copy(selectedStreamIndex = index) }
        startExoPlayerWithOption(detail.video, option, currentPos)
    }

    fun togglePlayPause() {
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(0L)
            }
            player.play()
        }
    }

    fun seekTo(positionMs: Long) {
        player.seekTo(positionMs.coerceAtLeast(0L))
    }

    fun seekBy(deltaMs: Long) {
        val target = (player.currentPosition + deltaMs).coerceIn(0L, player.duration.coerceAtLeast(0L))
        player.seekTo(target)
    }

    fun setPlaybackSpeed(speed: Float) {
        player.setPlaybackSpeed(speed)
        _playerState.update { it.copy(playbackSpeed = speed) }
    }

    fun playNextInQueue() {
        val queue = _playerState.value.upNextQueue
        val next = queue.firstOrNull() ?: return
        playVideo(next, queue = queue.drop(1), resumeIfAvailable = false)
    }

    fun unskipLastSegment() {
        val toast = _playerState.value.lastSkippedToast ?: return
        player.seekTo(toast.resumeFromMs)
        _playerState.update { it.copy(lastSkippedToast = null) }
    }

    fun expandPlayer() {
        _playerState.update { it.copy(isPlayerExpanded = true) }
    }

    fun minimizePlayer() {
        _playerState.update { it.copy(isPlayerExpanded = false, isFullscreen = false) }
    }

    fun closePlayer() {
        player.stop()
        player.clearMediaItems()
        _playerState.value = PlayerUiState()
    }

    fun toggleFullscreen() {
        _playerState.update { it.copy(isFullscreen = !it.isFullscreen) }
    }

    fun setPipMode(inPip: Boolean) {
        _playerState.update { it.copy(isInPipMode = inPip) }
    }

    fun toggleOriginalTitle() {
        _playerState.update { it.copy(showOriginalTitle = !it.showOriginalTitle) }
    }

    fun toggleCurrentChannelSubscription() {
        val video = _playerState.value.detail?.video ?: _playerState.value.currentVideo ?: return
        if (video.channelId.isBlank()) return
        val subscriberText = _playerState.value.detail?.subscriberCountText.orEmpty()
        viewModelScope.launch {
            repository.toggleSubscription(
                channelId = video.channelId,
                channelName = video.channelName,
                avatarUrl = video.channelAvatarUrl,
                subscriberCountText = subscriberText,
                currentlySubscribed = isCurrentChannelSubscribed.value
            )
        }
    }

    fun toggleChannelSubscription(channel: ChannelSearchResult, currentlySubscribed: Boolean) {
        viewModelScope.launch {
            repository.toggleSubscription(
                channelId = channel.channelId,
                channelName = channel.name,
                avatarUrl = channel.avatarUrl,
                subscriberCountText = channel.subscriberCountText,
                currentlySubscribed = currentlySubscribed
            )
        }
    }

    fun unsubscribeChannel(channelId: String) {
        viewModelScope.launch {
            repository.toggleSubscription(
                channelId = channelId,
                channelName = "",
                avatarUrl = "",
                currentlySubscribed = true
            )
        }
    }

    fun toggleCurrentVideoSaved() {
        val video = _playerState.value.detail?.video ?: _playerState.value.currentVideo ?: return
        viewModelScope.launch {
            repository.toggleSavedVideo(video, isCurrentVideoSaved.value)
        }
    }

    fun toggleSaveVideo(video: VideoItem, currentlySaved: Boolean) {
        viewModelScope.launch {
            repository.toggleSavedVideo(video, currentlySaved)
        }
    }

    fun removeHistoryItem(videoId: String) {
        viewModelScope.launch { repository.removeHistoryItem(videoId) }
    }

    fun clearHistory() {
        viewModelScope.launch { repository.clearHistory() }
    }

    fun removeSavedVideo(videoId: String) {
        viewModelScope.launch { repository.removeSavedVideo(videoId) }
    }

    fun clearSavedVideos() {
        viewModelScope.launch { repository.clearSavedVideos() }
    }

    // Settings actions
    fun setSponsorBlockEnabled(enabled: Boolean) = viewModelScope.launch { settingsStore.setSponsorBlockEnabled(enabled) }
    fun toggleSponsorCategory(category: SponsorCategory) = viewModelScope.launch { settingsStore.toggleSponsorCategory(category) }
    fun setDeArrowEnabled(enabled: Boolean) = viewModelScope.launch { settingsStore.setDeArrowEnabled(enabled) }
    fun setReturnDislikeEnabled(enabled: Boolean) = viewModelScope.launch { settingsStore.setReturnDislikeEnabled(enabled) }
    fun setHideShorts(enabled: Boolean) = viewModelScope.launch {
        settingsStore.setHideShorts(enabled)
        loadHomeFeed()
    }
    fun setAutoplayNext(enabled: Boolean) = viewModelScope.launch { settingsStore.setAutoplayNext(enabled) }
    fun setBackgroundPlayback(enabled: Boolean) = viewModelScope.launch { settingsStore.setBackgroundPlayback(enabled) }
    fun setAutoPip(enabled: Boolean) = viewModelScope.launch { settingsStore.setAutoPip(enabled) }
    fun setDefaultSpeed(speed: Float) = viewModelScope.launch { settingsStore.setDefaultSpeed(speed) }
    fun setThemePreference(theme: ThemePreference) = viewModelScope.launch { settingsStore.setThemePreference(theme) }
    fun setInstanceUrl(url: String) = viewModelScope.launch {
        settingsStore.setInstanceUrl(url)
        _instanceTestStatus.value = null
        loadHomeFeed()
    }

    fun testInstance(url: String) {
        viewModelScope.launch {
            _instanceTestStatus.value = "Testing connection..."
            repository.testInstanceConnectivity(url)
                .onSuccess { latencyMs ->
                    _instanceTestStatus.value = "Connected (${latencyMs}ms)"
                }
                .onFailure { err ->
                    _instanceTestStatus.value = "Unreachable: ${err.localizedMessage ?: "Timeout"}"
                }
        }
    }

    fun onAppBackgrounded() {
        if (!settings.value.backgroundPlayback && !_playerState.value.isInPipMode) {
            player.pause()
        }
    }

    override fun onCleared() {
        player.removeListener(playerListener)
        super.onCleared()
    }
}
