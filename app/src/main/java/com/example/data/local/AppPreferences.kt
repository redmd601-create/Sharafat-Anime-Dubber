package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.AppConfig
import com.example.data.GuideLanguage
import com.example.data.JsonParsers
import com.example.data.PremiumPlan
import com.example.data.PremiumState
import com.example.model.ContinueItem
import com.example.model.SiteConfig
import com.example.model.UserProfile
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject

private val Context.appDataStore: DataStore<Preferences> by preferencesDataStore(name = "anime_client_prefs")

class AppPreferences(context: Context) {
  private val dataStore = context.applicationContext.appDataStore

  // In-memory mirror for fast synchronous access inside OkHttp/Coil interceptors.
  private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val cookieCache = ConcurrentHashMap<String, String>()
  @Volatile private var tokenCache: String? = null
  @Volatile private var warmedUp: Boolean = false

  private object Keys {
    val AUTH_TOKEN = stringPreferencesKey("auth_token")
    val USER_JSON = stringPreferencesKey("user_json")
    val APP_CONFIG_JSON = stringPreferencesKey("app_config_json")
    val WIFI_ONLY = booleanPreferencesKey("wifi_only")
    val LAST_SEEN_TIME = stringPreferencesKey("last_seen_time")
    val LAST_SEEN_MAX_ANIME_ID = intPreferencesKey("last_seen_max_anime_id")
    val UPDATE_DISMISSED_AT = longPreferencesKey("update_dismissed_at")
    val RECENT_SEARCHES = stringPreferencesKey("recent_searches")
    val GUEST_CONTINUE = stringPreferencesKey("guest_continue")
    val HIDDEN_CONTINUE_MAP = stringPreferencesKey("hidden_continue_map")
    val NOTIFICATION_ASKED = booleanPreferencesKey("notification_asked")
    val PREMIUM_GUIDE_LANG = stringPreferencesKey("premium_guide_lang")
    val NOTIFIED_EPISODE_IDS = stringPreferencesKey("notified_episode_ids")
    val NOTIFIED_ANIME_IDS = stringPreferencesKey("notified_anime_ids")
  }

  private fun cookieKey(origin: String): Preferences.Key<String> = stringPreferencesKey("ck:$origin")
  private fun premiumPointsKey(userId: String): Preferences.Key<Int> = intPreferencesKey("pm_pts:$userId")
  private fun premiumUntilKey(userId: String): Preferences.Key<Long> = longPreferencesKey("pm_until:$userId")
  private fun premiumPendingStartKey(userId: String): Preferences.Key<Long> = longPreferencesKey("pm_task_start:$userId")

  suspend fun warmUp() {
    val prefs = dataStore.data.first()
    tokenCache = prefs[Keys.AUTH_TOKEN]?.takeIf { it.isNotBlank() }
    prefs.asMap().forEach { (key, value) ->
      if (key.name.startsWith("ck:") && value is String && value.isNotBlank()) {
        cookieCache[key.name.removePrefix("ck:")] = value
      }
    }
    warmedUp = true
  }

  fun cachedToken(): String? = tokenCache

  fun cachedCookie(origin: String): String? = cookieCache[origin]

  /** Safe to call from OkHttp background interceptor threads (never call on main thread). */
  fun getCookieBlocking(origin: String): String? {
    cookieCache[origin]?.let { return it }
    if (warmedUp) return null
    return runCatching { runBlocking { getCookie(origin) } }.getOrNull()
  }

  fun setCookieAsync(origin: String, cookie: String) {
    cookieCache[origin] = cookie
    ioScope.launch { runCatching { dataStore.edit { it[cookieKey(origin)] = cookie } } }
  }

  suspend fun getCookie(origin: String): String? {
    cookieCache[origin]?.let { return it }
    val stored = dataStore.data.first()[cookieKey(origin)]?.takeIf { it.isNotBlank() }
    if (stored != null) cookieCache[origin] = stored
    return stored
  }

  suspend fun setCookie(origin: String, cookie: String) {
    cookieCache[origin] = cookie
    dataStore.edit { it[cookieKey(origin)] = cookie }
  }

  suspend fun clearCookie(origin: String) {
    cookieCache.remove(origin)
    dataStore.edit { it.remove(cookieKey(origin)) }
  }

  val authTokenFlow: Flow<String?> = dataStore.data.map { it[Keys.AUTH_TOKEN]?.takeIf(String::isNotBlank) }

  val userFlow: Flow<UserProfile?> =
      dataStore.data.map { prefs ->
        val raw = prefs[Keys.USER_JSON] ?: return@map null
        try {
          JsonParsers.parseUser(JSONObject(raw))
        } catch (_: Exception) {
          null
        }
      }

  suspend fun getToken(): String? {
    tokenCache?.let { return it }
    val stored = dataStore.data.first()[Keys.AUTH_TOKEN]?.takeIf { it.isNotBlank() }
    tokenCache = stored
    return stored
  }

  suspend fun saveSession(token: String, user: UserProfile) {
    tokenCache = token
    dataStore.edit {
      it[Keys.AUTH_TOKEN] = token
      it[Keys.USER_JSON] = JsonParsers.serializeUser(user)
    }
  }

  suspend fun updateUser(user: UserProfile, newToken: String?) {
    if (newToken != null && newToken.isNotBlank()) tokenCache = newToken
    dataStore.edit {
      it[Keys.USER_JSON] = JsonParsers.serializeUser(user)
      if (!newToken.isNullOrBlank()) {
        it[Keys.AUTH_TOKEN] = newToken
      }
    }
  }

  suspend fun clearSession() {
    tokenCache = null
    dataStore.edit {
      it.remove(Keys.AUTH_TOKEN)
      it.remove(Keys.USER_JSON)
    }
  }

  val siteConfigFlow: Flow<SiteConfig> =
      dataStore.data.map { prefs ->
        val raw = prefs[Keys.APP_CONFIG_JSON] ?: return@map SiteConfig()
        try {
          JsonParsers.parseSiteConfig(raw)
        } catch (_: Exception) {
          SiteConfig()
        }
      }

  suspend fun getSiteConfig(): SiteConfig = siteConfigFlow.first()

  suspend fun saveSiteConfig(config: SiteConfig) {
    dataStore.edit { it[Keys.APP_CONFIG_JSON] = JsonParsers.serializeSiteConfig(config) }
  }

  val wifiOnlyFlow: Flow<Boolean> = dataStore.data.map { it[Keys.WIFI_ONLY] ?: true }

  suspend fun isWifiOnly(): Boolean = wifiOnlyFlow.first()

  suspend fun setWifiOnly(enabled: Boolean) {
    dataStore.edit { it[Keys.WIFI_ONLY] = enabled }
  }

  suspend fun getLastSeenTime(): String? = dataStore.data.first()[Keys.LAST_SEEN_TIME]?.takeIf { it.isNotBlank() }

  suspend fun setLastSeenTime(serverTime: String) {
    if (serverTime.isNotBlank()) {
      dataStore.edit { it[Keys.LAST_SEEN_TIME] = serverTime }
    }
  }

  suspend fun getLastSeenMaxAnimeId(): Int? = dataStore.data.first()[Keys.LAST_SEEN_MAX_ANIME_ID]

  suspend fun setLastSeenMaxAnimeId(id: Int) {
    if (id > 0) {
      dataStore.edit { it[Keys.LAST_SEEN_MAX_ANIME_ID] = id }
    }
  }

  suspend fun getNotifiedEpisodeIds(): Set<Int> =
      parseIdSet(dataStore.data.first()[Keys.NOTIFIED_EPISODE_IDS])

  suspend fun addNotifiedEpisodeIds(ids: Collection<Int>) {
    if (ids.isEmpty()) return
    dataStore.edit { prefs ->
      val current = parseIdList(prefs[Keys.NOTIFIED_EPISODE_IDS])
      val merged = (ids.filter { it > 0 } + current).distinct().take(MAX_NOTIFIED_IDS)
      prefs[Keys.NOTIFIED_EPISODE_IDS] = merged.joinToString(",")
    }
  }

  suspend fun getNotifiedAnimeIds(): Set<Int> =
      parseIdSet(dataStore.data.first()[Keys.NOTIFIED_ANIME_IDS])

  suspend fun addNotifiedAnimeIds(ids: Collection<Int>) {
    if (ids.isEmpty()) return
    dataStore.edit { prefs ->
      val current = parseIdList(prefs[Keys.NOTIFIED_ANIME_IDS])
      val merged = (ids.filter { it > 0 } + current).distinct().take(MAX_NOTIFIED_IDS)
      prefs[Keys.NOTIFIED_ANIME_IDS] = merged.joinToString(",")
    }
  }

  private fun parseIdList(raw: String?): List<Int> {
    if (raw.isNullOrBlank()) return emptyList()
    return raw.split(',').mapNotNull { it.trim().toIntOrNull() }
  }

  private fun parseIdSet(raw: String?): Set<Int> = parseIdList(raw).toHashSet()

  suspend fun getGuideLanguage(): GuideLanguage =
      GuideLanguage.fromCode(dataStore.data.first()[Keys.PREMIUM_GUIDE_LANG])

  suspend fun setGuideLanguage(language: GuideLanguage) {
    dataStore.edit { it[Keys.PREMIUM_GUIDE_LANG] = language.code }
  }

  suspend fun getPremiumState(userId: String): PremiumState {
    val prefs = dataStore.data.first()
    return PremiumState(
        points = (prefs[premiumPointsKey(userId)] ?: 0).coerceAtLeast(0),
        premiumUntilMs = (prefs[premiumUntilKey(userId)] ?: 0L).coerceAtLeast(0L),
        pendingTaskStartMs = (prefs[premiumPendingStartKey(userId)] ?: 0L).coerceAtLeast(0L),
        guideLanguage = GuideLanguage.fromCode(prefs[Keys.PREMIUM_GUIDE_LANG]),
    )
  }

  suspend fun setPendingTaskStart(userId: String, startMs: Long) {
    dataStore.edit { prefs ->
      if (startMs > 0L) {
        prefs[premiumPendingStartKey(userId)] = startMs
      } else {
        prefs.remove(premiumPendingStartKey(userId))
      }
    }
  }

  suspend fun completePointTask(userId: String, pointsToAdd: Int): PremiumState {
    var updated = PremiumState()
    dataStore.edit { prefs ->
      val nextPts = ((prefs[premiumPointsKey(userId)] ?: 0) + pointsToAdd).coerceAtLeast(0)
      prefs[premiumPointsKey(userId)] = nextPts
      prefs.remove(premiumPendingStartKey(userId))
      updated =
          PremiumState(
              points = nextPts,
              premiumUntilMs = (prefs[premiumUntilKey(userId)] ?: 0L).coerceAtLeast(0L),
              pendingTaskStartMs = 0L,
              guideLanguage = GuideLanguage.fromCode(prefs[Keys.PREMIUM_GUIDE_LANG]),
          )
    }
    return updated
  }

  suspend fun redeemPremium(userId: String, plan: PremiumPlan, nowMs: Long = System.currentTimeMillis()): PremiumState? {
    var updated: PremiumState? = null
    dataStore.edit { prefs ->
      val currentPts = (prefs[premiumPointsKey(userId)] ?: 0).coerceAtLeast(0)
      if (currentPts < plan.costPoints) return@edit
      val currentUntil = (prefs[premiumUntilKey(userId)] ?: 0L).coerceAtLeast(0L)
      val baseMs = maxOf(nowMs, currentUntil)
      val nextUntil = baseMs + plan.durationMs
      val nextPts = currentPts - plan.costPoints
      prefs[premiumPointsKey(userId)] = nextPts
      prefs[premiumUntilKey(userId)] = nextUntil
      updated =
          PremiumState(
              points = nextPts,
              premiumUntilMs = nextUntil,
              pendingTaskStartMs = (prefs[premiumPendingStartKey(userId)] ?: 0L).coerceAtLeast(0L),
              guideLanguage = GuideLanguage.fromCode(prefs[Keys.PREMIUM_GUIDE_LANG]),
          )
    }
    return updated
  }

  suspend fun getUpdateDismissedAt(): Long = dataStore.data.first()[Keys.UPDATE_DISMISSED_AT] ?: 0L

  suspend fun setUpdateDismissedNow() {
    dataStore.edit { it[Keys.UPDATE_DISMISSED_AT] = System.currentTimeMillis() }
  }

  suspend fun wasNotificationAsked(): Boolean = dataStore.data.first()[Keys.NOTIFICATION_ASKED] ?: false

  suspend fun markNotificationAsked() {
    dataStore.edit { it[Keys.NOTIFICATION_ASKED] = true }
  }

  val recentSearchesFlow: Flow<List<String>> =
      dataStore.data.map { prefs ->
        val raw = prefs[Keys.RECENT_SEARCHES] ?: return@map emptyList()
        JsonParsers.parseStringArray(raw)
      }

  suspend fun addRecentSearch(query: String) {
    val clean = query.trim()
    if (clean.isEmpty()) return
    dataStore.edit { prefs ->
      val current = prefs[Keys.RECENT_SEARCHES]?.let(JsonParsers::parseStringArray) ?: emptyList()
      val updated = (listOf(clean) + current.filterNot { it.equals(clean, ignoreCase = true) })
          .take(AppConfig.MAX_RECENT_SEARCHES)
      prefs[Keys.RECENT_SEARCHES] = JsonParsers.serializeStringArray(updated)
    }
  }

  suspend fun removeRecentSearch(query: String) {
    dataStore.edit { prefs ->
      val current = prefs[Keys.RECENT_SEARCHES]?.let(JsonParsers::parseStringArray) ?: emptyList()
      val updated = current.filterNot { it.equals(query, ignoreCase = true) }
      prefs[Keys.RECENT_SEARCHES] = JsonParsers.serializeStringArray(updated)
    }
  }

  suspend fun clearRecentSearches() {
    dataStore.edit { it.remove(Keys.RECENT_SEARCHES) }
  }

  val guestContinueFlow: Flow<List<ContinueItem>> =
      dataStore.data.map { prefs ->
        val raw = prefs[Keys.GUEST_CONTINUE] ?: return@map emptyList()
        try {
          JsonParsers.parseContinueArray(JSONArray(raw))
        } catch (_: Exception) {
          emptyList()
        }
      }

  suspend fun getGuestContinue(): List<ContinueItem> = guestContinueFlow.first()

  suspend fun upsertGuestContinue(item: ContinueItem) {
    dataStore.edit { prefs ->
      val current =
          prefs[Keys.GUEST_CONTINUE]?.let {
            try {
              JsonParsers.parseContinueArray(JSONArray(it))
            } catch (_: Exception) {
              emptyList()
            }
          } ?: emptyList()
      val stamped = item.copy(updatedAt = System.currentTimeMillis())
      val updated = (listOf(stamped) + current.filterNot { it.animeId == item.animeId })
          .take(AppConfig.MAX_GUEST_CONTINUE)
      prefs[Keys.GUEST_CONTINUE] = JsonParsers.serializeContinueList(updated)
      // Watching this anime again restores it to Continue Watching even if it was previously cleared.
      val hidden = parseHiddenMap(prefs[Keys.HIDDEN_CONTINUE_MAP])
      if (hidden.remove(item.animeId.toString()) != null) {
        prefs[Keys.HIDDEN_CONTINUE_MAP] = encodeHiddenMap(hidden)
      }
    }
  }

  suspend fun getHiddenContinueMap(): Map<String, String> =
      parseHiddenMap(dataStore.data.first()[Keys.HIDDEN_CONTINUE_MAP])

  suspend fun hideAndRemoveContinueItems(items: List<ContinueItem>) {
    if (items.isEmpty()) return
    val animeIds = items.map { it.animeId }.toHashSet()
    dataStore.edit { prefs ->
      val current =
          prefs[Keys.GUEST_CONTINUE]?.let {
            try {
              JsonParsers.parseContinueArray(JSONArray(it))
            } catch (_: Exception) {
              emptyList()
            }
          } ?: emptyList()
      val filtered = current.filterNot { animeIds.contains(it.animeId) }
      prefs[Keys.GUEST_CONTINUE] = JsonParsers.serializeContinueList(filtered)

      val hidden = parseHiddenMap(prefs[Keys.HIDDEN_CONTINUE_MAP])
      items.forEach { item -> hidden[item.animeId.toString()] = continueSignature(item) }
      prefs[Keys.HIDDEN_CONTINUE_MAP] = encodeHiddenMap(hidden)
    }
  }

  suspend fun clearAllGuestContinueAndHide(items: List<ContinueItem>) {
    dataStore.edit { prefs ->
      val currentGuest =
          prefs[Keys.GUEST_CONTINUE]?.let {
            try {
              JsonParsers.parseContinueArray(JSONArray(it))
            } catch (_: Exception) {
              emptyList()
            }
          } ?: emptyList()
      prefs.remove(Keys.GUEST_CONTINUE)
      val hidden = parseHiddenMap(prefs[Keys.HIDDEN_CONTINUE_MAP])
      (currentGuest + items).forEach { item ->
        hidden[item.animeId.toString()] = continueSignature(item)
      }
      prefs[Keys.HIDDEN_CONTINUE_MAP] = encodeHiddenMap(hidden)
    }
  }

  private fun parseHiddenMap(raw: String?): MutableMap<String, String> {
    if (raw.isNullOrBlank()) return mutableMapOf()
    return runCatching {
      val obj = JSONObject(raw)
      val out = mutableMapOf<String, String>()
      val keys = obj.keys()
      while (keys.hasNext()) {
        val k = keys.next()
        val v = obj.optString(k, "")
        if (k.isNotBlank() && v.isNotBlank()) out[k] = v
      }
      out
    }.getOrDefault(mutableMapOf())
  }

  private fun encodeHiddenMap(map: Map<String, String>): String {
    val obj = JSONObject()
    map.forEach { (k, v) -> obj.put(k, v) }
    return obj.toString()
  }

  companion object {
    private const val MAX_NOTIFIED_IDS = 80
    fun continueSignature(item: ContinueItem): String = "${item.episodeId}:${item.position}"
  }
}
