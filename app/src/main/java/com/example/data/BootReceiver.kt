package com.example.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Re-registers periodic background release checks after device reboot or app update so new
 * anime/episode notifications continue arriving without requiring the user to reopen the app.
 */
class BootReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent?) {
    val action = intent?.action ?: return
    if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
      val appCtx = context.applicationContext
      NewReleaseJobService.schedule(appCtx, forceReschedule = true)
      ReleaseCheckReceiver.schedule(appCtx)
    }
  }
}
