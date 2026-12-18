package com.example.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AnimeRepository
import com.example.data.network.HostBlockedException
import com.example.model.HomeData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@Immutable
data class HomeUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val data: HomeData? = null,
    val genres: List<String> = emptyList(),
    val fromOfflineCache: Boolean = false,
    val error: String? = null,
    val hostBlocked: Boolean = false,
)

class HomeViewModel(private val repo: AnimeRepository) : ViewModel() {
  private val initialHome = repo.peekMemHome()
  private val initialGenres = repo.peekMemGenres().orEmpty()
  private val _state =
      MutableStateFlow(
          HomeUiState(
              loading = initialHome == null,
              data = initialHome,
              genres = initialGenres,
          )
      )
  val state: StateFlow<HomeUiState> = _state.asStateFlow()

  private var loadJob: Job? = null

  init {
    load(forceRefresh = false)
  }

  fun load(forceRefresh: Boolean = false, silent: Boolean = false) {
    loadJob?.cancel()
    loadJob =
        viewModelScope.launch {
          val current = _state.value
          if (current.data == null && !forceRefresh) {
            val cachedHome = async { repo.getCachedHome() }
            val cachedGenres = async { repo.getCachedGenres().orEmpty() }
            val diskHome = cachedHome.await()
            val diskGenres = cachedGenres.await()
            if (diskHome != null) {
              _state.value =
                  HomeUiState(
                      loading = false,
                      refreshing = false,
                      data = diskHome,
                      genres = diskGenres.ifEmpty { current.genres },
                  )
            }
          }
          val afterCache = _state.value
          _state.value =
              afterCache.copy(
                  loading = afterCache.data == null && (!forceRefresh || silent),
                  refreshing = forceRefresh && !silent,
                  error = null,
                  hostBlocked = false,
              )
          try {
            val homeDeferred = async { repo.getHome(forceRefresh = true) }
            val genresDeferred = async { runCatching { repo.getGenres(forceRefresh = true).data }.getOrDefault(afterCache.genres) }
            val homeRes = homeDeferred.await()
            val genres = genresDeferred.await()
            _state.value =
                HomeUiState(
                    loading = false,
                    refreshing = false,
                    data = homeRes.data,
                    genres = genres,
                    fromOfflineCache = homeRes.fromOfflineCache,
                )
          } catch (e: CancellationException) {
            throw e
          } catch (_: HostBlockedException) {
            _state.value = afterCache.copy(loading = false, refreshing = false, hostBlocked = true)
          } catch (e: Exception) {
            _state.value =
                afterCache.copy(
                    loading = false,
                    refreshing = false,
                    fromOfflineCache = afterCache.data != null || afterCache.fromOfflineCache,
                    error = if (afterCache.data == null) (e.message ?: "Could not load home") else null,
                )
          }
        }
  }
}
