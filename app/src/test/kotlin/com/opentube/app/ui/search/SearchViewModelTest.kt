package com.opentube.app.ui.search

import com.opentube.app.data.local.SearchHistoryDao
import com.opentube.app.data.local.SearchHistoryEntity
import com.opentube.app.data.model.SearchResultItem
import com.opentube.app.data.model.VideoSummary
import com.opentube.app.data.network.SearchFilter
import com.opentube.app.data.network.SearchPageResult
import com.opentube.app.testutil.MainDispatcherRule
import com.opentube.app.ui.home.FakeDownloadDao
import com.opentube.app.ui.home.FakeYouTubeRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private class FakeSearchHistoryDao : SearchHistoryDao {
  val items = MutableStateFlow<List<SearchHistoryEntity>>(emptyList())
  override fun observeRecent(): Flow<List<SearchHistoryEntity>> = items
  override suspend fun upsert(entity: SearchHistoryEntity) {
    items.value = listOf(entity) + items.value.filterNot { it.query == entity.query }
  }
  override suspend fun deleteByQuery(query: String) {
    items.value = items.value.filterNot { it.query == query }
  }
  override suspend fun clearAll() {
    items.value = emptyList()
  }
}

class SearchViewModelTest {

  @get:Rule
  val mainRule = MainDispatcherRule()

  @Test
  fun submitSearch_populatesResultsAndPersistsQuery() = runTest {
    val repo = FakeYouTubeRepository().apply {
      searchResult = Result.success(
        SearchPageResult(
          items = listOf(
            SearchResultItem.Video(
              VideoSummary(
                id = "vid1",
                url = "https://youtube.com/watch?v=vid1",
                title = "Helio G85 Performance",
                channelName = "TechBench",
              ),
            ),
          ),
          nextPage = null,
          queryUsed = "Helio G85",
        ),
      )
    }
    val historyDao = FakeSearchHistoryDao()
    val vm = SearchViewModel(repo, historyDao, FakeDownloadDao(), mainRule.dispatcher)

    vm.submitSearch("Helio G85")

    val state = vm.uiState.value
    assertFalse(state.isLoading)
    assertTrue(state.hasSearched)
    assertEquals(1, state.results.size)
    assertEquals("Helio G85", historyDao.items.value.first().query)
  }

  @Test
  fun isEditingNewQuery_onlyWhenTypingSomethingOtherThanTheSubmittedQuery() = runTest {
    val vm = SearchViewModel(FakeYouTubeRepository(), FakeSearchHistoryDao(), FakeDownloadDao(), mainRule.dispatcher)
    vm.submitSearch("music")
    assertFalse(vm.uiState.value.isEditingNewQuery)

    vm.onQueryChange("music video")
    assertTrue(vm.uiState.value.isEditingNewQuery)

    vm.onQueryChange("music ")
    assertFalse(vm.uiState.value.isEditingNewQuery)

    vm.onQueryChange("")
    assertFalse(vm.uiState.value.isEditingNewQuery)
  }

  @Test
  fun selectFilter_triggersSearchWithUpdatedFilter() = runTest {
    val repo = FakeYouTubeRepository()
    val vm = SearchViewModel(repo, FakeSearchHistoryDao(), FakeDownloadDao(), mainRule.dispatcher)
    vm.submitSearch("music")
    vm.selectFilter(SearchFilter.CHANNELS)
    assertEquals(SearchFilter.CHANNELS, vm.uiState.value.activeFilter)
  }
}
