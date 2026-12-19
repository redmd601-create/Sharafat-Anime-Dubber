package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.AppConfig
import com.example.AppContainer
import com.example.R
import com.example.data.network.AdBlockReason
import com.example.model.DownloadStatus
import com.example.model.ExploreFilter
import com.example.model.SiteConfig
import com.example.ui.ads.AdOrPremiumDialog
import com.example.ui.ads.AdUrlPolicy
import com.example.ui.ads.BannerAdHost
import com.example.ui.ads.LoginRequiredForPremiumDialog
import com.example.ui.ads.SmartlinkAdOverlay
import com.example.ui.ads.SocialBarAdHost
import com.example.ui.ads.openInExternalBrowser
import com.example.ui.components.AdBlockGateScreen
import com.example.ui.components.AnimeImage
import com.example.ui.components.HostBlockedScreen
import com.example.ui.components.ImageSizePreset
import com.example.ui.components.NewEpisodesBanner
import com.example.ui.components.OfflineBanner
import com.example.ui.components.SetupRequiredScreen
import com.example.ui.screens.AccountScreen
import com.example.ui.screens.AnimeDetailScreen
import com.example.ui.screens.DiagnosticsScreen
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PremiumScreen
import com.example.ui.screens.SavedScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashOverlay
import com.example.ui.screens.WatchScreen
import com.example.ui.theme.AnimeNeonTheme
import com.example.viewModelFactory
import com.example.viewmodel.AccountViewModel
import com.example.viewmodel.AppViewModel
import com.example.viewmodel.DetailViewModel
import com.example.viewmodel.ExploreViewModel
import com.example.viewmodel.HomeViewModel
import com.example.viewmodel.SearchViewModel
import com.example.viewmodel.WatchViewModel
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

object Routes {
  const val HOME = "home"
  const val EXPLORE = "explore"
  const val DOWNLOADS = "downloads"
  const val SAVED = "saved"
  const val ACCOUNT = "account"
  const val SEARCH = "search"
  const val SETTINGS = "settings"
  const val PREMIUM = "premium"
  const val DIAGNOSTICS = "diagnostics"
  const val ANIME = "anime/{id}"
  const val WATCH = "watch/{id}"

  fun anime(id: Int) = "anime/$id"
  fun watch(id: Int) = "watch/$id"
}

sealed interface DeepLinkTarget {
  data class Episode(val id: Int) : DeepLinkTarget
  data class Anime(val id: Int) : DeepLinkTarget
  data object Downloads : DeepLinkTarget
}

private data class TopTab(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
)

private val TOP_TABS =
    listOf(
        TopTab(Routes.HOME, R.string.nav_home, Icons.Outlined.Home, Icons.Rounded.Home),
        TopTab(Routes.EXPLORE, R.string.nav_explore, Icons.Outlined.Explore, Icons.Rounded.Explore),
        TopTab(Routes.DOWNLOADS, R.string.nav_downloads, Icons.Outlined.Download, Icons.Rounded.Download),
        TopTab(Routes.SAVED, R.string.nav_saved, Icons.Outlined.BookmarkBorder, Icons.Rounded.Bookmark),
        TopTab(Routes.ACCOUNT, R.string.nav_account, Icons.Outlined.PersonOutline, Icons.Rounded.Person),
    )

private val TOP_TAB_ROUTES = TOP_TABS.map { it.route }.toSet()

@Composable
fun MainApp(
    container: AppContainer,
    appViewModel: AppViewModel,
    deepLinks: SharedFlow<DeepLinkTarget>,
) {
  val accentHex by
      remember(appViewModel) { appViewModel.siteConfig.map { it.accent }.distinctUntilChanged() }
          .collectAsStateWithLifecycle(initialValue = appViewModel.siteConfig.value.accent)

  AnimeNeonTheme(accentHex = accentHex) {
    if (appViewModel.setupRequired) {
      SetupRequiredScreen(Modifier.fillMaxSize())
      return@AnimeNeonTheme
    }

    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val homeVm: HomeViewModel =
        viewModel(factory = remember(container) { viewModelFactory { HomeViewModel(container.repository) } })
    val exploreVm: ExploreViewModel =
        viewModel(factory = remember(container) { viewModelFactory { ExploreViewModel(container.repository) } })
    val accountVm: AccountViewModel =
        viewModel(factory = remember(container) { viewModelFactory { AccountViewModel(container.repository) } })

    var playerFullscreen by remember { mutableStateOf(false) }
    var lastBackPressMs by remember { mutableLongStateOf(0L) }
    var pendingExploreFilter by remember { mutableStateOf<ExploreFilter?>(null) }

    val startDestination = remember { if (appViewModel.initialOffline) Routes.DOWNLOADS else Routes.HOME }

    // Runtime notification permission request (Android 13+) after launch and on first download.
    val notifLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
          if (granted) {
            com.example.data.NewReleaseJobService.schedule(context, forceReschedule = true)
            appViewModel.onNotificationPermissionGranted()
          }
        }
    LaunchedEffect(Unit) {
      appViewModel.requestNotifPermission.collect {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
      }
    }

    LaunchedEffect(Unit) {
      appViewModel.messages.collect { msg ->
        snackbarHostState.showSnackbar(msg)
      }
    }

    fun navigateToTab(route: String) {
      playerFullscreen = false
      if (navController.currentDestination?.route == route) return
      navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
      }
    }

    fun safePopBack() {
      if (navController.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) {
        navController.popBackStack()
      }
    }

    fun openEpisodeWithAd(episodeId: Int) {
      playerFullscreen = false
      appViewModel.showEpisodeAdThen(forWatchEpisodeId = episodeId) {
        navController.navigate(Routes.watch(episodeId))
      }
    }

    fun openExploreWith(filter: ExploreFilter) {
      pendingExploreFilter = filter
      exploreVm.applyFilter(filter, force = false)
      navigateToTab(Routes.EXPLORE)
    }

    fun openExternalUrl(url: String) {
      val safe = AdUrlPolicy.sanitizeExternalHttpUrl(url)
      if (safe == null) {
        appViewModel.emitMessage("Could not open link")
        return
      }
      runCatching {
        val intent =
            Intent(Intent.ACTION_VIEW, Uri.parse(safe)).apply {
              addCategory(Intent.CATEGORY_BROWSABLE)
              addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        context.startActivity(intent)
      }.onFailure {
        appViewModel.emitMessage("Could not open link")
      }
    }

    LaunchedEffect(Unit) {
      appViewModel.openLoginEvents.collect {
        navigateToTab(Routes.ACCOUNT)
      }
    }

    LaunchedEffect(Unit) {
      appViewModel.openPremiumEvents.collect {
        playerFullscreen = false
        navController.navigate(Routes.PREMIUM) { launchSingleTop = true }
      }
    }

    LaunchedEffect(Unit) {
      appViewModel.reconnectedEvents.collect {
        homeVm.load(forceRefresh = true)
        exploreVm.refresh()
      }
    }

    LaunchedEffect(Unit) {
      appViewModel.resumedEvents.collect {
        homeVm.load(forceRefresh = true, silent = true)
        exploreVm.refresh(silent = true)
      }
    }

    var seenHomeRoute by remember { mutableStateOf(false) }
    var lastHomeRevisitSyncMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(currentRoute) {
      if (currentRoute == Routes.HOME) {
        if (seenHomeRoute) {
          val now = System.currentTimeMillis()
          if (now - lastHomeRevisitSyncMs >= 5_000L) {
            lastHomeRevisitSyncMs = now
            homeVm.load(forceRefresh = true, silent = true)
          }
        } else {
          seenHomeRoute = true
        }
      }
    }

    LaunchedEffect(Unit) {
      deepLinks.collect { target ->
        when (target) {
          is DeepLinkTarget.Episode -> openEpisodeWithAd(target.id)
          is DeepLinkTarget.Anime -> {
            playerFullscreen = false
            navController.navigate(Routes.anime(target.id)) { launchSingleTop = true }
          }
          DeepLinkTarget.Downloads -> navigateToTab(Routes.DOWNLOADS)
        }
      }
    }

    // Observe VM side-effect flags without collecting full UI states at the root.
    LaunchedEffect(homeVm) {
      homeVm.state.map { it.hostBlocked }.distinctUntilChanged().collect { blocked ->
        if (blocked) appViewModel.markHostBlocked(true)
      }
    }
    LaunchedEffect(exploreVm) {
      exploreVm.state.map { it.hostBlocked }.distinctUntilChanged().collect { blocked ->
        if (blocked) appViewModel.markHostBlocked(true)
      }
    }
    LaunchedEffect(accountVm) {
      accountVm.authState.map { it.hostBlocked }.distinctUntilChanged().collect { blocked ->
        if (blocked) appViewModel.markHostBlocked(true)
      }
    }
    LaunchedEffect(accountVm) {
      accountVm.authState.map { it.successMessage }.distinctUntilChanged().collect { msg ->
        if (msg != null) {
          appViewModel.emitMessage(msg)
          accountVm.clearMessages()
        }
      }
    }

    val isTopTab = currentRoute in TOP_TAB_ROUTES

    // Back press handling on root tab: double-press to exit.
    BackHandler(enabled = currentRoute == startDestination && !playerFullscreen) {
      val now = System.currentTimeMillis()
      if (now - lastBackPressMs < 2_000L) {
        activity?.finish()
      } else {
        lastBackPressMs = now
        scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.toast_press_back_again)) }
      }
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
      HostBlockedGate(
          appViewModel = appViewModel,
          currentRoute = currentRoute,
          onOpenDownloads = {
            appViewModel.markHostBlocked(false)
            navigateToTab(Routes.DOWNLOADS)
          },
      ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
          val useRail = maxWidth >= 640.dp && isTopTab && !playerFullscreen
          val showBottomBar = !useRail && isTopTab && !playerFullscreen

          Scaffold(
              containerColor = MaterialTheme.colorScheme.background,
              contentWindowInsets = WindowInsets(0, 0, 0, 0),
              snackbarHost = { SnackbarHost(snackbarHostState) },
              topBar = {
                if (isTopTab && !playerFullscreen) {
                  MainTopChrome(
                      appViewModel = appViewModel,
                      homeVm = homeVm,
                      currentRoute = currentRoute,
                      onSearchClick = { navController.navigate(Routes.SEARCH) { launchSingleTop = true } },
                      onOpenEpisode = ::openEpisodeWithAd,
                  )
                }
              },
              bottomBar = {
                Column {
                  SocialBarAdHost(
                      appViewModel = appViewModel,
                      isFullscreen = playerFullscreen,
                      includeNavBarPadding = false,
                  )
                  BannerAdHost(
                      appViewModel = appViewModel,
                      currentRoute = currentRoute,
                      isFullscreen = playerFullscreen,
                      includeNavBarPadding = !showBottomBar,
                  )
                  if (showBottomBar) {
                    MainBottomBar(
                        appViewModel = appViewModel,
                        currentRoute = currentRoute,
                        onSelectTab = ::navigateToTab,
                    )
                  }
                }
              },
          ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding)) {
              if (useRail) {
                MainNavRail(
                    appViewModel = appViewModel,
                    currentRoute = currentRoute,
                    onSelectTab = ::navigateToTab,
                )
              }

              NavHost(
                  navController = navController,
                  startDestination = startDestination,
                  enterTransition = {
                    val from = initialState.destination.route
                    val to = targetState.destination.route
                    if (from in TOP_TAB_ROUTES && to in TOP_TAB_ROUTES) EnterTransition.None
                    else fadeIn(animationSpec = tween(100))
                  },
                  exitTransition = {
                    val from = initialState.destination.route
                    val to = targetState.destination.route
                    if (from in TOP_TAB_ROUTES && to in TOP_TAB_ROUTES) ExitTransition.None
                    else fadeOut(animationSpec = tween(75))
                  },
                  popEnterTransition = {
                    val from = initialState.destination.route
                    val to = targetState.destination.route
                    if (from in TOP_TAB_ROUTES && to in TOP_TAB_ROUTES) EnterTransition.None
                    else fadeIn(animationSpec = tween(80))
                  },
                  popExitTransition = {
                    val from = initialState.destination.route
                    val to = targetState.destination.route
                    if (from in TOP_TAB_ROUTES && to in TOP_TAB_ROUTES) ExitTransition.None
                    else fadeOut(animationSpec = tween(70))
                  },
                  modifier = Modifier.weight(1f).fillMaxHeight(),
              ) {
                composable(Routes.HOME) {
                  val homeState by homeVm.state.collectAsStateWithLifecycle()
                  val notice by
                      remember(appViewModel) { appViewModel.siteConfig.map { it.notice }.distinctUntilChanged() }
                          .collectAsStateWithLifecycle(initialValue = appViewModel.siteConfig.value.notice)
                  val noticeDismissed by appViewModel.noticeDismissed.collectAsStateWithLifecycle()
                  val continueWatching by appViewModel.continueWatching.collectAsStateWithLifecycle()
                  HomeScreen(
                      uiState = homeState,
                      notice = notice,
                      noticeDismissed = noticeDismissed,
                      continueWatching = continueWatching,
                      onRefresh = {
                        homeVm.load(forceRefresh = true)
                        appViewModel.refreshAppConfig()
                        appViewModel.refreshContinueWatching()
                      },
                      onDismissNotice = { appViewModel.dismissNotice() },
                      onOpenAnime = { id -> navController.navigate(Routes.anime(id)) },
                      onOpenEpisode = ::openEpisodeWithAd,
                      onOpenExternalLink = ::openExternalUrl,
                      onOpenExplore = ::openExploreWith,
                      onOpenDownloads = { navigateToTab(Routes.DOWNLOADS) },
                      onRemoveContinueItems = { appViewModel.removeContinueItems(it) },
                      onClearAllContinue = { appViewModel.clearAllContinueWatching() },
                  )
                }

                composable(Routes.EXPLORE) {
                  val exploreState by exploreVm.state.collectAsStateWithLifecycle()
                  LaunchedEffect(pendingExploreFilter) {
                    pendingExploreFilter?.let {
                      exploreVm.applyFilter(it, force = false)
                      pendingExploreFilter = null
                    }
                  }
                  ExploreScreen(
                      uiState = exploreState,
                      onFilterChange = { exploreVm.applyFilter(it) },
                      onLoadMore = { exploreVm.loadNextPage() },
                      onRefresh = { exploreVm.refresh() },
                      onOpenAnime = { id -> navController.navigate(Routes.anime(id)) },
                      onOpenDownloads = { navigateToTab(Routes.DOWNLOADS) },
                  )
                }

                composable(Routes.DOWNLOADS) {
                  val downloads by appViewModel.downloads.collectAsStateWithLifecycle()
                  val totalStorageBytes by appViewModel.totalStorageBytes.collectAsStateWithLifecycle()
                  val networkState by appViewModel.networkState.collectAsStateWithLifecycle()
                  val wifiOnly by appViewModel.wifiOnly.collectAsStateWithLifecycle()
                  DownloadsScreen(
                      downloads = downloads,
                      totalStorageBytes = totalStorageBytes,
                      isOnline = networkState.isOnline,
                      isWifi = networkState.isWifi,
                      wifiOnly = wifiOnly,
                      onPlayEpisode = ::openEpisodeWithAd,
                      onPauseDownload = { appViewModel.pauseDownload(it) },
                      onResumeDownload = { appViewModel.resumeDownload(it) },
                      onRetryDownload = { appViewModel.retryDownload(it) },
                      onDeleteDownload = { appViewModel.deleteDownload(it) },
                      onDeleteAll = { appViewModel.deleteAllDownloads() },
                  )
                }

                composable(Routes.SAVED) {
                  val user by appViewModel.user.collectAsStateWithLifecycle()
                  val savedItems by appViewModel.savedItems.collectAsStateWithLifecycle()
                  val savedLoading by appViewModel.savedLoading.collectAsStateWithLifecycle()
                  val savedError by appViewModel.savedError.collectAsStateWithLifecycle()
                  SavedScreen(
                      user = user,
                      items = savedItems,
                      loading = savedLoading,
                      error = savedError,
                      onRefresh = { appViewModel.refreshSaved() },
                      onSignInClick = { navigateToTab(Routes.ACCOUNT) },
                      onOpenAnime = { id -> navController.navigate(Routes.anime(id)) },
                  )
                }

                composable(Routes.ACCOUNT) {
                  val user by appViewModel.user.collectAsStateWithLifecycle()
                  val authState by accountVm.authState.collectAsStateWithLifecycle()
                  val premiumState by appViewModel.premiumState.collectAsStateWithLifecycle()
                  val premiumSummary =
                      if (premiumState.isActive()) {
                        "Active • ${premiumState.formatRemaining()} • ${premiumState.points} pts"
                      } else {
                        "${premiumState.points} pts • Tap to collect or redeem"
                      }
                  AccountScreen(
                      user = user,
                      authState = authState,
                      onLogin = { e, p -> accountVm.login(e, p) },
                      onRegister = { n, e, p -> accountVm.register(n, e, p) },
                      onClearAuthError = { accountVm.clearMessages() },
                      onUpdateName = { n, cb -> accountVm.updateName(n, cb) },
                      onUpdatePassword = { o, n, cb -> accountVm.updatePassword(o, n, cb) },
                      onOpenAdminPanel = { openExternalUrl(AppConfig.adminPanelUrl()) },
                      onOpenSaved = { navigateToTab(Routes.SAVED) },
                      onOpenPremium = { navController.navigate(Routes.PREMIUM) { launchSingleTop = true } },
                      premiumSummary = premiumSummary,
                      onOpenSettings = { navController.navigate(Routes.SETTINGS) { launchSingleTop = true } },
                      onLogout = { accountVm.logout() },
                      onToast = { appViewModel.emitMessage(it) },
                  )
                }

                composable(Routes.PREMIUM) { entry ->
                  val user by appViewModel.user.collectAsStateWithLifecycle()
                  val premiumState by appViewModel.premiumState.collectAsStateWithLifecycle()
                  LaunchedEffect(user) {
                    if (user == null) {
                      navigateToTab(Routes.ACCOUNT)
                    }
                  }
                  DisposableEffect(entry.lifecycle) {
                    val observer = LifecycleEventObserver { _, event ->
                      if (event == Lifecycle.Event.ON_RESUME) {
                        appViewModel.refreshPremiumActiveFlag()
                        appViewModel.verifyPendingPointTask()
                      }
                    }
                    entry.lifecycle.addObserver(observer)
                    onDispose { entry.lifecycle.removeObserver(observer) }
                  }
                  PremiumScreen(
                      state = premiumState,
                      onBack = ::safePopBack,
                      onStartPointTask = {
                        val taskUrl = appViewModel.startPointTask()
                        if (taskUrl != null) {
                          val opened = openInExternalBrowser(context, taskUrl)
                          if (!opened) {
                            appViewModel.cancelPendingPointTaskIfNotLeft()
                            appViewModel.emitMessage("Could not open browser")
                          }
                        }
                      },
                      onSelectLanguage = { appViewModel.setGuideLanguage(it) },
                      onRedeemPlan = { appViewModel.redeemPremiumPlan(it) },
                      onDismissTaskResult = { appViewModel.clearLastTaskResult() },
                  )
                }

                composable(Routes.SEARCH) { entry ->
                  val searchVm: SearchViewModel =
                      viewModel(
                          entry,
                          factory = remember(container) { viewModelFactory { SearchViewModel(container.repository) } },
                      )
                  val searchState by searchVm.state.collectAsStateWithLifecycle()
                  val recents by searchVm.recentSearches.collectAsStateWithLifecycle()
                  LaunchedEffect(searchState.hostBlocked) {
                    if (searchState.hostBlocked) appViewModel.markHostBlocked(true)
                  }
                  SearchScreen(
                      uiState = searchState,
                      recentSearches = recents,
                      onBack = ::safePopBack,
                      onQueryChange = { searchVm.onQueryChange(it) },
                      onSubmit = { searchVm.submitSearch(it) },
                      onRemoveRecent = { searchVm.removeRecent(it) },
                      onClearRecents = { searchVm.clearRecents() },
                      onLoadMore = { searchVm.loadNextPage() },
                      onOpenAnime = { id -> navController.navigate(Routes.anime(id)) },
                      onOpenExploreGenre = { filter ->
                        navController.popBackStack()
                        openExploreWith(filter)
                      },
                  )
                }

                composable(
                    route = Routes.ANIME,
                    arguments = listOf(navArgument("id") { type = NavType.IntType }),
                ) { entry ->
                  val animeId = entry.arguments?.getInt("id") ?: 0
                  val detailVm: DetailViewModel =
                      viewModel(
                          entry,
                          factory = remember(animeId, container) { viewModelFactory { DetailViewModel(animeId, container.repository) } },
                      )
                  val detailState by detailVm.state.collectAsStateWithLifecycle()
                  val isSaved by
                      remember(appViewModel, animeId) {
                        appViewModel.savedIds.map { it.contains(animeId) }.distinctUntilChanged()
                      }.collectAsStateWithLifecycle(initialValue = appViewModel.savedIds.value.contains(animeId))
                  val continueItem by
                      remember(appViewModel, animeId) {
                        appViewModel.continueWatching
                            .map { list -> list.firstOrNull { it.animeId == animeId } }
                            .distinctUntilChanged()
                      }.collectAsStateWithLifecycle(
                          initialValue = appViewModel.continueWatching.value.firstOrNull { it.animeId == animeId }
                      )
                  val downloadsByEpisode by appViewModel.downloadsByEpisode.collectAsStateWithLifecycle()
                  LaunchedEffect(detailState.hostBlocked) {
                    if (detailState.hostBlocked) appViewModel.markHostBlocked(true)
                  }
                  DisposableEffect(entry.lifecycle, animeId) {
                    var skipFirst = true
                    var lastSyncMs = System.currentTimeMillis()
                    val observer = LifecycleEventObserver { _, event ->
                      if (event == Lifecycle.Event.ON_RESUME) {
                        if (skipFirst) {
                          skipFirst = false
                        } else {
                          val now = System.currentTimeMillis()
                          if (now - lastSyncMs >= 3_000L) {
                            lastSyncMs = now
                            detailVm.load(forceRefresh = true, silent = true)
                          }
                        }
                      }
                    }
                    entry.lifecycle.addObserver(observer)
                    onDispose { entry.lifecycle.removeObserver(observer) }
                  }
                  AnimeDetailScreen(
                      uiState = detailState,
                      isSaved = isSaved,
                      continueItem = continueItem,
                      downloadsByEpisode = downloadsByEpisode,
                      onBack = ::safePopBack,
                      onRetry = { detailVm.load(true) },
                      onSelectSeason = { detailVm.selectSeason(it) },
                      onWatchEpisode = ::openEpisodeWithAd,
                      onToggleSave = { appViewModel.toggleSave(animeId, isSaved) },
                      onDownloadEpisode = { appViewModel.requestEpisodeDownload(it, fromWatchScreen = false) },
                      onDownloadSeason = { appViewModel.requestSeasonDownload(it) },
                      onPauseDownload = { appViewModel.pauseDownload(it) },
                      onResumeDownload = { appViewModel.resumeDownload(it) },
                      onCancelDownload = { appViewModel.cancelDownload(it) },
                      onRetryDownload = { appViewModel.retryDownload(it) },
                      onDeleteDownload = { appViewModel.deleteDownload(it) },
                      onOpenAnime = { id -> navController.navigate(Routes.anime(id)) },
                      onOpenExplore = { filter ->
                        navController.popBackStack()
                        openExploreWith(filter)
                      },
                  )
                }

                composable(
                    route = Routes.WATCH,
                    arguments = listOf(navArgument("id") { type = NavType.IntType }),
                ) { entry ->
                  val episodeId = entry.arguments?.getInt("id") ?: 0
                  val watchVm: WatchViewModel =
                      viewModel(
                          entry,
                          factory =
                              remember(episodeId, container) {
                                viewModelFactory { WatchViewModel(episodeId, container.repository, container.downloads) }
                              },
                      )
                  val watchState by watchVm.state.collectAsStateWithLifecycle()
                  val isOnline by
                      remember(appViewModel) { appViewModel.networkState.map { it.isOnline }.distinctUntilChanged() }
                          .collectAsStateWithLifecycle(initialValue = appViewModel.networkState.value.isOnline)
                  val savedIds by appViewModel.savedIds.collectAsStateWithLifecycle()
                  val downloadsByEpisode by appViewModel.downloadsByEpisode.collectAsStateWithLifecycle()
                  val isAdShowing by
                      remember(appViewModel) { appViewModel.activeAd.map { it != null }.distinctUntilChanged() }
                          .collectAsStateWithLifecycle(initialValue = appViewModel.activeAd.value != null)
                  val isAdBlocked by
                      remember(appViewModel) { appViewModel.adBlockStatus.map { it.blocked }.distinctUntilChanged() }
                          .collectAsStateWithLifecycle(initialValue = appViewModel.adBlockStatus.value.blocked)
                  LaunchedEffect(watchState.hostBlocked) {
                    if (watchState.hostBlocked) appViewModel.markHostBlocked(true)
                  }
                  DisposableEffect(entry.lifecycle) {
                    val observer = LifecycleEventObserver { _, event ->
                      if (event == Lifecycle.Event.ON_STOP && appViewModel.activeAd.value == null) {
                        appViewModel.clearWatchAdUnlock()
                      }
                    }
                    entry.lifecycle.addObserver(observer)
                    onDispose {
                      entry.lifecycle.removeObserver(observer)
                      if (appViewModel.activeAd.value == null) {
                        appViewModel.clearWatchAdUnlock()
                      }
                    }
                  }
                  WatchScreen(
                      uiState = watchState,
                      isOnline = isOnline,
                      isFullscreen = playerFullscreen,
                      savedIds = savedIds,
                      downloadsByEpisode = downloadsByEpisode,
                      pauseForOverlay = isAdShowing || isAdBlocked,
                      onFullscreenChange = { playerFullscreen = it },
                      onBack = {
                        playerFullscreen = false
                        appViewModel.clearWatchAdUnlock()
                        safePopBack()
                      },
                      onRetry = {
                        val curId = watchState.data?.episode?.id ?: episodeId
                        watchVm.loadEpisode(curId, forceRefresh = true)
                      },
                      onSelectEpisode = { newId ->
                        playerFullscreen = false
                        appViewModel.showEpisodeAdThen(forWatchEpisodeId = newId) { watchVm.loadEpisode(newId) }
                      },
                      onSelectSeason = { watchVm.selectSeason(it) },
                      onToggleSave = { animeId, currentlySaved ->
                        appViewModel.toggleSave(animeId, currentlySaved) { next -> watchVm.setSaved(next) }
                      },
                      onReportProgress = { appViewModel.recordLocalProgressImmediate(it) },
                      onReportView = { watchVm.reportViewOnce(it) },
                      onDownloadEpisode = { appViewModel.requestEpisodeDownload(it, fromWatchScreen = true) },
                      onPauseDownload = { appViewModel.pauseDownload(it) },
                      onResumeDownload = { appViewModel.resumeDownload(it) },
                      onCancelDownload = { appViewModel.cancelDownload(it) },
                      onRetryDownload = { appViewModel.retryDownload(it) },
                      onDeleteDownload = { appViewModel.deleteDownload(it) },
                      onOpenAnime = { animeId ->
                        playerFullscreen = false
                        appViewModel.clearWatchAdUnlock()
                        navController.navigate(Routes.anime(animeId))
                      },
                  )
                }

                composable(Routes.SETTINGS) {
                  val wifiOnly by appViewModel.wifiOnly.collectAsStateWithLifecycle()
                  val totalStorageBytes by appViewModel.totalStorageBytes.collectAsStateWithLifecycle()
                  val continueWatching by appViewModel.continueWatching.collectAsStateWithLifecycle()
                  var alertState by remember { mutableStateOf(appViewModel.getReleaseAlertState()) }
                  LaunchedEffect(Unit) {
                    alertState = appViewModel.getReleaseAlertState()
                  }
                  androidx.compose.runtime.DisposableEffect(context) {
                    val owner = context.findActivity() as? androidx.lifecycle.LifecycleOwner
                    val obs =
                        androidx.lifecycle.LifecycleEventObserver { _, event ->
                          if (event == Lifecycle.Event.ON_RESUME) {
                            alertState = appViewModel.getReleaseAlertState()
                          }
                        }
                    owner?.lifecycle?.addObserver(obs)
                    onDispose { owner?.lifecycle?.removeObserver(obs) }
                  }
                  SettingsScreen(
                      wifiOnly = wifiOnly,
                      totalStorageBytes = totalStorageBytes,
                      continueCount = continueWatching.size,
                      releaseAlertState = alertState,
                      onBack = ::safePopBack,
                      onToggleWifiOnly = { appViewModel.setWifiOnly(it) },
                      onDeleteAllDownloads = { appViewModel.deleteAllDownloads() },
                      onClearCache = { appViewModel.clearCache() },
                      onClearContinueWatching = { appViewModel.clearAllContinueWatching() },
                      onOpenNotificationSettings = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !container.notifications.hasPermission()
                        ) {
                          notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                          container.notifications.openNotificationSettings(context)
                        }
                      },
                      onSendTestNotification = { appViewModel.sendTestNotification() },
                      onOpenBatterySettings = { container.notifications.openAppInfoSettings(context) },
                      onOpenDiagnostics = { navController.navigate(Routes.DIAGNOSTICS) { launchSingleTop = true } },
                  )
                }

                composable(Routes.DIAGNOSTICS) {
                  val diagLoading by accountVm.diagLoading.collectAsStateWithLifecycle()
                  val diagResult by accountVm.diagResult.collectAsStateWithLifecycle()
                  DiagnosticsScreen(
                      loading = diagLoading,
                      result = diagResult,
                      onBack = ::safePopBack,
                      onRunTest = { accountVm.runDiagnostics() },
                  )
                }
              }
            }
          }
        }
      }

      GlobalOverlayHost(
          appViewModel = appViewModel,
          onOpenExternalUrl = ::openExternalUrl,
          onGoLogin = { navigateToTab(Routes.ACCOUNT) },
      )
    }
  }
}

@Composable
private fun HostBlockedGate(
    appViewModel: AppViewModel,
    currentRoute: String?,
    onOpenDownloads: () -> Unit,
    content: @Composable () -> Unit,
) {
  val hostBlocked by appViewModel.hostBlocked.collectAsStateWithLifecycle()
  if (hostBlocked && currentRoute != Routes.DOWNLOADS && currentRoute != Routes.DIAGNOSTICS && currentRoute != Routes.SETTINGS) {
    HostBlockedScreen(
        onRetry = { appViewModel.retryAfterHostBlock() },
        onOpenDownloads = onOpenDownloads,
        modifier = Modifier.fillMaxSize(),
    )
  } else {
    content()
  }
}

@Composable
private fun MainTopChrome(
    appViewModel: AppViewModel,
    homeVm: HomeViewModel,
    currentRoute: String?,
    onSearchClick: () -> Unit,
    onOpenEpisode: (Int) -> Unit,
) {
  val siteConfig by appViewModel.siteConfig.collectAsStateWithLifecycle()
  val isOnline by
      remember(appViewModel) { appViewModel.networkState.map { it.isOnline }.distinctUntilChanged() }
          .collectAsStateWithLifecycle(initialValue = appViewModel.networkState.value.isOnline)
  val newEpisodes by appViewModel.newEpisodes.collectAsStateWithLifecycle()
  val homeFromOfflineCache by
      remember(homeVm) { homeVm.state.map { it.fromOfflineCache }.distinctUntilChanged() }
          .collectAsStateWithLifecycle(initialValue = homeVm.state.value.fromOfflineCache)

  Column {
    BrandTopBar(
        config = siteConfig,
        onSearchClick = onSearchClick,
    )
    if (!isOnline) {
      OfflineBanner(showingCached = currentRoute == Routes.HOME && homeFromOfflineCache)
    }
    newEpisodes?.let { banner ->
      NewEpisodesBanner(
          count = banner.count,
          onClick = {
            appViewModel.dismissNewEpisodes()
            onOpenEpisode(banner.firstItem.episodeId)
          },
          onDismiss = { appViewModel.dismissNewEpisodes() },
      )
    }
  }
}

@Composable
private fun rememberActiveDownloadCount(appViewModel: AppViewModel): Int {
  val initial =
      remember(appViewModel) {
        appViewModel.downloads.value.count {
          it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED
        }
      }
  val count by
      remember(appViewModel) {
        appViewModel.downloads
            .map { list ->
              list.count { it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED }
            }
            .distinctUntilChanged()
      }.collectAsStateWithLifecycle(initialValue = initial)
  return count
}

@Composable
private fun MainBottomBar(
    appViewModel: AppViewModel,
    currentRoute: String?,
    onSelectTab: (String) -> Unit,
) {
  val activeDownloadCount = rememberActiveDownloadCount(appViewModel)
  Column {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        windowInsets = WindowInsets.navigationBars,
        tonalElevation = 0.dp,
    ) {
      TOP_TABS.forEach { tab ->
        val selected = currentRoute == tab.route
        NavigationBarItem(
            selected = selected,
            onClick = { onSelectTab(tab.route) },
            icon = {
              TabIconWithBadge(
                  tab = tab,
                  selected = selected,
                  badgeCount = if (tab.route == Routes.DOWNLOADS) activeDownloadCount else 0,
              )
            },
            label = {
              Text(
                  text = stringResource(tab.labelRes),
                  style = MaterialTheme.typography.labelMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
              )
            },
            colors =
                NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            modifier = Modifier.testTag("nav_tab_${tab.route}"),
        )
      }
    }
  }
}

@Composable
private fun MainNavRail(
    appViewModel: AppViewModel,
    currentRoute: String?,
    onSelectTab: (String) -> Unit,
) {
  val activeDownloadCount = rememberActiveDownloadCount(appViewModel)
  NavigationRail(
      containerColor = MaterialTheme.colorScheme.surface,
      modifier = Modifier.fillMaxHeight(),
  ) {
    TOP_TABS.forEach { tab ->
      val selected = currentRoute == tab.route
      NavigationRailItem(
          selected = selected,
          onClick = { onSelectTab(tab.route) },
          icon = {
            TabIconWithBadge(
                tab = tab,
                selected = selected,
                badgeCount = if (tab.route == Routes.DOWNLOADS) activeDownloadCount else 0,
            )
          },
          label = { Text(stringResource(tab.labelRes), maxLines = 1) },
          colors =
              NavigationRailItemDefaults.colors(
                  selectedIconColor = MaterialTheme.colorScheme.primary,
                  selectedTextColor = MaterialTheme.colorScheme.primary,
                  indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                  unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                  unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
              ),
      )
    }
  }
}

@Composable
private fun GlobalOverlayHost(
    appViewModel: AppViewModel,
    onOpenExternalUrl: (String) -> Unit,
    onGoLogin: () -> Unit,
) {
  val context = LocalContext.current
  val pendingUpdate by appViewModel.pendingUpdate.collectAsStateWithLifecycle()
  val showSplash by appViewModel.showSplash.collectAsStateWithLifecycle()
  val activeAd by appViewModel.activeAd.collectAsStateWithLifecycle()
  val pendingAdChoice by appViewModel.pendingAdChoice.collectAsStateWithLifecycle()
  val showLoginForPremium by appViewModel.showLoginForPremium.collectAsStateWithLifecycle()
  val adBlockStatus by appViewModel.adBlockStatus.collectAsStateWithLifecycle()
  val siteConfig by appViewModel.siteConfig.collectAsStateWithLifecycle()
  val isOnline by
      remember(appViewModel) { appViewModel.networkState.map { it.isOnline }.distinctUntilChanged() }
          .collectAsStateWithLifecycle(initialValue = appViewModel.networkState.value.isOnline)

  // App update dialog (shown only after splash, ad-block gate, and any interstitial ad have closed).
  if (!showSplash && !adBlockStatus.blocked && activeAd == null && pendingAdChoice == null) {
    pendingUpdate?.let { update ->
      AlertDialog(
          onDismissRequest = { appViewModel.dismissUpdateFor24h() },
          title = { Text(stringResource(R.string.update_title)) },
          text = {
            Column {
              Text(
                  text = stringResource(R.string.update_version_label, update.version),
                  style = MaterialTheme.typography.titleSmall,
                  color = MaterialTheme.colorScheme.primary,
              )
              if (update.note.isNotBlank()) {
                Text(
                    text = update.note,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
              }
            }
          },
          confirmButton = {
            TextButton(
                onClick = {
                  appViewModel.dismissUpdateFor24h()
                  onOpenExternalUrl(update.apkUrl)
                }
            ) {
              Text(stringResource(R.string.action_update))
            }
          },
          dismissButton = {
            TextButton(onClick = { appViewModel.dismissUpdateFor24h() }) {
              Text(stringResource(R.string.action_later))
            }
          },
      )
    }
  }

  // Choice dialog before playing or downloading a video (when Premium is not active).
  if (!showSplash && !adBlockStatus.blocked && activeAd == null) {
    pendingAdChoice?.let {
      AdOrPremiumDialog(
          onWatchAd = { appViewModel.chooseWatchAd() },
          onGetPremium = { appViewModel.chooseGetPremium() },
          onDismiss = { appViewModel.dismissAdChoice() },
      )
    }
  }

  if (!showSplash && !adBlockStatus.blocked && showLoginForPremium) {
    LoginRequiredForPremiumDialog(
        onGoLogin = {
          appViewModel.dismissLoginForPremium()
          onGoLogin()
        },
        onDismiss = { appViewModel.dismissLoginForPremium() },
    )
  }

  // Full-screen in-app ad browser shown after choosing "Watch Ad".
  if (!adBlockStatus.blocked) {
    activeAd?.let { ad ->
      SmartlinkAdOverlay(
          ad = ad,
          splashVisible = showSplash,
          isOnline = isOnline,
          onRefreshConnectivity = { appViewModel.refreshConnectivity() },
          onDismiss = { appViewModel.dismissActiveAd() },
          onCancel = { appViewModel.cancelActiveAd() },
      )
    }
  }

  // Full-screen gate shown before entering the app when an ad-blocking Private DNS or VPN is detected.
  if (adBlockStatus.blocked) {
    BackHandler(enabled = !showSplash) { /* Block dismissing the gate via Back. */ }
    AdBlockGateScreen(
        status = adBlockStatus,
        onOpenSettings = {
          val actions =
              if (adBlockStatus.reason == AdBlockReason.VPN_AD_BLOCK) {
                listOf(Settings.ACTION_VPN_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS, Settings.ACTION_SETTINGS)
              } else {
                listOf(Settings.ACTION_WIRELESS_SETTINGS, Settings.ACTION_SETTINGS)
              }
          val opened =
              actions.any { action ->
                runCatching {
                  context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }.isSuccess
              }
          if (!opened) {
            appViewModel.emitMessage("Could not open system settings")
          }
        },
        onCheckAgain = { appViewModel.recheckAdBlocker() },
        modifier = Modifier.fillMaxSize().pointerInput(Unit) {},
    )
  }

  // Animated splash overlay fading out into the app (or launch ad / ad-block gate).
  SplashOverlay(visible = showSplash, config = siteConfig)
}

@Composable
private fun BrandTopBar(
    config: SiteConfig,
    onSearchClick: () -> Unit,
) {
  Row(
      modifier =
          Modifier.fillMaxWidth()
              .background(MaterialTheme.colorScheme.background)
              .statusBarsPadding()
              .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF0B0B12),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = Modifier.size(34.dp),
    ) {
      AnimeImage(
          model = config.logo.ifBlank { null },
          contentDescription = config.siteName,
          sizePreset = ImageSizePreset.LOGO,
          placeholderRes = R.drawable.ic_anime_launcher_1797555399641,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)),
      )
    }
    Spacer(Modifier.width(10.dp))
    Text(
        text = config.siteName,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
    )
    IconButton(
        onClick = onSearchClick,
        modifier = Modifier.testTag("topbar_search_button"),
    ) {
      Icon(
          imageVector = Icons.Rounded.Search,
          contentDescription = stringResource(R.string.action_search),
          tint = MaterialTheme.colorScheme.onBackground,
          modifier = Modifier.size(24.dp),
      )
    }
  }
}

@Composable
private fun TabIconWithBadge(
    tab: TopTab,
    selected: Boolean,
    badgeCount: Int,
) {
  if (badgeCount > 0) {
    BadgedBox(
        badge = {
          Badge(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) {
            Text(if (badgeCount > 9) "9+" else badgeCount.toString())
          }
        }
    ) {
      Icon(
          imageVector = if (selected) tab.selectedIcon else tab.icon,
          contentDescription = stringResource(tab.labelRes),
          modifier = Modifier.size(23.dp),
      )
    }
  } else {
    Icon(
        imageVector = if (selected) tab.selectedIcon else tab.icon,
        contentDescription = stringResource(tab.labelRes),
        modifier = Modifier.size(23.dp),
    )
  }
}

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
      is Activity -> this
      is ContextWrapper -> baseContext.findActivity()
      else -> null
    }
