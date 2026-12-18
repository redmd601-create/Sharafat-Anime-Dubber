package com.example.data

import com.example.AppConfig
import com.example.model.AnimeCard
import com.example.model.AnimeDetail
import com.example.model.AnimeDetailData
import com.example.model.AuthResponse
import com.example.model.BrowseResponse
import com.example.model.CategoriesData
import com.example.model.CategoryItem
import com.example.model.ContinueItem
import com.example.model.EpisodeDetail
import com.example.model.EpisodeItem
import com.example.model.EpisodeWatchData
import com.example.model.HeroItem
import com.example.model.HomeData
import com.example.model.HomeSection
import com.example.model.LatestData
import com.example.model.LatestItem
import com.example.model.PingResult
import com.example.model.ProfileUpdateResponse
import com.example.model.SavedData
import com.example.model.SeasonItem
import com.example.model.SimpleCategory
import com.example.model.SiteConfig
import com.example.model.UpdateInfo
import com.example.model.UserProfile
import com.example.model.WatchAnimeSummary
import org.json.JSONArray
import org.json.JSONObject

/**
 * Defensive JSON parsers tailored for PHP/MySQL APIs where numeric columns may arrive as either
 * JSON numbers or strings, and durations may arrive as seconds or "MM:SS" / "HH:MM:SS".
 */
object JsonParsers {

  private fun JSONObject.str(key: String, default: String = ""): String {
    if (!has(key) || isNull(key)) return default
    return optString(key, default).trim()
  }

  private fun JSONObject.strOrNull(key: String): String? {
    val value = str(key, "")
    return value.takeIf { it.isNotEmpty() }
  }

  private fun JSONObject.intVal(key: String, default: Int = 0): Int {
    if (!has(key) || isNull(key)) return default
    val raw = opt(key) ?: return default
    return when (raw) {
      is Number -> raw.toInt()
      is String -> raw.trim().toDoubleOrNull()?.toInt() ?: default
      is Boolean -> if (raw) 1 else 0
      else -> default
    }
  }

  private fun JSONObject.intOrNull(key: String): Int? {
    if (!has(key) || isNull(key)) return null
    val raw = opt(key) ?: return null
    return when (raw) {
      is Number -> raw.toInt()
      is String -> raw.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()?.toInt()
      else -> null
    }
  }

  private fun JSONObject.longVal(key: String, default: Long = 0L): Long {
    if (!has(key) || isNull(key)) return default
    val raw = opt(key) ?: return default
    return when (raw) {
      is Number -> raw.toLong()
      is String -> raw.trim().toDoubleOrNull()?.toLong() ?: default
      else -> default
    }
  }

  private fun JSONObject.doubleVal(key: String, default: Double = 0.0): Double {
    if (!has(key) || isNull(key)) return default
    val raw = opt(key) ?: return default
    return when (raw) {
      is Number -> raw.toDouble()
      is String -> raw.trim().toDoubleOrNull() ?: default
      else -> default
    }
  }

  private fun JSONObject.boolVal(key: String, default: Boolean = false): Boolean {
    if (!has(key) || isNull(key)) return default
    val raw = opt(key) ?: return default
    return when (raw) {
      is Boolean -> raw
      is Number -> raw.toInt() != 0
      is String -> raw.equals("true", ignoreCase = true) || raw.trim() == "1"
      else -> default
    }
  }

  private fun JSONObject.stringList(key: String): List<String> {
    if (!has(key) || isNull(key)) return emptyList()
    val raw = opt(key) ?: return emptyList()
    return when (raw) {
      is JSONArray -> {
        buildList {
          for (i in 0 until raw.length()) {
            val s = raw.optString(i, "").trim()
            if (s.isNotEmpty()) add(s)
          }
        }
      }
      is String -> raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }
      else -> emptyList()
    }
  }

  fun parseDuration(raw: Any?): Pair<Int, String> {
    if (raw == null || raw === JSONObject.NULL) return 0 to ""
    return when (raw) {
      is Number -> {
        val sec = raw.toInt().coerceAtLeast(0)
        sec to if (sec > 0) formatDuration(sec) else ""
      }
      is String -> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return 0 to ""
        val asNum = trimmed.toDoubleOrNull()?.toInt()
        if (asNum != null) {
          val sec = asNum.coerceAtLeast(0)
          return sec to if (sec > 0) formatDuration(sec) else ""
        }
        val parts = trimmed.split(':').mapNotNull { it.trim().toIntOrNull() }
        val sec =
            when (parts.size) {
              3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
              2 -> parts[0] * 60 + parts[1]
              else -> 0
            }
        sec to trimmed
      }
      else -> 0 to ""
    }
  }

  fun parseSiteConfig(json: String): SiteConfig {
    val obj = JSONObject(json)
    val updateObj = obj.optJSONObject("update")
    val update =
        if (updateObj != null) {
          val ver = updateObj.str("version")
          val url = updateObj.str("apk_url")
          if (ver.isNotEmpty() || url.isNotEmpty()) {
            UpdateInfo(version = ver, apkUrl = url, note = updateObj.str("note"))
          } else null
        } else null
    val accent = obj.str("accent").takeIf { it.startsWith("#") && (it.length == 7 || it.length == 4 || it.length == 9) }
        ?: AppConfig.DEFAULT_ACCENT
    return SiteConfig(
        api = obj.intVal("api", 2),
        siteName = obj.str("site_name").ifEmpty { AppConfig.DEFAULT_SITE_NAME },
        logo = obj.str("logo"),
        accent = accent,
        notice = obj.str("notice"),
        base = obj.str("base"),
        shareBase = obj.str("share_base"),
        update = update,
    )
  }

  fun serializeSiteConfig(config: SiteConfig): String {
    val obj = JSONObject()
    obj.put("api", config.api)
    obj.put("site_name", config.siteName)
    obj.put("logo", config.logo)
    obj.put("accent", config.accent)
    obj.put("notice", config.notice)
    obj.put("base", config.base)
    obj.put("share_base", config.shareBase)
    config.update?.let { u ->
      val uObj = JSONObject()
      uObj.put("version", u.version)
      uObj.put("apk_url", u.apkUrl)
      uObj.put("note", u.note)
      obj.put("update", uObj)
    }
    return obj.toString()
  }

  fun parsePing(json: String): PingResult {
    val obj = JSONObject(json)
    return PingResult(
        ok = obj.boolVal("ok", false),
        api = obj.intVal("api", 0),
        site = obj.str("site"),
        time = obj.str("time"),
    )
  }

  fun parseCard(obj: JSONObject): AnimeCard =
      AnimeCard(
          id = obj.intVal("id"),
          title = obj.str("title"),
          poster = obj.str("poster"),
          type = obj.str("type"),
          status = obj.str("status"),
          rating = obj.doubleVal("rating", 0.0),
          year = obj.intOrNull("year"),
          eps = if (obj.has("eps") && !obj.isNull("eps")) obj.intVal("eps", 0).coerceAtLeast(0) else -1,
          genres = obj.stringList("genres"),
          trendingRank = obj.intOrNull("trending_rank"),
      )

  private fun parseCardArray(arr: JSONArray?): List<AnimeCard> {
    if (arr == null) return emptyList()
    return buildList(arr.length()) {
      for (i in 0 until arr.length()) {
        arr.optJSONObject(i)?.let { add(parseCard(it)) }
      }
    }
  }

  fun parseHome(json: String): HomeData {
    val obj = JSONObject(json)
    val heroArr = obj.optJSONArray("hero")
    val hero =
        if (heroArr != null) {
          buildList(heroArr.length()) {
            for (i in 0 until heroArr.length()) {
              val h = heroArr.optJSONObject(i) ?: continue
              add(
                  HeroItem(
                      title = h.str("title"),
                      image = h.str("image"),
                      animeId = h.intOrNull("anime_id"),
                      link = h.strOrNull("link"),
                      desc = h.str("desc"),
                      type = h.str("type"),
                      rating = h.doubleVal("rating", 0.0),
                  )
              )
            }
          }
        } else emptyList()

    val trending = parseCardArray(obj.optJSONArray("trending"))
    val secArr = obj.optJSONArray("sections")
    val sections =
        if (secArr != null) {
          buildList(secArr.length()) {
            for (i in 0 until secArr.length()) {
              val s = secArr.optJSONObject(i) ?: continue
              val items = parseCardArray(s.optJSONArray("items"))
              if (items.isNotEmpty()) {
                add(
                    HomeSection(
                        key = s.str("key", "cat"),
                        cat = s.intOrNull("cat"),
                        title = s.str("title"),
                        items = items,
                    )
                )
              }
            }
          }
        } else emptyList()

    return HomeData(hero = hero, trending = trending, sections = sections)
  }

  fun parseCategories(json: String): CategoriesData {
    val obj = JSONObject(json)
    val arr = obj.optJSONArray("categories")
    val categories =
        if (arr != null) {
          buildList(arr.length()) {
            for (i in 0 until arr.length()) {
              val c = arr.optJSONObject(i) ?: continue
              add(
                  CategoryItem(
                      id = c.intVal("id"),
                      name = c.str("name"),
                      count = c.intVal("count", 0),
                  )
              )
            }
          }
        } else emptyList()
    return CategoriesData(categories = categories, trending = obj.intVal("trending", 0))
  }

  fun parseGenres(json: String): List<String> = JSONObject(json).stringList("genres")

  fun parseBrowse(json: String): BrowseResponse {
    val obj = JSONObject(json)
    return BrowseResponse(
        items = parseCardArray(obj.optJSONArray("items")),
        total = obj.intVal("total", 0),
        page = obj.intVal("page", 1),
        more = obj.boolVal("more", false),
    )
  }

  private fun parseSeasons(arr: JSONArray?): List<SeasonItem> {
    if (arr == null) return emptyList()
    return buildList(arr.length()) {
      for (i in 0 until arr.length()) {
        val s = arr.optJSONObject(i) ?: continue
        add(SeasonItem(id = s.intVal("id"), number = s.intVal("number", i + 1), title = s.str("title")))
      }
    }
  }

  private fun parseEpisodes(arr: JSONArray?): List<EpisodeItem> {
    if (arr == null) return emptyList()
    return buildList(arr.length()) {
      for (i in 0 until arr.length()) {
        val e = arr.optJSONObject(i) ?: continue
        val (durSec, durText) = parseDuration(if (e.has("duration")) e.opt("duration") else null)
        add(
            EpisodeItem(
                id = e.intVal("id"),
                seasonId = e.intVal("season_id"),
                number = e.intVal("number", i + 1),
                title = e.str("title"),
                thumb = e.str("thumb"),
                durationSec = durSec,
                durationText = durText,
                dl = e.str("dl"),
                views = e.longVal("views", 0L),
            )
        )
      }
    }
  }

  fun parseAnimeDetail(json: String): AnimeDetailData {
    val obj = JSONObject(json)
    val a = obj.optJSONObject("anime") ?: JSONObject()
    val anime =
        AnimeDetail(
            id = a.intVal("id"),
            title = a.str("title"),
            altTitle = a.str("alt_title"),
            description = a.str("description"),
            poster = a.str("poster"),
            banner = a.str("banner"),
            type = a.str("type"),
            status = a.str("status"),
            year = a.intOrNull("year"),
            rating = a.doubleVal("rating", 0.0),
            dubBy = a.str("dub_by"),
            language = a.str("language"),
            studio = a.str("studio"),
            genres = a.stringList("genres"),
            views = a.longVal("views", 0L),
            trendingRank = a.intOrNull("trending_rank"),
        )
    val catArr = obj.optJSONArray("categories")
    val cats =
        if (catArr != null) {
          buildList(catArr.length()) {
            for (i in 0 until catArr.length()) {
              val c = catArr.optJSONObject(i) ?: continue
              add(SimpleCategory(id = c.intVal("id"), name = c.str("name")))
            }
          }
        } else emptyList()
    return AnimeDetailData(
        anime = anime,
        categories = cats,
        seasons = parseSeasons(obj.optJSONArray("seasons")),
        episodes = parseEpisodes(obj.optJSONArray("episodes")),
        similar = parseCardArray(obj.optJSONArray("similar")),
    )
  }

  fun parseEpisodeWatch(json: String): EpisodeWatchData {
    val obj = JSONObject(json)
    val e = obj.optJSONObject("episode") ?: JSONObject()
    val (durSec, durText) = parseDuration(if (e.has("duration")) e.opt("duration") else null)
    val episode =
        EpisodeDetail(
            id = e.intVal("id"),
            number = e.intVal("number", 1),
            seasonId = e.intVal("season_id"),
            title = e.str("title"),
            description = e.str("description"),
            video = e.str("video"),
            thumb = e.str("thumb"),
            dl = e.str("dl"),
            durationSec = durSec,
            durationText = durText,
        )
    val a = obj.optJSONObject("anime") ?: JSONObject()
    val anime =
        WatchAnimeSummary(
            id = a.intVal("id"),
            title = a.str("title"),
            poster = a.str("poster"),
            banner = a.str("banner"),
            description = a.str("description"),
            type = a.str("type"),
            rating = a.doubleVal("rating", 0.0),
            genres = a.stringList("genres"),
        )
    return EpisodeWatchData(
        episode = episode,
        anime = anime,
        seasons = parseSeasons(obj.optJSONArray("seasons")),
        episodes = parseEpisodes(obj.optJSONArray("episodes")),
        next = obj.intOrNull("next"),
        position = obj.intVal("position", 0),
        saved = obj.boolVal("saved", false),
        similar = parseCardArray(obj.optJSONArray("similar")),
    )
  }

  fun parseLatest(json: String): LatestData {
    val obj = JSONObject(json)
    val arr = obj.optJSONArray("items")
    val items =
        if (arr != null) {
          buildList(arr.length()) {
            for (i in 0 until arr.length()) {
              val it = arr.optJSONObject(i) ?: continue
              add(
                  LatestItem(
                      episodeId = it.intVal("episode_id"),
                      number = it.intVal("number"),
                      animeId = it.intVal("anime_id"),
                      title = it.str("title"),
                      poster = it.str("poster"),
                      createdAt = it.str("created_at"),
                  )
              )
            }
          }
        } else emptyList()
    return LatestData(now = obj.str("now"), items = items)
  }

  fun parseContinueList(json: String): List<ContinueItem> {
    val obj = JSONObject(json)
    val arr = obj.optJSONArray("items") ?: return emptyList()
    return parseContinueArray(arr)
  }

  fun parseContinueArray(arr: JSONArray): List<ContinueItem> =
      buildList(arr.length()) {
        for (i in 0 until arr.length()) {
          val it = arr.optJSONObject(i) ?: continue
          val (durSec, _) = parseDuration(if (it.has("duration")) it.opt("duration") else null)
          add(
              ContinueItem(
                  episodeId = it.intVal("episode_id"),
                  animeId = it.intVal("anime_id"),
                  title = it.str("title"),
                  number = it.intVal("number"),
                  image = it.str("image"),
                  position = it.intVal("position", 0),
                  duration = durSec,
                  updatedAt = it.longVal("updated_at", 0L),
              )
          )
        }
      }

  fun serializeContinueList(items: List<ContinueItem>): String {
    val arr = JSONArray()
    for (item in items) {
      arr.put(
          JSONObject()
              .put("episode_id", item.episodeId)
              .put("anime_id", item.animeId)
              .put("title", item.title)
              .put("number", item.number)
              .put("image", item.image)
              .put("position", item.position)
              .put("duration", item.duration)
              .put("updated_at", item.updatedAt)
      )
    }
    return arr.toString()
  }

  fun parseSaved(json: String): SavedData {
    val obj = JSONObject(json)
    return SavedData(
        auth = obj.boolVal("auth", true),
        items = parseCardArray(obj.optJSONArray("items")),
    )
  }

  fun parseUser(obj: JSONObject): UserProfile =
      UserProfile(
          id = obj.intVal("id"),
          name = obj.str("name"),
          email = obj.str("email"),
          role = obj.str("role", "user"),
      )

  fun serializeUser(user: UserProfile): String =
      JSONObject()
          .put("id", user.id)
          .put("name", user.name)
          .put("email", user.email)
          .put("role", user.role)
          .toString()

  fun parseMe(json: String): UserProfile? {
    val obj = JSONObject(json)
    val userObj = obj.optJSONObject("user") ?: return null
    return parseUser(userObj)
  }

  fun parseAuthResponse(json: String): AuthResponse {
    val obj = JSONObject(json)
    val userObj = obj.optJSONObject("user") ?: throw IllegalStateException("Missing user in response")
    return AuthResponse(user = parseUser(userObj), token = obj.str("token"))
  }

  fun parseProfileUpdate(json: String): ProfileUpdateResponse {
    val obj = JSONObject(json)
    val userObj = obj.optJSONObject("user") ?: throw IllegalStateException("Missing user in response")
    return ProfileUpdateResponse(user = parseUser(userObj), token = obj.strOrNull("token"))
  }

  fun parseErrorMessage(body: String): Pair<String?, String?> {
    return try {
      val obj = JSONObject(body)
      obj.strOrNull("error") to obj.strOrNull("code")
    } catch (_: Exception) {
      null to null
    }
  }

  fun parseStringArray(json: String): List<String> {
    return try {
      val arr = JSONArray(json)
      buildList(arr.length()) {
        for (i in 0 until arr.length()) {
          val s = arr.optString(i, "").trim()
          if (s.isNotEmpty()) add(s)
        }
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  fun serializeStringArray(items: List<String>): String {
    val arr = JSONArray()
    items.forEach { arr.put(it) }
    return arr.toString()
  }
}

fun formatDuration(totalSeconds: Int): String {
  val clamped = totalSeconds.coerceAtLeast(0)
  val hours = clamped / 3600
  val minutes = (clamped % 3600) / 60
  val seconds = clamped % 60
  return if (hours > 0) {
    "%d:%02d:%02d".format(hours, minutes, seconds)
  } else {
    "%02d:%02d".format(minutes, seconds)
  }
}

fun formatBytes(bytes: Long): String {
  if (bytes <= 0L) return "0 MB"
  val kb = 1024.0
  val mb = kb * 1024.0
  val gb = mb * 1024.0
  return when {
    bytes >= gb -> "%.2f GB".format(bytes / gb)
    bytes >= mb -> "%.1f MB".format(bytes / mb)
    bytes >= kb -> "%.0f KB".format(bytes / kb)
    else -> "$bytes B"
  }
}

fun compareSemver(remote: String, current: String): Int {
  val r = remote.trim().removePrefix("v").split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
  val c = current.trim().removePrefix("v").split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
  val len = maxOf(r.size, c.size)
  for (i in 0 until len) {
    val rv = r.getOrElse(i) { 0 }
    val cv = c.getOrElse(i) { 0 }
    if (rv != cv) return rv.compareTo(cv)
  }
  return 0
}
