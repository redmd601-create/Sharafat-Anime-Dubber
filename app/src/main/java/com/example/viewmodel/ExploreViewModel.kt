package com.example.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AnimeRepository
import com.example.data.network.HostBlockedException
import com.example.model.AnimeCard
import com.example.model.CategoriesData
import com.example.model.ExploreFilter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@Immutable
data class ExploreUiState(
    val filter: ExploreFilter = ExploreFilter(),
    val categories: CategoriesData = CategoriesData(emptyList(), 0),
    val genres: List<String> = emptyList(),
    val items: List<AnimeCard> = emptyList(),
    val total: Int = 0,
    val page: Int = 1,
    val more: Boolean = false,
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val error: String? = null,
    val hostBlocked: Boolean = false,
)

class ExploreViewModel(private val repo: AnimeRepository) : ViewModel() {
  private val _state = MutableStateFlow(ExploreUiState())
  val state: StateFlow<ExploreUiState> = _state.asStateFlow()

  private var loadJob: Job? = null
  private var metaLoaded = false

  init {
    loadMeta(force = true)
    loadPage(page = 1, reset = true, force = true)
  }

  private fun loadMeta(force: Boolean = false) {
    if (metaLoaded && !force) return
    viewModelScope.launch {
      val catDef = async { runCatching { repo.getCategories(force).data }.getOrNull() }
      val genDef = async { runCatching { repo.getGenres(force).data }.getOrNull() }
      val cats = catDef.await()
      val gens = genDef.await()
      if (cats != null || gens != null) {
        metaLoaded = true
        _state.value =
            _state.value.copy(
                categories = cats ?: _state.value.categories,
                genres = gens ?: _state.value.genres,
            )
      }
    }
  }

  fun applyFilter(newFilter: ExploreFilter, force: Boolean = false) {
    if (_state.value.filter == newFilter && !force && _state.value.items.isNotEmpty()) return
    _state.value = _state.value.copy(filter = newFilter)
    loadMeta(force)
    loadPage(page = 1, reset = true, force = force)
  }

  fun refresh(silent: Boolean = false) {
    loadMeta(force = true)
    loadPage(page = 1, reset = true, force = true, silent = silent)
  }

  fun loadNextPage() {
    val cur = _state.value
    if (cur.loading || cur.loadingMore || !cur.more) return
    loadPage(page = cur.page + 1, reset = false)
  }

  private fun loadPage(page: Int, reset: Boolean, force: Boolean = false, silent: Boolean = false) {
    loadJob?.cancel()
    loadJob =
        viewModelScope.launch {
          val cur = _state.value
          _state.value =
              cur.copy(
                  loading = reset && !(silent && cur.items.isNotEmpty()),
                  loadingMore = !reset,
                  error = if (reset && !silent) null else cur.error,
                  hostBlocked = false,
              )
          try {
            val resp = repo.browse(filter = cur.filter, page = page, forceRefresh = force)
            val merged =
                if (reset) resp.items
                else {
                  val existingIds = cur.items.map { it.id }.toHashSet()
                  cur.items + resp.items.filterNot { existingIds.contains(it.id) }
                }
            _state.value =
                _state.value.copy(
                    items = merged,
                    total = resp.total,
                    page = resp.page,
                    more = resp.more,
                    loading = false,
                    loadingMore = false,
                    error = null,
                )
          } catch (e: CancellationException) {
            throw e
          } catch (_: HostBlockedException) {
            _state.value = _state.value.copy(loading = false, loadingMore = false, hostBlocked = true)
          } catch (e: Exception) {
            _state.value =
                _state.value.copy(
                    loading = false,
                    loadingMore = false,
                    error = if (reset && cur.items.isEmpty()) (e.message ?: "Could not load catalog") else null,
                )
          }
        }
  }
}
