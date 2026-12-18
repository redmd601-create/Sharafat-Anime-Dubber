package com.example

object AppConfig {
  /** Base URL of your existing anime website (no trailing slash). */
  const val BASE_URL: String = "https://sharafatanimedubber.site.je"

  const val APP_VERSION: String = "1.0.0"
  const val DEFAULT_SITE_NAME: String = "Sharafat Anime Dubber"
  const val DEFAULT_ACCENT: String = "#d946ef"

  /** Shared across API, Coil images, downloads, and ExoPlayer so host cookies match. */
  const val USER_AGENT: String =
      "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

  const val CONNECT_TIMEOUT_SEC: Long = 20L
  const val READ_TIMEOUT_SEC: Long = 30L
  const val WRITE_TIMEOUT_SEC: Long = 30L

  const val CACHE_TTL_HOME_MS: Long = 15_000L
  const val CACHE_TTL_ANIME_MS: Long = 10_000L
  const val CACHE_TTL_BROWSE_MS: Long = 15_000L
  const val UPDATE_DISMISS_MS: Long = 24L * 60L * 60L * 1000L

  const val MAX_RECENT_SEARCHES: Int = 8
  const val MAX_GUEST_CONTINUE: Int = 15

  const val AD_SMARTLINK_URL: String = "https://araplhn.org/4/ae421ed7ffbfc13e1226099ffb39483e"
  const val AD_SOCIAL_BAR_SCRIPT_URL: String = "https://bauval.org/14/2d774df777082fe4388f3209110bfbeb"
  const val AD_BANNER_KEY: String = "6556d13804f9b2c9d724c1e4b5940875"
  const val AD_BANNER_SCRIPT_URL: String = "https://bauval.org/22/6556d13804f9b2c9d724c1e4b5940875"
  const val AD_BANNER_WIDTH: Int = 728
  const val AD_BANNER_HEIGHT: Int = 90
  const val AD_LAUNCH_SECONDS: Int = 8
  const val AD_EPISODE_SECONDS: Int = 5

  val DOWNLOAD_CHECK_HOST_REGEX: Regex =
      Regex(
          """infinityfree|infinityfreeapp|epizy|rf\.gd|wuaze|great-site|42web|free\.nf|kesug|lovestoblog|ct\.ws|gt\.tc|hstn\.me|xp3\.biz|site\.je""",
          RegexOption.IGNORE_CASE,
      )

  fun normalizedBaseUrl(): String = BASE_URL.trim().trimEnd('/')

  fun isSetupRequired(): Boolean =
      BASE_URL.contains("YOUR-SITE-URL-HERE", ignoreCase = true) || normalizedBaseUrl().isBlank()

  /**
   * Normalizes image/media URLs returned by the PHP API: converts backslashes, resolves relative
   * and protocol-relative paths against BASE_URL, upgrades `http://` to `https://` (required when
   * `usesCleartextTraffic="false"` and when free hosts sit behind TLS proxies), and encodes spaces.
   */
  fun resolveMediaUrl(raw: String, baseOverride: String? = null): String {
    val cleaned = raw.trim().replace('\\', '/')
    if (cleaned.isEmpty()) return ""
    if (cleaned.startsWith("data:", ignoreCase = true) ||
        cleaned.startsWith("content://", ignoreCase = true) ||
        cleaned.startsWith("file://", ignoreCase = true)
    ) {
      return cleaned
    }
    val base = baseOverride?.trim()?.trimEnd('/')?.takeIf { it.isNotEmpty() } ?: normalizedBaseUrl()
    val resolved =
        when {
          cleaned.startsWith("https://", ignoreCase = true) -> cleaned
          cleaned.startsWith("http://", ignoreCase = true) -> "https://${cleaned.substring(7)}"
          cleaned.startsWith("//") -> "https:$cleaned"
          cleaned.startsWith("/") -> "$base$cleaned"
          else -> "$base/${cleaned.removePrefix("./")}"
        }
    return resolved.replace(" ", "%20")
  }

  fun shareAnimeUrl(animeId: Int, shareBase: String? = null): String {
    val base = shareBase?.takeIf { it.isNotBlank() }?.trimEnd('/') ?: normalizedBaseUrl()
    return "$base/s.php?a=$animeId"
  }

  fun shareEpisodeUrl(episodeId: Int, shareBase: String? = null): String {
    val base = shareBase?.takeIf { it.isNotBlank() }?.trimEnd('/') ?: normalizedBaseUrl()
    return "$base/s.php?e=$episodeId"
  }

  fun adminPanelUrl(): String = "${normalizedBaseUrl()}/admin/"
}
