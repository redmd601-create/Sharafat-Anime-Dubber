package com.example.data

import com.example.AppConfig
import com.example.data.local.AppPreferences
import com.example.model.AnimeCard
import com.example.model.ExploreFilter
import com.example.model.LatestItem
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class ReleaseCheckResult(
    val newEpisodes: List<LatestItem> = emptyList(),
    val newAnimes: List<AnimeCard> = emptyList(),
)

/**
 * Checks for newly uploaded episodes and newly added anime titles in parallel and dispatches
 * lightweight text notifications immediately (no artwork download delay).
 */
class NewReleaseChecker(
    private val repository: AnimeRepository,
    private val preferences: AppPreferences,
    private val notifications: NotificationHelper,
) {
  private val checkMutex = Mutex()

  suspend fun checkAndNotify(notify: Boolean = true): ReleaseCheckResult =
      checkMutex.withLock {
        if (AppConfig.isSetupRequired()) return ReleaseCheckResult()

        val (since, prevMaxId) =
            coroutineScope {
              val sinceDef = async { preferences.getLastSeenTime() }
              val maxIdDef = async { preferences.getLastSeenMaxAnimeId() }
              sinceDef.await() to maxIdDef.await()
            }

        val (latestData, browseData) =
            coroutineScope {
              val latestDef = async { runCatching { repository.getLatest(since) }.getOrNull() }
              val browseDef = async {
                runCatching { repository.browse(ExploreFilter(sort = "new"), page = 1, forceRefresh = true) }.getOrNull()
              }
              latestDef.await() to browseDef.await()
            }

        var newEpisodes: List<LatestItem> = emptyList()
        if (latestData != null) {
          if (latestData.now.isNotBlank()) {
            preferences.setLastSeenTime(latestData.now)
          }
          if (!since.isNullOrBlank() && latestData.items.isNotEmpty()) {
            newEpisodes = latestData.items
          }
        }

        var newAnimes: List<AnimeCard> = emptyList()
        if (browseData != null) {
          val maxId = browseData.items.maxOfOrNull { it.id } ?: 0
          if (maxId > 0 && (prevMaxId == null || maxId > prevMaxId)) {
            preferences.setLastSeenMaxAnimeId(maxId)
            if (prevMaxId != null) {
              val episodeAnimeIds = newEpisodes.map { it.animeId }.toHashSet()
              newAnimes =
                  browseData.items
                      .filter { it.id > prevMaxId && !episodeAnimeIds.contains(it.id) }
                      .sortedByDescending { it.id }
            }
          }
        }

        if (notify && notifications.hasPermission()) {
          if (newAnimes.isNotEmpty()) {
            val first = newAnimes.first()
            notifications.notifyNewAnime(
                count = newAnimes.size,
                firstAnimeId = first.id,
                animeTitle = first.title,
            )
          }
          if (newEpisodes.isNotEmpty()) {
            val first = newEpisodes.first()
            notifications.notifyNewEpisodes(
                count = newEpisodes.size,
                firstAnimeId = first.animeId,
                firstEpisodeId = first.episodeId,
                animeTitle = first.title,
                episodeNumber = first.number,
            )
          }
        }

        ReleaseCheckResult(newEpisodes = newEpisodes, newAnimes = newAnimes)
      }
}
