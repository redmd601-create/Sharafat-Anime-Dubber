package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.download.DownloadEnqueueRequest
import com.example.model.ContinueItem
import com.example.model.DownloadRecord
import com.example.model.DownloadStatus
import com.example.model.EpisodeItem
import com.example.model.ExploreFilter
import com.example.ui.components.AnimeImage
import com.example.ui.components.AnimePosterCard
import com.example.ui.components.DownloadActionButton
import com.example.ui.components.ImageSizePreset
import com.example.ui.components.NetworkErrorView
import com.example.ui.components.OfflineBanner
import com.example.ui.components.SectionHeader
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StarGold
import com.example.ui.theme.StatusWarning
import com.example.viewmodel.DetailUiState
import java.text.NumberFormat
import java.util.Locale

private val DetailBannerScrim =
    Brush.verticalGradient(
        0.0f to ObsidianBg.copy(alpha = 0.5f),
        0.45f to ObsidianBg.copy(alpha = 0.35f),
        1.0f to ObsidianBg,
    )
private val EpisodeRowShape = RoundedCornerShape(12.dp)
private val EpisodeThumbShape = RoundedCornerShape(9.dp)
private val EpisodeBadgeShape = RoundedCornerShape(5.dp)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AnimeDetailScreen(
    uiState: DetailUiState,
    isSaved: Boolean,
    continueItem: ContinueItem?,
    downloadsByEpisode: Map<Int, DownloadRecord>,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onSelectSeason: (Int) -> Unit,
    onWatchEpisode: (Int) -> Unit,
    onToggleSave: () -> Unit,
    onShare: (title: String) -> Unit,
    onDownloadEpisode: (DownloadEnqueueRequest) -> Unit,
    onDownloadSeason: (List<DownloadEnqueueRequest>) -> Unit,
    onPauseDownload: (Int) -> Unit,
    onResumeDownload: (Int) -> Unit,
    onCancelDownload: (Int) -> Unit,
    onRetryDownload: (Int) -> Unit,
    onDeleteDownload: (Int) -> Unit,
    onOpenAnime: (Int) -> Unit,
    onOpenExplore: (ExploreFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
  Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    when {
      uiState.loading && uiState.data == null -> {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator()
        }
      }
      uiState.error != null && uiState.data == null -> {
        NetworkErrorView(message = uiState.error, onRetry = onRetry)
      }
      uiState.data != null -> {
        val data = uiState.data
        val anime = data.anime
        val selectedSeasonId = uiState.selectedSeasonId ?: data.seasons.firstOrNull()?.id
        val selectedSeason = data.seasons.firstOrNull { it.id == selectedSeasonId }
        val seasonLabel = selectedSeason?.displayLabel() ?: "Season 1"
        val seasonEpisodes =
            remember(data.episodes, selectedSeasonId, data.seasons) {
              if (data.seasons.isEmpty() || selectedSeasonId == null) data.episodes.sortedBy { it.number }
              else data.episodes.filter { it.seasonId == selectedSeasonId }.sortedBy { it.number }
            }
        var descExpanded by remember { mutableStateOf(false) }
        var seasonMenuOpen by remember { mutableStateOf(false) }

        fun toRequest(ep: EpisodeItem) =
            DownloadEnqueueRequest(
                episodeId = ep.id,
                animeId = anime.id,
                animeTitle = anime.title,
                posterUrl = anime.poster,
                thumbUrl = ep.thumb.ifBlank { anime.banner.ifBlank { anime.poster } },
                seasonLabel = seasonLabel,
                number = ep.number,
                title = ep.title,
                durationSec = ep.durationSec,
                downloadUrl = ep.dl,
            )

        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        PullToRefreshBox(
            isRefreshing = uiState.refreshing,
            onRefresh = onRetry,
            modifier = Modifier.fillMaxSize(),
        ) {
          LazyColumn(
              modifier = Modifier.fillMaxSize().testTag("anime_detail_list"),
              contentPadding = PaddingValues(bottom = navBottom + 72.dp),
              verticalArrangement = Arrangement.spacedBy(16.dp),
          ) {
          // Banner + overlapping poster + title.
          item(key = "detail_header", contentType = "header") {
            Box(modifier = Modifier.fillMaxWidth()) {
              Box(modifier = Modifier.fillMaxWidth().aspectRatio(16f / 10f)) {
                AnimeImage(
                    model = anime.banner.ifBlank { anime.poster },
                    contentDescription = anime.title,
                    sizePreset = ImageSizePreset.BANNER,
                    placeholderRes = R.drawable.img_empty_cinema_1797555400015,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(modifier = Modifier.fillMaxSize().background(DetailBannerScrim))
              }

              Column(modifier = Modifier.fillMaxWidth().padding(top = 128.dp, start = 16.dp, end = 16.dp)) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                  Box(
                      modifier =
                          Modifier.width(114.dp)
                              .aspectRatio(2f / 3f)
                              .clip(RoundedCornerShape(14.dp))
                              .background(MaterialTheme.colorScheme.surfaceContainer)
                              .border(1.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp)),
                  ) {
                    AnimeImage(
                        model = anime.poster,
                        contentDescription = anime.title,
                        sizePreset = ImageSizePreset.POSTER,
                        modifier = Modifier.fillMaxSize(),
                    )
                  }
                  Column(modifier = Modifier.weight(1f).padding(bottom = 4.dp)) {
                    if (anime.trendingRank != null && anime.trendingRank > 0) {
                      Row(
                          modifier =
                              Modifier.clip(RoundedCornerShape(6.dp))
                                  .background(MaterialTheme.colorScheme.primary)
                                  .padding(horizontal = 7.dp, vertical = 3.dp),
                          verticalAlignment = Alignment.CenterVertically,
                      ) {
                        Icon(
                            Icons.Rounded.LocalFireDepartment,
                            null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = "TOP TRENDING #${anime.trendingRank}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                      }
                      Spacer(Modifier.height(6.dp))
                    }
                    Text(
                        text = anime.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (anime.altTitle.isNotBlank()) {
                      Spacer(Modifier.height(2.dp))
                      Text(
                          text = anime.altTitle,
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                          maxLines = 2,
                          overflow = TextOverflow.Ellipsis,
                      )
                    }
                  }
                }
              }
            }
          }

          if (uiState.fromOfflineCache) {
            item(key = "detail_offline", contentType = "offline") { OfflineBanner(showingCached = true) }
          }

          // Metadata chips.
          item(key = "detail_chips", contentType = "chips") {
            FlowRow(
                modifier = Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              if (anime.rating > 0.0) {
                MetaPill(text = "%.1f".format(anime.rating), icon = Icons.Rounded.Star, iconTint = StarGold)
              }
              if (anime.type.isNotBlank()) MetaPill(text = anime.type)
              if (anime.status.isNotBlank()) MetaPill(text = anime.status)
              anime.year?.let { MetaPill(text = it.toString()) }
              if (data.episodes.isNotEmpty()) {
                MetaPill(text = "${data.episodes.size} Episodes")
              } else {
                MetaPill(
                    text = stringResource(R.string.status_coming_soon),
                    icon = Icons.Rounded.Schedule,
                    iconTint = StatusWarning,
                )
              }
            }
          }

          // Primary actions: Watch / Continue Ep N, Save, Share, Download season.
          item(key = "detail_actions", contentType = "actions") {
            val targetEpisodeId = continueItem?.episodeId ?: data.episodes.minByOrNull { it.number }?.id
            val watchLabel =
                when {
                  targetEpisodeId == null -> stringResource(R.string.status_coming_soon)
                  continueItem != null -> stringResource(R.string.detail_continue_ep, continueItem.number)
                  else -> stringResource(R.string.action_watch)
                }
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Button(
                  onClick = { targetEpisodeId?.let(onWatchEpisode) },
                  enabled = targetEpisodeId != null,
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier.fillMaxWidth().height(50.dp).testTag("detail_watch_button"),
              ) {
                Icon(
                    imageVector = if (targetEpisodeId == null) Icons.Rounded.Schedule else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(watchLabel, style = MaterialTheme.typography.titleMedium)
              }

              Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedButton(
                    onClick = onToggleSave,
                    shape = RoundedCornerShape(12.dp),
                    border =
                        BorderStroke(
                            1.dp,
                            if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("detail_save_button"),
                ) {
                  Icon(
                      imageVector = if (isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                      contentDescription = null,
                      tint = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                      modifier = Modifier.size(18.dp),
                  )
                  Spacer(Modifier.width(5.dp))
                  Text(
                      text = if (isSaved) stringResource(R.string.action_saved) else stringResource(R.string.action_save),
                      color = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                      maxLines = 1,
                  )
                }
                OutlinedButton(
                    onClick = { onShare(anime.title) },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("detail_share_button"),
                ) {
                  Icon(Icons.Rounded.Share, null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(5.dp))
                  Text(stringResource(R.string.action_share), maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                      val downloadable = seasonEpisodes.filter { it.dl.isNotBlank() }.map(::toRequest)
                      if (downloadable.isNotEmpty()) onDownloadSeason(downloadable)
                    },
                    enabled = seasonEpisodes.any { it.dl.isNotBlank() },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.weight(1.3f).height(48.dp).testTag("detail_download_season_button"),
                ) {
                  Icon(Icons.Rounded.DownloadForOffline, null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(5.dp))
                  Text(stringResource(R.string.detail_download_season), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
            }
          }

          // Expandable description.
          if (anime.description.isNotBlank()) {
            item(key = "detail_desc", contentType = "desc") {
              Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Text(
                    text = anime.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (descExpanded) Int.MAX_VALUE else 4,
                    overflow = TextOverflow.Ellipsis,
                )
                if (anime.description.length > 180) {
                  TextButton(
                      onClick = { descExpanded = !descExpanded },
                      contentPadding = PaddingValues(0.dp),
                  ) {
                    Text(
                        text = if (descExpanded) stringResource(R.string.detail_show_less) else stringResource(R.string.detail_show_more),
                        color = MaterialTheme.colorScheme.primary,
                    )
                  }
                }
              }
            }
          }

          // Info card.
          item(key = "detail_info", contentType = "info") {
            val formattedViews =
                remember(anime.views) {
                  if (anime.views > 0L) NumberFormat.getIntegerInstance(Locale.US).format(anime.views) else null
                }
            val rows =
                buildList {
                  if (anime.dubBy.isNotBlank()) add(stringResource(R.string.detail_dub_by) to anime.dubBy)
                  if (anime.language.isNotBlank()) add(stringResource(R.string.detail_language) to anime.language)
                  if (anime.studio.isNotBlank()) add(stringResource(R.string.detail_studio) to anime.studio)
                  if (anime.type.isNotBlank()) add(stringResource(R.string.detail_type) to anime.type)
                  if (anime.status.isNotBlank()) add(stringResource(R.string.detail_status) to anime.status)
                  anime.year?.let { add(stringResource(R.string.detail_year) to it.toString()) }
                  formattedViews?.let { add(stringResource(R.string.detail_views) to it) }
                }
            if (rows.isNotEmpty()) {
              Surface(
                  shape = RoundedCornerShape(14.dp),
                  color = MaterialTheme.colorScheme.surfaceContainer,
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
              ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  rows.forEach { (k, v) ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                      Text(k, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                      Spacer(Modifier.width(12.dp))
                      Text(v, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                  }
                }
              }
            }
          }

          // Genre & category chips.
          if (anime.genres.isNotEmpty() || data.categories.isNotEmpty()) {
            item(key = "detail_tags", contentType = "tags") {
              FlowRow(
                  modifier = Modifier.padding(horizontal = 16.dp),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                data.categories.forEach { cat ->
                  Surface(
                      shape = RoundedCornerShape(10.dp),
                      color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                      border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                      modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onOpenExplore(ExploreFilter(cat = cat.id)) },
                  ) {
                    Text(
                        text = cat.name,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                  }
                }
                anime.genres.forEach { genre ->
                  Surface(
                      shape = RoundedCornerShape(10.dp),
                      color = MaterialTheme.colorScheme.surfaceContainer,
                      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                      modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onOpenExplore(ExploreFilter(genre = genre)) },
                  ) {
                    Text(
                        text = genre,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                  }
                }
              }
            }
          }

          // Episodes header + Season selector dropdown.
          item(key = "detail_ep_header", contentType = "ep_header") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier =
                        Modifier.width(4.dp)
                            .height(18.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.primary)
                )
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.detail_episodes), style = MaterialTheme.typography.titleLarge)
              }
              if (data.seasons.size > 1) {
                Box {
                  OutlinedButton(
                      onClick = { seasonMenuOpen = true },
                      shape = RoundedCornerShape(10.dp),
                      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                      modifier = Modifier.height(48.dp).testTag("season_dropdown"),
                  ) {
                    Text(seasonLabel, style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Rounded.KeyboardArrowDown, null, modifier = Modifier.size(18.dp))
                  }
                  DropdownMenu(
                      expanded = seasonMenuOpen,
                      onDismissRequest = { seasonMenuOpen = false },
                      containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                  ) {
                    data.seasons.forEach { season ->
                      DropdownMenuItem(
                          text = { Text(season.displayLabel()) },
                          onClick = {
                            seasonMenuOpen = false
                            onSelectSeason(season.id)
                          },
                      )
                    }
                  }
                }
              } else if (data.seasons.size == 1) {
                Text(
                    text = seasonLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }

          if (seasonEpisodes.isEmpty()) {
            item(key = "detail_no_eps", contentType = "no_eps") {
              Surface(
                  shape = RoundedCornerShape(14.dp),
                  color = MaterialTheme.colorScheme.surfaceContainer,
                  border = BorderStroke(1.dp, StatusWarning.copy(alpha = 0.35f)),
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("detail_coming_soon_card"),
              ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Icon(
                      imageVector = Icons.Rounded.Schedule,
                      contentDescription = null,
                      tint = StatusWarning,
                      modifier = Modifier.size(22.dp),
                  )
                  Column {
                    Text(
                        text = stringResource(R.string.status_coming_soon),
                        style = MaterialTheme.typography.titleSmall,
                        color = StatusWarning,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.detail_no_episodes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          } else {
            val fallbackThumb = anime.banner.ifBlank { anime.poster }
            items(seasonEpisodes, key = { "ep_${it.id}" }, contentType = { "episode" }) { ep ->
              val rec = downloadsByEpisode[ep.id]
              EpisodeListRow(
                  animeTitle = anime.title,
                  episode = ep,
                  fallbackThumb = fallbackThumb,
                  downloadRecord = rec,
                  onClick = { onWatchEpisode(ep.id) },
                  onDownload = { onDownloadEpisode(toRequest(ep)) },
                  onPause = { onPauseDownload(ep.id) },
                  onResume = { onResumeDownload(ep.id) },
                  onCancel = { onCancelDownload(ep.id) },
                  onRetry = { onRetryDownload(ep.id) },
                  onDelete = { onDeleteDownload(ep.id) },
              )
            }
          }

          // More like this.
          if (data.similar.isNotEmpty()) {
            item(key = "detail_similar", contentType = "similar") {
              Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
                SectionHeader(title = stringResource(R.string.detail_more_like_this))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  items(data.similar, key = { "sim_${it.id}" }, contentType = { "poster" }) { card ->
                    AnimePosterCard(
                        item = card,
                        onClick = { onOpenAnime(card.id) },
                        modifier = Modifier.width(126.dp),
                    )
                  }
                }
              }
            }
          }
          }
        }
      }
    }

    // Floating circular back button (respects status bar).
    Surface(
        shape = CircleShape,
        color = ObsidianBg.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.statusBarsPadding().padding(12.dp).align(Alignment.TopStart),
    ) {
      IconButton(onClick = onBack, modifier = Modifier.testTag("detail_back_button")) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = stringResource(R.string.action_back),
            tint = Color.White,
        )
      }
    }
  }
}

@Composable
private fun MetaPill(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    iconTint: Color = MaterialTheme.colorScheme.primary,
) {
  Surface(
      shape = RoundedCornerShape(8.dp),
      color = MaterialTheme.colorScheme.surfaceContainer,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      if (icon != null) {
        Icon(icon, null, tint = iconTint, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(4.dp))
      }
      Text(text = text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
  }
}

@Composable
private fun EpisodeListRow(
    animeTitle: String,
    episode: EpisodeItem,
    fallbackThumb: String,
    downloadRecord: DownloadRecord?,
    onClick: () -> Unit,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
) {
  Row(
      modifier =
          Modifier.fillMaxWidth()
              .padding(horizontal = 16.dp)
              .clip(EpisodeRowShape)
              .background(MaterialTheme.colorScheme.surfaceContainer)
              .border(1.dp, MaterialTheme.colorScheme.outlineVariant, EpisodeRowShape)
              .clickable(onClick = onClick)
              .padding(start = 8.dp, top = 8.dp, bottom = 8.dp, end = 4.dp)
              .testTag("episode_row_${episode.id}"),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
        modifier =
            Modifier.width(120.dp)
                .aspectRatio(16f / 9f)
                .clip(EpisodeThumbShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
      AnimeImage(
          model = episode.thumb.ifBlank { fallbackThumb },
          contentDescription = "Episode ${episode.number}",
          sizePreset = ImageSizePreset.THUMB,
          modifier = Modifier.fillMaxSize(),
      )
      Box(
          modifier =
              Modifier.align(Alignment.TopStart)
                  .padding(5.dp)
                  .clip(EpisodeBadgeShape)
                  .background(Color(0xD80B0B12))
                  .padding(horizontal = 5.dp, vertical = 2.dp),
      ) {
        Text(
            text = stringResource(R.string.detail_ep_short, episode.number),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
        )
      }
      if (episode.durationText.isNotBlank()) {
        Box(
            modifier =
                Modifier.align(Alignment.BottomEnd)
                    .padding(5.dp)
                    .clip(EpisodeBadgeShape)
                    .background(Color(0xD80B0B12))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
        ) {
          Text(episode.durationText, style = MaterialTheme.typography.labelSmall, color = Color.White)
        }
      }
    }
    Spacer(Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
          text = stringResource(R.string.detail_episode_n, episode.number),
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onBackground,
          maxLines = 1,
      )
      if (episode.title.isNotBlank()) {
        Spacer(Modifier.height(2.dp))
        Text(
            text = episode.title,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
      }
      if (downloadRecord?.status == DownloadStatus.PAUSED) {
        Spacer(Modifier.height(2.dp))
        Text(
            text =
                if (downloadRecord.progress > 0) "${stringResource(R.string.action_paused)} • ${downloadRecord.progress}%"
                else stringResource(R.string.action_paused),
            style = MaterialTheme.typography.labelSmall,
            color = StatusWarning,
            maxLines = 1,
        )
      }
    }
    DownloadActionButton(
        record = downloadRecord,
        hasDownloadLink = episode.dl.isNotBlank(),
        onDownload = onDownload,
        onPause = onPause,
        onResume = onResume,
        onCancel = onCancel,
        onRetry = onRetry,
        onPlayOffline = onClick,
        onDelete = onDelete,
        itemLabel = "$animeTitle • Ep ${episode.number}",
    )
  }
}
