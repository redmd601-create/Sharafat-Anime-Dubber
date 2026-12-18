package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Precision
import coil.size.Scale
import com.example.AppConfig
import com.example.data.local.AppPreferences
import com.example.model.AnimeCard
import com.example.model.ExploreFilter
import com.example.model.LatestItem
import com.example.ui.ads.AdUrlPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class ReleaseCheckResult(
    val newEpisodes: List<LatestItem> = emptyList(),
    val newAnimes: List<AnimeCard> = emptyList(),
)

/**
 * Checks for newly uploaded episodes and newly added anime titles, fetches their poster artwork
 * through the shared cookie-aware ImageLoader, and dispatches rich release notifications.
 */
class NewReleaseChecker(
    context: Context,
    private val repository: AnimeRepository,
    private val preferences: AppPreferences,
    private val notifications: NotificationHelper,
    private val imageLoader: ImageLoader,
) {
  private val appContext = context.applicationContext
  private val checkMutex = Mutex()

  suspend fun checkAndNotify(notify: Boolean = true): ReleaseCheckResult =
      checkMutex.withLock {
        if (AppConfig.isSetupRequired()) return ReleaseCheckResult()

        var newEpisodes: List<LatestItem> = emptyList()
        var newAnimes: List<AnimeCard> = emptyList()

        // 1. Check newly uploaded episodes via r=latest&since=...
        runCatching {
          val since = preferences.getLastSeenTime()
          val data = repository.getLatest(since)
          if (data.now.isNotBlank()) {
            preferences.setLastSeenTime(data.now)
          }
          if (!since.isNullOrBlank() && data.items.isNotEmpty()) {
            newEpisodes = data.items
          }
        }

        // 2. Check newly uploaded anime series (covers brand-new anime with 0 episodes yet).
        runCatching {
          val prevMaxId = preferences.getLastSeenMaxAnimeId()
          val browse = repository.browse(ExploreFilter(sort = "new"), page = 1, forceRefresh = true)
          val maxId = browse.items.maxOfOrNull { it.id } ?: 0
          if (maxId > 0 && (prevMaxId == null || maxId > prevMaxId)) {
            preferences.setLastSeenMaxAnimeId(maxId)
            if (prevMaxId != null) {
              val episodeAnimeIds = newEpisodes.map { it.animeId }.toHashSet()
              newAnimes =
                  browse.items
                      .filter { it.id > prevMaxId && !episodeAnimeIds.contains(it.id) }
                      .sortedByDescending { it.id }
            }
          }
        }

        if (notify && notifications.hasPermission()) {
          if (newEpisodes.isNotEmpty()) {
            val first = newEpisodes.first()
            val artwork = loadNotificationArtwork(first.poster)
            notifications.notifyNewEpisodes(
                count = newEpisodes.size,
                firstEpisodeId = first.episodeId,
                animeTitle = first.title,
                episodeNumber = first.number,
                artwork = artwork,
            )
          }
          if (newAnimes.isNotEmpty()) {
            val first = newAnimes.first()
            val artwork = loadNotificationArtwork(first.poster)
            notifications.notifyNewAnime(
                count = newAnimes.size,
                firstAnimeId = first.id,
                animeTitle = first.title,
                artwork = artwork,
            )
          }
        }

        ReleaseCheckResult(newEpisodes = newEpisodes, newAnimes = newAnimes)
      }

  private suspend fun loadNotificationArtwork(rawPosterUrl: String): Bitmap? =
      withContext(Dispatchers.IO) {
        val resolved = AppConfig.resolveMediaUrl(rawPosterUrl)
        val safeUrl = AdUrlPolicy.sanitizeExternalHttpUrl(resolved) ?: return@withContext null
        withTimeoutOrNull(6_000L) {
          runCatching {
            val request =
                ImageRequest.Builder(appContext)
                    .data(safeUrl)
                    .size(720, 405)
                    .scale(Scale.FILL)
                    .precision(Precision.INEXACT)
                    .allowHardware(false) // Required for NotificationCompat remote views.
                    .allowRgb565(false)
                    .build()
            val result = imageLoader.execute(request)
            (result as? SuccessResult)?.drawable?.let { (it as? BitmapDrawable)?.bitmap }
          }.getOrNull()
        }
      }
}
