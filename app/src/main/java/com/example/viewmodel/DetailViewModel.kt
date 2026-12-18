package com.example.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AnimeRepository
import com.example.data.network.HostBlockedException
import com.example.model.AnimeDetailData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@Immutable
data class DetailUiState(
    val loading: Boolean = true,
    val data: AnimeDetailData? = null,
    val selectedSeasonId: Int? = null,
    val fromOfflineCache: Boolean = false,
    val error: String? = null,
    val hostBlocked: Boolean = false,
)

class DetailViewModel(
    private val animeId: Int,
    private val repo: AnimeRepository,
) : ViewModel() {
  private val _state = MutableStateFlow(DetailUiState())
  val state: StateFlow<DetailUiState> = _state.asStateFlow()

  init {
    load(false)
  }

  fun load(forceRefresh: Boolean = false) {
    viewModelScope.launch {
      _state.value = _state.value.copy(loading = true, error = null, hostBlocked = false)
      try {
        val res = repo.getAnime(animeId, forceRefresh)
        val firstSeason = res.data.seasons.firstOrNull()?.id
        _state.value =
            DetailUiState(
                loading = false,
                data = res.data,
                selectedSeasonId = _state.value.selectedSeasonId ?: firstSeason,
                fromOfflineCache = res.fromOfflineCache,
            )
      } catch (_: HostBlockedException) {
        _state.value = _state.value.copy(loading = false, hostBlocked = true)
      } catch (e: Exception) {
        _state.value =
            _state.value.copy(
                loading = false,
                error = e.message ?: "Could not load anime details",
            )
      }
    }
  }

  fun selectSeason(seasonId: Int) {
    _state.value = _state.value.copy(selectedSeasonId = seasonId)
  }
}
