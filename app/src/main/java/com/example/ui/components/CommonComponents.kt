package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.example.AppConfig
import com.example.AppContainer
import com.example.R
import com.example.data.formatDuration
import com.example.model.AnimeCard
import com.example.model.ContinueItem
import com.example.model.DownloadRecord
import com.example.model.DownloadStatus
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StarGold
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import java.io.File

enum class ImageSizePreset(val widthPx: Int, val heightPx: Int) {
  LOGO(128, 128),
  POSTER(400, 600),
  THUMB(440, 248),
  BANNER(960, 540),
}

private val PlaceholderPainter = ColorPainter(Color(0xFF161622))
private val CardShape14 = RoundedCornerShape(14.dp)
private val CardTopClipShape =
    RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
private val BadgeShape6 = RoundedCornerShape(6.dp)
private val BadgeShape4 = RoundedCornerShape(4.dp)
private val PosterBottomScrim =
    Brush.verticalGradient(colors = listOf(Color.Transparent, Color(0xCC0B0B12)))
private val BadgeDarkBg = Color(0xCC0B0B12)
private val RankStroke = Stroke(width = 4f, join = StrokeJoin.Round)
private val RankBaseStyleNormal =
    TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 64.sp,
        lineHeight = 60.sp,
        letterSpacing = (-3).sp,
    )
private val RankBaseStyleTwoDigit =
    TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 48.sp,
        lineHeight = 60.sp,
        letterSpacing = (-3).sp,
    )

@Composable
fun AnimeImage(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    sizePreset: ImageSizePreset = ImageSizePreset.POSTER,
    placeholderRes: Int? = null,
    crossfade: Boolean = false,
) {
  val context = LocalContext.current
  val appContext = remember(context) { context.applicationContext }
  val imageLoader = remember(appContext) { AppContainer.get(appContext).imageLoader }
  val localPrefixes =
      remember(appContext) {
        arrayOf(appContext.filesDir.path, appContext.cacheDir.path, "/data/")
      }
  var remoteFailed by remember(model) { mutableStateOf(false) }

  val resolvedData =
      remember(model, remoteFailed, placeholderRes) {
        if (remoteFailed && placeholderRes != null) {
          placeholderRes
        } else {
          when (model) {
            is String -> {
              val trimmed = model.trim()
              when {
                trimmed.isEmpty() -> placeholderRes
                localPrefixes.any { trimmed.startsWith(it) } -> File(trimmed)
                else -> AppConfig.resolveMediaUrl(trimmed).ifBlank { null } ?: placeholderRes
              }
            }
            null -> placeholderRes
            else -> model
          }
        }
      }

  val shouldEnhance =
      (resolvedData is String || resolvedData is File) && sizePreset != ImageSizePreset.LOGO

  val transformation =
      remember(shouldEnhance, sizePreset) {
        if (shouldEnhance) ClaritySharpenTransformation(sizePreset.widthPx, sizePreset.heightPx) else null
      }

  val cacheKey =
      remember(resolvedData, sizePreset, shouldEnhance) {
        val tag = if (shouldEnhance) "c1" else "raw"
        when (resolvedData) {
          is String -> "${tag}:${sizePreset.name}:$resolvedData"
          is File -> "${tag}:${sizePreset.name}:${resolvedData.path}"
          is Int -> "${sizePreset.name}:res:$resolvedData"
          else -> null
        }
      }

  val request =
      remember(appContext, resolvedData, sizePreset, crossfade, cacheKey, transformation) {
        ImageRequest.Builder(appContext)
            .data(resolvedData)
            .size(sizePreset.widthPx, sizePreset.heightPx)
            .scale(Scale.FILL)
            .precision(Precision.INEXACT)
            .allowHardware(!shouldEnhance)
            .allowRgb565(false)
            .crossfade(if (crossfade) 120 else 0)
            .apply {
              if (transformation != null) {
                transformations(transformation)
              }
              if (cacheKey != null) {
                memoryCacheKey(cacheKey)
              }
              if (resolvedData is String) {
                diskCacheKey(resolvedData)
              }
            }
            .build()
      }

  AsyncImage(
      model = request,
      imageLoader = imageLoader,
      contentDescription = contentDescription,
      modifier = modifier,
      contentScale = contentScale,
      filterQuality = FilterQuality.High,
      placeholder = PlaceholderPainter,
      error = PlaceholderPainter,
      fallback = PlaceholderPainter,
      onError =
          if (placeholderRes != null && !remoteFailed && resolvedData != placeholderRes) {
            { remoteFailed = true }
          } else null,
  )
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    onSeeAll: (() -> Unit)? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
  Row(
      modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
      Box(
          modifier =
              Modifier.width(4.dp)
                  .height(18.dp)
                  .clip(RoundedCornerShape(2.dp))
                  .background(MaterialTheme.colorScheme.primary)
      )
      Spacer(Modifier.width(10.dp))
      Text(
          text = title,
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onBackground,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
      )
    }
    if (onAction != null && !actionLabel.isNullOrBlank()) {
      TextButton(
          onClick = onAction,
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
          modifier = Modifier.testTag("action_${title.lowercase().replace(' ', '_')}"),
      ) {
        Text(
            text = actionLabel,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
      }
    } else if (onSeeAll != null) {
      TextButton(
          onClick = onSeeAll,
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
          modifier = Modifier.testTag("see_all_${title.lowercase().replace(' ', '_')}"),
      ) {
        Text(
            text = stringResource(R.string.action_see_all),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
fun AnimePosterCard(
    item: AnimeCard,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
  Column(
      modifier =
          modifier
              .clip(CardTopClipShape)
              .clickable(onClick = onClick)
              .padding(bottom = 2.dp)
              .testTag("anime_card_${item.id}"),
  ) {
    Box(
        modifier =
            Modifier.fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(CardShape14)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CardShape14),
    ) {
      AnimeImage(
          model = item.poster,
          contentDescription = item.title,
          sizePreset = ImageSizePreset.POSTER,
          modifier = Modifier.fillMaxSize(),
      )
      // Subtle bottom scrim for crisp badge legibility (no blur).
      Box(
          modifier =
              Modifier.fillMaxWidth()
                  .fillMaxHeight(0.36f)
                  .align(Alignment.BottomCenter)
                  .background(PosterBottomScrim)
      )
      if (item.rating > 0.0) {
        Row(
            modifier =
                Modifier.align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(BadgeShape6)
                    .background(BadgeDarkBg)
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
              imageVector = Icons.Rounded.Star,
              contentDescription = null,
              tint = StarGold,
              modifier = Modifier.size(11.dp),
          )
          Spacer(Modifier.width(2.dp))
          Text(
              text = "%.1f".format(item.rating),
              style = MaterialTheme.typography.labelSmall,
              color = Color.White,
          )
        }
      }
      if (item.eps > 0) {
        Box(
            modifier =
                Modifier.align(Alignment.BottomStart)
                    .padding(6.dp)
                    .clip(BadgeShape6)
                    .background(MaterialTheme.colorScheme.primary)
                    .padding(horizontal = 5.dp, vertical = 2.dp),
        ) {
          Text(
              text = "${item.eps} EP",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onPrimary,
          )
        }
      } else if (item.eps == 0) {
        Box(
            modifier =
                Modifier.align(Alignment.BottomStart)
                    .padding(6.dp)
                    .clip(BadgeShape6)
                    .background(BadgeDarkBg)
                    .border(1.dp, StatusWarning.copy(alpha = 0.75f), BadgeShape6)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
          Text(
              text = stringResource(R.string.status_coming_soon),
              style = MaterialTheme.typography.labelSmall,
              color = StatusWarning,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
          )
        }
      }
      if (item.type.isNotBlank()) {
        Box(
            modifier =
                Modifier.align(if (item.eps == 0) Alignment.TopEnd else Alignment.BottomEnd)
                    .padding(6.dp)
                    .clip(BadgeShape6)
                    .background(BadgeDarkBg)
                    .padding(horizontal = 5.dp, vertical = 2.dp),
        ) {
          Text(
              text = item.type,
              style = MaterialTheme.typography.labelSmall,
              color = Color.White.copy(alpha = 0.9f),
          )
        }
      }
    }
    Spacer(Modifier.height(6.dp))
    Text(
        text = item.title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
    val meta =
        remember(item.year, item.status) {
          listOfNotNull(item.year?.toString(), item.status.takeIf { it.isNotBlank() }).joinToString(" • ")
        }
    if (meta.isNotEmpty()) {
      Text(
          text = meta,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun TrendingRankCard(
    item: AnimeCard,
    rank: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val accent = MaterialTheme.colorScheme.primary
  Row(
      modifier =
          modifier
              .width(172.dp)
              .clip(CardTopClipShape)
              .clickable(onClick = onClick)
              .padding(bottom = 2.dp)
              .testTag("trending_card_${item.id}"),
      verticalAlignment = Alignment.Bottom,
  ) {
    Box(
        modifier = Modifier.width(44.dp).height(174.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
      val rankText = rank.toString()
      val baseStyle = if (rank >= 10) RankBaseStyleTwoDigit else RankBaseStyleNormal
      val fillStyle = remember(accent, baseStyle) { baseStyle.copy(color = accent.copy(alpha = 0.14f)) }
      val strokeStyle = remember(accent, baseStyle) { baseStyle.copy(color = accent, drawStyle = RankStroke) }
      // Subtle translucent fill + crisp outlined neon stroke.
      Text(
          text = rankText,
          style = fillStyle,
          modifier = Modifier.offset(x = 6.dp, y = (-4).dp),
          maxLines = 1,
          softWrap = false,
      )
      Text(
          text = rankText,
          style = strokeStyle,
          modifier = Modifier.offset(x = 6.dp, y = (-4).dp),
          maxLines = 1,
          softWrap = false,
      )
    }
    Column(modifier = Modifier.width(126.dp)) {
      val borderColor = remember(accent, rank) { accent.copy(alpha = if (rank <= 3) 0.55f else 0.2f) }
      Box(
          modifier =
              Modifier.fillMaxWidth()
                  .aspectRatio(2f / 3f)
                  .clip(CardShape14)
                  .background(MaterialTheme.colorScheme.surfaceContainer)
                  .border(1.dp, borderColor, CardShape14),
      ) {
        AnimeImage(
            model = item.poster,
            contentDescription = item.title,
            sizePreset = ImageSizePreset.POSTER,
            modifier = Modifier.fillMaxSize(),
        )
        if (item.rating > 0.0) {
          Row(
              modifier =
                  Modifier.align(Alignment.TopEnd)
                      .padding(6.dp)
                      .clip(BadgeShape6)
                      .background(BadgeDarkBg)
                      .padding(horizontal = 5.dp, vertical = 2.dp),
              verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Rounded.Star, null, tint = StarGold, modifier = Modifier.size(11.dp))
            Spacer(Modifier.width(2.dp))
            Text("%.1f".format(item.rating), style = MaterialTheme.typography.labelSmall, color = Color.White)
          }
        }
        if (item.eps == 0) {
          Box(
              modifier =
                  Modifier.fillMaxWidth()
                      .fillMaxHeight(0.32f)
                      .align(Alignment.BottomCenter)
                      .background(PosterBottomScrim)
          )
          Box(
              modifier =
                  Modifier.align(Alignment.BottomStart)
                      .padding(6.dp)
                      .clip(BadgeShape6)
                      .background(BadgeDarkBg)
                      .border(1.dp, StatusWarning.copy(alpha = 0.75f), BadgeShape6)
                      .padding(horizontal = 6.dp, vertical = 2.dp),
          ) {
            Text(
                text = stringResource(R.string.status_coming_soon),
                style = MaterialTheme.typography.labelSmall,
                color = StatusWarning,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
      Spacer(Modifier.height(6.dp))
      Text(
          text = item.title,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onBackground,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ContinueWatchingCard(
    item: ContinueItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
  val haptics = LocalHapticFeedback.current
  Column(
      modifier =
          modifier
              .width(210.dp)
              .clip(CardTopClipShape)
              .combinedClickable(
                  onClick = onClick,
                  onLongClick =
                      onLongClick?.let { handler ->
                        {
                          haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                          handler()
                        }
                      },
              )
              .padding(bottom = 2.dp)
              .testTag("continue_card_${item.episodeId}"),
  ) {
    Box(
        modifier =
            Modifier.fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(CardShape14)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    shape = CardShape14,
                ),
    ) {
      AnimeImage(
          model = item.image,
          contentDescription = item.title,
          sizePreset = ImageSizePreset.THUMB,
          modifier = Modifier.fillMaxSize(),
      )
      Box(
          Modifier.fillMaxSize()
              .background(
                  if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                  else Color(0x4A0B0B12)
              )
      )
      Box(
          modifier =
              Modifier.size(38.dp)
                  .align(Alignment.Center)
                  .alpha(if (selectionMode) 0.35f else 1f)
                  .clip(CircleShape)
                  .background(MaterialTheme.colorScheme.primary),
          contentAlignment = Alignment.Center,
      ) {
        Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(22.dp),
        )
      }
      Box(
          modifier =
              Modifier.align(Alignment.TopStart)
                  .padding(8.dp)
                  .clip(BadgeShape6)
                  .background(BadgeDarkBg)
                  .padding(horizontal = 6.dp, vertical = 2.dp),
      ) {
        Text(
            text = stringResource(R.string.detail_ep_short, item.number),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
        )
      }
      if (selectionMode) {
        Box(
            modifier =
                Modifier.align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color(0xC80B0B12)),
            contentAlignment = Alignment.Center,
        ) {
          Icon(
              imageVector =
                  if (selected) Icons.Rounded.CheckCircle
                  else Icons.Rounded.RadioButtonUnchecked,
              contentDescription = null,
              tint = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.85f),
              modifier = Modifier.size(22.dp),
          )
        }
      }
      if (item.duration > 0) {
        val remaining = (item.duration - item.position).coerceAtLeast(0)
        Box(
            modifier =
                Modifier.align(Alignment.BottomEnd)
                    .padding(end = 8.dp, bottom = 10.dp)
                    .clip(BadgeShape4)
                    .background(BadgeDarkBg)
                    .padding(horizontal = 4.dp, vertical = 1.dp),
        ) {
          Text(
              text = "${formatDuration(remaining)} left",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
              color = Color.White.copy(alpha = 0.9f),
          )
        }
      }
      // Bottom progress bar.
      Box(
          modifier =
              Modifier.fillMaxWidth()
                  .height(4.dp)
                  .align(Alignment.BottomCenter)
                  .background(Color(0x38FFFFFF)),
      ) {
        Box(
            modifier =
                Modifier.fillMaxWidth(item.progressFraction)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.primary),
        )
      }
    }
    Spacer(Modifier.height(6.dp))
    Text(
        text = item.title,
        style = MaterialTheme.typography.titleSmall,
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun DownloadDeleteConfirmDialog(
    itemLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
  AlertDialog(
      onDismissRequest = onDismiss,
      title = { Text(stringResource(R.string.downloads_delete_title)) },
      text = {
        Text(
            if (itemLabel.isNotBlank()) stringResource(R.string.downloads_delete_confirm, itemLabel)
            else stringResource(R.string.downloads_delete_confirm_generic)
        )
      },
      confirmButton = {
        TextButton(onClick = onConfirm, modifier = Modifier.testTag("download_delete_confirm_button")) {
          Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(onClick = onDismiss, modifier = Modifier.testTag("download_delete_cancel_button")) {
          Text(stringResource(R.string.action_cancel))
        }
      },
  )
}

@Composable
fun DownloadActionButton(
    record: DownloadRecord?,
    hasDownloadLink: Boolean,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onPlayOffline: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    onPause: () -> Unit = {},
    onResume: () -> Unit = {},
    canResume: Boolean = true,
    itemLabel: String = "",
) {
  var menuExpanded by remember { mutableStateOf(false) }
  var pendingDeleteAction by remember { mutableStateOf<(() -> Unit)?>(null) }

  Box(modifier = modifier, contentAlignment = Alignment.Center) {
    when (record?.status) {
      null -> {
        IconButton(
            onClick = onDownload,
            enabled = hasDownloadLink,
            modifier = Modifier.testTag("download_btn_idle"),
        ) {
          Icon(
              imageVector = Icons.Rounded.Download,
              contentDescription = stringResource(R.string.action_download),
              tint =
                  if (hasDownloadLink) MaterialTheme.colorScheme.onSurfaceVariant
                  else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
              modifier = Modifier.size(22.dp),
          )
        }
      }
      DownloadStatus.QUEUED -> {
        IconButton(
            onClick = { menuExpanded = true },
            modifier = Modifier.testTag("download_btn_queued"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Rounded.Schedule,
                contentDescription = stringResource(R.string.action_queued),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
          }
        }
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
          DropdownMenuItem(
              text = { Text(stringResource(R.string.downloads_pause_download)) },
              onClick = {
                menuExpanded = false
                onPause()
              },
              leadingIcon = { Icon(Icons.Rounded.Pause, null, modifier = Modifier.size(18.dp)) },
          )
          DropdownMenuItem(
              text = { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) },
              onClick = {
                menuExpanded = false
                pendingDeleteAction = onCancel
              },
              leadingIcon = {
                Icon(Icons.Rounded.DeleteOutline, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
              },
          )
        }
      }
      DownloadStatus.DOWNLOADING -> {
        val desc = "Downloading ${record.progress} percent. Tap for options."
        IconButton(
            onClick = { menuExpanded = true },
            modifier = Modifier.semantics { contentDescription = desc }.testTag("download_btn_progress"),
        ) {
          Box(contentAlignment = Alignment.Center, modifier = Modifier.size(32.dp)) {
            CircularProgressIndicator(
                progress = { (record.progress / 100f).coerceIn(0.05f, 1f) },
                modifier = Modifier.size(30.dp),
                strokeWidth = 2.5.dp,
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.outlineVariant,
            )
            if (record.progress > 0) {
              Text(
                  text = "${record.progress}",
                  style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, fontFamily = MonoFontFamily),
                  color = MaterialTheme.colorScheme.onBackground,
              )
            } else {
              Icon(
                  imageVector = Icons.Rounded.Pause,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onBackground,
                  modifier = Modifier.size(12.dp),
              )
            }
          }
        }
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
          DropdownMenuItem(
              text = { Text(stringResource(R.string.downloads_pause_download)) },
              onClick = {
                menuExpanded = false
                onPause()
              },
              leadingIcon = { Icon(Icons.Rounded.Pause, null, modifier = Modifier.size(18.dp)) },
          )
          DropdownMenuItem(
              text = { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) },
              onClick = {
                menuExpanded = false
                pendingDeleteAction = onCancel
              },
              leadingIcon = {
                Icon(Icons.Rounded.DeleteOutline, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
              },
          )
        }
      }
      DownloadStatus.PAUSED -> {
        val desc = "Paused at ${record.progress} percent. Tap to resume or delete."
        IconButton(
            onClick = { menuExpanded = true },
            modifier = Modifier.semantics { contentDescription = desc }.testTag("download_btn_paused"),
        ) {
          Box(contentAlignment = Alignment.Center, modifier = Modifier.size(32.dp)) {
            CircularProgressIndicator(
                progress = { (record.progress / 100f).coerceIn(0.05f, 1f) },
                modifier = Modifier.size(30.dp),
                strokeWidth = 2.5.dp,
                color = StatusWarning,
                trackColor = MaterialTheme.colorScheme.outlineVariant,
            )
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = StatusWarning,
                modifier = Modifier.size(15.dp),
            )
          }
        }
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
          DropdownMenuItem(
              text = { Text(stringResource(R.string.downloads_resume_download)) },
              enabled = canResume,
              onClick = {
                menuExpanded = false
                onResume()
              },
              leadingIcon = { Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp)) },
          )
          DropdownMenuItem(
              text = { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) },
              onClick = {
                menuExpanded = false
                pendingDeleteAction = onDelete
              },
              leadingIcon = {
                Icon(Icons.Rounded.DeleteOutline, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
              },
          )
        }
      }
      DownloadStatus.DONE -> {
        IconButton(
            onClick = { menuExpanded = true },
            modifier = Modifier.testTag("download_btn_done"),
        ) {
          Icon(
              imageVector = Icons.Rounded.CheckCircle,
              contentDescription = stringResource(R.string.action_downloaded),
              tint = StatusSuccess,
              modifier = Modifier.size(22.dp),
          )
        }
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
          DropdownMenuItem(
              text = { Text(stringResource(R.string.action_play_offline)) },
              onClick = {
                menuExpanded = false
                onPlayOffline()
              },
              leadingIcon = { Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp)) },
          )
          DropdownMenuItem(
              text = { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) },
              onClick = {
                menuExpanded = false
                pendingDeleteAction = onDelete
              },
              leadingIcon = {
                Icon(Icons.Rounded.DeleteOutline, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
              },
          )
        }
      }
      DownloadStatus.ERROR -> {
        IconButton(
            onClick = { menuExpanded = true },
            modifier = Modifier.testTag("download_btn_error"),
        ) {
          Icon(
              imageVector = Icons.Rounded.ErrorOutline,
              contentDescription = stringResource(R.string.action_retry),
              tint = MaterialTheme.colorScheme.error,
              modifier = Modifier.size(22.dp),
          )
        }
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
          DropdownMenuItem(
              text = { Text(stringResource(R.string.action_retry)) },
              onClick = {
                menuExpanded = false
                onRetry()
              },
              leadingIcon = { Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp)) },
          )
          DropdownMenuItem(
              text = { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) },
              onClick = {
                menuExpanded = false
                pendingDeleteAction = onDelete
              },
              leadingIcon = {
                Icon(Icons.Rounded.DeleteOutline, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
              },
          )
        }
      }
    }
  }

  pendingDeleteAction?.let { action ->
    DownloadDeleteConfirmDialog(
        itemLabel = itemLabel,
        onConfirm = {
          pendingDeleteAction = null
          action()
        },
        onDismiss = { pendingDeleteAction = null },
    )
  }
}

@Composable
fun SkeletonPulseBox(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp,
) {
  val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
  Box(
      modifier =
          modifier
              .clip(shape)
              .background(MaterialTheme.colorScheme.surfaceContainerHigh)
  )
}
