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

  fun notifyDownloadComplete(episodeId: Int, animeTitle: String, episodeNumber: Int) {
    if (!hasPermission()) return
    val intent =
        Intent(appContext, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
          putExtra(EXTRA_OPEN_DOWNLOADS, true)
        }
    val pending =
        PendingIntent.getActivity(
            appContext,
            20_000 + episodeId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    val notif =
        NotificationCompat.Builder(appContext, CHANNEL_DOWNLOADS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(appContext.getString(R.string.notif_download_complete))
            .setContentText("Download complete: $animeTitle Episode $episodeNumber")
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
    runCatching { NotificationManagerCompat.from(appContext).notify(20_000 + episodeId, notif) }
  }

  fun notifyDownloadError(episodeId: Int, animeTitle: String, episodeNumber: Int, reason: String) {
    if (!hasPermission()) return
    val notif =
        NotificationCompat.Builder(appContext, CHANNEL_DOWNLOADS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(appContext.getString(R.string.notif_download_failed))
            .setContentText("$animeTitle Episode $episodeNumber — $reason")
            .setAutoCancel(true)
            .build()
    runCatching { NotificationManagerCompat.from(appContext).notify(30_000 + episodeId, notif) }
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
