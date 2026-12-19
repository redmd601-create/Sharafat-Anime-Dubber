package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.data.NewReleaseJobService
import com.example.data.NotificationHelper
import com.example.data.ReleaseCheckReceiver
import com.example.ui.DeepLinkTarget
import com.example.ui.MainApp
import com.example.viewmodel.AppViewModel
import kotlinx.coroutines.flow.MutableSharedFlow

class MainActivity : ComponentActivity() {
  private val container: AppContainer by lazy { AppContainer.get(applicationContext) }
  private val appViewModel: AppViewModel by viewModels { viewModelFactory { AppViewModel(container) } }
  private val deepLinks = MutableSharedFlow<DeepLinkTarget>(replay = 1, extraBufferCapacity = 4)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
        statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
    )
    handleIntent(intent)
    AppContainer.get(applicationContext) // Ensure Coil imageLoader and preferences are wired before rendering.
    NewReleaseJobService.schedule(applicationContext)
    ReleaseCheckReceiver.schedule(applicationContext)
    setContent {
      MainApp(
          container = container,
          appViewModel = appViewModel,
          deepLinks = deepLinks,
      )
    }
  }

  override fun onResume() {
    super.onResume()
    appViewModel.onAppResumed()
  }

  override fun onStop() {
    super.onStop()
    NewReleaseJobService.schedule(applicationContext)
    ReleaseCheckReceiver.schedule(applicationContext)
    appViewModel.onAppBackgrounded()
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    handleIntent(intent)
  }

  private fun handleIntent(intent: Intent?) {
    if (intent == null) return
    val episodeId = intent.getIntExtra(NotificationHelper.EXTRA_EPISODE_ID, -1)
    val animeId = intent.getIntExtra(NotificationHelper.EXTRA_ANIME_ID, -1)
    if (episodeId > 0) {
      deepLinks.tryEmit(DeepLinkTarget.Episode(episodeId))
      intent.removeExtra(NotificationHelper.EXTRA_EPISODE_ID)
    } else if (animeId > 0) {
      deepLinks.tryEmit(DeepLinkTarget.Anime(animeId))
      intent.removeExtra(NotificationHelper.EXTRA_ANIME_ID)
    } else if (intent.getBooleanExtra(NotificationHelper.EXTRA_OPEN_DOWNLOADS, false)) {
      deepLinks.tryEmit(DeepLinkTarget.Downloads)
      intent.removeExtra(NotificationHelper.EXTRA_OPEN_DOWNLOADS)
    }
  }
}
