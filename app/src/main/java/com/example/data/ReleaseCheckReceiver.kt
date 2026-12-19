package com.example.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.example.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Backup inexact repeating AlarmManager check (~15 min) alongside JobScheduler so new anime and
 * episode notifications arrive more reliably on devices that throttle background jobs.
 */
class ReleaseCheckReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent?) {
    if (intent?.action != ACTION_CHECK_RELEASES) return
    val appCtx = context.applicationContext
    val pendingResult = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        withTimeoutOrNull(20_000L) {
          val container = AppContainer.get(appCtx)
          container.preferences.warmUp()
          container.releaseChecker.checkAndNotify(notify = true)
        }
      } catch (_: Exception) {
        // Ignore transient network errors; next window will retry.
      } finally {
        pendingResult.finish()
      }
    }
  }

  companion object {
    const val ACTION_CHECK_RELEASES = "com.sharafatanimedubber.app.ACTION_CHECK_RELEASES"
    private const val REQUEST_CODE = 7402
    private const val INTERVAL_MS = AlarmManager.INTERVAL_FIFTEEN_MINUTES

    fun schedule(context: Context) {
      val appCtx = context.applicationContext
      val alarmManager = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
      val intent =
          Intent(appCtx, ReleaseCheckReceiver::class.java).apply {
            action = ACTION_CHECK_RELEASES
          }
      val pending =
          PendingIntent.getBroadcast(
              appCtx,
              REQUEST_CODE,
              intent,
              PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
          )
      val firstTriggerAt = SystemClock.elapsedRealtime() + INTERVAL_MS
      runCatching {
        alarmManager.setInexactRepeating(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            firstTriggerAt,
            INTERVAL_MS,
            pending,
        )
      }
    }
  }
}
