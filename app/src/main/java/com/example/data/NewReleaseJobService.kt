package com.example.data

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.app.job.JobService
import com.example.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Periodically polls the website for newly uploaded anime or episodes while the app is closed and
 * posts an immediate high-priority heads-up notification with the anime title.
 */
class NewReleaseJobService : JobService() {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  @Volatile private var activeJob: Job? = null

  override fun onStartJob(params: JobParameters): Boolean {
    activeJob?.cancel()
    activeJob =
        scope.launch {
          var succeeded = false
          try {
            val result =
                withTimeoutOrNull(25_000L) {
                  val container = AppContainer.get(applicationContext)
                  container.preferences.warmUp()
                  container.releaseChecker.checkAndNotify(notify = true)
                  true
                }
            succeeded = result == true
          } catch (_: Exception) {
            succeeded = false
          } finally {
            jobFinished(params, !succeeded)
          }
        }
    return true
  }

  override fun onStopJob(params: JobParameters): Boolean {
    activeJob?.cancel()
    activeJob = null
    return true
  }

  companion object {
    private const val JOB_ID = 7401
    private const val INTERVAL_MS = 15L * 60L * 1000L
    private const val FLEX_MS = 5L * 60L * 1000L

    fun schedule(context: Context, forceReschedule: Boolean = false) {
      val appCtx = context.applicationContext
      ReleaseCheckReceiver.schedule(appCtx)
      val scheduler = appCtx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
      val existing = scheduler.getPendingJob(JOB_ID)
      if (!forceReschedule && existing != null && existing.isPeriodic && existing.intervalMillis == INTERVAL_MS) {
        return
      }
      val component = ComponentName(appCtx, NewReleaseJobService::class.java)
      // Note: Do NOT call setBackoffCriteria() on periodic JobInfo — Android rejects that combination.
      val persistedInfo =
          runCatching {
            JobInfo.Builder(JOB_ID, component)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(INTERVAL_MS, FLEX_MS)
                .setPersisted(true)
                .build()
          }.getOrNull()
      val scheduled =
          persistedInfo != null &&
              runCatching { scheduler.schedule(persistedInfo) == JobScheduler.RESULT_SUCCESS }.getOrDefault(false)
      if (!scheduled) {
        val fallbackInfo =
            runCatching {
              JobInfo.Builder(JOB_ID, component)
                  .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                  .setPeriodic(INTERVAL_MS, FLEX_MS)
                  .build()
            }.getOrNull()
        if (fallbackInfo != null) {
          runCatching { scheduler.schedule(fallbackInfo) }
        }
      }
    }
  }
}
