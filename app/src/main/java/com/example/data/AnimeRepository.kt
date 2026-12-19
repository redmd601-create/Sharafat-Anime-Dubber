package com.example.data

import android.content.Context
import coil.Coil
import coil.annotation.ExperimentalCoilApi
import com.example.AppConfig
import com.example.data.local.ApiCacheDao
import com.example.data.local.ApiCacheEntity
import com.example.data.local.AppPreferences
import com.example.data.network.ApiException
import com.example.data.network.HostBlockedException
import com.example.data.network.NetworkClient
import com.example.model.AnimeDetailData
import com.example.model.AuthResponse
import com.example.model.BrowseResponse
import com.example.model.CachedResult
import com.example.model.CategoriesData
import com.example.model.ContinueItem
import com.example.model.EpisodeWatchData
import com.example.model.ExploreFilter
import com.example.model.HomeData
import com.example.model.LatestData
import com.example.model.PingDiagnostics
import com.example.model.ProfileUpdateResponse
import com.example.model.SavedData
import com.example.model.SiteConfig
import com.example.model.UserProfile
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONObject

class AnimeRepository(
    private val context: Context,
    private val network: NetworkClient,
    private val cacheDao: ApiCacheDao,
    val preferences: AppPreferences,
) {
  private data class MemEntry<T>(val value: T, val storedAt: Long)

  private val memCache = ConcurrentHashMap<String, MemEntry<Any>>()

  @Suppress("UNCHECKED_CAST")
  private fun <T : Any> getMem(key: String, ttlMs: Long): T? {
    val entry = memCache[key] ?: return null
    if (System.currentTimeMillis() - entry.storedAt > ttlMs) return null
    return entry.value as? T
  }

  @Suppress("UNCHECKED_CAST")
  private fun <T : Any> peekMemAny(key: String): T? = memCache[key]?.value as? T

  private fun putMem(key: String, value: Any) {
    memCache[key] = MemEntry(value, System.currentTimeMillis())
  }

  fun peekMemHome(): HomeData? = peekMemAny("home")
  fun peekMemGenres(): List<String>? = peekMemAny("genres")
  fun peekMemAnime(id: Int): AnimeDetailData? = peekMemAny("anime:$id")
  fun peekMemEpisode(id: Int): EpisodeWatchData? = peekMemAny("episode:$id")

  private fun isNotFoundError(e: Exception): Boolean =
      e is ApiException && (e.httpStatus == 404 || e.httpStatus == 410)

  val siteConfigFlow: Flow<SiteConfig> = preferences.siteConfigFlow
  val userFlow: Flow<UserProfile?> = preferences.userFlow
  val wifiOnlyFlow: Flow<Boolean> = preferences.wifiOnlyFlow
  val recentSearchesFlow: Flow<List<String>> = preferences.recentSearchesFlow
  val guestContinueFlow: Flow<List<ContinueItem>> = preferences.guestContinueFlow

  suspend fun fetchAppConfig(): SiteConfig =
      withContext(Dispatchers.IO) {
        val raw = network.get("app_config")
        val parsed = JsonParsers.parseSiteConfig(raw)
        preferences.saveSiteConfig(parsed)
        parsed
      }

  suspend fun pingDiagnostics(): PingDiagnostics = network.pingWithDiagnostics()

  suspend fun getCachedHome(): HomeData? =
      withContext(Dispatchers.IO) {
        val entity = cacheDao.get("home") ?: return@withContext null
        runCatching { JsonParsers.parseHome(entity.json) }.getOrNull()
      }

  suspend fun getCachedGenres(): List<String>? =
      withContext(Dispatchers.IO) {
        val entity = cacheDao.get("genres") ?: return@withContext null
        runCatching { JsonParsers.parseGenres(entity.json) }.getOrNull()
      }

  suspend fun getHome(forceRefresh: Boolean = false): CachedResult<HomeData> =
      withContext(Dispatchers.IO) {
        if (!forceRefresh) {
          getMem<HomeData>("home", AppConfig.CACHE_TTL_HOME_MS)?.let {
            return@withContext CachedResult(it, fromOfflineCache = false)
          }
        }
        try {
          val raw = network.get("home")
          val parsed = JsonParsers.parseHome(raw)
          putMem("home", parsed)
          cacheDao.put(ApiCacheEntity("home", raw, System.currentTimeMillis()))
          CachedResult(parsed, fromOfflineCache = false)
        } catch (e: CancellationException) {
          throw e
        } catch (e: HostBlockedException) {
          throw e
        } catch (e: Exception) {
          val cached = getCachedHome()
          if (cached != null) CachedResult(cached, fromOfflineCache = true) else throw e
        }
      }

  suspend fun getCategories(forceRefresh: Boolean = false): CachedResult<CategoriesData> =
      withContext(Dispatchers.IO) {
        if (!forceRefresh) {
          getMem<CategoriesData>("categories", AppConfig.CACHE_TTL_HOME_MS)?.let {
            return@withContext CachedResult(it, fromOfflineCache = false)
          }
        }
        try {
          val raw = network.get("categories")
          val parsed = JsonParsers.parseCategories(raw)
          putMem("categories", parsed)
          cacheDao.put(ApiCacheEntity("categories", raw, System.currentTimeMillis()))
          CachedResult(parsed, fromOfflineCache = false)
        } catch (e: CancellationException) {
          throw e
        } catch (e: HostBlockedException) {
          throw e
        } catch (e: Exception) {
          val entity = cacheDao.get("categories")
          val cached = entity?.let { runCatching { JsonParsers.parseCategories(it.json) }.getOrNull() }
          if (cached != null) CachedResult(cached, fromOfflineCache = true) else throw e
        }
      }

  suspend fun getGenres(forceRefresh: Boolean = false): CachedResult<List<String>> =
      withContext(Dispatchers.IO) {
        if (!forceRefresh) {
          getMem<List<String>>("genres", AppConfig.CACHE_TTL_HOME_MS)?.let {
            return@withContext CachedResult(it, fromOfflineCache = false)
          }
        }
        try {
          val raw = network.get("genres")
          val parsed = JsonParsers.parseGenres(raw)
          putMem("genres", parsed)
          cacheDao.put(ApiCacheEntity("genres", raw, System.currentTimeMillis()))
          CachedResult(parsed, fromOfflineCache = false)
        } catch (e: CancellationException) {
          throw e
        } catch (e: HostBlockedException) {
          throw e
        } catch (e: Exception) {
          val cached = getCachedGenres()
          if (cached != null) CachedResult(cached, fromOfflineCache = true) else throw e
        }
      }

  suspend fun browse(
      filter: ExploreFilter = ExploreFilter(),
      query: String? = null,
      page: Int = 1,
      forceRefresh: Boolean = false,
  ): BrowseResponse =
      withContext(Dispatchers.IO) {
        val cleanQuery = query?.trim()?.takeIf { it.isNotEmpty() }
        val key = if (cleanQuery != null) "search|$cleanQuery|p=$page" else filter.cacheKey(page)
        if (!forceRefresh) {
          getMem<BrowseResponse>(key, AppConfig.CACHE_TTL_BROWSE_MS)?.let { return@withContext it }
        }
        val params =
            buildMap<String, String?> {
              if (cleanQuery != null) put("q", cleanQuery)
              if (filter.trending) put("trending", "1")
              filter.cat?.let { put("cat", it.toString()) }
              filter.genre?.takeIf { it.isNotBlank() }?.let { put("genre", it) }
              filter.type?.takeIf { it.isNotBlank() }?.let { put("type", it) }
              filter.status?.takeIf { it.isNotBlank() }?.let { put("status", it) }
              put("sort", filter.sort.ifBlank { "new" })
              put("page", page.toString())
            }
        val raw = network.get("browse", params)
        val parsed = JsonParsers.parseBrowse(raw)
        putMem(key, parsed)
        parsed
      }

  suspend fun getCachedAnime(id: Int): AnimeDetailData? =
      withContext(Dispatchers.IO) {
        val entity = cacheDao.get("anime:$id") ?: return@withContext null
        runCatching { JsonParsers.parseAnimeDetail(entity.json) }.getOrNull()
      }

  suspend fun getAnime(id: Int, forceRefresh: Boolean = false): CachedResult<AnimeDetailData> =
      withContext(Dispatchers.IO) {
        val key = "anime:$id"
        if (!forceRefresh) {
          getMem<AnimeDetailData>(key, AppConfig.CACHE_TTL_ANIME_MS)?.let {
            return@withContext CachedResult(it, fromOfflineCache = false)
          }
        }
        try {
          val raw = network.get("anime", mapOf("id" to id.toString()))
          val parsed = JsonParsers.parseAnimeDetail(raw)
          putMem(key, parsed)
          cacheDao.put(ApiCacheEntity(key, raw, System.currentTimeMillis()))
          CachedResult(parsed, fromOfflineCache = false)
        } catch (e: CancellationException) {
          throw e
        } catch (e: HostBlockedException) {
          throw e
        } catch (e: Exception) {
          if (isNotFoundError(e)) {
            memCache.remove(key)
            cacheDao.delete(key)
            throw e
          }
          val cached = getCachedAnime(id)
          if (cached != null) CachedResult(cached, fromOfflineCache = true) else throw e
        }
      }

  suspend fun getCachedEpisode(id: Int): EpisodeWatchData? =
      withContext(Dispatchers.IO) {
        val entity = cacheDao.get("episode:$id") ?: return@withContext null
        runCatching { JsonParsers.parseEpisodeWatch(entity.json) }.getOrNull()
      }

  suspend fun getEpisode(id: Int, forceRefresh: Boolean = false): CachedResult<EpisodeWatchData> =
      withContext(Dispatchers.IO) {
        val key = "episode:$id"
        if (!forceRefresh) {
          getMem<EpisodeWatchData>(key, AppConfig.CACHE_TTL_ANIME_MS)?.let {
            return@withContext CachedResult(it, fromOfflineCache = false)
          }
        }
        try {
          val raw = network.get("episode", mapOf("id" to id.toString()))
          val parsed = JsonParsers.parseEpisodeWatch(raw)
          putMem(key, parsed)
          cacheDao.put(ApiCacheEntity(key, raw, System.currentTimeMillis()))
          CachedResult(parsed, fromOfflineCache = false)
        } catch (e: CancellationException) {
          throw e
        } catch (e: HostBlockedException) {
          throw e
        } catch (e: Exception) {
          if (isNotFoundError(e)) {
            memCache.remove(key)
            cacheDao.delete(key)
            throw e
          }
          val cached = getCachedEpisode(id)
          if (cached != null) CachedResult(cached, fromOfflineCache = true) else throw e
        }
      }

  suspend fun getLatest(since: String?): LatestData =
      withContext(Dispatchers.IO) {
        val params = if (!since.isNullOrBlank()) mapOf("since" to since) else emptyMap()
        val raw = network.get("latest", params)
        JsonParsers.parseLatest(raw)
      }

  suspend fun getContinueWatching(): List<ContinueItem> =
      withContext(Dispatchers.IO) {
        val token = preferences.getToken()
        val rawList =
            if (!token.isNullOrBlank()) {
              try {
                val raw = network.get("continue")
                JsonParsers.parseContinueList(raw)
              } catch (_: Exception) {
                preferences.getGuestContinue()
              }
            } else {
              preferences.getGuestContinue()
            }
        val hidden = preferences.getHiddenContinueMap()
        if (hidden.isEmpty()) rawList
        else {
          rawList.filterNot { item ->
            hidden[item.animeId.toString()] == AppPreferences.continueSignature(item)
          }
        }
      }

  suspend fun removeContinueItems(items: List<ContinueItem>) =
      withContext(Dispatchers.IO) {
        preferences.hideAndRemoveContinueItems(items)
      }

  suspend fun clearAllContinueWatching(currentItems: List<ContinueItem>) =
      withContext(Dispatchers.IO) {
        preferences.clearAllGuestContinueAndHide(currentItems)
      }

  suspend fun getSaved(): SavedData =
      withContext(Dispatchers.IO) {
        val raw = network.get("saved")
        JsonParsers.parseSaved(raw)
      }

  suspend fun fetchMe(): UserProfile? {
    val raw = network.get("me")
    val user = JsonParsers.parseMe(raw)
    if (user != null) {
      preferences.updateUser(user, null)
    }
    return user
  }

  suspend fun login(email: String, password: String): AuthResponse {
    val payload = JSONObject().put("email", email.trim()).put("password", password)
    val raw = network.post("login", payload)
    val resp = JsonParsers.parseAuthResponse(raw)
    preferences.saveSession(resp.token, resp.user)
    return resp
  }

  suspend fun register(name: String, email: String, password: String): AuthResponse {
    val payload = JSONObject().put("name", name.trim()).put("email", email.trim()).put("password", password)
    val raw = network.post("register", payload)
    val resp = JsonParsers.parseAuthResponse(raw)
    preferences.saveSession(resp.token, resp.user)
    return resp
  }

  suspend fun updateName(name: String): ProfileUpdateResponse {
    val payload = JSONObject().put("name", name.trim())
    val raw = network.post("profile", payload)
    val resp = JsonParsers.parseProfileUpdate(raw)
    preferences.updateUser(resp.user, resp.token)
    return resp
  }

  suspend fun updatePassword(oldPassword: String, newPassword: String): ProfileUpdateResponse {
    val payload = JSONObject().put("old_password", oldPassword).put("new_password", newPassword)
    val raw = network.post("profile", payload)
    val resp = JsonParsers.parseProfileUpdate(raw)
    preferences.updateUser(resp.user, resp.token)
    return resp
  }

  suspend fun logout() {
    preferences.clearSession()
  }

  suspend fun toggleSave(animeId: Int, on: Boolean) {
    val payload = JSONObject().put("anime_id", animeId).put("on", if (on) 1 else 0)
    network.post("save", payload)
    memCache.remove("episode:$animeId")
  }

  suspend fun reportProgress(item: ContinueItem) {
    val token = preferences.getToken()
    if (!token.isNullOrBlank()) {
      runCatching {
        val payload =
            JSONObject()
                .put("episode_id", item.episodeId)
                .put("position", item.position)
                .put("duration", item.duration)
        network.post("progress", payload)
      }
    }
    // Always keep local fallback fresh for offline/guest resume.
    preferences.upsertGuestContinue(item)
  }

  suspend fun reportView(episodeId: Int) {
    runCatching {
      network.post("view", JSONObject().put("id", episodeId))
    }
  }

  fun clearMemoryCache() {
    memCache.clear()
  }

  @OptIn(ExperimentalCoilApi::class)
  suspend fun clearAllCache() =
      withContext(Dispatchers.IO) {
        memCache.clear()
        cacheDao.clearAll()
        runCatching {
          val loader = Coil.imageLoader(context)
          loader.memoryCache?.clear()
          loader.diskCache?.clear()
        }
      }
}
