package com.example.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

class NotificationHelper(private val context: Context) {
  private val appContext = context.applicationContext

  companion object {
    const val CHANNEL_DOWNLOADS = "sharafat_downloads"
    const val CHANNEL_EPISODES = "sharafat_new_episodes"
    const val EXTRA_EPISODE_ID = "open_episode_id"
    const val EXTRA_OPEN_DOWNLOADS = "open_downloads"
    private const val PROGRESS_ID_BASE = 10_000
    private const val COMPLETE_ID_BASE = 20_000
    private const val ERROR_ID_BASE = 30_000
  }

  init {
    createChannels()
  }

  private fun createChannels() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      val dlChannel =
          NotificationChannel(
              CHANNEL_DOWNLOADS,
              appContext.getString(R.string.notif_channel_downloads),
              NotificationManager.IMPORTANCE_LOW,
          )
      val epChannel =
          NotificationChannel(
              CHANNEL_EPISODES,
              appContext.getString(R.string.notif_channel_episodes),
              NotificationManager.IMPORTANCE_DEFAULT,
          )
      nm.createNotificationChannel(dlChannel)
      nm.createNotificationChannel(epChannel)
    }
  }

  fun hasPermission(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
  }

  private fun downloadsPendingIntent(requestCode: Int): PendingIntent {
    val intent =
        Intent(appContext, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
          putExtra(EXTRA_OPEN_DOWNLOADS, true)
        }
    return PendingIntent.getActivity(
        appContext,
        requestCode,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  fun notifyDownloadProgress(
      episodeId: Int,
      animeTitle: String,
      episodeNumber: Int,
      percent: Int,
      downloadedBytes: Long,
      totalBytes: Long,
  ) {
    if (!hasPermission()) return
    val indeterminate = totalBytes <= 0L
    val safePct = percent.coerceIn(0, 100)
    val contentText =
        when {
          !indeterminate -> {
            val remaining = (totalBytes - downloadedBytes).coerceAtLeast(0L)
            appContext.getString(
                R.string.notif_download_progress_text,
                safePct,
                formatBytes(downloadedBytes),
                formatBytes(totalBytes),
                formatBytes(remaining),
            )
          }
          downloadedBytes > 0L ->
              appContext.getString(R.string.notif_download_progress_indeterminate, formatBytes(downloadedBytes))
          else -> appContext.getString(R.string.notif_download_starting)
        }
    val notif =
        NotificationCompat.Builder(appContext, CHANNEL_DOWNLOADS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(appContext.getString(R.string.notif_download_progress_title, animeTitle, episodeNumber))
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setProgress(100, if (indeterminate) 0 else safePct, indeterminate)
            .setContentIntent(downloadsPendingIntent(PROGRESS_ID_BASE + episodeId))
            .build()
    runCatching { NotificationManagerCompat.from(appContext).notify(PROGRESS_ID_BASE + episodeId, notif) }
  }

  fun cancelDownloadProgress(episodeId: Int) {
    runCatching { NotificationManagerCompat.from(appContext).cancel(PROGRESS_ID_BASE + episodeId) }
  }

  fun notifyDownloadComplete(episodeId: Int, animeTitle: String, episodeNumber: Int) {
    cancelDownloadProgress(episodeId)
    if (!hasPermission()) return
    val notif =
        NotificationCompat.Builder(appContext, CHANNEL_DOWNLOADS)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(appContext.getString(R.string.notif_download_complete))
            .setContentText("Download complete: $animeTitle Episode $episodeNumber")
            .setAutoCancel(true)
            .setContentIntent(downloadsPendingIntent(COMPLETE_ID_BASE + episodeId))
            .build()
    runCatching { NotificationManagerCompat.from(appContext).notify(COMPLETE_ID_BASE + episodeId, notif) }
  }

  fun notifyDownloadError(episodeId: Int, animeTitle: String, episodeNumber: Int, reason: String) {
    cancelDownloadProgress(episodeId)
    if (!hasPermission()) return
    val notif =
        NotificationCompat.Builder(appContext, CHANNEL_DOWNLOADS)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(appContext.getString(R.string.notif_download_failed))
            .setContentText("$animeTitle Episode $episodeNumber — $reason")
            .setAutoCancel(true)
            .setContentIntent(downloadsPendingIntent(ERROR_ID_BASE + episodeId))
            .build()
    runCatching { NotificationManagerCompat.from(appContext).notify(ERROR_ID_BASE + episodeId, notif) }
  }

  fun notifyNewEpisodes(count: Int, firstEpisodeId: Int, firstTitle: String) {
    if (!hasPermission() || count <= 0) return
    val intent =
        Intent(appContext, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
          putExtra(EXTRA_EPISODE_ID, firstEpisodeId)
        }
    val pending =
        PendingIntent.getActivity(
            appContext,
            40_001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    val text =
        if (count == 1) "$firstTitle is out now"
        else "$count new episodes including $firstTitle"
    val notif =
        NotificationCompat.Builder(appContext, CHANNEL_EPISODES)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(appContext.getString(R.string.notif_new_episodes_title))
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
    runCatching { NotificationManagerCompat.from(appContext).notify(40_001, notif) }
  }
}
