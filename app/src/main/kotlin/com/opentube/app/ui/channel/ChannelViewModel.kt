package com.opentube.app.ui.channel

import com.opentube.app.data.local.DownloadDao
import com.opentube.app.data.local.SubscriptionDao
import com.opentube.app.data.local.SubscriptionEntity
import com.opentube.app.data.model.ChannelDetails
import com.opentube.app.data.network.YouTubeRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChannelUiState(
  val isLoading: Boolean = true,
  val channel: ChannelDetails? = null,
  val isSubscribed: Boolean = false,
  val downloadedIds: Set<String> = emptySet(),
  val errorMessage: String? = null,
)

class ChannelViewModel(
  private val youTubeRepository: YouTubeRepository,
  private val subscriptionDao: SubscriptionDao,
  private val downloadDao: DownloadDao,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var loadJob: Job? = null
  private var subJob: Job? = null
  private var requestedUrl: String? = null

  private val _uiState = MutableStateFlow(ChannelUiState())
  val uiState: StateFlow<ChannelUiState> = _uiState.asStateFlow()

  init {
    scope.launch {
      downloadDao.observeCompleted().collect { completed ->
        _uiState.update { it.copy(downloadedIds = completed.map { d -> d.videoId }.toSet()) }
      }
    }
  }

  fun load(channelUrl: String) {
    loadJob?.cancel()
    subJob?.cancel()
    // One view model serves every channel screen: drop the previous channel so its name,
    // banner and subscribe state aren't shown (or toggled) while the new one loads.
    if (requestedUrl != channelUrl) {
      requestedUrl = channelUrl
      _uiState.update { it.copy(channel = null, isSubscribed = false) }
    }
    subJob = scope.launch {
      subscriptionDao.observeIsSubscribed(channelUrl).collect { sub ->
        _uiState.update { it.copy(isSubscribed = sub) }
      }
    }
    loadJob = scope.launch {
      _uiState.update { it.copy(isLoading = true, errorMessage = null) }
      youTubeRepository.getChannelDetails(channelUrl)
        .onSuccess { details ->
          _uiState.update { it.copy(isLoading = false, channel = details, errorMessage = null) }
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(isLoading = false, errorMessage = err.message ?: "Failed to load channel")
          }
        }
    }
  }

  fun toggleSubscribe() {
    val ch = _uiState.value.channel ?: return
    scope.launch(Dispatchers.IO) {
      if (subscriptionDao.isSubscribed(ch.url)) {
        subscriptionDao.deleteByUrl(ch.url)
      } else {
        subscriptionDao.upsert(
          SubscriptionEntity(
            channelUrl = ch.url,
            channelName = ch.name,
            avatarUrl = ch.avatarUrl,
            subscriberCount = ch.subscriberCount,
          ),
        )
      }
    }
  }
}
