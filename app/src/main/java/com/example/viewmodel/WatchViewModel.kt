package com.example.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AnimeRepository
import com.example.data.download.EpisodeDownloadManager
import com.example.data.network.HostBlockedException
import com.example.model.DownloadStatus
import com.example.model.EpisodeDetail
import com.example.model.EpisodeItem
import com.example.model.EpisodeWatchData
import com.example.model.WatchAnimeSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@Immutable
data class WatchUiState(
    val loading: Boolean = true,
    val data: EpisodeWatchData? = null,
    val selectedSeasonId: Int? = null,
    val saved: Boolean = false,
    val resumePositionSec: Int = 0,
    val fromOfflineCache: Boolean = false,
    val error: String? = null,
    val hostBlocked: Boolean = false,
)

class WatchViewModel(
    private val initialEpisodeId: Int,
    private val repo: AnimeRepository,
    private val downloads: EpisodeDownloadManager,
) : ViewModel() {
  private val _state = MutableStateFlow(WatchUiState())
  val state: StateFlow<WatchUiState> = _state.asStateFlow()

  private var reportedViewForEpisode: Int? = null

  init {
    loadEpisode(initialEpisodeId)
  }

  fun loadEpisode(episodeId: Int, forceRefresh: Boolean = false) {
    reportedViewForEpisode = null
    viewModelScope.launch {
      _state.value = _state.value.copy(loading = true, error = null, hostBlocked = false)
      val guestList = runCatching { repo.preferences.getGuestContinue() }.getOrDefault(emptyList())
      val localResume = guestList.firstOrNull { it.episodeId == episodeId }?.position ?: 0
      val isLoggedIn = !repo.preferences.getToken().isNullOrBlank()

      try {
        val res = repo.getEpisode(episodeId, forceRefresh)
        val resume = if (isLoggedIn && res.data.position > 0) res.data.position else localResume
        _state.value =
            WatchUiState(
                loading = false,
                data = res.data,
                selectedSeasonId = res.data.episode.seasonId,
                saved = res.data.saved,
                resumePositionSec = resume,
                fromOfflineCache = res.fromOfflineCache,
            )
      } catch (_: HostBlockedException) {
        val fallback = buildOfflineWatchData(episodeId)
        if (fallback != null) {
          _state.value =
              WatchUiState(
                  loading = false,
                  data = fallback,
                  selectedSeasonId = 0,
                  resumePositionSec = localResume,
                  fromOfflineCache = true,
              )
        } else {
          _state.value = _state.value.copy(loading = false, hostBlocked = true)
        }
      } catch (e: Exception) {
        val fallback = buildOfflineWatchData(episodeId)
        if (fallback != null) {
          _state.value =
              WatchUiState(
                  loading = false,
                  data = fallback,
                  selectedSeasonId = 0,
                  resumePositionSec = localResume,
                  fromOfflineCache = true,
              )
        } else {
          _state.value =
              _state.value.copy(
                  loading = false,
                  error = e.message ?: "Could not load episode",
              )
        }
      }
    }
  }

  private fun buildOfflineWatchData(episodeId: Int): EpisodeWatchData? {
    val all = downloads.downloads.value.filter { it.status == DownloadStatus.DONE }
    val target = all.firstOrNull { it.episodeId == episodeId } ?: return null
    val sameAnime = all.filter { it.animeId == target.animeId }.sortedBy { it.number }
    val episodes =
        sameAnime.map { rec ->
          EpisodeItem(
              id = rec.episodeId,
              seasonId = 0,
              number = rec.number,
              title = rec.title,
              thumb = rec.thumbLocal,
              durationSec = rec.durationSec,
              durationText = "",
              dl = rec.sourceUrl,
              views = 0L,
          )
        }
    val idx = sameAnime.indexOfFirst { it.episodeId == episodeId }
    val nextId = if (idx >= 0 && idx + 1 < sameAnime.size) sameAnime[idx + 1].episodeId else null
    return EpisodeWatchData(
        episode =
            EpisodeDetail(
                id = target.episodeId,
                number = target.number,
                seasonId = 0,
                title = target.title,
                description = "",
                video = "",
                thumb = target.thumbLocal,
                dl = target.sourceUrl,
                durationSec = target.durationSec,
                durationText = "",
            ),
        anime =
            WatchAnimeSummary(
                id = target.animeId,
                title = target.animeTitle,
                poster = target.animePosterLocal,
                banner = target.animePosterLocal,
                description = "",
                type = "Offline",
                rating = 0.0,
                genres = emptyList(),
            ),
        seasons = emptyList(),
        episodes = episodes,
        next = nextId,
        position = 0,
        saved = false,
        similar = emptyList(),
    )
  }

  fun selectSeason(seasonId: Int) {
    _state.value = _state.value.copy(selectedSeasonId = seasonId)
  }

  fun setSaved(saved: Boolean) {
    _state.value = _state.value.copy(saved = saved)
  }

  fun reportViewOnce(episodeId: Int) {
    if (reportedViewForEpisode == episodeId) return
    reportedViewForEpisode = episodeId
    viewModelScope.launch { repo.reportView(episodeId) }
  }
}
