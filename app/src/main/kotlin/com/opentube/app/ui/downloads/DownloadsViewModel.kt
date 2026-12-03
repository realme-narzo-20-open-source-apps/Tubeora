package com.opentube.app.ui.downloads

import com.opentube.app.data.local.DownloadedVideoEntity
import com.opentube.app.data.model.DownloadMediaType
import com.opentube.app.data.model.DownloadStatus
import com.opentube.app.download.DownloadController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class OfflineFilter(val label: String) {
  ALL("All"),
  VIDEO("Videos"),
  AUDIO("Audio"),
}

data class DownloadsUiState(
  val activeDownloads: List<DownloadedVideoEntity> = emptyList(),
  /** Completed downloads matching the current filter and search query. */
  val completedDownloads: List<DownloadedVideoEntity> = emptyList(),
  /** All completed downloads, regardless of filter/search. */
  val totalCompletedCount: Int = 0,
  val filter: OfflineFilter = OfflineFilter.ALL,
  val searchQuery: String = "",
  val totalStorageUsedBytes: Long = 0L,
  val snackbarMessage: String? = null,
)

class DownloadsViewModel(
  private val downloadController: DownloadController,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  private val _uiState = MutableStateFlow(DownloadsUiState())
  val uiState: StateFlow<DownloadsUiState> = _uiState.asStateFlow()

  private var allRows: List<DownloadedVideoEntity> = emptyList()

  init {
    scope.launch {
      downloadController.observeDownloads().collect { list ->
        allRows = list
        recompute()
      }
    }
  }

  fun setFilter(filter: OfflineFilter) {
    _uiState.update { it.copy(filter = filter) }
    recompute()
  }

  fun setSearchQuery(query: String) {
    _uiState.update { it.copy(searchQuery = query) }
    recompute()
  }

  fun pause(videoId: String) {
    scope.launch { downloadController.pauseDownload(videoId) }
  }

  fun resume(videoId: String) {
    scope.launch { downloadController.resumeDownload(videoId) }
  }

  fun delete(videoId: String) {
    scope.launch {
      downloadController.deleteDownload(videoId)
      _uiState.update { it.copy(snackbarMessage = "Download removed") }
    }
  }

  fun exportToShared(videoId: String) {
    scope.launch {
      downloadController.exportToSharedStorage(videoId)
        .onSuccess { msg -> _uiState.update { it.copy(snackbarMessage = msg) } }
        .onFailure { err -> _uiState.update { it.copy(snackbarMessage = err.message ?: "Export failed") } }
    }
  }

  fun clearMessage() {
    _uiState.update { it.copy(snackbarMessage = null) }
  }

  private fun recompute() {
    val active = allRows.filter { it.statusEnum() != DownloadStatus.COMPLETED }
    val allCompleted = allRows.filter { it.statusEnum() == DownloadStatus.COMPLETED }
    val totalBytes = allCompleted.sumOf { it.fileSizeBytes }

    val query = _uiState.value.searchQuery.trim()
    val filter = _uiState.value.filter
    val filteredCompleted = allCompleted.filter { item ->
      val matchesFilter = when (filter) {
        OfflineFilter.ALL -> true
        OfflineFilter.VIDEO -> item.mediaTypeEnum() == DownloadMediaType.VIDEO_MP4
        OfflineFilter.AUDIO -> item.mediaTypeEnum() == DownloadMediaType.AUDIO_M4A
      }
      val matchesQuery = query.isBlank() ||
        item.title.contains(query, ignoreCase = true) ||
        item.channelName.contains(query, ignoreCase = true)
      matchesFilter && matchesQuery
    }

    _uiState.update {
      it.copy(
        activeDownloads = active,
        completedDownloads = filteredCompleted,
        totalCompletedCount = allCompleted.size,
        totalStorageUsedBytes = totalBytes,
      )
    }
  }
}
