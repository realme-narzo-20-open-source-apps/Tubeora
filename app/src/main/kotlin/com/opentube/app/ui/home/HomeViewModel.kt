package com.opentube.app.ui.home

import com.opentube.app.data.local.DownloadDao
import com.opentube.app.data.local.SettingsStore
import com.opentube.app.data.local.SubscriptionDao
import com.opentube.app.data.model.DownloadStatus
import com.opentube.app.data.model.VideoSummary
import com.opentube.app.data.network.YouTubeRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class HomeFeedTab(val label: String) {
  TRENDING("Trending"),
  SUBSCRIPTIONS("Subscriptions"),
}

data class HomeUiState(
  val activeTab: HomeFeedTab = HomeFeedTab.TRENDING,
  val regionCode: String = "IN",
  val isLoading: Boolean = true,
  val isRefreshing: Boolean = false,
  val videos: List<VideoSummary> = emptyList(),
  val downloadedIds: Set<String> = emptySet(),
  val errorMessage: String? = null,
)

class HomeViewModel(
  private val youTubeRepository: YouTubeRepository,
  private val subscriptionDao: SubscriptionDao,
  private val downloadDao: DownloadDao,
  private val settingsStore: SettingsStore,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  private val _uiState = MutableStateFlow(
    HomeUiState(regionCode = settingsStore.settings.value.regionCode),
  )
  val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

  init {
    scope.launch {
      downloadDao.observeCompleted().collect { completed ->
        _uiState.update { it.copy(downloadedIds = completed.map { d -> d.videoId }.toSet()) }
      }
    }
    scope.launch {
      var prevRegion = settingsStore.settings.value.regionCode
      settingsStore.settings.collect { settings ->
        if (settings.regionCode != prevRegion) {
          prevRegion = settings.regionCode
          _uiState.update { it.copy(regionCode = settings.regionCode) }
          if (_uiState.value.activeTab == HomeFeedTab.TRENDING) {
            loadFeed(isRefresh = true)
          }
        }
      }
    }
    loadFeed(isRefresh = false)
  }

  fun selectTab(tab: HomeFeedTab) {
    if (_uiState.value.activeTab == tab && _uiState.value.videos.isNotEmpty()) return
    _uiState.update { it.copy(activeTab = tab, errorMessage = null) }
    loadFeed(isRefresh = false)
  }

  fun refresh() {
    loadFeed(isRefresh = true)
  }

  private fun loadFeed(isRefresh: Boolean) {
    scope.launch {
      _uiState.update {
        it.copy(
          isLoading = !isRefresh && it.videos.isEmpty(),
          isRefreshing = isRefresh,
          errorMessage = null,
        )
      }
      val tab = _uiState.value.activeTab
      if (tab == HomeFeedTab.TRENDING) {
        val region = settingsStore.settings.value.regionCode
        youTubeRepository.getTrending(region)
          .onSuccess { list ->
            _uiState.update {
              it.copy(
                isLoading = false,
                isRefreshing = false,
                videos = list,
                errorMessage = if (list.isEmpty()) "No videos returned for $region" else null,
              )
            }
          }
          .onFailure { err ->
            _uiState.update {
              it.copy(
                isLoading = false,
                isRefreshing = false,
                errorMessage = err.message ?: "Unable to connect. Check your network or open your downloads.",
              )
            }
          }
      } else {
        loadSubscriptionFeed()
      }
    }
  }

  private suspend fun loadSubscriptionFeed() {
    val subs = subscriptionDao.getAllOnce()
    if (subs.isEmpty()) {
      _uiState.update {
        it.copy(
          isLoading = false,
          isRefreshing = false,
          videos = emptyList(),
          errorMessage = null,
        )
      }
      return
    }
    val collected = coroutineScope {
      subs.take(8).map { sub ->
        async {
          youTubeRepository.getChannelDetails(sub.channelUrl)
            .getOrNull()
            ?.videos
            ?.take(5)
            .orEmpty()
        }
      }.awaitAll().flatten()
    }
    _uiState.update {
      it.copy(
        isLoading = false,
        isRefreshing = false,
        videos = collected.distinctBy { v -> v.id },
        errorMessage = if (collected.isEmpty()) "Could not refresh subscriptions right now." else null,
      )
    }
  }
}
