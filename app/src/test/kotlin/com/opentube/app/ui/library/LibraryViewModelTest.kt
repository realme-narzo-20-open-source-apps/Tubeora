package com.opentube.app.ui.library

import com.opentube.app.data.local.HistoryDao
import com.opentube.app.data.local.SubscriptionEntity
import com.opentube.app.data.local.WatchHistoryEntity
import com.opentube.app.testutil.MainDispatcherRule
import com.opentube.app.ui.home.FakeSubscriptionDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

private class FakeHistoryDao : HistoryDao {
  val items = MutableStateFlow<List<WatchHistoryEntity>>(emptyList())
  override fun observeRecent(): Flow<List<WatchHistoryEntity>> = items
  override suspend fun getById(videoId: String) = items.value.firstOrNull { it.videoId == videoId }
  override suspend fun upsert(entity: WatchHistoryEntity) {
    items.value = listOf(entity) + items.value.filterNot { it.videoId == entity.videoId }
  }
  override suspend fun updatePosition(videoId: String, positionMs: Long, watchedAtMs: Long) {}
  override suspend fun deleteById(videoId: String) {
    items.value = items.value.filterNot { it.videoId == videoId }
  }
  override suspend fun clearAll() {
    items.value = emptyList()
  }
}

class LibraryViewModelTest {

  @get:Rule
  val mainRule = MainDispatcherRule()

  @Test
  fun unsubscribeAndClearHistory_updatesUiState() = runTest {
    val subDao = FakeSubscriptionDao().apply {
      subs.value = listOf(SubscriptionEntity("https://youtube.com/@c1", "Creator 1", null, 100L))
    }
    val histDao = FakeHistoryDao().apply {
      items.value = listOf(
        WatchHistoryEntity("v1", "https://youtube.com/watch?v=v1", "Video 1", "Creator 1", "", null, 60L, 10_000L),
      )
    }

    val vm = LibraryViewModel(subDao, histDao, mainRule.dispatcher)
    assertEquals(1, vm.uiState.value.subscriptions.size)
    assertEquals(1, vm.uiState.value.history.size)

    vm.unsubscribe("https://youtube.com/@c1")
    vm.clearHistory()

    assertEquals(0, vm.uiState.value.subscriptions.size)
    assertEquals(0, vm.uiState.value.history.size)
  }
}
