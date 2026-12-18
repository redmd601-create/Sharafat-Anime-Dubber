package com.example.data.download

import android.content.Context
import android.graphics.BitmapFactory
import coil.Coil
import coil.annotation.ExperimentalCoilApi
import com.example.AppConfig
import com.example.data.NotificationHelper
import com.example.data.local.AppPreferences
import com.example.data.local.DownloadDao
import com.example.data.local.DownloadEntity
import com.example.data.network.ConnectivityObserver
import com.example.data.network.NetworkClient
import com.example.model.DownloadRecord
import com.example.model.DownloadStatus
import com.example.ui.ads.AdUrlPolicy
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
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
  private val pausedIds = ConcurrentHashMap.newKeySet<Int>()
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
      if (connectivity.currentState().isOnline) {
        scope.launch { repairMissingImages() }
      }
    }

    // Automatically resume queue when connectivity / Wi-Fi-only settings allow it.
    scope.launch {
      combine(connectivity.state, preferences.wifiOnlyFlow) { net, wifiOnly -> net to wifiOnly }
          .collect { (net, wifiOnly) ->
            if (net.isOnline) {
              scope.launch { repairMissingImages() }
              if (!wifiOnly || net.isWifi) {
                kickQueue()
              }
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
    if (existing != null) {
      when (existing.status) {
        DownloadStatus.DONE.name,
        DownloadStatus.DOWNLOADING.name,
        DownloadStatus.QUEUED.name -> return false
        DownloadStatus.PAUSED.name -> {
          resumeDownload(req.episodeId)
          return false
        }
      }
    }
    if (!preferences.wasNotificationAsked() && !notifications.hasPermission()) {
      preferences.markNotificationAsked()
      _requestNotifPermission.tryEmit(Unit)
    }
    val ext = extractExtension(req.downloadUrl)
    val targetFile = File(downloadsDir, "${req.episodeId}.$ext")
    val partFile = File("${targetFile.absolutePath}.part")
    if (existing != null && existing.sourceUrl != req.downloadUrl) {
      runCatching { partFile.delete() }
    }
    val preservedBytes = if (existing?.sourceUrl == req.downloadUrl && partFile.exists()) partFile.length().coerceAtLeast(0L) else 0L
    val preservedTotal = if (preservedBytes > 0L) (existing?.totalBytes ?: 0L).coerceAtLeast(0L) else 0L
    val preservedPct = if (preservedBytes > 0L) computePct(preservedBytes, preservedTotal, existing?.progress ?: 0) else 0
    val resolvedPosterUrl = req.posterUrl.ifBlank { existing?.posterUrl.orEmpty() }
    val resolvedThumbUrl = req.thumbUrl.ifBlank { existing?.thumbUrl.orEmpty() }
    val (quickPosterPath, quickThumbPath) =
        withContext(Dispatchers.IO) {
          copyCachedImagesIfPresent(
              episodeId = req.episodeId,
              animeId = req.animeId,
              posterUrl = resolvedPosterUrl,
              thumbUrl = resolvedThumbUrl,
              existingPoster = existing?.animePosterLocal.orEmpty(),
              existingThumb = existing?.thumbLocal.orEmpty(),
          )
        }
    val entity =
        DownloadEntity(
            episodeId = req.episodeId,
            animeId = req.animeId,
            animeTitle = req.animeTitle,
            animePosterLocal = quickPosterPath,
            thumbLocal = quickThumbPath,
            posterUrl = resolvedPosterUrl,
            thumbUrl = resolvedThumbUrl,
            seasonLabel = req.seasonLabel,
            number = req.number,
            title = req.title,
            durationSec = req.durationSec,
            filePath = targetFile.absolutePath,
            sourceUrl = req.downloadUrl,
            sizeBytes = preservedBytes,
            totalBytes = preservedTotal,
            status = DownloadStatus.QUEUED.name,
            progress = preservedPct,
            errorMessage = "",
            createdAt = System.currentTimeMillis(),
        )
    cancelledIds.remove(req.episodeId)
    pausedIds.remove(req.episodeId)
    dao.upsert(entity)
    if (quickPosterPath.isNotEmpty()) {
      dao.backfillAnimePoster(req.animeId, quickPosterPath)
    }
    // Persist poster & thumbnail in private filesDir so clearing cache never removes them.
    if (quickPosterPath.isEmpty() || quickThumbPath.isEmpty()) {
      scope.launch { cacheEpisodeImages(req.episodeId, req.animeId, resolvedPosterUrl, resolvedThumbUrl) }
    }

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

  fun pauseDownload(episodeId: Int) {
    scope.launch {
      pausedIds.add(episodeId)
      cancelledIds.remove(episodeId)
      activeCalls.remove(episodeId)?.cancel()
      notifications.cancelDownloadProgress(episodeId)
      dao.pauseIfActive(episodeId)
      if (activeEpisodeId == episodeId) {
        activeJob?.cancel()
      }
      kickQueue()
    }
  }

  fun resumeDownload(episodeId: Int) {
    scope.launch {
      if (activeEpisodeId == episodeId) {
        activeJob?.join()
      }
      val existing = dao.getByEpisode(episodeId) ?: return@launch
      if (existing.status != DownloadStatus.PAUSED.name) return@launch
      pausedIds.remove(episodeId)
      cancelledIds.remove(episodeId)
      dao.resumePaused(episodeId)
      val net = connectivity.currentState()
      if (net.isOnline && preferences.isWifiOnly() && !net.isWifi) {
        _events.tryEmit("Queued — waiting for Wi-Fi (change in Settings).")
      }
      kickQueue()
    }
  }

  fun cancelDownload(episodeId: Int) {
    scope.launch {
      pausedIds.remove(episodeId)
      cancelledIds.add(episodeId)
      activeCalls.remove(episodeId)?.cancel()
      notifications.cancelDownloadProgress(episodeId)
      if (activeEpisodeId == episodeId) {
        activeJob?.cancel()
        activeJob?.join()
      }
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

  fun retryDownload(episodeId: Int) {
    scope.launch {
      dao.getByEpisode(episodeId) ?: return@launch
      pausedIds.remove(episodeId)
      cancelledIds.remove(episodeId)
      dao.requeueKeepingProgress(episodeId)
      val net = connectivity.currentState()
      if (net.isOnline && preferences.isWifiOnly() && !net.isWifi) {
        _events.tryEmit("Queued — waiting for Wi-Fi (change in Settings).")
      }
      kickQueue()
    }
  }

  fun deleteDownload(episodeId: Int) {
    scope.launch {
      pausedIds.remove(episodeId)
      cancelledIds.add(episodeId)
      activeCalls.remove(episodeId)?.cancel()
      notifications.cancelDownloadProgress(episodeId)
      if (activeEpisodeId == episodeId) {
        activeJob?.cancel()
        activeJob?.join()
      }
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
      pausedIds.clear()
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
          if (pausedIds.contains(next.episodeId)) {
            dao.pauseIfActive(next.episodeId)
            continue
          }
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

        var existingBytes = if (partFile.exists()) partFile.length().coerceAtLeast(0L) else 0L
        var currentTotal = item.totalBytes.coerceAtLeast(0L)

        if (pausedIds.contains(item.episodeId)) {
          persistPaused(item.episodeId, partFile, currentTotal)
          return@withContext
        }
        if (cancelledIds.contains(item.episodeId)) {
          runCatching { partFile.delete() }
          return@withContext
        }

        val initialPct = computePct(existingBytes, currentTotal, fallback = if (existingBytes > 0L) item.progress else 0)
        dao.updateState(item.episodeId, DownloadStatus.DOWNLOADING.name, initialPct, "")
        notifications.notifyDownloadProgress(item.episodeId, item.animeTitle, item.number, initialPct, existingBytes, currentTotal)

        // Ensure permanent poster & thumbnail are downloaded alongside the video if still missing.
        val imageJob =
            scope.launch {
              val posterMissing = item.animePosterLocal.isBlank() || !isValidImageFile(File(item.animePosterLocal))
              val thumbMissing = item.thumbLocal.isBlank() || !isValidImageFile(File(item.thumbLocal))
              if (posterMissing || thumbMissing) {
                cacheEpisodeImages(item.episodeId, item.animeId, item.posterUrl, item.thumbUrl)
              }
            }

        try {
          val resolved = network.resolveDownloadUrl(item.sourceUrl)
          if (pausedIds.contains(item.episodeId)) {
            persistPaused(item.episodeId, partFile, currentTotal)
            return@withContext
          }
          if (cancelledIds.contains(item.episodeId)) {
            runCatching { partFile.delete() }
            return@withContext
          }

          fun openCall(rangeStart: Long): Call {
            val reqBuilder =
                Request.Builder()
                    .url(resolved.url)
                    .get()
                    .header("User-Agent", AppConfig.USER_AGENT)
            if (!resolved.cookie.isNullOrBlank()) {
              reqBuilder.header("Cookie", resolved.cookie)
            }
            if (rangeStart > 0L) {
              reqBuilder.header("Range", "bytes=$rangeStart-")
            }
            val call = network.downloadClient.newCall(reqBuilder.build())
            activeCalls[item.episodeId] = call
            return call
          }

          var response = openCall(existingBytes).execute()
          if (response.code == 416 && existingBytes > 0L) {
            response.close()
            runCatching { partFile.delete() }
            existingBytes = 0L
            response = openCall(0L).execute()
          }

          response.use { resp ->
            if (!resp.isSuccessful && resp.code != 206) {
              throw IllegalStateException("HTTP ${resp.code}")
            }
            val body = resp.body ?: throw IllegalStateException("Empty download body")
            val append: Boolean
            val totalBytes: Long
            var downloaded: Long
            if (existingBytes > 0L && resp.code == 206) {
              append = true
              downloaded = existingBytes
              val fromHeader = parseContentRangeTotal(resp.header("Content-Range"))
              totalBytes =
                  when {
                    fromHeader > 0L -> fromHeader
                    body.contentLength() > 0L -> existingBytes + body.contentLength()
                    currentTotal > 0L -> currentTotal
                    else -> -1L
                  }
            } else {
              append = false
              downloaded = 0L
              totalBytes = body.contentLength()
            }
            currentTotal = totalBytes.coerceAtLeast(0L)

            val startPct = computePct(downloaded, currentTotal, fallback = 0)
            var lastProgress = startPct
            var lastEmitTime = System.currentTimeMillis()
            var lastEmitBytes = downloaded
            if (currentTotal > 0L || downloaded > 0L) {
              dao.updateProgress(item.episodeId, startPct, downloaded, currentTotal)
              notifications.notifyDownloadProgress(item.episodeId, item.animeTitle, item.number, startPct, downloaded, currentTotal)
            }

            body.byteStream().use { input ->
              FileOutputStream(partFile, append).use { output ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                  if (pausedIds.contains(item.episodeId)) {
                    output.flush()
                    throw CancellationException("Paused by user")
                  }
                  if (cancelledIds.contains(item.episodeId)) {
                    throw CancellationException("Cancelled by user")
                  }
                  val read = input.read(buffer)
                  if (read == -1) break
                  output.write(buffer, 0, read)
                  downloaded += read
                  val pct = computePct(downloaded, currentTotal, fallback = 0)
                  val now = System.currentTimeMillis()
                  val elapsed = now - lastEmitTime
                  val shouldEmit =
                      (pct != lastProgress && elapsed >= 600L) ||
                          (currentTotal > 0L && downloaded - lastEmitBytes >= 256 * 1024 && elapsed >= 800L) ||
                          (currentTotal <= 0L && elapsed >= 1000L)
                  if (shouldEmit) {
                    lastProgress = pct
                    lastEmitTime = now
                    lastEmitBytes = downloaded
                    dao.updateProgress(item.episodeId, pct, downloaded, currentTotal)
                    notifications.notifyDownloadProgress(
                        item.episodeId,
                        item.animeTitle,
                        item.number,
                        pct,
                        downloaded,
                        currentTotal,
                    )
                  }
                }
                output.flush()
              }
            }
          }

          if (pausedIds.contains(item.episodeId)) {
            persistPaused(item.episodeId, partFile, currentTotal)
            return@withContext
          }
          if (cancelledIds.contains(item.episodeId)) {
            runCatching { partFile.delete() }
            return@withContext
          }

          val finalSize = partFile.length()
          if (!partFile.exists() || finalSize <= 0L) {
            runCatching { partFile.delete() }
            throw IllegalStateException("Downloaded file is empty")
          }

          // Guard against free-host HTML error pages disguised as tiny video files (< 50 KB).
          if (finalSize < 50 * 1024 && looksLikeHtml(partFile)) {
            runCatching { partFile.delete() }
            throw IllegalStateException("Host returned a web page instead of the video")
          }

          if (targetFile.exists()) targetFile.delete()
          if (!partFile.renameTo(targetFile)) {
            partFile.copyTo(targetFile, overwrite = true)
            partFile.delete()
          }

          // Give the lightweight artwork download a moment to finish before marking DONE.
          runCatching { withTimeoutOrNull(4_000L) { imageJob.join() } }
          dao.markDone(item.episodeId, targetFile.length())
          notifications.notifyDownloadComplete(item.episodeId, item.animeTitle, item.number)
        } catch (e: CancellationException) {
          when {
            pausedIds.contains(item.episodeId) -> persistPaused(item.episodeId, partFile, currentTotal)
            cancelledIds.contains(item.episodeId) -> runCatching { partFile.delete() }
          }
          throw e
        } catch (e: Exception) {
          if (pausedIds.contains(item.episodeId)) {
            persistPaused(item.episodeId, partFile, currentTotal)
            return@withContext
          }
          if (cancelledIds.contains(item.episodeId)) {
            runCatching { partFile.delete() }
            return@withContext
          }
          val msg = e.message?.take(120) ?: "Download failed"
          val savedBytes = if (partFile.exists()) partFile.length().coerceAtLeast(0L) else 0L
          val pct = computePct(savedBytes, currentTotal, fallback = 0)
          withContext(NonCancellable) {
            dao.updateProgress(item.episodeId, pct, savedBytes, currentTotal)
            dao.updateState(item.episodeId, DownloadStatus.ERROR.name, pct, msg)
          }
          notifications.notifyDownloadError(item.episodeId, item.animeTitle, item.number, msg)
        } finally {
          activeCalls.remove(item.episodeId)
          notifications.cancelDownloadProgress(item.episodeId)
        }
      }

  private suspend fun persistPaused(episodeId: Int, partFile: File, knownTotal: Long) {
    withContext(NonCancellable) {
      val bytes = if (partFile.exists()) partFile.length().coerceAtLeast(0L) else 0L
      val total = knownTotal.coerceAtLeast(0L)
      val pct = computePct(bytes, total, fallback = 0)
      dao.markPaused(episodeId, pct, bytes, total)
    }
  }

  private fun computePct(downloaded: Long, total: Long, fallback: Int): Int {
    return if (total > 0L) ((downloaded.coerceAtLeast(0L) * 100L) / total).toInt().coerceIn(0, 99)
    else fallback.coerceIn(0, 99)
  }

  private fun parseContentRangeTotal(header: String?): Long {
    if (header.isNullOrBlank()) return -1L
    val slash = header.lastIndexOf('/')
    if (slash < 0 || slash + 1 >= header.length) return -1L
    val raw = header.substring(slash + 1).trim()
    if (raw == "*") return -1L
    return raw.toLongOrNull()?.takeIf { it > 0L } ?: -1L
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

  private val imageRepairLock = Mutex()

  private suspend fun repairMissingImages() =
      withContext(Dispatchers.IO) {
        if (!imageRepairLock.tryLock()) return@withContext
        try {
          val all = dao.getAll()
          for (item in all) {
            val posterOk = item.animePosterLocal.isNotBlank() && isValidImageFile(File(item.animePosterLocal))
            val thumbOk = item.thumbLocal.isNotBlank() && isValidImageFile(File(item.thumbLocal))
            if (!posterOk || !thumbOk) {
              cacheEpisodeImages(item.episodeId, item.animeId, item.posterUrl, item.thumbUrl)
            }
          }
        } finally {
          imageRepairLock.unlock()
        }
      }

  private fun copyCachedImagesIfPresent(
      episodeId: Int,
      animeId: Int,
      posterUrl: String,
      thumbUrl: String,
      existingPoster: String,
      existingThumb: String,
  ): Pair<String, String> {
    ensureDirs()
    val posterFile = File(imagesDir, "poster_$animeId.jpg")
    val thumbFile = File(imagesDir, "thumb_$episodeId.jpg")

    var posterPath =
        when {
          isValidImageFile(posterFile) -> posterFile.absolutePath
          existingPoster.isNotBlank() && isValidImageFile(File(existingPoster)) -> existingPoster
          posterUrl.isNotBlank() && copyFromCoilDiskCache(posterUrl, posterFile) -> posterFile.absolutePath
          else -> ""
        }
    var thumbPath =
        when {
          isValidImageFile(thumbFile) -> thumbFile.absolutePath
          existingThumb.isNotBlank() && isValidImageFile(File(existingThumb)) -> existingThumb
          thumbUrl.isNotBlank() && copyFromCoilDiskCache(thumbUrl, thumbFile) -> thumbFile.absolutePath
          thumbUrl.isNotBlank() && thumbUrl == posterUrl && posterPath.isNotEmpty() && copyFileAtomically(File(posterPath), thumbFile) ->
              thumbFile.absolutePath
          else -> ""
        }
    if (posterPath.isEmpty() && thumbPath.isNotEmpty() && posterUrl == thumbUrl && copyFileAtomically(File(thumbPath), posterFile)) {
      posterPath = posterFile.absolutePath
    }
    return posterPath to thumbPath
  }

  private suspend fun cacheEpisodeImages(episodeId: Int, animeId: Int, posterUrl: String, thumbUrl: String) =
      withContext(Dispatchers.IO) {
        ensureDirs()
        val posterFile = File(imagesDir, "poster_$animeId.jpg")
        val thumbFile = File(imagesDir, "thumb_$episodeId.jpg")
        var posterPath = if (isValidImageFile(posterFile)) posterFile.absolutePath else ""
        var thumbPath = if (isValidImageFile(thumbFile)) thumbFile.absolutePath else ""

        if (posterPath.isEmpty() && posterUrl.isNotBlank()) {
          if (copyFromCoilDiskCache(posterUrl, posterFile) || downloadImageAtomically(posterUrl, posterFile)) {
            posterPath = posterFile.absolutePath
          }
        }
        if (thumbPath.isEmpty() && thumbUrl.isNotBlank()) {
          val copiedSame = thumbUrl == posterUrl && posterPath.isNotEmpty() && copyFileAtomically(File(posterPath), thumbFile)
          if (copiedSame || copyFromCoilDiskCache(thumbUrl, thumbFile) || downloadImageAtomically(thumbUrl, thumbFile)) {
            thumbPath = thumbFile.absolutePath
          }
        }
        // Fallback: if the episode thumbnail failed to fetch, copy the anime poster so Downloads stays visually complete.
        if (thumbPath.isEmpty() && posterPath.isNotEmpty() && copyFileAtomically(File(posterPath), thumbFile)) {
          thumbPath = thumbFile.absolutePath
        }
        if (posterPath.isNotEmpty() || thumbPath.isNotEmpty()) {
          if (dao.getByEpisode(episodeId) != null) {
            dao.updateImages(episodeId, posterPath, thumbPath)
          }
          if (posterPath.isNotEmpty()) {
            dao.backfillAnimePoster(animeId, posterPath)
          }
        }
      }

  @OptIn(ExperimentalCoilApi::class)
  private fun copyFromCoilDiskCache(url: String, dest: File): Boolean {
    val resolved = AppConfig.resolveMediaUrl(url)
    if (resolved.isBlank()) return false
    return runCatching {
      val snapshot = Coil.imageLoader(appContext).diskCache?.openSnapshot(resolved) ?: return@runCatching false
      snapshot.use { snap -> copyFileAtomically(snap.data.toFile(), dest) }
    }.getOrDefault(false)
  }

  private suspend fun downloadImageAtomically(url: String, dest: File): Boolean {
    val resolved = AppConfig.resolveMediaUrl(url)
    val safeUrl = AdUrlPolicy.sanitizeExternalHttpUrl(resolved) ?: return false
    repeat(2) { attempt ->
      val tmp = File(dest.parentFile ?: imagesDir, "${dest.name}.tmp")
      val ok =
          try {
            val req = Request.Builder().url(safeUrl).get().build()
            network.imageClient.newCall(req).execute().use { resp ->
              if (!resp.isSuccessful) return@use false
              val body = resp.body ?: return@use false
              FileOutputStream(tmp).use { out ->
                body.byteStream().copyTo(out)
                out.flush()
              }
              if (!tmp.exists() || tmp.length() <= 16L || looksLikeHtml(tmp) || !isValidImageFile(tmp)) {
                false
              } else {
                replaceFileAtomically(tmp, dest)
              }
            }
          } catch (_: Exception) {
            false
          } finally {
            if (tmp.exists()) runCatching { tmp.delete() }
          }
      if (ok) return true
      if (attempt == 0) delay(700L)
    }
    return false
  }

  private fun copyFileAtomically(src: File, dest: File): Boolean {
    if (!src.exists() || src.length() <= 16L) return false
    val tmp = File(dest.parentFile ?: imagesDir, "${dest.name}.tmp")
    return try {
      src.inputStream().use { input ->
        FileOutputStream(tmp).use { out ->
          input.copyTo(out)
          out.flush()
        }
      }
      if (isValidImageFile(tmp)) replaceFileAtomically(tmp, dest) else false
    } catch (_: Exception) {
      false
    } finally {
      if (tmp.exists()) runCatching { tmp.delete() }
    }
  }

  private fun replaceFileAtomically(tmp: File, dest: File): Boolean {
    if (dest.exists()) dest.delete()
    if (tmp.renameTo(dest)) return isValidImageFile(dest)
    return try {
      tmp.copyTo(dest, overwrite = true)
      tmp.delete()
      isValidImageFile(dest)
    } catch (_: Exception) {
      runCatching { dest.delete() }
      false
    }
  }

  private fun isValidImageFile(file: File): Boolean {
    if (!file.exists() || file.length() <= 16L) return false
    return runCatching {
      val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeFile(file.absolutePath, opts)
      opts.outWidth > 0 && opts.outHeight > 0
    }.getOrDefault(false)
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
