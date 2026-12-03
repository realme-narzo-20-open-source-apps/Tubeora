package com.opentube.app

import android.app.Activity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.opentube.app.core.AppContainer
import com.opentube.app.data.model.VideoSummary
import com.opentube.app.ui.channel.ChannelScreen
import com.opentube.app.ui.channel.ChannelViewModel
import com.opentube.app.ui.channel.PlaylistScreen
import com.opentube.app.ui.components.MiniPlayerBar
import com.opentube.app.ui.downloads.DownloadsScreen
import com.opentube.app.ui.downloads.DownloadsViewModel
import com.opentube.app.ui.home.HomeScreen
import com.opentube.app.ui.home.HomeViewModel
import com.opentube.app.ui.library.LibraryScreen
import com.opentube.app.ui.library.LibraryViewModel
import com.opentube.app.ui.player.PlayerScreen
import com.opentube.app.ui.player.PlayerViewModel
import com.opentube.app.ui.search.SearchScreen
import com.opentube.app.ui.search.SearchViewModel
import com.opentube.app.ui.settings.SettingsScreen

private data class BottomTabItem(
  val key: NavKey,
  val label: String,
  val icon: ImageVector,
  val testTag: String,
)

@Composable
fun OpenTubeRoot(
  container: AppContainer,
  initialDeepLinkVideo: VideoSummary?,
  openDownloadsOnStart: Boolean,
  onClearDeepLink: () -> Unit,
) {
  val backStack = rememberNavBackStack(HomeKey)

  val homeViewModel = remember(container) {
    HomeViewModel(
      youTubeRepository = container.youTubeRepository,
      subscriptionDao = container.database.subscriptionDao(),
      downloadDao = container.database.downloadDao(),
      settingsStore = container.settingsStore,
    )
  }
  val searchViewModel = remember(container) {
    SearchViewModel(
      youTubeRepository = container.youTubeRepository,
      searchHistoryDao = container.database.searchHistoryDao(),
      downloadDao = container.database.downloadDao(),
    )
  }
  val downloadsViewModel = remember(container) {
    DownloadsViewModel(container.downloadController)
  }
  val libraryViewModel = remember(container) {
    LibraryViewModel(
      subscriptionDao = container.database.subscriptionDao(),
      historyDao = container.database.historyDao(),
    )
  }
  val channelViewModel = remember(container) {
    ChannelViewModel(
      youTubeRepository = container.youTubeRepository,
      subscriptionDao = container.database.subscriptionDao(),
      downloadDao = container.database.downloadDao(),
    )
  }
  val playerViewModel = remember(container) {
    PlayerViewModel(
      youTubeRepository = container.youTubeRepository,
      sponsorBlockClient = container.sponsorBlockClient,
      subscriptionDao = container.database.subscriptionDao(),
      historyDao = container.database.historyDao(),
      downloadController = container.downloadController,
      settingsStore = container.settingsStore,
      playerController = container.playerController,
      deviceProfile = container.deviceProfile,
    )
  }

  fun openVideo(
    video: VideoSummary,
    startOffline: Boolean = false,
    openDownloadOptions: Boolean = false,
  ) {
    val target = PlayerKey(
      videoId = video.id,
      videoUrl = video.url,
      title = video.title,
      channelName = video.channelName,
      thumbnailUrl = video.thumbnailUrl,
      durationSeconds = video.durationSeconds,
      startOffline = startOffline,
      openDownloadOptions = openDownloadOptions,
    )
    val top = backStack.lastOrNull()
    if (top is PlayerKey) {
      backStack[backStack.lastIndex] = target
    } else {
      backStack.add(target)
    }
  }

  fun switchTopTab(tabKey: NavKey) {
    while (backStack.size > 1) {
      backStack.removeLastOrNull()
    }
    if (backStack.firstOrNull() != tabKey) {
      backStack[0] = tabKey
    }
  }

  LaunchedEffect(initialDeepLinkVideo) {
    if (initialDeepLinkVideo != null) {
      openVideo(initialDeepLinkVideo, startOffline = false)
      onClearDeepLink()
    }
  }

  LaunchedEffect(openDownloadsOnStart) {
    if (openDownloadsOnStart) {
      switchTopTab(DownloadsKey)
    }
  }

  val playerState by container.playerController.state.collectAsStateWithLifecycle()
  val currentKey = backStack.lastOrNull()
  // With edge-to-edge the keyboard no longer resizes the window, so pad for it ourselves and
  // tuck the bottom chrome away (it would sit behind the keyboard anyway). Otherwise the end of
  // lists like recent searches stays hidden behind the keyboard and can't be scrolled into view.
  val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
  val showBottomChrome = currentKey !is PlayerKey && !imeVisible

  // The player's status bar area is black video, so it needs light icons even in the light theme.
  // Decided here from the top of the back stack (not inside PlayerScreen) so switching between
  // videos, where the old player is disposed after the new one appears, can't undo it.
  val playerOnTop = currentKey is PlayerKey
  val lightTheme = MaterialTheme.colorScheme.background.luminance() > 0.5f
  val view = LocalView.current
  DisposableEffect(view, playerOnTop, lightTheme) {
    val window = (view.context as? Activity)?.window
    if (window != null) {
      WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = lightTheme && !playerOnTop
    }
    onDispose { }
  }

  val tabs = remember {
    listOf(
      BottomTabItem(HomeKey, "Home", Icons.Rounded.Home, "tab_home"),
      BottomTabItem(SearchKey, "Search", Icons.Rounded.Search, "tab_search"),
      BottomTabItem(DownloadsKey, "Downloads", Icons.Rounded.DownloadForOffline, "tab_downloads"),
      BottomTabItem(LibraryKey, "Library", Icons.Rounded.VideoLibrary, "tab_library"),
    )
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .imePadding(),
  ) {
    Box(modifier = Modifier.weight(1f)) {
      NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        entryProvider = entryProvider {
          entry<HomeKey> {
            HomeScreen(
              viewModel = homeViewModel,
              onVideoClick = { video -> openVideo(video) },
              onChannelClick = { url, name -> backStack.add(ChannelKey(url, name)) },
              onOpenSearch = { switchTopTab(SearchKey) },
              onOpenSettings = { backStack.add(SettingsKey) },
              onOpenDownloads = { switchTopTab(DownloadsKey) },
              onDownloadClick = { video -> openVideo(video, openDownloadOptions = true) },
            )
          }

          entry<SearchKey> {
            SearchScreen(
              viewModel = searchViewModel,
              onVideoClick = { video -> openVideo(video) },
              onChannelClick = { url, name -> backStack.add(ChannelKey(url, name)) },
              onPlaylistClick = { url, name -> backStack.add(PlaylistKey(url, name)) },
            )
          }

          entry<DownloadsKey> {
            DownloadsScreen(
              viewModel = downloadsViewModel,
              onPlayOffline = { video -> openVideo(video, startOffline = true) },
            )
          }

          entry<LibraryKey> {
            LibraryScreen(
              viewModel = libraryViewModel,
              onVideoClick = { video -> openVideo(video) },
              onChannelClick = { url, name -> backStack.add(ChannelKey(url, name)) },
            )
          }

          entry<ChannelKey> { key ->
            ChannelScreen(
              channelUrl = key.channelUrl,
              initialName = key.channelName,
              viewModel = channelViewModel,
              onBack = { backStack.removeLastOrNull() },
              onVideoClick = { video -> openVideo(video) },
            )
          }

          entry<PlaylistKey> { key ->
            PlaylistScreen(
              playlistUrl = key.playlistUrl,
              initialName = key.playlistName,
              youTubeRepository = container.youTubeRepository,
              downloadDao = container.database.downloadDao(),
              onBack = { backStack.removeLastOrNull() },
              onVideoClick = { video -> openVideo(video) },
            )
          }

          entry<SettingsKey> {
            SettingsScreen(
              settingsStore = container.settingsStore,
              deviceProfile = container.deviceProfile,
              onClearHistory = { libraryViewModel.clearHistory() },
              onBack = { backStack.removeLastOrNull() },
            )
          }

          entry<PlayerKey> { key ->
            val summary = VideoSummary(
              id = key.videoId,
              url = key.videoUrl,
              title = key.title,
              channelName = key.channelName,
              thumbnailUrl = key.thumbnailUrl,
              durationSeconds = key.durationSeconds,
            )
            PlayerScreen(
              video = summary,
              preferOffline = key.startOffline,
              viewModel = playerViewModel,
              onMinimize = { backStack.removeLastOrNull() },
              onVideoClick = { next -> openVideo(next) },
              onChannelClick = { url, name -> backStack.add(ChannelKey(url, name)) },
              openDownloadOptions = key.openDownloadOptions,
            )
          }
        },
      )
    }

    if (showBottomChrome) {
      if (playerState.showMiniPlayer && playerState.currentVideo != null) {
        MiniPlayerBar(
          state = playerState,
          onExpandClick = {
            val active = playerState.currentVideo ?: return@MiniPlayerBar
            openVideo(active, startOffline = playerState.isOfflinePlayback)
          },
          onPlayPauseClick = { container.playerController.togglePlayPause() },
          onCloseClick = { container.playerController.stopAndDismiss() },
        )
      }

      NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.navigationBarsPadding(),
      ) {
        tabs.forEach { tab ->
          // Keep the parent tab highlighted on pushed screens (channel, playlist, settings).
          val selected = backStack.firstOrNull() == tab.key
          NavigationBarItem(
            selected = selected,
            onClick = { switchTopTab(tab.key) },
            icon = { Icon(tab.icon, contentDescription = tab.label) },
            label = { Text(tab.label) },
            modifier = Modifier.testTag(tab.testTag),
          )
        }
      }
    }
  }
}
