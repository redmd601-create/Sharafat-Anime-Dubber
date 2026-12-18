package com.example.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AnimeRepository
import com.example.data.network.HostBlockedException
import com.example.model.HomeData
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
  private val _state = MutableStateFlow(HomeUiState())
  val state: StateFlow<HomeUiState> = _state.asStateFlow()

  init {
    load(forceRefresh = false)
  }

  fun load(forceRefresh: Boolean = false) {
    viewModelScope.launch {
      val current = _state.value
      _state.value =
          current.copy(
              loading = current.data == null && !forceRefresh,
              refreshing = forceRefresh,
              error = null,
              hostBlocked = false,
          )
      try {
        val homeDeferred = async { repo.getHome(forceRefresh) }
        val genresDeferred = async { runCatching { repo.getGenres(forceRefresh).data }.getOrDefault(current.genres) }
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
      } catch (_: HostBlockedException) {
        _state.value = current.copy(loading = false, refreshing = false, hostBlocked = true)
      } catch (e: Exception) {
        _state.value =
            current.copy(
                loading = false,
                refreshing = false,
                error = if (current.data == null) (e.message ?: "Could not load home") else null,
            )
      }
    }
  }
}
