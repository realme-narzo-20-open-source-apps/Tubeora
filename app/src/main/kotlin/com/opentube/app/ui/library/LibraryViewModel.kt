package com.opentube.app.ui.library

import com.opentube.app.data.local.HistoryDao
import com.opentube.app.data.local.SubscriptionDao
import com.opentube.app.data.local.SubscriptionEntity
import com.opentube.app.data.local.WatchHistoryEntity
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LibraryUiState(
  val subscriptions: List<SubscriptionEntity> = emptyList(),
  val history: List<WatchHistoryEntity> = emptyList(),
)

class LibraryViewModel(
  private val subscriptionDao: SubscriptionDao,
  private val historyDao: HistoryDao,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  private val _uiState = MutableStateFlow(LibraryUiState())
  val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

  init {
    scope.launch {
      subscriptionDao.observeAll().collect { subs ->
        _uiState.update { it.copy(subscriptions = subs) }
      }
    }
    scope.launch {
      historyDao.observeRecent().collect { items ->
        _uiState.update { it.copy(history = items) }
      }
    }
  }

  fun unsubscribe(channelUrl: String) {
    scope.launch(ioDispatcher) { subscriptionDao.deleteByUrl(channelUrl) }
  }

  fun removeHistoryItem(videoId: String) {
    scope.launch(ioDispatcher) { historyDao.deleteById(videoId) }
  }

  fun clearHistory() {
    scope.launch(ioDispatcher) { historyDao.clearAll() }
  }
}
