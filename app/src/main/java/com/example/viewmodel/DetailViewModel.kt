package com.example.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AnimeRepository
import com.example.data.network.ApiException
import com.example.data.network.HostBlockedException
import com.example.model.AnimeDetailData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@Immutable
data class DetailUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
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
  private val initial = repo.peekMemAnime(animeId)
  private val _state =
      MutableStateFlow(
          DetailUiState(
              loading = initial == null,
              data = initial,
              selectedSeasonId = initial?.seasons?.firstOrNull()?.id,
          )
      )
  val state: StateFlow<DetailUiState> = _state.asStateFlow()

  private var loadJob: Job? = null

  init {
    load(false)
  }

  fun load(forceRefresh: Boolean = false, silent: Boolean = false) {
    loadJob?.cancel()
    loadJob =
        viewModelScope.launch {
          if (_state.value.data == null && !forceRefresh) {
            repo.getCachedAnime(animeId)?.let { cached ->
              _state.value =
                  DetailUiState(
                      loading = false,
                      refreshing = false,
                      data = cached,
                      selectedSeasonId = _state.value.selectedSeasonId ?: cached.seasons.firstOrNull()?.id,
                  )
            }
          }
          val before = _state.value
          _state.value =
              before.copy(
                  loading = before.data == null && (!forceRefresh || silent),
                  refreshing = forceRefresh && !silent && before.data != null,
                  error = null,
                  hostBlocked = false,
              )
          try {
            val res = repo.getAnime(animeId, forceRefresh = true)
            val firstSeason = res.data.seasons.firstOrNull()?.id
            val prevSeason = _state.value.selectedSeasonId
            val validSeason =
                prevSeason?.takeIf { id -> res.data.seasons.any { it.id == id } } ?: firstSeason
            _state.value =
                DetailUiState(
                    loading = false,
                    refreshing = false,
                    data = res.data,
                    selectedSeasonId = validSeason,
                    fromOfflineCache = res.fromOfflineCache,
                )
          } catch (e: CancellationException) {
            throw e
          } catch (_: HostBlockedException) {
            _state.value = _state.value.copy(loading = false, refreshing = false, hostBlocked = true)
          } catch (e: ApiException) {
            if (e.httpStatus == 404 || e.httpStatus == 410) {
              _state.value =
                  DetailUiState(
                      loading = false,
                      refreshing = false,
                      data = null,
                      error = e.message,
                  )
            } else {
              val cur = _state.value
              _state.value =
                  cur.copy(
                      loading = false,
                      refreshing = false,
                      fromOfflineCache = cur.data != null || cur.fromOfflineCache,
                      error = if (cur.data == null) e.message else null,
                  )
            }
          } catch (e: Exception) {
            val cur = _state.value
            _state.value =
                cur.copy(
                    loading = false,
                    refreshing = false,
                    fromOfflineCache = cur.data != null || cur.fromOfflineCache,
                    error = if (cur.data == null) (e.message ?: "Could not load anime details") else null,
                )
          }
        }
  }

  fun selectSeason(seasonId: Int) {
    _state.value = _state.value.copy(selectedSeasonId = seasonId)
  }
}
