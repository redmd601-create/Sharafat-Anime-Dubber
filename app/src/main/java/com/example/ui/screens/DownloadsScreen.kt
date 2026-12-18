package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.formatBytes
import com.example.model.DownloadRecord
import com.example.model.DownloadStatus
import com.example.ui.components.AnimeImage
import com.example.ui.components.DownloadDeleteConfirmDialog
import com.example.ui.components.IllustratedStateView
import com.example.ui.components.ImageSizePreset
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusWarning

@Composable
fun DownloadsScreen(
    downloads: List<DownloadRecord>,
    totalStorageBytes: Long,
    isOnline: Boolean,
    isWifi: Boolean,
    wifiOnly: Boolean,
    onPlayEpisode: (Int) -> Unit,
    onPauseDownload: (Int) -> Unit,
    onResumeDownload: (Int) -> Unit,
    onRetryDownload: (Int) -> Unit,
    onDeleteDownload: (Int) -> Unit,
    onDeleteAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
  // When completely offline, keep completed downloads and paused items (with saved partial bytes) visible.
  val visibleDownloads =
      remember(downloads, isOnline) {
        if (isOnline) downloads
        else downloads.filter { it.status == DownloadStatus.DONE || it.status == DownloadStatus.PAUSED }
      }
  val grouped =
      remember(visibleDownloads) {
        visibleDownloads
            .groupBy { it.animeId }
            .values
            .map { list -> list.sortedBy { it.number } }
            .sortedByDescending { list -> list.maxOfOrNull { it.createdAt } ?: 0L }
      }
  val expandedMap = remember { mutableStateMapOf<Int, Boolean>() }
  var confirmDeleteAll by remember { mutableStateOf(false) }
  var pendingDelete by remember { mutableStateOf<DownloadRecord?>(null) }

  Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    if (downloads.isNotEmpty()) {
      Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceContainer,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
      ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(Icons.Rounded.Storage, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
          Spacer(Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${stringResource(R.string.downloads_storage_used)}: ${formatBytes(totalStorageBytes)}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = stringResource(R.string.downloads_private_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          TextButton(
              onClick = { confirmDeleteAll = true },
              modifier = Modifier.testTag("downloads_delete_all_button"),
          ) {
            Text(stringResource(R.string.downloads_delete_all), color = MaterialTheme.colorScheme.error)
          }
        }
      }
    }

    if (grouped.isEmpty()) {
      IllustratedStateView(
          title = stringResource(R.string.downloads_empty_title),
          subtitle = stringResource(R.string.downloads_empty_desc),
          icon = Icons.Rounded.DownloadDone,
      )
    } else {
      LazyColumn(
          modifier = Modifier.fillMaxSize().testTag("downloads_list"),
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 28.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        items(grouped, key = { "dlg_${it.first().animeId}" }, contentType = { "dl_group" }) { episodes ->
          val first = episodes.first()
          val expanded = expandedMap[first.animeId] ?: (grouped.size <= 3)
          val totalSize = episodes.sumOf { it.sizeBytes }
          val doneCount = episodes.count { it.status == DownloadStatus.DONE }
          val summary =
              if (doneCount == episodes.size) {
                "${episodes.size} episode${if (episodes.size == 1) "" else "s"} • ${formatBytes(totalSize)}"
              } else {
                "$doneCount/${episodes.size} ready • ${formatBytes(totalSize)}"
              }

          Surface(
              shape = RoundedCornerShape(14.dp),
              color = MaterialTheme.colorScheme.surfaceContainer,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.fillMaxWidth(),
          ) {
            Column {
              // Anime group header.
              Row(
                  modifier =
                      Modifier.fillMaxWidth()
                          .clickable { expandedMap[first.animeId] = !expanded }
                          .padding(12.dp)
                          .testTag("download_group_${first.animeId}"),
                  verticalAlignment = Alignment.CenterVertically,
              ) {
                val groupPoster =
                    remember(episodes) {
                      episodes.firstNotNullOfOrNull { it.animePosterLocal.takeIf { p -> p.isNotBlank() } }.orEmpty()
                    }
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.width(50.dp).aspectRatio(2f / 3f),
                ) {
                  AnimeImage(model = groupPoster, contentDescription = first.animeTitle, sizePreset = ImageSizePreset.POSTER, modifier = Modifier.fillMaxSize())
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                      text = first.animeTitle,
                      style = MaterialTheme.typography.titleMedium,
                      color = MaterialTheme.colorScheme.onBackground,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                  )
                  Spacer(Modifier.height(3.dp))
                  Text(
                      text = summary,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
              }

              if (expanded) {
                episodes.forEach { rec ->
                  HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                  val waitingWifi = rec.status == DownloadStatus.QUEUED && isOnline && wifiOnly && !isWifi
                  Row(
                      modifier =
                          Modifier.fillMaxWidth()
                              .clickable(enabled = rec.status == DownloadStatus.DONE) { onPlayEpisode(rec.episodeId) }
                              .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp)
                              .testTag("download_item_${rec.episodeId}"),
                      verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Box(
                        modifier =
                            Modifier.width(78.dp)
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    ) {
                      val groupPosterFallback =
                          episodes.firstNotNullOfOrNull { it.animePosterLocal.takeIf { p -> p.isNotBlank() } }.orEmpty()
                      AnimeImage(
                          model = rec.thumbLocal.ifBlank { rec.animePosterLocal.ifBlank { groupPosterFallback } },
                          contentDescription = "Episode ${rec.number}",
                          sizePreset = ImageSizePreset.THUMB,
                          modifier = Modifier.fillMaxSize(),
                      )
                      if (rec.status == DownloadStatus.DONE) {
                        Box(
                            modifier = Modifier.fillMaxSize().background(Color(0x40000000)),
                            contentAlignment = Alignment.Center,
                        ) {
                          Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                      }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                      val epHeading =
                          if (rec.title.isNotBlank()) "Ep ${rec.number} • ${rec.title}"
                          else "Episode ${rec.number}"
                      Text(
                          text = epHeading,
                          style = MaterialTheme.typography.titleSmall,
                          color = MaterialTheme.colorScheme.onBackground,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                      )
                      Spacer(Modifier.height(2.dp))
                      when (rec.status) {
                        DownloadStatus.DONE -> {
                          Text(
                              text = "${rec.seasonLabel} • ${formatBytes(rec.sizeBytes)}",
                              style = MaterialTheme.typography.bodySmall,
                              color = MaterialTheme.colorScheme.onSurfaceVariant,
                          )
                        }
                        DownloadStatus.QUEUED -> {
                          Text(
                              text =
                                  if (waitingWifi) stringResource(R.string.downloads_wifi_waiting)
                                  else stringResource(R.string.action_queued),
                              style = MaterialTheme.typography.bodySmall,
                              color = if (waitingWifi) StatusWarning else MaterialTheme.colorScheme.primary,
                          )
                        }
                        DownloadStatus.DOWNLOADING -> {
                          val statusText =
                              when {
                                rec.totalBytes > 0L ->
                                    "${rec.progress}% • ${formatBytes(rec.sizeBytes)} / ${formatBytes(rec.totalBytes)}"
                                rec.progress > 0 -> "Downloading ${rec.progress}%"
                                else -> "Downloading ${formatBytes(rec.sizeBytes)}"
                              }
                          Text(
                              text = statusText,
                              style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                              color = MaterialTheme.colorScheme.primary,
                              maxLines = 1,
                              overflow = TextOverflow.Ellipsis,
                          )
                          Spacer(Modifier.height(4.dp))
                          if (rec.progress > 0) {
                            LinearProgressIndicator(
                                progress = { rec.progress / 100f },
                                modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)),
                            )
                          } else {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)),
                            )
                          }
                        }
                        DownloadStatus.PAUSED -> {
                          val pausedText =
                              when {
                                !isOnline -> stringResource(R.string.downloads_paused_offline)
                                rec.totalBytes > 0L ->
                                    "${stringResource(R.string.action_paused)} • ${rec.progress}% (${formatBytes(rec.sizeBytes)} / ${formatBytes(rec.totalBytes)})"
                                rec.sizeBytes > 0L ->
                                    "${stringResource(R.string.action_paused)} • ${formatBytes(rec.sizeBytes)}"
                                else -> stringResource(R.string.action_paused)
                              }
                          Text(
                              text = pausedText,
                              style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                              color = StatusWarning,
                              maxLines = 1,
                              overflow = TextOverflow.Ellipsis,
                          )
                          if (rec.progress > 0) {
                            Spacer(Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { rec.progress / 100f },
                                color = StatusWarning,
                                trackColor = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)),
                            )
                          }
                        }
                        DownloadStatus.ERROR -> {
                          Text(
                              text = rec.errorMessage.ifBlank { "Download failed — tap to retry" },
                              style = MaterialTheme.typography.bodySmall,
                              color = MaterialTheme.colorScheme.error,
                              maxLines = 1,
                              overflow = TextOverflow.Ellipsis,
                          )
                        }
                      }
                    }
                    when (rec.status) {
                      DownloadStatus.DOWNLOADING,
                      DownloadStatus.QUEUED -> {
                        IconButton(
                            onClick = { onPauseDownload(rec.episodeId) },
                            modifier = Modifier.testTag("download_pause_${rec.episodeId}"),
                        ) {
                          Icon(
                              imageVector = Icons.Rounded.Pause,
                              contentDescription = stringResource(R.string.action_pause),
                              tint = MaterialTheme.colorScheme.primary,
                              modifier = Modifier.size(21.dp),
                          )
                        }
                      }
                      DownloadStatus.PAUSED -> {
                        IconButton(
                            onClick = { onResumeDownload(rec.episodeId) },
                            enabled = isOnline,
                            modifier = Modifier.testTag("download_resume_${rec.episodeId}"),
                        ) {
                          Icon(
                              imageVector = Icons.Rounded.PlayArrow,
                              contentDescription = stringResource(R.string.action_resume),
                              tint =
                                  if (isOnline) MaterialTheme.colorScheme.primary
                                  else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                              modifier = Modifier.size(22.dp),
                          )
                        }
                      }
                      DownloadStatus.ERROR -> {
                        IconButton(
                            onClick = { onRetryDownload(rec.episodeId) },
                            enabled = isOnline,
                            modifier = Modifier.testTag("download_retry_${rec.episodeId}"),
                        ) {
                          Icon(
                              imageVector = Icons.Rounded.Refresh,
                              contentDescription = stringResource(R.string.action_retry),
                              tint =
                                  if (isOnline) MaterialTheme.colorScheme.primary
                                  else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                              modifier = Modifier.size(21.dp),
                          )
                        }
                      }
                      DownloadStatus.DONE -> Unit
                    }
                    IconButton(
                        onClick = { pendingDelete = rec },
                        modifier = Modifier.testTag("download_delete_${rec.episodeId}"),
                    ) {
                      Icon(
                          imageVector = Icons.Rounded.DeleteOutline,
                          contentDescription = stringResource(R.string.action_delete),
                          tint = MaterialTheme.colorScheme.error,
                          modifier = Modifier.size(21.dp),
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
  }

  pendingDelete?.let { rec ->
    DownloadDeleteConfirmDialog(
        itemLabel = "${rec.animeTitle} • Ep ${rec.number}",
        onConfirm = {
          pendingDelete = null
          onDeleteDownload(rec.episodeId)
        },
        onDismiss = { pendingDelete = null },
    )
  }

  if (confirmDeleteAll) {
    AlertDialog(
        onDismissRequest = { confirmDeleteAll = false },
        title = { Text(stringResource(R.string.downloads_delete_all)) },
        text = { Text(stringResource(R.string.downloads_delete_all_confirm)) },
        confirmButton = {
          TextButton(
              onClick = {
                confirmDeleteAll = false
                onDeleteAll()
              }
          ) {
            Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
          }
        },
        dismissButton = {
          TextButton(onClick = { confirmDeleteAll = false }) { Text(stringResource(R.string.action_cancel)) }
        },
    )
  }
}
