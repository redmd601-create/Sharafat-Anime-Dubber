package com.example

object AppConfig {
  /** Base URL of your existing anime website (no trailing slash). */
  const val BASE_URL: String = "https://sharafatanimedubber.site.je"

  const val APP_VERSION: String = "1.0.0"
  const val DEFAULT_SITE_NAME: String = "Sharafat Anime Dubber"
  const val DEFAULT_ACCENT: String = "#d946ef"

  const val CONNECT_TIMEOUT_SEC: Long = 20L
  const val READ_TIMEOUT_SEC: Long = 30L
  const val WRITE_TIMEOUT_SEC: Long = 30L

  const val CACHE_TTL_HOME_MS: Long = 60_000L
  const val CACHE_TTL_ANIME_MS: Long = 120_000L
  const val CACHE_TTL_BROWSE_MS: Long = 60_000L
  const val UPDATE_DISMISS_MS: Long = 24L * 60L * 60L * 1000L

  const val MAX_RECENT_SEARCHES: Int = 8
  const val MAX_GUEST_CONTINUE: Int = 15

  val DOWNLOAD_CHECK_HOST_REGEX: Regex =
      Regex(
          """infinityfree|infinityfreeapp|epizy|rf\.gd|wuaze|great-site|42web|free\.nf|kesug|lovestoblog|ct\.ws|gt\.tc|hstn\.me|xp3\.biz""",
          RegexOption.IGNORE_CASE,
      )

  fun normalizedBaseUrl(): String = BASE_URL.trim().trimEnd('/')

  fun isSetupRequired(): Boolean =
      BASE_URL.contains("YOUR-SITE-URL-HERE", ignoreCase = true) || normalizedBaseUrl().isBlank()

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
