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

        val (since, prevMaxId, notifiedEpIds, notifiedAnimeIds) =
            coroutineScope {
              val sinceDef = async { preferences.getLastSeenTime() }
              val maxIdDef = async { preferences.getLastSeenMaxAnimeId() }
              val epIdsDef = async { preferences.getNotifiedEpisodeIds() }
              val animeIdsDef = async { preferences.getNotifiedAnimeIds() }
              ReleaseCursor(sinceDef.await(), maxIdDef.await(), epIdsDef.await(), animeIdsDef.await())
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
          if (latestData.items.isNotEmpty()) {
            if (!since.isNullOrBlank()) {
              newEpisodes = latestData.items.filter { it.episodeId > 0 && !notifiedEpIds.contains(it.episodeId) }
            }
            preferences.addNotifiedEpisodeIds(latestData.items.map { it.episodeId })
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
                      .filter {
                        it.id > prevMaxId &&
                            !episodeAnimeIds.contains(it.id) &&
                            !notifiedAnimeIds.contains(it.id)
                      }
                      .sortedByDescending { it.id }
            }
          }
          if (browseData.items.isNotEmpty()) {
            preferences.addNotifiedAnimeIds(browseData.items.map { it.id })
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

  private data class ReleaseCursor(
      val since: String?,
      val prevMaxAnimeId: Int?,
      val notifiedEpIds: Set<Int>,
      val notifiedAnimeIds: Set<Int>,
  )
}
