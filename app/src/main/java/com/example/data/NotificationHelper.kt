package com.example.data

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

enum class ReleaseAlertState {
  ENABLED,
  MUTED_BANNER,
  DISABLED,
}

class NotificationHelper(private val context: Context) {
  private val appContext = context.applicationContext
  private val releaseSoundUri by lazy { RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION) }
  private val brandLargeIcon: Bitmap? by lazy {
    runCatching { BitmapFactory.decodeResource(appContext.resources, R.drawable.ic_notif_brand) }.getOrNull()
  }

  companion object {
    const val CHANNEL_DOWNLOADS = "sharafat_downloads"
    private const val ACCENT_COLOR_ARGB = 0xFFD946EF.toInt()
    private const val LEGACY_CHANNEL_EPISODES = "sharafat_new_episodes"
    private const val LEGACY_CHANNEL_RELEASES_V2 = "sharafat_new_releases_v2"
    const val CHANNEL_EPISODES = "sharafat_new_releases_v3"
    const val EXTRA_EPISODE_ID = "open_episode_id"
    const val EXTRA_ANIME_ID = "open_anime_id"
    const val EXTRA_OPEN_DOWNLOADS = "open_downloads"
    private const val PROGRESS_ID_BASE = 10_000
    private const val COMPLETE_ID_BASE = 20_000
    private const val ERROR_ID_BASE = 30_000
    private const val NEW_EPISODE_ID_BASE = 40_000
    private const val NEW_ANIME_ID_BASE = 50_000
    private const val TEST_NOTIF_ID = 59_999
    private val RELEASE_VIBRATION_PATTERN = longArrayOf(0L, 280L, 120L, 280L)
  }

  init {
    createChannels()
  }

  private fun createChannels() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      // Clean up legacy channels so users only see one fresh high-priority New Releases channel.
      runCatching { nm.deleteNotificationChannel(LEGACY_CHANNEL_EPISODES) }
      runCatching { nm.deleteNotificationChannel(LEGACY_CHANNEL_RELEASES_V2) }

      val dlChannel =
          NotificationChannel(
              CHANNEL_DOWNLOADS,
              appContext.getString(R.string.notif_channel_downloads),
              NotificationManager.IMPORTANCE_LOW,
          )
      val soundAttrs =
          AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_NOTIFICATION)
              .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
              .build()
      val epChannel =
          NotificationChannel(
              CHANNEL_EPISODES,
              appContext.getString(R.string.notif_channel_episodes),
              NotificationManager.IMPORTANCE_HIGH,
          ).apply {
            description = appContext.getString(R.string.notif_channel_episodes_desc)
            enableLights(true)
            enableVibration(true)
            vibrationPattern = RELEASE_VIBRATION_PATTERN
            setShowBadge(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(releaseSoundUri, soundAttrs)
          }
      nm.createNotificationChannel(dlChannel)
      nm.createNotificationChannel(epChannel)
    }
  }

  fun hasPermission(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
  }

  fun getReleaseAlertState(): ReleaseAlertState {
    if (!hasPermission()) return ReleaseAlertState.DISABLED
    if (!NotificationManagerCompat.from(appContext).areNotificationsEnabled()) {
      return ReleaseAlertState.DISABLED
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      val ch = nm.getNotificationChannel(CHANNEL_EPISODES) ?: return ReleaseAlertState.ENABLED
      return when {
        ch.importance == NotificationManager.IMPORTANCE_NONE -> ReleaseAlertState.DISABLED
        ch.importance < NotificationManager.IMPORTANCE_HIGH -> ReleaseAlertState.MUTED_BANNER
        else -> ReleaseAlertState.ENABLED
      }
    }
    return ReleaseAlertState.ENABLED
  }

  fun openNotificationSettings(context: Context) {
    val intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL_EPISODES)
          }
        } else {
          Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
          }
        }
    val opened =
        runCatching {
          context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
    if (!opened) {
      runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
      }
    }
  }

  fun openAppInfoSettings(context: Context) {
    val intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
          data = Uri.fromParts("package", context.packageName, null)
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    val opened = runCatching { context.startActivity(intent) }.isSuccess
    if (!opened) {
      runCatching {
        context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
      }
    }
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
            .setSmallIcon(R.drawable.ic_stat_sharafat)
            .setColor(ACCENT_COLOR_ARGB)
            .setLargeIcon(brandLargeIcon)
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

  fun notifyNewEpisodes(
      count: Int,
      firstAnimeId: Int,
      firstEpisodeId: Int,
      animeTitle: String,
      episodeNumber: Int,
  ) {
    if (!hasPermission() || count <= 0) return
    val notifId = NEW_EPISODE_ID_BASE + ((firstEpisodeId.coerceAtLeast(0)) % 9_000)
    val intent =
        Intent(appContext, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
          if (firstAnimeId > 0) {
            putExtra(EXTRA_ANIME_ID, firstAnimeId)
          } else {
            putExtra(EXTRA_EPISODE_ID, firstEpisodeId)
          }
        }
    val pending =
        PendingIntent.getActivity(
            appContext,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    val safeTitle = animeTitle.ifBlank { appContext.getString(R.string.app_name) }
    val title =
        if (count == 1) appContext.getString(R.string.notif_new_release_single_title, safeTitle)
        else appContext.getString(R.string.notif_new_release_multi_title, count)
    val shortText =
        if (count == 1) appContext.getString(R.string.notif_new_release_single_short, episodeNumber)
        else appContext.getString(R.string.notif_new_release_multi_short, safeTitle, episodeNumber, count - 1)
    val bigBody =
        if (count == 1) appContext.getString(R.string.notif_new_release_single_body, episodeNumber, safeTitle)
        else appContext.getString(R.string.notif_new_release_multi_body, safeTitle, episodeNumber, count - 1)
    val notif =
        buildHeadsUpReleaseNotification(
            title = title,
            shortText = shortText,
            bigBody = bigBody,
            subText = appContext.getString(R.string.notif_subtext_release),
            pending = pending,
        )
    runCatching { NotificationManagerCompat.from(appContext).notify(notifId, notif) }
  }

  fun notifyNewAnime(
      count: Int,
      firstAnimeId: Int,
      animeTitle: String,
  ) {
    if (!hasPermission() || count <= 0) return
    val notifId = NEW_ANIME_ID_BASE + ((firstAnimeId.coerceAtLeast(0)) % 9_000)
    val intent =
        Intent(appContext, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
          putExtra(EXTRA_ANIME_ID, firstAnimeId)
        }
    val pending =
        PendingIntent.getActivity(
            appContext,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    val safeTitle = animeTitle.ifBlank { appContext.getString(R.string.app_name) }
    val title =
        if (count == 1) appContext.getString(R.string.notif_new_anime_single_title, safeTitle)
        else appContext.getString(R.string.notif_new_anime_multi_title, count)
    val shortText =
        if (count == 1) appContext.getString(R.string.notif_new_anime_single_short)
        else appContext.getString(R.string.notif_new_anime_multi_short, safeTitle, count - 1)
    val bigBody =
        if (count == 1) appContext.getString(R.string.notif_new_anime_single_body, safeTitle)
        else appContext.getString(R.string.notif_new_anime_multi_body, safeTitle, count - 1)
    val notif =
        buildHeadsUpReleaseNotification(
            title = title,
            shortText = shortText,
            bigBody = bigBody,
            subText = appContext.getString(R.string.notif_subtext_anime),
            pending = pending,
        )
    runCatching { NotificationManagerCompat.from(appContext).notify(notifId, notif) }
  }

  fun sendTestReleaseNotification(): Boolean {
    if (!hasPermission()) return false
    val intent =
        Intent(appContext, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
    val pending =
        PendingIntent.getActivity(
            appContext,
            TEST_NOTIF_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    val title = appContext.getString(R.string.notif_test_title)
    val body = appContext.getString(R.string.notif_test_body)
    val notif =
        buildHeadsUpReleaseNotification(
            title = title,
            shortText = body.lineSequence().firstOrNull().orEmpty(),
            bigBody = body,
            subText = appContext.getString(R.string.notif_subtext_release),
            pending = pending,
        )
    return runCatching {
      NotificationManagerCompat.from(appContext).notify(TEST_NOTIF_ID, notif)
    }.isSuccess
  }

  private fun buildHeadsUpReleaseNotification(
      title: String,
      shortText: String,
      bigBody: String,
      subText: String,
      pending: PendingIntent,
  ): Notification =
      NotificationCompat.Builder(appContext, CHANNEL_EPISODES)
          .setSmallIcon(R.drawable.ic_stat_sharafat)
          .setColor(ACCENT_COLOR_ARGB)
          .setLargeIcon(brandLargeIcon)
          .setSubText(subText)
          .setContentTitle(title)
          .setContentText(shortText)
          .setStyle(
              NotificationCompat.BigTextStyle()
                  .setBigContentTitle(title)
                  .bigText(bigBody)
                  .setSummaryText(appContext.getString(R.string.notif_summary_brand))
          )
          .setPriority(NotificationCompat.PRIORITY_HIGH)
          .setCategory(NotificationCompat.CATEGORY_SOCIAL)
          .setDefaults(NotificationCompat.DEFAULT_ALL)
          .setSound(releaseSoundUri)
          .setVibrate(RELEASE_VIBRATION_PATTERN)
          .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
          .setWhen(System.currentTimeMillis())
          .setShowWhen(true)
          .setOnlyAlertOnce(false)
          .setAutoCancel(true)
          .setContentIntent(pending)
          .build()
}
