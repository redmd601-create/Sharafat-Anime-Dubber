package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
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
import com.example.ui.components.AnimePosterCard
import com.example.ui.components.DownloadActionButton
import com.example.ui.components.NetworkErrorView
import com.example.ui.components.OfflineBanner
import com.example.ui.components.SectionHeader
import com.example.ui.player.AnimeVideoPlayer
import com.example.ui.theme.MonoFontFamily
import com.example.viewmodel.WatchUiState
import java.io.File

private val WatchEpChipShape = RoundedCornerShape(10.dp)

@Composable
fun WatchScreen(
    uiState: WatchUiState,
    isOnline: Boolean,
    isFullscreen: Boolean,
    savedIds: Set<Int>,
    downloadsByEpisode: Map<Int, DownloadRecord>,
    onFullscreenChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onSelectEpisode: (Int) -> Unit,
    onSelectSeason: (Int) -> Unit,
    onToggleSave: (animeId: Int, currentlySaved: Boolean) -> Unit,
    onShareEpisode: (episodeId: Int, label: String) -> Unit,
    onReportProgress: (ContinueItem) -> Unit,
    onReportView: (Int) -> Unit,
    onDownloadEpisode: (DownloadEnqueueRequest) -> Unit,
    onPauseDownload: (Int) -> Unit,
    onResumeDownload: (Int) -> Unit,
    onCancelDownload: (Int) -> Unit,
    onRetryDownload: (Int) -> Unit,
    onDeleteDownload: (Int) -> Unit,
    onOpenAnime: (Int) -> Unit,
    modifier: Modifier = Modifier,
    pauseForOverlay: Boolean = false,
) {
  BackHandler(enabled = isFullscreen) {
    onFullscreenChange(false)
  }

  val data = uiState.data
  if (uiState.loading && data == null) {
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
      CircularProgressIndicator()
    }
    return
  }
  if (uiState.error != null && data == null) {
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
      IconButton(onClick = onBack, modifier = Modifier.padding(4.dp)) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back))
      }
      NetworkErrorView(message = uiState.error, onRetry = onRetry)
    }
    return
  }
  if (data == null) return

  val ep = data.episode
  val anime = data.anime
  val isSaved = uiState.saved || savedIds.contains(anime.id)
  val dlRecord = downloadsByEpisode[ep.id]
  val localFile =
      remember(dlRecord?.status, dlRecord?.filePath) {
        if (dlRecord?.status == DownloadStatus.DONE && dlRecord.filePath.isNotBlank()) {
          File(dlRecord.filePath)
        } else null
      }
  val isLocalSource = localFile != null
  val sourceUri =
      remember(localFile, ep.video) {
        when {
          localFile != null -> Uri.fromFile(localFile)
          ep.video.isNotBlank() -> Uri.parse(ep.video)
          else -> null
        }
      }

  // Offline mode rule: next-episode navigation MUST only advance to downloaded episodes.
  val downloadedIds =
      remember(downloadsByEpisode) {
        downloadsByEpisode.values.filter { it.status == DownloadStatus.DONE }.map { it.episodeId }.toHashSet()
      }
  val effectiveNextId =
      remember(data.next, data.episodes, ep.id, isOnline, downloadedIds) {
        if (isOnline) {
          data.next
        } else {
          val sorted = data.episodes.sortedBy { it.number }.filter { downloadedIds.contains(it.id) }
          val idx = sorted.indexOfFirst { it.id == ep.id }
          if (idx >= 0 && idx + 1 < sorted.size) sorted[idx + 1].id else null
        }
      }

  val headerLabel =
      if (ep.title.isNotBlank()) "Episode ${ep.number} — ${ep.title}" else "Episode ${ep.number}"
  val selectedSeasonId = uiState.selectedSeasonId ?: ep.seasonId
  val seasonLabel = data.seasons.firstOrNull { it.id == selectedSeasonId }?.displayLabel() ?: "Season 1"
  val seasonEpisodes =
      remember(data.episodes, selectedSeasonId, data.seasons) {
        if (data.seasons.isEmpty() || selectedSeasonId == 0) data.episodes.sortedBy { it.number }
        else data.episodes.filter { it.seasonId == selectedSeasonId }.sortedBy { it.number }
      }

  fun makeDownloadRequest() =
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

  Column(
      modifier =
          modifier
              .fillMaxSize()
              .background(if (isFullscreen) Color.Black else MaterialTheme.colorScheme.background)
              .then(if (isFullscreen) Modifier else Modifier.statusBarsPadding().navigationBarsPadding()),
  ) {
    // Portrait top heading clearly showing "Episode N" (and episode title) ABOVE the player.
    if (!isFullscreen) {
      Row(
          modifier =
              Modifier.fillMaxWidth()
                  .background(MaterialTheme.colorScheme.background)
                  .padding(horizontal = 4.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(onClick = onBack, modifier = Modifier.testTag("watch_back_button")) {
          Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = stringResource(R.string.action_back),
              tint = MaterialTheme.colorScheme.onBackground,
          )
        }
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
          Text(
              text = stringResource(R.string.detail_episode_n, ep.number),
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.primary,
              maxLines = 1,
          )
          if (ep.title.isNotBlank()) {
            Text(
                text = ep.title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }

    // Sticky 16:9 player in portrait, full-window in fullscreen.
    AnimeVideoPlayer(
        episodeId = ep.id,
        sourceUri = sourceUri,
        titleText = "${anime.title} • $headerLabel",
        resumePositionSec = uiState.resumePositionSec,
        isFullscreen = isFullscreen,
        isOffline = !isOnline,
        isLocalSource = isLocalSource,
        hasDownloadLink = ep.dl.isNotBlank(),
        hasNextEpisode = effectiveNextId != null,
        onToggleFullscreen = { onFullscreenChange(!isFullscreen) },
        onReportProgress = { posSec, durSec ->
          onReportProgress(
              ContinueItem(
                  episodeId = ep.id,
                  animeId = anime.id,
                  title = anime.title,
                  number = ep.number,
                  image = ep.thumb.ifBlank { anime.banner.ifBlank { anime.poster } },
                  position = posSec,
                  duration = if (durSec > 0) durSec else ep.durationSec,
                  updatedAt = System.currentTimeMillis(),
              )
          )
        },
        onReportView = { onReportView(ep.id) },
        onPlayNext = { effectiveNextId?.let(onSelectEpisode) },
        onDownloadInstead = { onDownloadEpisode(makeDownloadRequest()) },
        pauseForOverlay = pauseForOverlay,
        modifier =
            if (isFullscreen) Modifier.fillMaxSize()
            else Modifier.fillMaxWidth().aspectRatio(16f / 9f),
    )

    // Scrollable details below sticky player.
    if (!isFullscreen) {
      if (!isOnline || uiState.fromOfflineCache) {
        OfflineBanner(showingCached = !isLocalSource)
      }
      Column(
          modifier =
              Modifier.fillMaxSize()
                  .verticalScroll(rememberScrollState())
                  .padding(top = 14.dp, bottom = 56.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        // Episode N heading + anime title.
        Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
              text = headerLabel,
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onBackground,
          )
          Text(
              text = anime.title,
              style = MaterialTheme.typography.bodyLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.testTag("watch_anime_title"),
          )
        }

        // Action row: Download, Save, Share, Next episode.
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            DownloadActionButton(
                record = dlRecord,
                hasDownloadLink = ep.dl.isNotBlank() && isOnline,
                onDownload = { onDownloadEpisode(makeDownloadRequest()) },
                onPause = { onPauseDownload(ep.id) },
                onResume = { onResumeDownload(ep.id) },
                canResume = isOnline,
                onCancel = { onCancelDownload(ep.id) },
                onRetry = { onRetryDownload(ep.id) },
                onPlayOffline = {},
                onDelete = { onDeleteDownload(ep.id) },
                itemLabel = "${anime.title} • Ep ${ep.number}",
            )
            Text(
                text =
                    when (dlRecord?.status) {
                      DownloadStatus.DONE -> stringResource(R.string.action_downloaded)
                      DownloadStatus.DOWNLOADING -> "${dlRecord.progress}%"
                      DownloadStatus.PAUSED ->
                          if (dlRecord.progress > 0) "${stringResource(R.string.action_paused)} ${dlRecord.progress}%"
                          else stringResource(R.string.action_paused)
                      DownloadStatus.QUEUED -> stringResource(R.string.action_queued)
                      DownloadStatus.ERROR -> stringResource(R.string.action_retry)
                      null -> stringResource(R.string.action_download)
                    },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            IconButton(
                onClick = { onToggleSave(anime.id, isSaved) },
                enabled = isOnline,
                modifier = Modifier.testTag("watch_save_button"),
            ) {
              Icon(
                  imageVector = if (isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                  contentDescription = stringResource(R.string.action_save),
                  tint = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Text(
                text = if (isSaved) stringResource(R.string.action_saved) else stringResource(R.string.action_save),
                style = MaterialTheme.typography.labelMedium,
                color = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            IconButton(
                onClick = { onShareEpisode(ep.id, "${anime.title} — Episode ${ep.number}") },
                modifier = Modifier.testTag("watch_share_button"),
            ) {
              Icon(
                  imageVector = Icons.Rounded.Share,
                  contentDescription = stringResource(R.string.action_share),
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Text(
                text = stringResource(R.string.action_share),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            IconButton(
                onClick = { effectiveNextId?.let(onSelectEpisode) },
                enabled = effectiveNextId != null,
                modifier = Modifier.testTag("watch_next_button"),
            ) {
              Icon(
                  imageVector = Icons.Rounded.SkipNext,
                  contentDescription = stringResource(R.string.player_next_episode),
                  tint =
                      if (effectiveNextId != null) MaterialTheme.colorScheme.primary
                      else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
              )
            }
            Text(
                text = "Next",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        // Season dropdown + horizontal episode number buttons.
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(stringResource(R.string.detail_episodes), style = MaterialTheme.typography.titleMedium)
            if (data.seasons.size > 1) {
              var menuOpen by remember { mutableStateOf(false) }
              Box {
                OutlinedButton(
                    onClick = { menuOpen = true },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.height(48.dp),
                ) {
                  Text(seasonLabel, style = MaterialTheme.typography.labelLarge)
                  Icon(Icons.Rounded.KeyboardArrowDown, null, modifier = Modifier.size(18.dp))
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                  data.seasons.forEach { s ->
                    DropdownMenuItem(
                        text = { Text(s.displayLabel()) },
                        onClick = {
                          menuOpen = false
                          onSelectSeason(s.id)
                        },
                    )
                  }
                }
              }
            }
          }

          LazyRow(
              contentPadding = PaddingValues(horizontal = 16.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(seasonEpisodes, key = { "wep_${it.id}" }, contentType = { "wep" }) { item ->
              val selected = item.id == ep.id
              val playable = isOnline || downloadedIds.contains(item.id)
              Row(
                  modifier =
                      Modifier.widthIn(min = 52.dp)
                          .height(48.dp)
                          .alpha(if (playable) 1f else 0.38f)
                          .clip(WatchEpChipShape)
                          .background(
                              if (selected) MaterialTheme.colorScheme.primary
                              else MaterialTheme.colorScheme.surfaceContainer
                          )
                          .then(
                              if (selected) Modifier
                              else Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, WatchEpChipShape)
                          )
                          .clickable(enabled = playable && !selected) { onSelectEpisode(item.id) }
                          .padding(horizontal = 12.dp)
                          .testTag("watch_ep_btn_${item.number}"),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.Center,
              ) {
                Text(
                    text = item.number.toString(),
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                )
                if (!isOnline && !playable) {
                  Spacer(Modifier.width(3.dp))
                  Icon(Icons.Rounded.CloudOff, null, modifier = Modifier.size(12.dp))
                }
              }
            }
          }
        }

        // Description.
        val descText = ep.description.ifBlank { anime.description }
        if (descText.isNotBlank()) {
          Surface(
              shape = RoundedCornerShape(14.dp),
              color = MaterialTheme.colorScheme.surfaceContainer,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
          ) {
            Text(
                text = descText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(14.dp),
            )
          }
        }

        // More like this.
        if (isOnline && data.similar.isNotEmpty()) {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionHeader(title = stringResource(R.string.detail_more_like_this))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              items(data.similar, key = { "wsim_${it.id}" }, contentType = { "poster" }) { card ->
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
