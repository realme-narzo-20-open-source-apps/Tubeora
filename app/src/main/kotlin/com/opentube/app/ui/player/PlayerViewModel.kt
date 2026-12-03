package com.opentube.app.ui.player

import com.opentube.app.core.DeviceProfile
import com.opentube.app.data.local.DownloadedVideoEntity
import com.opentube.app.data.local.HistoryDao
import com.opentube.app.data.local.SettingsStore
import com.opentube.app.data.local.SubscriptionDao
import com.opentube.app.data.local.SubscriptionEntity
import com.opentube.app.data.model.CommentItem
import com.opentube.app.data.model.VideoDetails
import com.opentube.app.data.model.VideoSummary
import com.opentube.app.data.network.SponsorBlockClient
import com.opentube.app.data.network.YouTubeRepository
import com.opentube.app.download.DownloadController
import com.opentube.app.player.PlayerController
import com.opentube.app.ui.components.DownloadQualityChoice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlayerScreenUiState(
  val isLoadingDetails: Boolean = false,
  val details: VideoDetails? = null,
  val comments: List<CommentItem> = emptyList(),
  val commentsLoading: Boolean = false,
  val isSubscribed: Boolean = false,
  val downloadState: DownloadedVideoEntity? = null,
  val errorMessage: String? = null,
  val snackbarMessage: String? = null,
)

class PlayerViewModel(
  private val youTubeRepository: YouTubeRepository,
  private val sponsorBlockClient: SponsorBlockClient,
  private val subscriptionDao: SubscriptionDao,
  private val historyDao: HistoryDao,
  private val downloadController: DownloadController,
  private val settingsStore: SettingsStore,
  val playerController: PlayerController,
  val deviceProfile: DeviceProfile,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var loadJob: Job? = null
  private var subscriptionObserverJob: Job? = null
  private var downloadObserverJob: Job? = null
  private var loadedVideoId: String? = null

  private val _uiState = MutableStateFlow(PlayerScreenUiState())
  val uiState: StateFlow<PlayerScreenUiState> = _uiState.asStateFlow()

  fun loadVideo(
    video: VideoSummary,
    preferOfflineIfAvailable: Boolean = false,
    forceReload: Boolean = false,
  ) {
    val activeId = playerController.state.value.currentVideo?.id
    if (!forceReload && loadedVideoId == video.id && activeId == video.id && _uiState.value.details != null) {
      return
    }
    loadedVideoId = video.id
    loadJob?.cancel()
    observeDownload(video.id)

    loadJob = scope.launch {
      _uiState.update {
        it.copy(
          isLoadingDetails = true,
          details = null,
          comments = emptyList(),
          errorMessage = null,
        )
      }

      val completedDownload = downloadController.getCompletedDownload(video.id)
      if (completedDownload != null) {
        val resumeMs = completedDownload.lastPlayedPositionMs
        playerController.playOffline(
          video = video.copy(
            title = completedDownload.title.ifBlank { video.title },
            channelName = completedDownload.channelName.ifBlank { video.channelName },
            channelUrl = completedDownload.channelUrl.ifBlank { video.channelUrl },
            thumbnailUrl = completedDownload.thumbnailPath.takeIf { it.isNotBlank() } ?: video.thumbnailUrl,
            durationSeconds = completedDownload.durationSeconds.takeIf { it > 0L } ?: video.durationSeconds,
          ),
          filePath = completedDownload.filePath,
          qualityLabel = completedDownload.qualityLabel,
          resumePositionMs = resumeMs,
        )
        if (preferOfflineIfAvailable) {
          _uiState.update { it.copy(isLoadingDetails = false) }
        }
        if (completedDownload.channelUrl.isNotBlank()) {
          observeSubscription(completedDownload.channelUrl)
        }
        if (preferOfflineIfAvailable) return@launch
      }

      val historyPosMs = historyDao.getById(video.id)?.positionMs ?: 0L
      val detailsDeferred = async { youTubeRepository.getVideoDetails(video.url) }
      val sponsorDeferred = async {
        if (settingsStore.settings.value.sponsorBlockEnabled) {
          sponsorBlockClient.fetchSkipSegments(video.id)
        } else {
          emptyList()
        }
      }

      val detailsResult = detailsDeferred.await()
      val segments = sponsorDeferred.await()

      detailsResult
        .onSuccess { details ->
          _uiState.update {
            it.copy(
              isLoadingDetails = false,
              details = details,
              errorMessage = null,
            )
          }
          if (details.summary.channelUrl.isNotBlank()) {
            observeSubscription(details.summary.channelUrl)
          }
          if (completedDownload == null) {
            playerController.playOnline(
              details = details,
              sponsorSegments = segments,
              resumePositionMs = historyPosMs,
            )
          } else {
            playerController.updateSponsorSegments(segments)
          }
          loadComments(details.summary.url)
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              isLoadingDetails = false,
              errorMessage = if (completedDownload == null) {
                err.message ?: "Failed to load video"
              } else {
                null
              },
            )
          }
        }
    }
  }

  fun toggleSubscribe() {
    val details = _uiState.value.details ?: return
    val channelUrl = details.summary.channelUrl
    if (channelUrl.isBlank()) return
    scope.launch(Dispatchers.IO) {
      val currentlySubscribed = subscriptionDao.isSubscribed(channelUrl)
      if (currentlySubscribed) {
        subscriptionDao.deleteByUrl(channelUrl)
      } else {
        subscriptionDao.upsert(
          SubscriptionEntity(
            channelUrl = channelUrl,
            channelName = details.summary.channelName,
            avatarUrl = details.summary.channelAvatarUrl,
            subscriberCount = details.subscriberCount,
          ),
        )
      }
    }
  }

  fun startDownload(choice: DownloadQualityChoice) {
    val summary = _uiState.value.details?.summary ?: playerController.state.value.currentVideo ?: return
    scope.launch {
      downloadController.enqueueDownload(
        video = summary,
        targetHeight = choice.targetHeight,
        audioOnly = choice.audioOnly,
        qualityLabel = choice.label,
        estimatedBytes = choice.estimatedBytes,
      )
      _uiState.update { it.copy(snackbarMessage = "Downloading ${choice.label}") }
    }
  }

  fun clearMessage() {
    _uiState.update { it.copy(snackbarMessage = null) }
  }

  private fun loadComments(videoUrl: String) {
    scope.launch {
      _uiState.update { it.copy(commentsLoading = true) }
      val comments = youTubeRepository.getComments(videoUrl).getOrDefault(emptyList())
      _uiState.update { it.copy(comments = comments, commentsLoading = false) }
    }
  }

  private fun observeSubscription(channelUrl: String) {
    subscriptionObserverJob?.cancel()
    subscriptionObserverJob = scope.launch {
      subscriptionDao.observeIsSubscribed(channelUrl).collect { sub ->
        _uiState.update { it.copy(isSubscribed = sub) }
      }
    }
  }

  private fun observeDownload(videoId: String) {
    downloadObserverJob?.cancel()
    downloadObserverJob = scope.launch {
      downloadController.observeByVideoId(videoId).collect { entity ->
        _uiState.update { it.copy(downloadState = entity) }
      }
    }
  }
}
