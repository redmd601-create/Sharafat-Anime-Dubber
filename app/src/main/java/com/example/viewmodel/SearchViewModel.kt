package com.example.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AnimeRepository
import com.example.data.network.HostBlockedException
import com.example.model.AnimeCard
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class SearchUiState(
    val query: String = "",
    val items: List<AnimeCard> = emptyList(),
    val page: Int = 1,
    val more: Boolean = false,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val hasSearched: Boolean = false,
    val error: String? = null,
    val hostBlocked: Boolean = false,
    val genres: List<String> = emptyList(),
)

class SearchViewModel(private val repo: AnimeRepository) : ViewModel() {
  private val _state = MutableStateFlow(SearchUiState())
  val state: StateFlow<SearchUiState> = _state.asStateFlow()

  val recentSearches: StateFlow<List<String>> =
      repo.recentSearchesFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  private var debounceJob: Job? = null

  init {
    viewModelScope.launch {
      val gens = runCatching { repo.getGenres(false).data }.getOrDefault(emptyList())
      _state.value = _state.value.copy(genres = gens)
    }
  }

  fun onQueryChange(newQuery: String) {
    _state.value = _state.value.copy(query = newQuery)
    debounceJob?.cancel()
    val trimmed = newQuery.trim()
    if (trimmed.isEmpty()) {
      _state.value =
          _state.value.copy(
              items = emptyList(),
              loading = false,
              hasSearched = false,
              error = null,
              more = false,
          )
      return
    }
    debounceJob =
        viewModelScope.launch {
          delay(350L)
          executeSearch(trimmed, page = 1, reset = true)
        }
  }

  fun submitSearch(queryOverride: String? = null) {
    val q = (queryOverride ?: _state.value.query).trim()
    if (q.isEmpty()) return
    debounceJob?.cancel()
    _state.value = _state.value.copy(query = q)
    viewModelScope.launch {
      repo.preferences.addRecentSearch(q)
      executeSearch(q, page = 1, reset = true)
    }
  }

  fun removeRecent(q: String) {
    viewModelScope.launch { repo.preferences.removeRecentSearch(q) }
  }

  fun clearRecents() {
    viewModelScope.launch { repo.preferences.clearRecentSearches() }
  }

  fun loadNextPage() {
    val cur = _state.value
    if (cur.loading || cur.loadingMore || !cur.more || cur.query.isBlank()) return
    viewModelScope.launch { executeSearch(cur.query.trim(), page = cur.page + 1, reset = false) }
  }

  private suspend fun executeSearch(query: String, page: Int, reset: Boolean) {
    val cur = _state.value
    _state.value =
        cur.copy(
            loading = reset,
            loadingMore = !reset,
            error = if (reset) null else cur.error,
            hostBlocked = false,
        )
    try {
      val resp = repo.browse(query = query, page = page)
      val merged = if (reset) resp.items else cur.items + resp.items
      _state.value =
          _state.value.copy(
              items = merged,
              page = resp.page,
              more = resp.more,
              loading = false,
              loadingMore = false,
              hasSearched = true,
              error = null,
          )
    } catch (_: HostBlockedException) {
      _state.value = _state.value.copy(loading = false, loadingMore = false, hostBlocked = true)
    } catch (e: Exception) {
      _state.value =
          _state.value.copy(
              loading = false,
              loadingMore = false,
              hasSearched = true,
              error = if (reset) (e.message ?: "Search failed") else null,
          )
    }
  }
}
