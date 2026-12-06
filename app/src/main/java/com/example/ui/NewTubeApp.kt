package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AppTab
import com.example.ui.components.MiniPlayerBar
import com.example.ui.components.PlayerOverlay
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SubscriptionsScreen
import com.example.ui.theme.NewTubeTheme

@Composable
fun NewTubeApp(
    viewModel: NewTubeViewModel,
    widthSizeClass: WindowWidthSizeClass,
    onEnterPip: () -> Unit,
    onGoogleSignIn: () -> Unit,
    onGoogleSignOut: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val googleAccount by viewModel.googleAccountState.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val feedState by viewModel.feedState.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val subscriptions by viewModel.subscriptions.collectAsStateWithLifecycle()
    val subscriptionsUiState by viewModel.subscriptionsUiState.collectAsStateWithLifecycle()
    val watchHistory by viewModel.watchHistory.collectAsStateWithLifecycle()
    val savedVideos by viewModel.savedVideos.collectAsStateWithLifecycle()
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val isSubscribed by viewModel.isCurrentChannelSubscribed.collectAsStateWithLifecycle()
    val isSaved by viewModel.isCurrentVideoSaved.collectAsStateWithLifecycle()
    val instanceTestStatus by viewModel.instanceTestStatus.collectAsStateWithLifecycle()

    NewTubeTheme(themePreference = settings.themePreference) {
        Box(modifier = Modifier.fillMaxSize()) {
            val useRail = widthSizeClass != WindowWidthSizeClass.Compact

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (!useRail && !playerState.isInPipMode) {
                        Column {
                            if (playerState.currentVideo != null && !playerState.isPlayerExpanded) {
                                MiniPlayerBar(
                                    playerState = playerState,
                                    onExpand = viewModel::expandPlayer,
                                    onTogglePlayPause = viewModel::togglePlayPause,
                                    onNext = viewModel::playNextInQueue,
                                    onClose = viewModel::closePlayer
                                )
                            }
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                windowInsets = WindowInsets.navigationBars
                            ) {
                                AppTab.entries.filter { it != AppTab.SUBSCRIPTIONS }.forEach { tab ->
                                    val selected = tab == selectedTab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { viewModel.selectTab(tab) },
                                        icon = {
                                            Icon(
                                                imageVector = tabIcon(tab, selected),
                                                contentDescription = tab.label
                                            )
                                        },
                                        label = { Text(tab.label, maxLines = 1) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.primary,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        ),
                                        modifier = Modifier.testTag("nav_tab_${tab.name}")
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail && !playerState.isInPipMode) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.statusBarsPadding()
                        ) {
                            AppTab.entries.forEach { tab ->
                                val selected = tab == selectedTab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = {
                                        Icon(
                                            imageVector = tabIcon(tab, selected),
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label, maxLines = 1) },
                                    modifier = Modifier.testTag("rail_tab_${tab.name}")
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .statusBarsPadding()
                    ) {
                        when (selectedTab) {
                            AppTab.HOME -> HomeScreen(
                                widthSizeClass = widthSizeClass,
                                feedState = feedState,
                                selectedCategory = selectedCategory,
                                searchState = searchState,
                                settings = settings,
                                savedVideos = savedVideos,
                                subscriptions = subscriptions,
                                onSelectCategory = viewModel::selectCategory,
                                onRefreshFeed = { viewModel.loadHomeFeed() },
                                onOpenNotifications = { viewModel.selectTab(AppTab.SUBSCRIPTIONS) },
                                onSearchActiveChange = viewModel::setSearchActive,
                                onSearchQueryChange = viewModel::updateSearchQuery,
                                onSubmitSearch = { viewModel.submitSearch() },
                                onPlayVideo = { video, queue -> viewModel.playVideo(video, queue) },
                                onToggleSave = viewModel::toggleSaveVideo,
                                onToggleSubscribeChannel = viewModel::toggleChannelSubscription,
                                onOpenSettingsTab = { viewModel.selectTab(AppTab.SETTINGS) },
                                onOpenSubscriptions = { viewModel.selectTab(AppTab.SUBSCRIPTIONS) }
                            )

                            AppTab.SUBSCRIPTIONS -> SubscriptionsScreen(
                                subscriptions = subscriptions,
                                uiState = subscriptionsUiState,
                                savedVideos = savedVideos,
                                onRefresh = viewModel::refreshSubscriptionsFeed,
                                onFilterChannel = viewModel::filterSubscriptionsByChannel,
                                onUnsubscribe = viewModel::unsubscribeChannel,
                                onPlayVideo = { video, queue -> viewModel.playVideo(video, queue) },
                                onToggleSave = viewModel::toggleSaveVideo,
                                onGoDiscover = {
                                    viewModel.selectTab(AppTab.HOME)
                                    viewModel.setSearchActive(true)
                                }
                            )

                            AppTab.HISTORY -> HistoryScreen(
                                historyItems = watchHistory,
                                onPlayVideo = { video -> viewModel.playVideo(video) },
                                onRemoveItem = viewModel::removeHistoryItem,
                                onClearAll = viewModel::clearHistory,
                                onGoDiscover = { viewModel.selectTab(AppTab.HOME) }
                            )

                            AppTab.LIBRARY -> LibraryScreen(
                                savedVideos = savedVideos,
                                onPlayVideo = { video, queue -> viewModel.playVideo(video, queue) },
                                onRemoveSaved = viewModel::removeSavedVideo,
                                onClearSaved = viewModel::clearSavedVideos,
                                onGoDiscover = { viewModel.selectTab(AppTab.HOME) }
                            )

                            AppTab.SETTINGS -> SettingsScreen(
                                settings = settings,
                                googleAccount = googleAccount,
                                onGoogleSignIn = onGoogleSignIn,
                                onGoogleSignOut = onGoogleSignOut,
                                instanceTestStatus = instanceTestStatus,
                                onSetSponsorBlockEnabled = viewModel::setSponsorBlockEnabled,
                                onToggleSponsorCategory = viewModel::toggleSponsorCategory,
                                onSetDeArrowEnabled = viewModel::setDeArrowEnabled,
                                onSetReturnDislikeEnabled = viewModel::setReturnDislikeEnabled,
                                onSetHideShorts = viewModel::setHideShorts,
                                onSetAutoplayNext = viewModel::setAutoplayNext,
                                onSetBackgroundPlayback = viewModel::setBackgroundPlayback,
                                onSetAutoPip = viewModel::setAutoPip,
                                onSetDefaultSpeed = viewModel::setDefaultSpeed,
                                onSetThemePreference = viewModel::setThemePreference,
                                onSelectInstance = viewModel::setInstanceUrl,
                                onTestInstance = viewModel::testInstance
                            )
                        }

                        if (useRail && playerState.currentVideo != null && !playerState.isPlayerExpanded && !playerState.isInPipMode) {
                            Box(
                                modifier = Modifier
                                    .align(androidx.compose.ui.Alignment.BottomCenter)
                                    .padding(bottom = 12.dp)
                            ) {
                                MiniPlayerBar(
                                    playerState = playerState,
                                    onExpand = viewModel::expandPlayer,
                                    onTogglePlayPause = viewModel::togglePlayPause,
                                    onNext = viewModel::playNextInQueue,
                                    onClose = viewModel::closePlayer
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = playerState.currentVideo != null && (playerState.isPlayerExpanded || playerState.isInPipMode),
                enter = slideInVertically { it },
                exit = slideOutVertically { it }
            ) {
                PlayerOverlay(
                    player = viewModel.player,
                    playerState = playerState,
                    isSubscribed = isSubscribed,
                    isSaved = isSaved,
                    onMinimize = viewModel::minimizePlayer,
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onSeekTo = viewModel::seekTo,
                    onSeekBy = viewModel::seekBy,
                    onSelectSpeed = viewModel::setPlaybackSpeed,
                    onSelectStream = viewModel::selectStreamOption,
                    onToggleFullscreen = viewModel::toggleFullscreen,
                    onEnterPip = onEnterPip,
                    onUnskipSegment = viewModel::unskipLastSegment,
                    onToggleOriginalTitle = viewModel::toggleOriginalTitle,
                    onToggleSubscribe = viewModel::toggleCurrentChannelSubscription,
                    onToggleSave = viewModel::toggleCurrentVideoSaved,
                    onPlayRelated = { related ->
                        viewModel.playVideo(related, queue = playerState.upNextQueue, resumeIfAvailable = false)
                    }
                )
            }
        }
    }
}

private fun tabIcon(tab: AppTab, selected: Boolean) = when (tab) {
    AppTab.HOME -> if (selected) Icons.Filled.Home else Icons.Outlined.Home
    AppTab.SUBSCRIPTIONS -> if (selected) Icons.Filled.Subscriptions else Icons.Outlined.Subscriptions
    AppTab.HISTORY -> if (selected) Icons.Filled.History else Icons.Outlined.History
    AppTab.LIBRARY -> if (selected) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder
    AppTab.SETTINGS -> if (selected) Icons.Filled.Person else Icons.Outlined.Person
}
