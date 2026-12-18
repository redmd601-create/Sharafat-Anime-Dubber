package com.example.model

import androidx.compose.runtime.Immutable

@Immutable
data class UpdateInfo(
    val version: String = "",
    val apkUrl: String = "",
    val note: String = "",
)

@Immutable
data class SiteConfig(
    val api: Int = 2,
    val siteName: String = "Sharafat Anime Dubber",
    val logo: String = "",
    val accent: String = "#d946ef",
    val notice: String = "",
    val base: String = "",
    val shareBase: String = "",
    val update: UpdateInfo? = null,
)

@Immutable
data class PingResult(
    val ok: Boolean,
    val api: Int,
    val site: String,
    val time: String,
)

@Immutable
data class PingDiagnostics(
    val baseUrl: String,
    val success: Boolean,
    val result: PingResult? = null,
    val errorMessage: String? = null,
    val hostBlocked: Boolean = false,
    val browserCheckDetected: Boolean = false,
    val browserCheckSolved: Boolean = false,
    val cachedCookiePresent: Boolean = false,
    val latencyMs: Long = 0L,
    val sampleImageUrl: String? = null,
    val sampleImageStatus: String? = null,
)

@Immutable
data class HeroItem(
    val title: String,
    val image: String,
    val animeId: Int?,
    val link: String?,
    val desc: String,
    val type: String,
    val rating: Double,
)

@Immutable
data class AnimeCard(
    val id: Int,
    val title: String,
    val poster: String,
    val type: String,
    val status: String,
    val rating: Double,
    val year: Int?,
    val eps: Int,
    val genres: List<String>,
    val trendingRank: Int?,
)

@Immutable
data class HomeSection(
    val key: String, // "cat", "new", "top"
    val cat: Int?,
    val title: String,
    val items: List<AnimeCard>,
)

@Immutable
data class HomeData(
    val hero: List<HeroItem>,
    val trending: List<AnimeCard>,
    val sections: List<HomeSection>,
)

@Immutable
data class CategoryItem(
    val id: Int,
    val name: String,
    val count: Int,
)

@Immutable
data class CategoriesData(
    val categories: List<CategoryItem>,
    val trending: Int,
)

@Immutable
data class BrowseResponse(
    val items: List<AnimeCard>,
    val total: Int,
    val page: Int,
    val more: Boolean,
)

@Immutable
data class SimpleCategory(
    val id: Int,
    val name: String,
)

@Immutable
data class SeasonItem(
    val id: Int,
    val number: Int,
    val title: String,
) {
  fun displayLabel(): String = title.takeIf { it.isNotBlank() } ?: "Season $number"
}

@Immutable
data class EpisodeItem(
    val id: Int,
    val seasonId: Int,
    val number: Int,
    val title: String,
    val thumb: String,
    val durationSec: Int,
    val durationText: String,
    val dl: String,
    val views: Long,
)

@Immutable
data class AnimeDetail(
    val id: Int,
    val title: String,
    val altTitle: String,
    val description: String,
    val poster: String,
    val banner: String,
    val type: String,
    val status: String,
    val year: Int?,
    val rating: Double,
    val dubBy: String,
    val language: String,
    val studio: String,
    val genres: List<String>,
    val views: Long,
    val trendingRank: Int?,
)

@Immutable
data class AnimeDetailData(
    val anime: AnimeDetail,
    val categories: List<SimpleCategory>,
    val seasons: List<SeasonItem>,
    val episodes: List<EpisodeItem>,
    val similar: List<AnimeCard>,
)

@Immutable
data class EpisodeDetail(
    val id: Int,
    val number: Int,
    val seasonId: Int,
    val title: String,
    val description: String,
    val video: String,
    val thumb: String,
    val dl: String,
    val durationSec: Int,
    val durationText: String,
)

@Immutable
data class WatchAnimeSummary(
    val id: Int,
    val title: String,
    val poster: String,
    val banner: String,
    val description: String,
    val type: String,
    val rating: Double,
    val genres: List<String>,
)

@Immutable
data class EpisodeWatchData(
    val episode: EpisodeDetail,
    val anime: WatchAnimeSummary,
    val seasons: List<SeasonItem>,
    val episodes: List<EpisodeItem>,
    val next: Int?,
    val position: Int,
    val saved: Boolean,
    val similar: List<AnimeCard>,
)

@Immutable
data class LatestItem(
    val episodeId: Int,
    val number: Int,
    val animeId: Int,
    val title: String,
    val poster: String,
    val createdAt: String,
)

@Immutable
data class LatestData(
    val now: String,
    val items: List<LatestItem>,
)

@Immutable
data class ContinueItem(
    val episodeId: Int,
    val animeId: Int,
    val title: String,
    val number: Int,
    val image: String,
    val position: Int,
    val duration: Int,
    val updatedAt: Long = 0L,
) {
  val progressFraction: Float
    get() = if (duration > 0) (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0f
}

@Immutable
data class SavedData(
    val auth: Boolean,
    val items: List<AnimeCard>,
)

@Immutable
data class UserProfile(
    val id: Int,
    val name: String,
    val email: String,
    val role: String,
) {
  val isAdmin: Boolean
    get() = role.equals("admin", ignoreCase = true) || role.equals("superadmin", ignoreCase = true)

  val initial: String
    get() = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
}

@Immutable
data class AuthResponse(
    val user: UserProfile,
    val token: String,
)

@Immutable
data class ProfileUpdateResponse(
    val user: UserProfile,
    val token: String?,
)

enum class DownloadStatus {
  QUEUED,
  DOWNLOADING,
  PAUSED,
  DONE,
  ERROR,
}

@Immutable
data class DownloadRecord(
    val episodeId: Int,
    val animeId: Int,
    val animeTitle: String,
    val animePosterLocal: String,
    val thumbLocal: String,
    val seasonLabel: String,
    val number: Int,
    val title: String,
    val durationSec: Int,
    val filePath: String,
    val sourceUrl: String,
    val sizeBytes: Long,
    val totalBytes: Long = 0L,
    val status: DownloadStatus,
    val progress: Int,
    val errorMessage: String,
    val createdAt: Long,
)

@Immutable
data class CachedResult<T>(
    val data: T,
    val fromOfflineCache: Boolean = false,
)

@Immutable
data class NetworkState(
    val isOnline: Boolean = true,
    val isWifi: Boolean = false,
    val isVpn: Boolean = false,
    val isPrivateDnsActive: Boolean = false,
    val privateDnsHost: String? = null,
)

@Immutable
data class ExploreFilter(
    val cat: Int? = null,
    val trending: Boolean = false,
    val genre: String? = null,
    val type: String? = null,
    val status: String? = null,
    val sort: String = "new",
) {
  fun cacheKey(page: Int): String =
      "browse|c=${cat ?: ""}|tr=$trending|g=${genre ?: ""}|t=${type ?: ""}|st=${status ?: ""}|s=$sort|p=$page"
}
