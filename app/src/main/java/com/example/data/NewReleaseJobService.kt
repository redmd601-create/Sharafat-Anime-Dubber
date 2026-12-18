package com.example.data

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.example.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Periodically polls the website for newly uploaded anime or episodes while the app is closed and
 * posts an immediate lightweight notification with the anime title.
 */
class NewReleaseJobService : JobService() {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  @Volatile private var activeJob: Job? = null

  override fun onStartJob(params: JobParameters): Boolean {
    activeJob?.cancel()
    activeJob =
        scope.launch {
          try {
            val container = AppContainer.get(applicationContext)
            container.preferences.warmUp()
            container.releaseChecker.checkAndNotify(notify = true)
          } catch (_: Exception) {
            // Silently skip transient network errors; next scheduled window will retry.
          } finally {
            jobFinished(params, false)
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

    fun schedule(context: Context) {
      val appCtx = context.applicationContext
      val scheduler = appCtx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
      if (scheduler.getPendingJob(JOB_ID) != null) return
      val component = ComponentName(appCtx, NewReleaseJobService::class.java)
      val persistedInfo =
          JobInfo.Builder(JOB_ID, component)
              .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
              .setPeriodic(INTERVAL_MS, FLEX_MS)
              .setPersisted(true)
              .setBackoffCriteria(5L * 60L * 1000L, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
              .build()
      val scheduled = runCatching { scheduler.schedule(persistedInfo) == JobScheduler.RESULT_SUCCESS }.getOrDefault(false)
      if (!scheduled) {
        val fallbackInfo =
            JobInfo.Builder(JOB_ID, component)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(INTERVAL_MS, FLEX_MS)
                .setBackoffCriteria(5L * 60L * 1000L, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                .build()
        runCatching { scheduler.schedule(fallbackInfo) }
      }
    }
  }
}
