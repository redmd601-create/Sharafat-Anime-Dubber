package com.example

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.size.Precision
import com.example.data.AnimeRepository
import com.example.data.NewReleaseChecker
import com.example.data.NotificationHelper
import com.example.data.download.EpisodeDownloadManager
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.network.AdBlockDetector
import com.example.data.network.ConnectivityObserver
import com.example.data.network.NetworkClient
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

class AppContainer private constructor(context: Context) {
  val appContext: Context = context.applicationContext

  private val _unauthorizedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
  val unauthorizedEvents: SharedFlow<Unit> = _unauthorizedEvents.asSharedFlow()

  val preferences = AppPreferences(appContext)
  val database = AppDatabase.build(appContext)
  val connectivity = ConnectivityObserver(appContext)
  val adBlockDetector = AdBlockDetector(appContext)
  val notifications = NotificationHelper(appContext)
  val network = NetworkClient(preferences) { _unauthorizedEvents.tryEmit(Unit) }
  val repository = AnimeRepository(appContext, network, database.apiCacheDao(), preferences)
  val downloads =
      EpisodeDownloadManager(
          context = appContext,
          dao = database.downloadDao(),
          network = network,
          preferences = preferences,
          connectivity = connectivity,
          notifications = notifications,
      )

  private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  val imageLoader: ImageLoader = buildImageLoader()
  val releaseChecker = NewReleaseChecker(repository, preferences, notifications)

  init {
    Coil.setImageLoader(imageLoader)
  }

  private fun buildImageLoader(): ImageLoader {
    // Clean up legacy cache folder in the background so cold start never touches disk on main thread.
    ioScope.launch { runCatching { File(appContext.cacheDir, "anime_img_cache").deleteRecursively() } }
    return ImageLoader.Builder(appContext)
        .okHttpClient(network.imageClient)
        .allowHardware(true)
        .allowRgb565(false)
        .bitmapFactoryMaxParallelism(4)
        .precision(Precision.INEXACT)
        .crossfade(false)
        .memoryCache {
          MemoryCache.Builder(appContext)
              .maxSizePercent(0.20) // Balanced for 3-4 GB RAM phones.
              .build()
        }
        .diskCache {
          DiskCache.Builder()
              .directory(File(appContext.cacheDir, "anime_img_cache_v2"))
              .maxSizeBytes(100L * 1024L * 1024L)
              .build()
        }
        .respectCacheHeaders(false)
        .build()
  }

  companion object {
    @Volatile private var instance: AppContainer? = null

    fun get(context: Context): AppContainer =
        instance ?: synchronized(this) { instance ?: AppContainer(context).also { instance = it } }
  }
}

@Suppress("UNCHECKED_CAST")
inline fun <T : ViewModel> viewModelFactory(crossinline creator: () -> T): ViewModelProvider.Factory =
    object : ViewModelProvider.Factory {
      override fun <VM : ViewModel> create(modelClass: Class<VM>): VM = creator() as VM
    }
