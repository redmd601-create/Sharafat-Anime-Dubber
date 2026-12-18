package com.example

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.AnimeRepository
import com.example.data.NotificationHelper
import com.example.data.download.EpisodeDownloadManager
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.network.BrowserCheckSolver
import com.example.data.network.ConnectivityObserver
import com.example.data.network.NetworkClient
import java.io.File
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import okhttp3.OkHttpClient

class AppContainer private constructor(context: Context) {
  val appContext: Context = context.applicationContext

  private val _unauthorizedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
  val unauthorizedEvents: SharedFlow<Unit> = _unauthorizedEvents.asSharedFlow()

  val preferences = AppPreferences(appContext)
  val database = AppDatabase.build(appContext)
  val connectivity = ConnectivityObserver(appContext)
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

  init {
    configureCoil()
  }

  private fun configureCoil() {
    // Share any already-solved __test cookie with image fetches so posters load cleanly on free hosts.
    val imageOkHttp =
        OkHttpClient.Builder()
            .addInterceptor { chain ->
              val req = chain.request()
              val origin = BrowserCheckSolver.originOf(req.url.toString())
              val cookie = preferences.cachedCookie(origin)
              val updated =
                  if (!cookie.isNullOrBlank() && req.header("Cookie") == null) {
                    req.newBuilder().header("Cookie", cookie).build()
                  } else req
              chain.proceed(updated)
            }
            .build()

    val loader =
        ImageLoader.Builder(appContext)
            .okHttpClient(imageOkHttp)
            .memoryCache {
              MemoryCache.Builder(appContext)
                  .maxSizePercent(0.18) // Gentle on 3-4 GB RAM phones.
                  .build()
            }
            .diskCache {
              DiskCache.Builder()
                  .directory(File(appContext.cacheDir, "anime_img_cache"))
                  .maxSizeBytes(80L * 1024L * 1024L)
                  .build()
            }
            .respectCacheHeaders(false)
            .build()
    Coil.setImageLoader(loader)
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
