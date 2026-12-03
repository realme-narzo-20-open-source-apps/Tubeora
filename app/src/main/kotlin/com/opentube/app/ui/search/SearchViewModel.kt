package com.opentube.app.ui.search

import com.opentube.app.data.local.DownloadDao
import com.opentube.app.data.local.SearchHistoryDao
import com.opentube.app.data.local.SearchHistoryEntity
import com.opentube.app.data.model.SearchResultItem
import com.opentube.app.data.network.SearchFilter
import com.opentube.app.data.network.YouTubeRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.schabi.newpipe.extractor.Page

data class SearchUiState(
  val query: String = "",
  val activeFilter: SearchFilter = SearchFilter.ALL,
  val suggestions: List<String> = emptyList(),
  val recentQueries: List<String> = emptyList(),
  val results: List<SearchResultItem> = emptyList(),
  val downloadedIds: Set<String> = emptySet(),
  val isLoading: Boolean = false,
  val isLoadingMore: Boolean = false,
  val hasMore: Boolean = false,
  val errorMessage: String? = null,
  val hasSearched: Boolean = false,
  /** The query the current [results] belong to. */
  val submittedQuery: String = "",
) {
  /** The user is typing something other than what the results on screen were searched for. */
  val isEditingNewQuery: Boolean
    get() = query.isNotBlank() && query.trim() != submittedQuery
}

class SearchViewModel(
  private val youTubeRepository: YouTubeRepository,
  private val searchHistoryDao: SearchHistoryDao,
  private val downloadDao: DownloadDao,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var suggestionJob: Job? = null
  private var nextPage: Page? = null

  private val _uiState = MutableStateFlow(SearchUiState())
  val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

  init {
    scope.launch {
      searchHistoryDao.observeRecent().collect { history ->
        _uiState.update { it.copy(recentQueries = history.map { h -> h.query }) }
      }
    }
    scope.launch {
      downloadDao.observeCompleted().collect { completed ->
        _uiState.update { it.copy(downloadedIds = completed.map { d -> d.videoId }.toSet()) }
      }
    }
  }

  fun onQueryChange(newQuery: String) {
    _uiState.update { it.copy(query = newQuery) }
    suggestionJob?.cancel()
    if (newQuery.isBlank()) {
      _uiState.update { it.copy(suggestions = emptyList()) }
      return
    }
    suggestionJob = scope.launch {
      delay(220L)
      val list = youTubeRepository.getSuggestions(newQuery)
      _uiState.update { it.copy(suggestions = list) }
    }
  }

  fun selectFilter(filter: SearchFilter) {
    if (_uiState.value.activeFilter == filter) return
    _uiState.update { it.copy(activeFilter = filter) }
    if (_uiState.value.query.isNotBlank() && _uiState.value.hasSearched) {
      submitSearch(_uiState.value.query)
    }
  }

  fun submitSearch(rawQuery: String = _uiState.value.query) {
    val q = rawQuery.trim()
    if (q.isBlank()) return
    suggestionJob?.cancel()
    nextPage = null
    _uiState.update {
      it.copy(
        query = q,
        suggestions = emptyList(),
        isLoading = true,
        errorMessage = null,
        hasSearched = true,
        submittedQuery = q,
      )
    }
    scope.launch {
      launch(ioDispatcher) {
        searchHistoryDao.upsert(SearchHistoryEntity(query = q, searchedAtMs = System.currentTimeMillis()))
      }
      youTubeRepository.search(q, _uiState.value.activeFilter, page = null)
        .onSuccess { pageResult ->
          nextPage = pageResult.nextPage
          _uiState.update {
            it.copy(
              isLoading = false,
              results = pageResult.items,
              hasMore = pageResult.nextPage != null,
              errorMessage = null,
            )
          }
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              isLoading = false,
              results = emptyList(),
              hasMore = false,
              errorMessage = err.message ?: "Search failed. Check your network connection.",
            )
          }
        }
    }
  }

  fun loadMore() {
    val page = nextPage ?: return
    val current = _uiState.value
    if (current.isLoadingMore || current.isLoading || current.query.isBlank()) return
    _uiState.update { it.copy(isLoadingMore = true) }
    scope.launch {
      youTubeRepository.search(current.query, current.activeFilter, page = page)
        .onSuccess { pageResult ->
          nextPage = pageResult.nextPage
          _uiState.update {
            it.copy(
              isLoadingMore = false,
              results = (it.results + pageResult.items).distinctBy { item -> item.key },
              hasMore = pageResult.nextPage != null,
            )
          }
        }
        .onFailure {
          _uiState.update { it.copy(isLoadingMore = false) }
        }
    }
  }

  fun deleteRecentQuery(query: String) {
    scope.launch(ioDispatcher) {
      searchHistoryDao.deleteByQuery(query)
    }
  }

  fun clearHistory() {
    scope.launch(ioDispatcher) {
      searchHistoryDao.clearAll()
    }
  }
}
