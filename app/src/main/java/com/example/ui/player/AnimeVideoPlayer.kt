package com.example.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.AppConfig
import com.example.R
import com.example.data.formatDuration
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.delay

private val PLAYBACK_SPEEDS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
private val PlayerTopScrim = Brush.verticalGradient(listOf(Color(0xC8000000), Color.Transparent))
private val PlayerBottomScrim = Brush.verticalGradient(listOf(Color.Transparent, Color(0xE0000000)))

private enum class SeekFlashSide {
  NONE,
  LEFT,
  RIGHT,
}

@OptIn(UnstableApi::class)
@Composable
fun AnimeVideoPlayer(
    episodeId: Int,
    sourceUri: Uri?,
    titleText: String,
    resumePositionSec: Int,
    isFullscreen: Boolean,
    isOffline: Boolean,
    isLocalSource: Boolean,
    hasDownloadLink: Boolean,
    hasNextEpisode: Boolean,
    onToggleFullscreen: () -> Unit,
    onReportProgress: (positionSec: Int, durationSec: Int) -> Unit,
    onReportView: () -> Unit,
    onPlayNext: () -> Unit,
    onDownloadInstead: () -> Unit,
    modifier: Modifier = Modifier,
    pauseForOverlay: Boolean = false,
) {
  val context = LocalContext.current
  val activity = remember(context) { context.findActivity() }
  val lifecycleOwner = LocalLifecycleOwner.current

  val latestReportProgress by rememberUpdatedState(onReportProgress)
  val latestReportView by rememberUpdatedState(onReportView)
  val latestPlayNext by rememberUpdatedState(onPlayNext)
  val latestHasNext by rememberUpdatedState(hasNextEpisode)

  val exoPlayer = remember(context) {
    val httpFactory =
        DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(20_000)
            .setReadTimeoutMs(30_000)
            .setUserAgent(AppConfig.USER_AGENT)
    val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)
    val loadControl =
        DefaultLoadControl.Builder()
            .setBufferDurationsMs(10_000, 25_000, 500, 1_200)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
    ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
        .setLoadControl(loadControl)
        .setReleaseTimeoutMs(500L)
        .build()
  }

  var isPlaying by remember { mutableStateOf(false) }
  var isBuffering by remember { mutableStateOf(false) }
  var playbackError by remember { mutableStateOf<String?>(null) }
  var durationMs by remember { mutableLongStateOf(0L) }
  var positionMs by remember { mutableLongStateOf(0L) }
  var bufferedMs by remember { mutableLongStateOf(0L) }
  var isDragging by remember { mutableStateOf(false) }
  var dragPositionMs by remember { mutableLongStateOf(0L) }
  var controlsVisible by remember { mutableStateOf(true) }
  var controlsTrigger by remember { mutableIntStateOf(0) }
  var speed by remember { mutableFloatStateOf(1.0f) }
  var speedMenuOpen by remember { mutableStateOf(false) }
  var seekFlashSide by remember { mutableStateOf(SeekFlashSide.NONE) }
  var seekFlashSeq by remember { mutableIntStateOf(0) }
  var nextCountdown by remember { mutableIntStateOf(0) } // 0 = inactive, 1..5 = counting
  var reloadSeq by remember { mutableIntStateOf(0) }
  var resumedForEpisode by remember(episodeId) { mutableStateOf(false) }
  var viewReportedForEpisode by remember(episodeId) { mutableStateOf(false) }
  var containerSize by remember { mutableStateOf(IntSize.Zero) }

  var wasFullscreen by remember { mutableStateOf(false) }

  // Manage fullscreen orientation & system bars cleanly (skip redundant IPC on initial portrait entry).
  DisposableEffect(activity, isFullscreen) {
    if (activity != null) {
      val window = activity.window
      val controller = WindowCompat.getInsetsController(window, window.decorView)
      if (isFullscreen) {
        wasFullscreen = true
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
      } else if (wasFullscreen) {
        wasFullscreen = false
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        controller.show(WindowInsetsCompat.Type.systemBars())
      }
    }
    onDispose {}
  }

  // Stop immediately and defer MediaCodec release so back navigation never stalls.
  DisposableEffect(activity, exoPlayer) {
    onDispose {
      val pos = (exoPlayer.currentPosition / 1000L).toInt().coerceAtLeast(0)
      val dur = if (exoPlayer.duration != C.TIME_UNSET) (exoPlayer.duration / 1000L).toInt().coerceAtLeast(0) else 0
      if (pos > 0) latestReportProgress(pos, dur)
      activity?.let { act ->
        act.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (wasFullscreen) {
          wasFullscreen = false
          act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
          WindowCompat.getInsetsController(act.window, act.window.decorView)
              .show(WindowInsetsCompat.Type.systemBars())
        }
      }
      exoPlayer.playWhenReady = false
      exoPlayer.stop()
      exoPlayer.clearMediaItems()
      Handler(Looper.getMainLooper()).postDelayed({ runCatching { exoPlayer.release() } }, 60L)
    }
  }

  // Keep screen awake strictly while actively playing.
  LaunchedEffect(isPlaying, activity) {
    activity?.window?.let { win ->
      if (isPlaying) win.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
      else win.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
  }

  // Pause immediately when a full-screen ad overlay covers the player.
  LaunchedEffect(pauseForOverlay, exoPlayer) {
    if (pauseForOverlay && exoPlayer.isPlaying) {
      exoPlayer.pause()
    }
  }

  // Pause when backgrounded.
  DisposableEffect(lifecycleOwner, exoPlayer) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_PAUSE) {
        if (exoPlayer.isPlaying) {
          exoPlayer.pause()
        }
        val pos = (exoPlayer.currentPosition / 1000L).toInt().coerceAtLeast(0)
        val dur = if (exoPlayer.duration != C.TIME_UNSET) (exoPlayer.duration / 1000L).toInt().coerceAtLeast(0) else 0
        if (pos > 0) latestReportProgress(pos, dur)
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  // Attach ExoPlayer listener.
  DisposableEffect(exoPlayer, episodeId, resumePositionSec) {
    val listener =
        object : Player.Listener {
          override fun onIsPlayingChanged(playing: Boolean) {
            isPlaying = playing
            if (!playing) {
              val pos = (exoPlayer.currentPosition / 1000L).toInt().coerceAtLeast(0)
              val dur = if (exoPlayer.duration != C.TIME_UNSET) (exoPlayer.duration / 1000L).toInt().coerceAtLeast(0) else 0
              if (pos > 0) latestReportProgress(pos, dur)
            }
          }

          override fun onPlaybackStateChanged(playbackState: Int) {
            isBuffering = playbackState == Player.STATE_BUFFERING
            if (playbackState == Player.STATE_READY) {
              playbackError = null
              val rawDur = exoPlayer.duration
              if (rawDur != C.TIME_UNSET && rawDur > 0L) {
                durationMs = rawDur
              }
              if (!resumedForEpisode) {
                resumedForEpisode = true
                val durSec = if (rawDur != C.TIME_UNSET && rawDur > 0L) (rawDur / 1000L).toInt() else 0
                if (resumePositionSec > 0 && (durSec <= 0 || resumePositionSec < durSec - 10)) {
                  val seekTarget = resumePositionSec * 1000L
                  exoPlayer.seekTo(seekTarget)
                  positionMs = seekTarget
                }
              }
            } else if (playbackState == Player.STATE_ENDED) {
              val dur = if (exoPlayer.duration != C.TIME_UNSET) (exoPlayer.duration / 1000L).toInt().coerceAtLeast(0) else 0
              if (dur > 0) latestReportProgress(dur, dur)
              if (latestHasNext) {
                nextCountdown = 5
              } else {
                controlsVisible = true
              }
            }
          }

          override fun onPlayerError(error: PlaybackException) {
            isBuffering = false
            isPlaying = false
            playbackError = error.localizedMessage ?: "Unable to play video"
            controlsVisible = false
          }
        }
    exoPlayer.addListener(listener)
    onDispose { exoPlayer.removeListener(listener) }
  }

  // Load new source whenever episodeId / sourceUri / reloadSeq changes.
  LaunchedEffect(episodeId, sourceUri, reloadSeq, isOffline, isLocalSource) {
    nextCountdown = 0
    playbackError = null
    positionMs = 0L
    bufferedMs = 0L
    durationMs = 0L
    isDragging = false
    if (sourceUri == null) {
      exoPlayer.stop()
      exoPlayer.clearMediaItems()
      if (isOffline && !isLocalSource) {
        playbackError = context.getString(R.string.player_offline_unavailable)
      }
      return@LaunchedEffect
    }
    if (isOffline && !isLocalSource) {
      exoPlayer.stop()
      playbackError = context.getString(R.string.player_offline_unavailable)
      return@LaunchedEffect
    }
    exoPlayer.setMediaItem(MediaItem.fromUri(sourceUri))
    exoPlayer.playbackParameters = PlaybackParameters(speed)
    exoPlayer.prepare()
    exoPlayer.playWhenReady = true
  }

  val latestControlsVisible by rememberUpdatedState(controlsVisible)
  val latestIsDragging by rememberUpdatedState(isDragging)

  // Refresh seek bar immediately when controls are revealed.
  LaunchedEffect(controlsVisible) {
    if (controlsVisible && !isDragging) {
      positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
      bufferedMs = exoPlayer.bufferedPosition.coerceAtLeast(0L)
      val rawDur = exoPlayer.duration
      if (rawDur != C.TIME_UNSET && rawDur > 0L) durationMs = rawDur
    }
  }

  // Poll position only while controls are visible; still track watch time for view/progress reporting.
  LaunchedEffect(exoPlayer, episodeId) {
    var watchedAccumMs = 0L
    var reportAccumMs = 0L
    while (true) {
      delay(500L)
      if (latestControlsVisible && !latestIsDragging) {
        val cur = exoPlayer.currentPosition.coerceAtLeast(0L)
        val rawDur = exoPlayer.duration
        positionMs = cur
        bufferedMs = exoPlayer.bufferedPosition.coerceAtLeast(0L)
        if (rawDur != C.TIME_UNSET && rawDur > 0L) durationMs = rawDur
      }
      if (exoPlayer.isPlaying) {
        watchedAccumMs += 500L
        reportAccumMs += 500L
        if (!viewReportedForEpisode && watchedAccumMs >= 8_000L) {
          viewReportedForEpisode = true
          latestReportView()
        }
        if (reportAccumMs >= 15_000L) {
          reportAccumMs = 0L
          val posSec = (exoPlayer.currentPosition / 1000L).toInt().coerceAtLeast(0)
          val durSec = if (exoPlayer.duration != C.TIME_UNSET) (exoPlayer.duration / 1000L).toInt().coerceAtLeast(0) else 0
          if (posSec > 0) latestReportProgress(posSec, durSec)
        }
      }
    }
  }

  // Auto-hide controls after 3 s while playing.
  LaunchedEffect(controlsVisible, controlsTrigger, isPlaying, isDragging, speedMenuOpen) {
    if (controlsVisible && isPlaying && !isDragging && !speedMenuOpen) {
      delay(3_000L)
      if (isPlaying && !isDragging && !speedMenuOpen) {
        controlsVisible = false
      }
    }
  }

  // Double-tap flash dismissal.
  LaunchedEffect(seekFlashSeq) {
    if (seekFlashSeq > 0) {
      delay(650L)
      seekFlashSide = SeekFlashSide.NONE
    }
  }

  // Next episode countdown.
  LaunchedEffect(nextCountdown) {
    if (nextCountdown > 0) {
      delay(1_000L)
      if (nextCountdown == 1) {
        nextCountdown = 0
        latestPlayNext()
      } else if (nextCountdown > 1) {
        nextCountdown -= 1
      }
    }
  }

  fun seekBy(deltaMs: Long, showControls: Boolean = false) {
    val dur = if (exoPlayer.duration != C.TIME_UNSET && exoPlayer.duration > 0L) exoPlayer.duration else Long.MAX_VALUE
    val target = (exoPlayer.currentPosition + deltaMs).coerceIn(0L, dur)
    exoPlayer.seekTo(target)
    positionMs = target
    if (showControls) controlsTrigger++
  }

  fun togglePlayPause() {
    if (exoPlayer.playbackState == Player.STATE_ENDED) {
      exoPlayer.seekTo(0L)
      exoPlayer.play()
      nextCountdown = 0
    } else if (exoPlayer.isPlaying) {
      exoPlayer.pause()
    } else {
      exoPlayer.play()
    }
  }

  Box(
      modifier =
          modifier
              .background(Color.Black)
              .onSizeChanged { containerSize = it }
              .testTag("video_player_container"),
  ) {
    // Video surface (no native controls).
    AndroidView(
        factory = { ctx ->
          PlayerView(ctx).apply {
            player = exoPlayer
            useController = false
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            keepScreenOn = false
            layoutParams =
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                )
          }
        },
        update = { view ->
          if (view.player !== exoPlayer) view.player = exoPlayer
        },
        onRelease = { it.player = null },
        modifier = Modifier.fillMaxSize(),
    )

    // Tap / Double-tap gesture layer (double-tap NEVER forces controls to appear).
    if (playbackError == null && nextCountdown == 0) {
      Box(
          modifier =
              Modifier.fillMaxSize()
                  .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                          controlsVisible = !controlsVisible
                          if (controlsVisible) controlsTrigger++
                        },
                        onDoubleTap = { offset ->
                          val w = containerSize.width.toFloat().coerceAtLeast(1f)
                          val fraction = offset.x / w
                          when {
                            fraction < 0.33f -> {
                              seekBy(-10_000L, showControls = false)
                              seekFlashSide = SeekFlashSide.LEFT
                              seekFlashSeq++
                            }
                            fraction > 0.67f -> {
                              seekBy(10_000L, showControls = false)
                              seekFlashSide = SeekFlashSide.RIGHT
                              seekFlashSeq++
                            }
                            else -> togglePlayPause()
                          }
                        },
                    )
                  }
      )
    }

    // Double-tap seek flash indicators.
    if (seekFlashSide == SeekFlashSide.LEFT) {
      Box(
          modifier =
              Modifier.align(Alignment.CenterStart)
                  .padding(start = 28.dp)
                  .clip(RoundedCornerShape(14.dp))
                  .background(Color(0xB8000000))
                  .padding(horizontal = 14.dp, vertical = 10.dp),
      ) {
        Text("-10 s", style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily), color = Color.White)
      }
    }
    if (seekFlashSide == SeekFlashSide.RIGHT) {
      Box(
          modifier =
              Modifier.align(Alignment.CenterEnd)
                  .padding(end = 28.dp)
                  .clip(RoundedCornerShape(14.dp))
                  .background(Color(0xB8000000))
                  .padding(horizontal = 14.dp, vertical = 10.dp),
      ) {
        Text("+10 s", style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily), color = Color.White)
      }
    }

    // Buffering indicator (visible even when controls are hidden).
    if (isBuffering && playbackError == null && nextCountdown == 0) {
      CircularProgressIndicator(
          modifier = Modifier.align(Alignment.Center).size(42.dp),
          strokeWidth = 3.dp,
          color = MaterialTheme.colorScheme.primary,
      )
    }

    // Custom Controls Overlay.
    AnimatedVisibility(
        visible = controlsVisible && playbackError == null && nextCountdown == 0,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(180)),
        modifier = Modifier.fillMaxSize(),
    ) {
      Box(modifier = Modifier.fillMaxSize()) {
        // Top scrim (fullscreen shows back/title; portrait shows tiny offline/local pill if applicable).
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(PlayerTopScrim)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
          if (isFullscreen) {
            IconButton(onClick = onToggleFullscreen) {
              Icon(
                  Icons.AutoMirrored.Rounded.ArrowBack,
                  contentDescription = stringResource(R.string.player_exit_fullscreen),
                  tint = Color.White,
              )
            }
            Text(
                text = titleText,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
          } else {
            Spacer(Modifier.weight(1f))
          }
          if (isLocalSource) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                modifier = Modifier.padding(end = 6.dp),
            ) {
              Text(
                  text = "OFFLINE",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onPrimary,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }
        }

        // Center Play/Pause button.
        if (!isBuffering) {
          Box(
              modifier =
                  Modifier.align(Alignment.Center)
                      .size(56.dp)
                      .clip(CircleShape)
                      .background(Color(0xB80B0B12)),
              contentAlignment = Alignment.Center,
          ) {
            IconButton(
                onClick = {
                  togglePlayPause()
                  controlsTrigger++
                },
                modifier = Modifier.testTag("player_center_play_pause"),
            ) {
              Icon(
                  imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                  contentDescription =
                      if (isPlaying) stringResource(R.string.player_pause)
                      else stringResource(R.string.player_play),
                  tint = Color.White,
                  modifier = Modifier.size(34.dp),
              )
            }
          }
        }

        // Bottom bar: seek bar + times + transport controls.
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(PlayerBottomScrim)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
          val displayPos = if (isDragging) dragPositionMs else positionMs
          CustomSeekBar(
              positionMs = displayPos,
              bufferedMs = bufferedMs,
              durationMs = durationMs,
              accentColor = MaterialTheme.colorScheme.primary,
              onScrubStart = { ms ->
                isDragging = true
                dragPositionMs = ms
                controlsTrigger++
              },
              onScrubMove = { ms ->
                dragPositionMs = ms
              },
              onScrubEnd = { ms ->
                exoPlayer.seekTo(ms)
                positionMs = ms
                isDragging = false
                controlsTrigger++
              },
              modifier = Modifier.fillMaxWidth().height(28.dp).testTag("player_seek_bar"),
          )

          Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(
                onClick = {
                  togglePlayPause()
                  controlsTrigger++
                },
            ) {
              Icon(
                  imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                  contentDescription =
                      if (isPlaying) stringResource(R.string.player_pause)
                      else stringResource(R.string.player_play),
                  tint = Color.White,
                  modifier = Modifier.size(22.dp),
              )
            }
            IconButton(onClick = { seekBy(-10_000L, showControls = true) }) {
              Icon(
                  Icons.Rounded.Replay10,
                  contentDescription = stringResource(R.string.player_rewind_10),
                  tint = Color.White,
                  modifier = Modifier.size(20.dp),
              )
            }
            IconButton(onClick = { seekBy(10_000L, showControls = true) }) {
              Icon(
                  Icons.Rounded.Forward10,
                  contentDescription = stringResource(R.string.player_forward_10),
                  tint = Color.White,
                  modifier = Modifier.size(20.dp),
              )
            }

            Text(
                text = "${formatDuration((displayPos / 1000L).toInt())} / ${formatDuration((durationMs / 1000L).toInt())}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                color = Color.White.copy(alpha = 0.92f),
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )

            Box {
              TextButton(
                  onClick = { speedMenuOpen = true },
                  contentPadding = PaddingValues(horizontal = 6.dp),
                  modifier = Modifier.testTag("player_speed_button"),
              ) {
                Icon(Icons.Rounded.Speed, null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(3.dp))
                val label = if (speed % 1f == 0f) "${speed.toInt()}x" else "${speed}x"
                Text(label, style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = Color.White)
              }
              DropdownMenu(
                  expanded = speedMenuOpen,
                  onDismissRequest = { speedMenuOpen = false },
                  containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
              ) {
                PLAYBACK_SPEEDS.forEach { s ->
                  val text = if (s % 1f == 0f) "${s.toInt()}x" else "${s}x"
                  DropdownMenuItem(
                      text = {
                        Text(
                            text = text,
                            color = if (s == speed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                      },
                      onClick = {
                        speed = s
                        exoPlayer.playbackParameters = PlaybackParameters(s)
                        speedMenuOpen = false
                        controlsTrigger++
                      },
                  )
                }
              }
            }

            IconButton(
                onClick = onToggleFullscreen,
                modifier = Modifier.testTag("player_fullscreen_button"),
            ) {
              Icon(
                  imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                  contentDescription =
                      if (isFullscreen) stringResource(R.string.player_exit_fullscreen)
                      else stringResource(R.string.player_fullscreen),
                  tint = Color.White,
                  modifier = Modifier.size(22.dp),
              )
            }
          }
        }
      }
    }

    // Error overlay.
    if (playbackError != null) {
      Box(
          modifier = Modifier.fillMaxSize().background(Color(0xE00B0B12)),
          contentAlignment = Alignment.Center,
      ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(20.dp),
        ) {
          Icon(Icons.Rounded.ErrorOutline, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(34.dp))
          Text(stringResource(R.string.player_error_title), style = MaterialTheme.typography.titleMedium, color = Color.White)
          Text(
              text = playbackError ?: stringResource(R.string.player_error_desc),
              style = MaterialTheme.typography.bodySmall,
              color = Color.White.copy(alpha = 0.78f),
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = {
                  playbackError = null
                  reloadSeq++
                },
                shape = RoundedCornerShape(10.dp),
            ) {
              Text(stringResource(R.string.action_retry))
            }
            if (hasDownloadLink && !isOffline) {
              OutlinedButton(
                  onClick = onDownloadInstead,
                  shape = RoundedCornerShape(10.dp),
              ) {
                Icon(Icons.Rounded.Download, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.player_download_instead))
              }
            }
          }
        }
      }
    }

    // Next episode countdown overlay.
    if (nextCountdown > 0 && hasNextEpisode) {
      Box(
          modifier = Modifier.fillMaxSize().background(Color(0xD80B0B12)),
          contentAlignment = Alignment.Center,
      ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
              text = stringResource(R.string.player_next_in, nextCountdown),
              style = MaterialTheme.typography.titleLarge,
              color = Color.White,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { nextCountdown = 0 }) {
              Text(stringResource(R.string.action_cancel), color = Color.White)
            }
            Button(
                onClick = {
                  nextCountdown = 0
                  onPlayNext()
                }
            ) {
              Text(stringResource(R.string.action_play_now))
            }
          }
        }
      }
    }
  }
}

@Composable
private fun CustomSeekBar(
    positionMs: Long,
    bufferedMs: Long,
    durationMs: Long,
    accentColor: Color,
    onScrubStart: (Long) -> Unit,
    onScrubMove: (Long) -> Unit,
    onScrubEnd: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
  val latestDuration by rememberUpdatedState(durationMs)
  val latestStart by rememberUpdatedState(onScrubStart)
  val latestMove by rememberUpdatedState(onScrubMove)
  val latestEnd by rememberUpdatedState(onScrubEnd)
  var widthPx by remember { mutableFloatStateOf(1f) }
  var currentDragMs by remember { mutableLongStateOf(0L) }

  fun xToMs(x: Float): Long {
    val dur = latestDuration
    if (dur <= 0L) return 0L
    val frac = (x / widthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
    return (frac * dur).toLong()
  }

  Canvas(
      modifier =
          modifier
              .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
              .pointerInput(Unit) {
                detectTapGestures { offset ->
                  val ms = xToMs(offset.x)
                  if (latestDuration > 0L) {
                    latestStart(ms)
                    latestEnd(ms)
                  }
                }
              }
              .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                      if (latestDuration > 0L) {
                        currentDragMs = xToMs(offset.x)
                        latestStart(currentDragMs)
                      }
                    },
                    onHorizontalDrag = { change, _ ->
                      if (latestDuration > 0L) {
                        change.consume()
                        currentDragMs = xToMs(change.position.x)
                        latestMove(currentDragMs)
                      }
                    },
                    onDragEnd = {
                      if (latestDuration > 0L) latestEnd(currentDragMs)
                    },
                    onDragCancel = {
                      if (latestDuration > 0L) latestEnd(currentDragMs)
                    },
                )
              },
  ) {
    val trackHeight = 4.dp.toPx()
    val centerY = size.height / 2f
    val corner = CornerRadius(trackHeight / 2f, trackHeight / 2f)

    // Background track.
    drawRoundRect(
        color = Color.White.copy(alpha = 0.28f),
        topLeft = Offset(0f, centerY - trackHeight / 2f),
        size = Size(size.width, trackHeight),
        cornerRadius = corner,
    )

    if (durationMs > 0L) {
      val bufFrac = (bufferedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
      val posFrac = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)

      // Buffered bar.
      drawRoundRect(
          color = Color.White.copy(alpha = 0.5f),
          topLeft = Offset(0f, centerY - trackHeight / 2f),
          size = Size(size.width * bufFrac, trackHeight),
          cornerRadius = corner,
      )

      // Played bar.
      val playedW = size.width * posFrac
      drawRoundRect(
          color = accentColor,
          topLeft = Offset(0f, centerY - trackHeight / 2f),
          size = Size(playedW, trackHeight),
          cornerRadius = corner,
      )

      // Thumb.
      drawCircle(
          color = Color.White,
          radius = 7.dp.toPx(),
          center = Offset(playedW.coerceIn(7.dp.toPx(), (size.width - 7.dp.toPx()).coerceAtLeast(7.dp.toPx())), centerY),
      )
      drawCircle(
          color = accentColor,
          radius = 4.dp.toPx(),
          center = Offset(playedW.coerceIn(7.dp.toPx(), (size.width - 7.dp.toPx()).coerceAtLeast(7.dp.toPx())), centerY),
      )
    }
  }
}

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
      is Activity -> this
      is ContextWrapper -> baseContext.findActivity()
      else -> null
    }
