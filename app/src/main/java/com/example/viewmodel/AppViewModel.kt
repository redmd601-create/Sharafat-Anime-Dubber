package com.example.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.AppConfig
import com.example.AppContainer
import com.example.data.GuideLanguage
import com.example.data.PointTaskResult
import com.example.data.PremiumPlan
import com.example.data.PremiumPlans
import com.example.data.PremiumState
import com.example.data.ReleaseAlertState
import com.example.data.compareSemver
import com.example.data.download.DownloadEnqueueRequest
import com.example.data.network.AdBlockStatus
import com.example.data.network.ApiException
import com.example.data.network.HostBlockedException
import com.example.model.AnimeCard
import com.example.model.ContinueItem
import com.example.model.DownloadRecord
import com.example.model.DownloadStatus
import com.example.model.LatestItem
import com.example.model.NetworkState
import com.example.model.SiteConfig
import com.example.model.UpdateInfo
import com.example.model.UserProfile
import com.example.ui.ads.InterstitialAdRequest
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@Immutable
data class NewEpisodesBannerState(
    val count: Int,
    val firstItem: LatestItem,
)

@Immutable
data class AdChoiceRequest(
    val id: Long,
    val onWatchAd: () -> Unit,
)

class AppViewModel(private val container: AppContainer) : ViewModel() {
  private val repo = container.repository
  private val prefs = container.preferences
  private val dl = container.downloads

  val setupRequired: Boolean = AppConfig.isSetupRequired()

  val siteConfig: StateFlow<SiteConfig> =
      repo.siteConfigFlow.stateIn(viewModelScope, SharingStarted.Eagerly, SiteConfig())

  val user: StateFlow<UserProfile?> =
      repo.userFlow.stateIn(viewModelScope, SharingStarted.Eagerly, null)

  val networkState: StateFlow<NetworkState> = container.connectivity.state

  val wifiOnly: StateFlow<Boolean> =
      repo.wifiOnlyFlow.stateIn(viewModelScope, SharingStarted.Eagerly, true)

  val downloads: StateFlow<List<DownloadRecord>> = dl.downloads
  val downloadsByEpisode: StateFlow<Map<Int, DownloadRecord>> = dl.downloadsByEpisode
  val totalStorageBytes: StateFlow<Long> = dl.totalStorageBytes

  private val _showSplash = MutableStateFlow(true)
  val showSplash: StateFlow<Boolean> = _showSplash.asStateFlow()

  private val _activeAd = MutableStateFlow<InterstitialAdRequest?>(null)
  val activeAd: StateFlow<InterstitialAdRequest?> = _activeAd.asStateFlow()

  private val _pendingAdChoice = MutableStateFlow<AdChoiceRequest?>(null)
  val pendingAdChoice: StateFlow<AdChoiceRequest?> = _pendingAdChoice.asStateFlow()

  private val _showLoginForPremium = MutableStateFlow(false)
  val showLoginForPremium: StateFlow<Boolean> = _showLoginForPremium.asStateFlow()

  private val _premiumState = MutableStateFlow(PremiumState())
  val premiumState: StateFlow<PremiumState> = _premiumState.asStateFlow()

  private val _isPremiumActive = MutableStateFlow(false)
  val isPremiumActive: StateFlow<Boolean> = _isPremiumActive.asStateFlow()

  private val _hostBlocked = MutableStateFlow(false)
  val hostBlocked: StateFlow<Boolean> = _hostBlocked.asStateFlow()

  private val _adBlockStatus =
      MutableStateFlow(container.adBlockDetector.quickCheck(container.connectivity.currentState().isOnline))
  val adBlockStatus: StateFlow<AdBlockStatus> = _adBlockStatus.asStateFlow()

  private val _noticeDismissed = MutableStateFlow(false)
  val noticeDismissed: StateFlow<Boolean> = _noticeDismissed.asStateFlow()

  private val _newEpisodes = MutableStateFlow<NewEpisodesBannerState?>(null)
  val newEpisodes: StateFlow<NewEpisodesBannerState?> = _newEpisodes.asStateFlow()

  private val _pendingUpdate = MutableStateFlow<UpdateInfo?>(null)
  val pendingUpdate: StateFlow<UpdateInfo?> = _pendingUpdate.asStateFlow()

  private val _continueWatching = MutableStateFlow<List<ContinueItem>>(emptyList())
  val continueWatching: StateFlow<List<ContinueItem>> = _continueWatching.asStateFlow()

  private val _savedItems = MutableStateFlow<List<AnimeCard>>(emptyList())
  val savedItems: StateFlow<List<AnimeCard>> = _savedItems.asStateFlow()

  private val _savedLoading = MutableStateFlow(false)
  val savedLoading: StateFlow<Boolean> = _savedLoading.asStateFlow()

  private val _savedError = MutableStateFlow<String?>(null)
  val savedError: StateFlow<String?> = _savedError.asStateFlow()

  private val _savedIds = MutableStateFlow<Set<Int>>(emptySet())
  val savedIds: StateFlow<Set<Int>> = _savedIds.asStateFlow()

  private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 16)
  val messages: SharedFlow<String> = _messages.asSharedFlow()

  private val _openLoginEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
  val openLoginEvents: SharedFlow<Unit> = _openLoginEvents.asSharedFlow()

  private val _reconnectedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
  val reconnectedEvents: SharedFlow<Unit> = _reconnectedEvents.asSharedFlow()

  private val _resumedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
  val resumedEvents: SharedFlow<Unit> = _resumedEvents.asSharedFlow()

  private val _requestNotifPermission = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
  val requestNotifPermission: SharedFlow<Unit> = _requestNotifPermission.asSharedFlow()

  private val _openPremiumEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
  val openPremiumEvents: SharedFlow<Unit> = _openPremiumEvents.asSharedFlow()

  val initialOffline: Boolean = !container.connectivity.currentState().isOnline
  private var wasOnline = !initialOffline
  private var lastLatestCheckMs = 0L
  private var lastResumeRefreshMs = System.currentTimeMillis()
  private var adSeq = 0L
  private var adUnlockedWatchEpisodeId: Int? = null
  private var adBlockCheckJob: Job? = null
  private var premiumTickerJob: Job? = null
  private var appLeftSinceTaskStart = false
  private var verifyingPointTask = false

  init {
    viewModelScope.launch {
      prefs.warmUp()
      val cachedConfig = prefs.getSiteConfig()
      checkUpdate(cachedConfig.update)
      if (!setupRequired && networkState.value.isOnline) {
        launch { refreshAppConfig() }
        launch { checkNewEpisodes(notify = true) }
        if (!prefs.getToken().isNullOrBlank()) {
          launch { runCatching { repo.fetchMe() } }
          launch { refreshSaved() }
        }
        if (!_adBlockStatus.value.blocked) {
          withTimeoutOrNull(1_500L) { performAdBlockCheck(showSpinner = false) }
        }
      }
      delay(200L)
      _showSplash.value = false
    }

    viewModelScope.launch {
      dl.events.collect { msg -> _messages.tryEmit(msg) }
    }

    viewModelScope.launch {
      dl.requestNotifPermission.collect { _requestNotifPermission.tryEmit(Unit) }
    }

    viewModelScope.launch {
      combine(showSplash, activeAd) { splash, ad -> !splash && ad == null }
          .distinctUntilChanged()
          .first { it }
      if (!prefs.wasNotificationAsked() && !container.notifications.hasPermission()) {
        delay(600L)
        prefs.markNotificationAsked()
        _requestNotifPermission.tryEmit(Unit)
      }
    }

    // Periodic foreground check so newly uploaded anime/episodes notify promptly even while browsing.
    viewModelScope.launch {
      while (true) {
        delay(5L * 60L * 1000L)
        if (!setupRequired && networkState.value.isOnline && !_adBlockStatus.value.blocked) {
          checkNewEpisodes(notify = true)
        }
      }
    }

    viewModelScope.launch {
      container.unauthorizedEvents.collect {
        _savedItems.value = emptyList()
        _savedIds.value = emptySet()
        _messages.tryEmit("Session expired. Please log in again.")
        _openLoginEvents.tryEmit(Unit)
      }
    }

    viewModelScope.launch {
      networkState.collect { state ->
        if (state.isOnline && !wasOnline && !setupRequired) {
          _reconnectedEvents.tryEmit(Unit)
          refreshAppConfig()
          refreshContinueWatching()
          if (user.value != null) refreshSaved()
          if (System.currentTimeMillis() - lastLatestCheckMs > 15_000L) {
            launch { checkNewEpisodes(notify = true) }
          }
        }
        wasOnline = state.isOnline
        scheduleAdBlockCheck(debounceMs = 250L)
      }
    }

    viewModelScope.launch {
      user.collectLatest { current ->
        refreshContinueWatching()
        if (current != null) {
          val state = prefs.getPremiumState(current.id.toString())
          _premiumState.value = state
          appLeftSinceTaskStart = state.pendingTaskStartMs > 0L
          updatePremiumActiveAndTicker(state.premiumUntilMs)
          refreshSaved()
        } else {
          val lang = prefs.getGuideLanguage()
          _premiumState.value = PremiumState(guideLanguage = lang)
          appLeftSinceTaskStart = false
          updatePremiumActiveAndTicker(0L)
          _savedItems.value = emptyList()
          _savedIds.value = emptySet()
          _savedError.value = null
        }
      }
    }
  }

  fun onAppResumed() {
    container.connectivity.refresh()
    refreshPremiumActiveFlag()
    verifyPendingPointTask()
    scheduleAdBlockCheck(debounceMs = 0L, showSpinner = _adBlockStatus.value.blocked)
    if (!setupRequired && networkState.value.isOnline) {
      val now = System.currentTimeMillis()
      if (now - lastResumeRefreshMs >= 5_000L) {
        lastResumeRefreshMs = now
        repo.clearMemoryCache()
        refreshAppConfig()
        refreshContinueWatching()
        if (user.value != null) refreshSaved()
        _resumedEvents.tryEmit(Unit)
      }
      if (now - lastLatestCheckMs > 15_000L) {
        viewModelScope.launch { checkNewEpisodes(notify = true) }
      }
    }
  }

  fun onAppBackgrounded() {
    if (_premiumState.value.pendingTaskStartMs > 0L) {
      appLeftSinceTaskStart = true
    }
    // Keep the current watch-session unlock if the user tapped the active ad to view it in Chrome.
    if (_activeAd.value == null) {
      adUnlockedWatchEpisodeId = null
    }
  }

  fun clearWatchAdUnlock(episodeId: Int? = null) {
    if (episodeId == null || adUnlockedWatchEpisodeId == episodeId) {
      adUnlockedWatchEpisodeId = null
    }
  }

  fun refreshAppConfig() {
    if (setupRequired) return
    viewModelScope.launch {
      try {
        val cfg = repo.fetchAppConfig()
        _hostBlocked.value = false
        checkUpdate(cfg.update)
      } catch (_: HostBlockedException) {
        _hostBlocked.value = true
      } catch (_: Exception) {
        // Keep cached app_config silently.
      }
    }
  }

  fun markHostBlocked(blocked: Boolean) {
    _hostBlocked.value = blocked
  }

  fun retryAfterHostBlock() {
    _hostBlocked.value = false
    refreshAppConfig()
    _reconnectedEvents.tryEmit(Unit)
  }

  fun dismissNotice() {
    _noticeDismissed.value = true
  }

  fun dismissNewEpisodes() {
    _newEpisodes.value = null
  }

  fun dismissUpdateFor24h() {
    _pendingUpdate.value = null
    viewModelScope.launch { prefs.setUpdateDismissedNow() }
  }

  private suspend fun checkUpdate(update: UpdateInfo?) {
    if (update == null || update.version.isBlank() || update.apkUrl.isBlank()) return
    if (compareSemver(update.version, AppConfig.APP_VERSION) <= 0) return
    val dismissedAt = prefs.getUpdateDismissedAt()
    if (System.currentTimeMillis() - dismissedAt < AppConfig.UPDATE_DISMISS_MS) return
    _pendingUpdate.value = update
  }

  private suspend fun checkNewEpisodes(notify: Boolean) {
    lastLatestCheckMs = System.currentTimeMillis()
    runCatching {
      val result = container.releaseChecker.checkAndNotify(notify = notify)
      if (result.newEpisodes.isNotEmpty()) {
        _newEpisodes.value =
            NewEpisodesBannerState(
                count = result.newEpisodes.size,
                firstItem = result.newEpisodes.first(),
            )
      }
    }
  }

  fun getReleaseAlertState(): ReleaseAlertState = container.notifications.getReleaseAlertState()

  fun sendTestNotification() {
    if (!container.notifications.hasPermission()) {
      _requestNotifPermission.tryEmit(Unit)
      return
    }
    val sent = container.notifications.sendTestReleaseNotification()
    if (sent) {
      _messages.tryEmit("Test notification sent")
    } else {
      _messages.tryEmit("Could not send test notification")
    }
  }

  fun onNotificationPermissionGranted() {
    if (!setupRequired && networkState.value.isOnline) {
      viewModelScope.launch { checkNewEpisodes(notify = true) }
    }
  }

  private fun updatePremiumActiveAndTicker(premiumUntilMs: Long) {
    premiumTickerJob?.cancel()
    val now = System.currentTimeMillis()
    val active = premiumUntilMs > now
    _isPremiumActive.value = active
    if (active) {
      premiumTickerJob =
          viewModelScope.launch {
            while (true) {
              val remaining = premiumUntilMs - System.currentTimeMillis()
              if (remaining <= 0L) {
                _isPremiumActive.value = false
                break
              }
              delay(minOf(remaining, 30_000L).coerceAtLeast(1_000L))
            }
          }
    }
  }

  fun refreshPremiumActiveFlag() {
    val active = _premiumState.value.isActive()
    if (_isPremiumActive.value != active) {
      _isPremiumActive.value = active
    }
  }

  fun setGuideLanguage(language: GuideLanguage) {
    _premiumState.value = _premiumState.value.copy(guideLanguage = language)
    viewModelScope.launch { prefs.setGuideLanguage(language) }
  }

  fun startPointTask(): String? {
    val currentUser = user.value
    if (currentUser == null) {
      _showLoginForPremium.value = true
      return null
    }
    val url = AppConfig.AD_SMARTLINK_URL.trim()
    if (url.isBlank()) {
      _messages.tryEmit("Task link is not available right now.")
      return null
    }
    val now = System.currentTimeMillis()
    appLeftSinceTaskStart = false
    _premiumState.value =
        _premiumState.value.copy(
            pendingTaskStartMs = now,
            lastTaskResult = PointTaskResult.None,
        )
    viewModelScope.launch { prefs.setPendingTaskStart(currentUser.id.toString(), now) }
    return url
  }

  fun cancelPendingPointTaskIfNotLeft() {
    val currentUser = user.value ?: return
    if (!appLeftSinceTaskStart && _premiumState.value.pendingTaskStartMs > 0L) {
      _premiumState.value = _premiumState.value.copy(pendingTaskStartMs = 0L)
      viewModelScope.launch { prefs.setPendingTaskStart(currentUser.id.toString(), 0L) }
    }
  }

  fun verifyPendingPointTask() {
    if (verifyingPointTask) return
    val currentUser = user.value ?: return
    val userId = currentUser.id.toString()
    verifyingPointTask = true
    viewModelScope.launch {
      try {
        val inMemStart = _premiumState.value.pendingTaskStartMs
        val startMs = if (inMemStart > 0L) inMemStart else prefs.getPremiumState(userId).pendingTaskStartMs
        if (startMs <= 0L) return@launch
        val elapsedSec = ((System.currentTimeMillis() - startMs) / 1000L).coerceAtLeast(0L)
        if (!appLeftSinceTaskStart && elapsedSec < PremiumPlans.REQUIRED_TASK_SECONDS) return@launch
        appLeftSinceTaskStart = false
        if (elapsedSec >= PremiumPlans.REQUIRED_TASK_SECONDS) {
          val updated = prefs.completePointTask(userId, PremiumPlans.POINTS_PER_TASK)
          _premiumState.value = updated.copy(lastTaskResult = PointTaskResult.Completed)
          _messages.tryEmit("+${PremiumPlans.POINTS_PER_TASK} Point collected!")
        } else {
          prefs.setPendingTaskStart(userId, 0L)
          _premiumState.value =
              _premiumState.value.copy(
                  pendingTaskStartMs = 0L,
                  lastTaskResult = PointTaskResult.FailedTooEarly(elapsedSec),
              )
        }
      } finally {
        verifyingPointTask = false
      }
    }
  }

  fun clearLastTaskResult() {
    _premiumState.value = _premiumState.value.copy(lastTaskResult = PointTaskResult.None)
  }

  fun redeemPremiumPlan(plan: PremiumPlan) {
    val currentUser = user.value
    if (currentUser == null) {
      _showLoginForPremium.value = true
      return
    }
    viewModelScope.launch {
      val updated = prefs.redeemPremium(currentUser.id.toString(), plan)
      if (updated == null) {
        _messages.tryEmit("Not enough points for ${plan.shortDuration} Premium.")
        return@launch
      }
      _premiumState.value = updated.copy(lastTaskResult = _premiumState.value.lastTaskResult)
      updatePremiumActiveAndTicker(updated.premiumUntilMs)
      _pendingAdChoice.value = null
      _messages.tryEmit("${plan.shortDuration} Premium activated! Ads are now turned off.")
    }
  }

  fun refreshContinueWatching() {
    viewModelScope.launch {
      _continueWatching.value = runCatching { repo.getContinueWatching() }.getOrElse { prefs.getGuestContinue() }
    }
  }

  fun removeContinueItems(items: List<ContinueItem>) {
    if (items.isEmpty()) return
    val removedAnimeIds = items.map { it.animeId }.toHashSet()
    _continueWatching.value = _continueWatching.value.filterNot { removedAnimeIds.contains(it.animeId) }
    viewModelScope.launch {
      repo.removeContinueItems(items)
      val msg =
          if (items.size == 1) "Removed from Continue Watching"
          else "Removed ${items.size} from Continue Watching"
      _messages.tryEmit(msg)
    }
  }

  fun clearAllContinueWatching() {
    val snapshot = _continueWatching.value
    _continueWatching.value = emptyList()
    viewModelScope.launch {
      repo.clearAllContinueWatching(snapshot)
      _messages.tryEmit("Continue Watching cleared")
    }
  }

  fun recordLocalProgressImmediate(item: ContinueItem) {
    viewModelScope.launch {
      repo.reportProgress(item)
      val current = _continueWatching.value
      _continueWatching.value = (listOf(item) + current.filterNot { it.animeId == item.animeId })
          .take(AppConfig.MAX_GUEST_CONTINUE)
    }
  }

  fun refreshSaved() {
    if (user.value == null) return
    viewModelScope.launch {
      _savedLoading.value = true
      _savedError.value = null
      try {
        val data = repo.getSaved()
        if (!data.auth) {
          repo.logout()
          _openLoginEvents.tryEmit(Unit)
        } else {
          _savedItems.value = data.items
          _savedIds.value = data.items.map { it.id }.toSet()
        }
      } catch (_: HostBlockedException) {
        _hostBlocked.value = true
      } catch (e: ApiException) {
        if (e.httpStatus != 401) _savedError.value = e.message
      } catch (e: Exception) {
        _savedError.value = e.message ?: "Could not load saved anime"
      } finally {
        _savedLoading.value = false
      }
    }
  }

  fun toggleSave(animeId: Int, currentlySaved: Boolean, onResult: ((Boolean) -> Unit)? = null) {
    if (user.value == null) {
      _messages.tryEmit("Sign in to save anime to your list.")
      _openLoginEvents.tryEmit(Unit)
      onResult?.invoke(false)
      return
    }
    val next = !currentlySaved
    viewModelScope.launch {
      try {
        repo.toggleSave(animeId, next)
        _savedIds.value = if (next) _savedIds.value + animeId else _savedIds.value - animeId
        _messages.tryEmit(if (next) "Added to Saved" else "Removed from Saved")
        onResult?.invoke(next)
        refreshSaved()
      } catch (_: HostBlockedException) {
        _hostBlocked.value = true
      } catch (e: Exception) {
        _messages.tryEmit(e.message ?: "Could not update saved status")
      }
    }
  }

  fun enqueueDownload(req: DownloadEnqueueRequest) {
    viewModelScope.launch { dl.enqueueEpisode(req) }
  }

  fun enqueueSeason(requests: List<DownloadEnqueueRequest>) {
    viewModelScope.launch {
      val added = dl.enqueueSeason(requests)
      val msg =
          if (added > 0) "Queued $added episode${if (added == 1) "" else "s"} for download"
          else "All episodes in this season are already downloaded or queued."
      _messages.tryEmit(msg)
    }
  }

  fun requestEpisodeDownload(req: DownloadEnqueueRequest, fromWatchScreen: Boolean = false) {
    if (req.downloadUrl.isBlank()) {
      enqueueDownload(req)
      return
    }
    val existing = downloadsByEpisode.value[req.episodeId]
    when (existing?.status) {
      DownloadStatus.DONE,
      DownloadStatus.DOWNLOADING,
      DownloadStatus.QUEUED -> return
      DownloadStatus.PAUSED -> {
        dl.resumeDownload(req.episodeId)
        return
      }
      else -> Unit
    }
    val unlocked = fromWatchScreen && adUnlockedWatchEpisodeId == req.episodeId
    if (unlocked || isPremiumActive.value || setupRequired || !networkState.value.isOnline || AppConfig.AD_SMARTLINK_URL.isBlank()) {
      enqueueDownload(req)
    } else {
      showEpisodeAdThen(forWatchEpisodeId = null) { enqueueDownload(req) }
    }
  }

  fun requestSeasonDownload(requests: List<DownloadEnqueueRequest>) {
    val map = downloadsByEpisode.value
    val hasNew =
        requests.any { req ->
          req.downloadUrl.isNotBlank() &&
              map[req.episodeId]?.status !in
                  setOf(DownloadStatus.DONE, DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED, DownloadStatus.PAUSED)
        }
    if (!hasNew || isPremiumActive.value || setupRequired || !networkState.value.isOnline || AppConfig.AD_SMARTLINK_URL.isBlank()) {
      enqueueSeason(requests)
    } else {
      showEpisodeAdThen(forWatchEpisodeId = null) { enqueueSeason(requests) }
    }
  }

  fun pauseDownload(episodeId: Int) = dl.pauseDownload(episodeId)
  fun resumeDownload(episodeId: Int) = dl.resumeDownload(episodeId)
  fun cancelDownload(episodeId: Int) = dl.cancelDownload(episodeId)
  fun retryDownload(episodeId: Int) = dl.retryDownload(episodeId)
  fun deleteDownload(episodeId: Int) = dl.deleteDownload(episodeId)
  fun deleteAllDownloads() = dl.deleteAllDownloads()

  fun setWifiOnly(enabled: Boolean) {
    viewModelScope.launch { prefs.setWifiOnly(enabled) }
  }

  fun clearCache() {
    viewModelScope.launch {
      repo.clearAllCache()
      _messages.tryEmit("Cache cleared")
    }
  }

  fun emitMessage(msg: String) {
    _messages.tryEmit(msg)
  }

  fun showEpisodeAdThen(forWatchEpisodeId: Int? = null, onContinue: () -> Unit) {
    if (setupRequired || !networkState.value.isOnline || isPremiumActive.value || AppConfig.AD_SMARTLINK_URL.isBlank()) {
      if (forWatchEpisodeId != null) adUnlockedWatchEpisodeId = null
      onContinue()
      return
    }
    if (forWatchEpisodeId != null) {
      adUnlockedWatchEpisodeId = null
    }
    _pendingAdChoice.value =
        AdChoiceRequest(
            id = ++adSeq,
            onWatchAd = { launchSmartlinkInterstitial(forWatchEpisodeId, onContinue) },
        )
  }

  private fun launchSmartlinkInterstitial(forWatchEpisodeId: Int?, onContinue: () -> Unit) {
    if (setupRequired || !networkState.value.isOnline || isPremiumActive.value || AppConfig.AD_SMARTLINK_URL.isBlank()) {
      onContinue()
      return
    }
    val wrappedContinue: () -> Unit = {
      if (forWatchEpisodeId != null) {
        adUnlockedWatchEpisodeId = forWatchEpisodeId
      }
      onContinue()
    }
    val current = _activeAd.value
    if (current != null) {
      if (current.onComplete == null) {
        _activeAd.value = current.copy(onComplete = wrappedContinue)
      }
      return
    }
    _activeAd.value =
        InterstitialAdRequest(
            id = ++adSeq,
            url = AppConfig.AD_SMARTLINK_URL,
            countdownSeconds = AppConfig.AD_EPISODE_SECONDS,
            onComplete = wrappedContinue,
        )
  }

  fun chooseWatchAd() {
    val req = _pendingAdChoice.value ?: return
    _pendingAdChoice.value = null
    req.onWatchAd()
  }

  fun chooseGetPremium() {
    _pendingAdChoice.value = null
    if (user.value == null) {
      _showLoginForPremium.value = true
    } else {
      _openPremiumEvents.tryEmit(Unit)
    }
  }

  fun dismissAdChoice() {
    _pendingAdChoice.value = null
  }

  fun dismissLoginForPremium() {
    _showLoginForPremium.value = false
  }

  fun refreshConnectivity() {
    container.connectivity.refresh()
  }

  fun recheckAdBlocker() {
    container.connectivity.refresh()
    scheduleAdBlockCheck(debounceMs = 0L, showSpinner = true)
  }

  private fun scheduleAdBlockCheck(debounceMs: Long, showSpinner: Boolean = false) {
    adBlockCheckJob?.cancel()
    adBlockCheckJob =
        viewModelScope.launch {
          if (debounceMs > 0L) delay(debounceMs)
          performAdBlockCheck(showSpinner = showSpinner)
        }
  }

  private suspend fun performAdBlockCheck(showSpinner: Boolean) {
    val net = container.connectivity.currentState()
    if (!net.isOnline) {
      _adBlockStatus.value = AdBlockStatus()
      return
    }
    val wasBlocked = _adBlockStatus.value.blocked
    val quick = container.adBlockDetector.quickCheck(isOnline = true)
    if (quick.blocked) {
      _adBlockStatus.value = quick
      return
    }
    if (showSpinner && wasBlocked) {
      _adBlockStatus.value = _adBlockStatus.value.copy(checking = true)
    }
    val result = runCatching { container.adBlockDetector.check(isOnline = true, isVpnHint = net.isVpn) }.getOrNull()
    if (result != null) {
      _adBlockStatus.value = result
      if (wasBlocked && !result.blocked && !setupRequired) {
        refreshAppConfig()
        _reconnectedEvents.tryEmit(Unit)
      }
    } else if (showSpinner && wasBlocked) {
      _adBlockStatus.value = _adBlockStatus.value.copy(checking = false)
    }
  }

  fun dismissActiveAd() {
    val current = _activeAd.value ?: return
    _activeAd.value = null
    current.onComplete?.invoke()
  }

  fun cancelActiveAd() {
    _activeAd.value = null
  }
}
