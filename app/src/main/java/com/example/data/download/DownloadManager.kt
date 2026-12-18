package com.example.data.download

import android.content.Context
import com.example.AppConfig
import com.example.data.NotificationHelper
import com.example.data.local.AppPreferences
import com.example.data.local.DownloadDao
import com.example.data.local.DownloadEntity
import com.example.data.network.ConnectivityObserver
import com.example.data.network.NetworkClient
import com.example.model.DownloadRecord
import com.example.model.DownloadStatus
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request

data class DownloadEnqueueRequest(
    val episodeId: Int,
    val animeId: Int,
    val animeTitle: String,
    val posterUrl: String,
    val thumbUrl: String,
    val seasonLabel: String,
    val number: Int,
    val title: String,
    val durationSec: Int,
    val downloadUrl: String,
)

/**
 * Private app-storage download manager (`filesDir/downloads/`). Files are never indexed by the
 * system gallery or file manager. Supports 1 active download at a time, Wi-Fi-only gating,
 * InfinityFree browser-check cookie probing, HTML-error validation, and queue recovery on launch.
 */
class EpisodeDownloadManager(
    context: Context,
    private val dao: DownloadDao,
    private val network: NetworkClient,
    private val preferences: AppPreferences,
    private val connectivity: ConnectivityObserver,
    private val notifications: NotificationHelper,
) {
  private val appContext = context.applicationContext
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val queueMutex = Mutex()
  private val workerRunning = AtomicBoolean(false)
  private val activeCalls = ConcurrentHashMap<Int, Call>()
  private val cancelledIds = ConcurrentHashMap.newKeySet<Int>()
  @Volatile private var activeJob: Job? = null
  @Volatile private var activeEpisodeId: Int? = null

  private val downloadsDir: File = File(appContext.filesDir, "downloads")
  private val imagesDir: File = File(downloadsDir, "img")

  private fun ensureDirs() {
    if (!downloadsDir.exists()) downloadsDir.mkdirs()
    val nomedia = File(downloadsDir, ".nomedia")
    if (!nomedia.exists()) runCatching { nomedia.createNewFile() }
    if (!imagesDir.exists()) imagesDir.mkdirs()
  }

  private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
  val events: SharedFlow<String> = _events.asSharedFlow()

  private val _requestNotifPermission = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
  val requestNotifPermission: SharedFlow<Unit> = _requestNotifPermission.asSharedFlow()

  val downloads: StateFlow<List<DownloadRecord>> =
      dao.observeAll()
          .map { list -> list.map { it.toModel() } }
          .stateIn(scope, SharingStarted.Eagerly, emptyList())

  val downloadsByEpisode: StateFlow<Map<Int, DownloadRecord>> =
      downloads
          .map { list -> list.associateBy { it.episodeId } }
          .stateIn(scope, SharingStarted.Eagerly, emptyMap())

  val totalStorageBytes: StateFlow<Long> =
      downloads
          .map { list ->
            list.sumOf { rec -> if (rec.status == DownloadStatus.DONE) rec.sizeBytes else 0L }
          }
          .stateIn(scope, SharingStarted.Eagerly, 0L)

  init {
    scope.launch {
      ensureDirs()
      // Recover any downloads interrupted when the app process was killed.
      dao.resetDownloadingToQueued()
      // Verify completed files still exist on disk.
      val all = dao.getAll()
      for (item in all) {
        if (item.status == DownloadStatus.DONE.name) {
          val f = File(item.filePath)
          if (!f.exists() || f.length() <= 0L) {
            dao.updateState(item.episodeId, DownloadStatus.ERROR.name, 0, "File missing")
          }
        }
      }
      kickQueue()
    }

    // Automatically resume queue when connectivity / Wi-Fi-only settings allow it.
    scope.launch {
      combine(connectivity.state, preferences.wifiOnlyFlow) { net, wifiOnly -> net to wifiOnly }
          .collect { (net, wifiOnly) ->
            if (net.isOnline && (!wifiOnly || net.isWifi)) {
              kickQueue()
            }
          }
    }
  }

  fun getLocalPlayableFile(episodeId: Int): File? {
    val rec = downloadsByEpisode.value[episodeId] ?: return null
    if (rec.status != DownloadStatus.DONE) return null
    val f = File(rec.filePath)
    return f.takeIf { it.exists() && it.length() > 0L }
  }

  suspend fun enqueueEpisode(req: DownloadEnqueueRequest): Boolean {
    if (req.downloadUrl.isBlank()) {
      _events.tryEmit("No download link available for Episode ${req.number}.")
      return false
    }
    val existing = dao.getByEpisode(req.episodeId)
    if (existing != null &&
        (existing.status == DownloadStatus.DONE.name ||
            existing.status == DownloadStatus.DOWNLOADING.name ||
            existing.status == DownloadStatus.QUEUED.name)
    ) {
      return false
    }
    if (!preferences.wasNotificationAsked() && !notifications.hasPermission()) {
      preferences.markNotificationAsked()
      _requestNotifPermission.tryEmit(Unit)
    }
    val ext = extractExtension(req.downloadUrl)
    val targetFile = File(downloadsDir, "${req.episodeId}.$ext")
    val entity =
        DownloadEntity(
            episodeId = req.episodeId,
            animeId = req.animeId,
            animeTitle = req.animeTitle,
            animePosterLocal = existing?.animePosterLocal.orEmpty(),
            thumbLocal = existing?.thumbLocal.orEmpty(),
            seasonLabel = req.seasonLabel,
            number = req.number,
            title = req.title,
            durationSec = req.durationSec,
            filePath = targetFile.absolutePath,
            sourceUrl = req.downloadUrl,
            sizeBytes = 0L,
            status = DownloadStatus.QUEUED.name,
            progress = 0,
            errorMessage = "",
            createdAt = System.currentTimeMillis(),
        )
    cancelledIds.remove(req.episodeId)
    dao.upsert(entity)
    // Cache poster & thumbnail in background for offline Downloads tab.
    scope.launch { cacheEpisodeImages(req.episodeId, req.animeId, req.posterUrl, req.thumbUrl) }

    val net = connectivity.currentState()
    if (net.isOnline && preferences.isWifiOnly() && !net.isWifi) {
      _events.tryEmit("Queued — waiting for Wi-Fi (change in Settings).")
    }
    kickQueue()
    return true
  }

  suspend fun enqueueSeason(requests: List<DownloadEnqueueRequest>): Int {
    var count = 0
    for (req in requests.sortedBy { it.number }) {
      if (enqueueEpisode(req)) count++
    }
    return count
  }

  fun cancelDownload(episodeId: Int) {
    scope.launch {
      cancelledIds.add(episodeId)
      activeCalls.remove(episodeId)?.cancel()
      notifications.cancelDownloadProgress(episodeId)
      if (activeEpisodeId == episodeId) {
        activeJob?.cancel()
      }
      val existing = dao.getByEpisode(episodeId)
      if (existing != null) {
        runCatching { File(existing.filePath).delete() }
        runCatching { File("${existing.filePath}.part").delete() }
        dao.deleteByEpisode(episodeId)
      }
      kickQueue()
    }
  }

  fun retryDownload(episodeId: Int) {
    scope.launch {
      val existing = dao.getByEpisode(episodeId) ?: return@launch
      cancelledIds.remove(episodeId)
      dao.updateState(episodeId, DownloadStatus.QUEUED.name, 0, "")
      val net = connectivity.currentState()
      if (net.isOnline && preferences.isWifiOnly() && !net.isWifi) {
        _events.tryEmit("Queued — waiting for Wi-Fi (change in Settings).")
      }
      kickQueue()
    }
  }

  fun deleteDownload(episodeId: Int) {
    scope.launch {
      cancelledIds.add(episodeId)
      activeCalls.remove(episodeId)?.cancel()
      notifications.cancelDownloadProgress(episodeId)
      val existing = dao.getByEpisode(episodeId)
      if (existing != null) {
        runCatching { File(existing.filePath).delete() }
        runCatching { File("${existing.filePath}.part").delete() }
        if (existing.thumbLocal.isNotBlank()) runCatching { File(existing.thumbLocal).delete() }
        dao.deleteByEpisode(episodeId)
        cleanupOrphanPoster(existing.animeId, existing.animePosterLocal)
      }
      kickQueue()
    }
  }

  fun deleteAllDownloads() {
    scope.launch {
      val all = dao.getAll()
      all.forEach {
        cancelledIds.add(it.episodeId)
        notifications.cancelDownloadProgress(it.episodeId)
      }
      activeCalls.values.forEach { it.cancel() }
      activeCalls.clear()
      activeJob?.cancel()
      downloadsDir.listFiles()?.forEach { file ->
        if (file.name != ".nomedia") {
          runCatching { file.deleteRecursively() }
        }
      }
      imagesDir.mkdirs()
      dao.deleteAll()
    }
  }

  private suspend fun cleanupOrphanPoster(animeId: Int, posterPath: String) {
    if (posterPath.isBlank()) return
    val remaining = dao.getAll().any { it.animeId == animeId }
    if (!remaining) runCatching { File(posterPath).delete() }
  }

  private fun kickQueue() {
    if (!workerRunning.compareAndSet(false, true)) return
    scope.launch {
      try {
        while (true) {
          val net = connectivity.currentState()
          if (!net.isOnline) break
          if (preferences.isWifiOnly() && !net.isWifi) break
          val next = queueMutex.withLock { dao.getNextQueued() } ?: break
          activeEpisodeId = next.episodeId
          val job = scope.launch { runSingleDownload(next) }
          activeJob = job
          job.join()
          activeEpisodeId = null
          activeJob = null
        }
      } finally {
        workerRunning.set(false)
        // Recheck in case an item was queued right as we exited.
        val net = connectivity.currentState()
        if (net.isOnline && (!preferences.isWifiOnly() || net.isWifi)) {
          val pending = runCatching { dao.getNextQueued() }.getOrNull()
          if (pending != null) kickQueue()
        }
      }
    }
  }

  private suspend fun runSingleDownload(item: DownloadEntity) =
      withContext(Dispatchers.IO) {
        ensureDirs()
        val targetFile = File(item.filePath)
        val partFile = File("${item.filePath}.part")
        targetFile.parentFile?.mkdirs()
        if (partFile.exists()) partFile.delete()

        dao.updateState(item.episodeId, DownloadStatus.DOWNLOADING.name, 0, "")
        notifications.notifyDownloadProgress(item.episodeId, item.animeTitle, item.number, 0, 0L, 0L)

        try {
          val resolved = network.resolveDownloadUrl(item.sourceUrl)
          val reqBuilder =
              Request.Builder()
                  .url(resolved.url)
                  .get()
                  .header("User-Agent", AppConfig.USER_AGENT)
          if (!resolved.cookie.isNullOrBlank()) {
            reqBuilder.header("Cookie", resolved.cookie)
          }
          val call = network.downloadClient.newCall(reqBuilder.build())
          activeCalls[item.episodeId] = call

          call.execute().use { resp ->
            if (!resp.isSuccessful) {
              throw IllegalStateException("HTTP ${resp.code}")
            }
            val body = resp.body ?: throw IllegalStateException("Empty download body")
            val totalBytes = body.contentLength()
            var downloaded = 0L
            var lastProgress = -1
            var lastEmitTime = 0L
            var lastEmitBytes = 0L
            if (totalBytes > 0L) {
              lastProgress = 0
              lastEmitTime = System.currentTimeMillis()
              notifications.notifyDownloadProgress(item.episodeId, item.animeTitle, item.number, 0, 0L, totalBytes)
            }

            body.byteStream().use { input ->
              FileOutputStream(partFile).use { output ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                  if (cancelledIds.contains(item.episodeId)) {
                    throw CancellationException("Cancelled by user")
                  }
                  val read = input.read(buffer)
                  if (read == -1) break
                  output.write(buffer, 0, read)
                  downloaded += read
                  val pct =
                      if (totalBytes > 0L) ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 99)
                      else 0
                  val now = System.currentTimeMillis()
                  val elapsed = now - lastEmitTime
                  val shouldEmit =
                      (pct != lastProgress && elapsed >= 600L) ||
                          (totalBytes > 0L && downloaded - lastEmitBytes >= 256 * 1024 && elapsed >= 800L) ||
                          (totalBytes <= 0L && elapsed >= 1000L)
                  if (shouldEmit) {
                    lastProgress = pct
                    lastEmitTime = now
                    lastEmitBytes = downloaded
                    dao.updateProgress(item.episodeId, pct, downloaded)
                    notifications.notifyDownloadProgress(
                        item.episodeId,
                        item.animeTitle,
                        item.number,
                        pct,
                        downloaded,
                        totalBytes,
                    )
                  }
                }
                output.flush()
              }
            }
          }

          if (cancelledIds.contains(item.episodeId)) {
            partFile.delete()
            return@withContext
          }

          val finalSize = partFile.length()
          if (!partFile.exists() || finalSize <= 0L) {
            partFile.delete()
            throw IllegalStateException("Downloaded file is empty")
          }

          // Guard against free-host HTML error pages disguised as tiny video files (< 50 KB).
          if (finalSize < 50 * 1024 && looksLikeHtml(partFile)) {
            partFile.delete()
            throw IllegalStateException("Host returned a web page instead of the video")
          }

          if (targetFile.exists()) targetFile.delete()
          if (!partFile.renameTo(targetFile)) {
            partFile.copyTo(targetFile, overwrite = true)
            partFile.delete()
          }

          dao.markDone(item.episodeId, targetFile.length())
          notifications.notifyDownloadComplete(item.episodeId, item.animeTitle, item.number)
        } catch (e: CancellationException) {
          partFile.delete()
          throw e
        } catch (e: Exception) {
          partFile.delete()
          if (cancelledIds.contains(item.episodeId)) {
            return@withContext
          }
          val msg = e.message?.take(120) ?: "Download failed"
          dao.updateState(item.episodeId, DownloadStatus.ERROR.name, 0, msg)
          notifications.notifyDownloadError(item.episodeId, item.animeTitle, item.number, msg)
        } finally {
          activeCalls.remove(item.episodeId)
          notifications.cancelDownloadProgress(item.episodeId)
        }
      }

  private fun looksLikeHtml(file: File): Boolean {
    return try {
      val sample = file.inputStream().use { stream ->
        val buf = ByteArray(1024)
        val n = stream.read(buf)
        if (n <= 0) "" else String(buf, 0, n, Charsets.UTF_8)
      }.trimStart().lowercase()
      sample.startsWith("<!doctype") ||
          sample.startsWith("<html") ||
          sample.contains("<script") ||
          sample.contains("slowaes.decrypt")
    } catch (_: Exception) {
      false
    }
  }

  private suspend fun cacheEpisodeImages(episodeId: Int, animeId: Int, posterUrl: String, thumbUrl: String) {
    ensureDirs()
    val posterFile = File(imagesDir, "poster_$animeId.jpg")
    val thumbFile = File(imagesDir, "thumb_$episodeId.jpg")
    var posterPath = if (posterFile.exists() && posterFile.length() > 0L) posterFile.absolutePath else ""
    var thumbPath = if (thumbFile.exists() && thumbFile.length() > 0L) thumbFile.absolutePath else ""
    if (posterPath.isEmpty() && posterUrl.isNotBlank()) {
      if (downloadSmallFile(posterUrl, posterFile)) posterPath = posterFile.absolutePath
    }
    if (thumbPath.isEmpty() && thumbUrl.isNotBlank()) {
      if (downloadSmallFile(thumbUrl, thumbFile)) thumbPath = thumbFile.absolutePath
    }
    if (posterPath.isNotEmpty() || thumbPath.isNotEmpty()) {
      dao.updateImages(episodeId, posterPath, thumbPath)
    }
  }

  private fun downloadSmallFile(url: String, dest: File): Boolean {
    return try {
      val resolved = com.example.AppConfig.resolveMediaUrl(url)
      if (resolved.isBlank()) return false
      val req = Request.Builder().url(resolved).get().build()
      network.imageClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return false
        val body = resp.body ?: return false
        FileOutputStream(dest).use { out -> body.byteStream().copyTo(out) }
        dest.exists() && dest.length() > 0L
      }
    } catch (_: Exception) {
      false
    }
  }

  private fun extractExtension(url: String): String {
    val path = url.toHttpUrlOrNull()?.encodedPath.orEmpty()
    val seg = path.substringAfterLast('/')
    val ext = seg.substringAfterLast('.', "").lowercase()
    return when (ext) {
      "mp4", "mkv", "webm", "mov", "m4v" -> ext
      else -> "mp4"
    }
  }
}
