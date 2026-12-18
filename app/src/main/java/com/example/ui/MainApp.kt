package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import com.example.model.DownloadStatus
import com.example.model.ExploreFilter
import com.example.model.SiteConfig
import com.example.ui.components.AnimeImage
import com.example.ui.components.HostBlockedScreen
import com.example.ui.components.NewEpisodesBanner
import com.example.ui.components.OfflineBanner
import com.example.ui.components.SetupRequiredScreen
import com.example.ui.screens.AccountScreen
import com.example.ui.screens.AnimeDetailScreen
import com.example.ui.screens.DiagnosticsScreen
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.HomeScreen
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
import kotlinx.coroutines.launch

object Routes {
  const val HOME = "home"
  const val EXPLORE = "explore"
  const val DOWNLOADS = "downloads"
  const val SAVED = "saved"
  const val ACCOUNT = "account"
  const val SEARCH = "search"
  const val SETTINGS = "settings"
  const val DIAGNOSTICS = "diagnostics"
  const val ANIME = "anime/{id}"
  const val WATCH = "watch/{id}"

  fun anime(id: Int) = "anime/$id"
  fun watch(id: Int) = "watch/$id"
}

sealed interface DeepLinkTarget {
  data class Episode(val id: Int) : DeepLinkTarget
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

@Composable
fun MainApp(
    container: AppContainer,
    appViewModel: AppViewModel,
    deepLinks: SharedFlow<DeepLinkTarget>,
) {
  val siteConfig by appViewModel.siteConfig.collectAsStateWithLifecycle()

  AnimeNeonTheme(accentHex = siteConfig.accent) {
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

    val user by appViewModel.user.collectAsStateWithLifecycle()
    val networkState by appViewModel.networkState.collectAsStateWithLifecycle()
    val wifiOnly by appViewModel.wifiOnly.collectAsStateWithLifecycle()
    val downloads by appViewModel.downloads.collectAsStateWithLifecycle()
    val downloadsByEpisode by appViewModel.downloadsByEpisode.collectAsStateWithLifecycle()
    val totalStorageBytes by appViewModel.totalStorageBytes.collectAsStateWithLifecycle()
    val showSplash by appViewModel.showSplash.collectAsStateWithLifecycle()
    val hostBlocked by appViewModel.hostBlocked.collectAsStateWithLifecycle()
    val noticeDismissed by appViewModel.noticeDismissed.collectAsStateWithLifecycle()
    val newEpisodes by appViewModel.newEpisodes.collectAsStateWithLifecycle()
    val pendingUpdate by appViewModel.pendingUpdate.collectAsStateWithLifecycle()
    val continueWatching by appViewModel.continueWatching.collectAsStateWithLifecycle()
    val savedItems by appViewModel.savedItems.collectAsStateWithLifecycle()
    val savedLoading by appViewModel.savedLoading.collectAsStateWithLifecycle()
    val savedError by appViewModel.savedError.collectAsStateWithLifecycle()
    val savedIds by appViewModel.savedIds.collectAsStateWithLifecycle()

    val homeVm: HomeViewModel = viewModel(factory = viewModelFactory { HomeViewModel(container.repository) })
    val exploreVm: ExploreViewModel = viewModel(factory = viewModelFactory { ExploreViewModel(container.repository) })
    val accountVm: AccountViewModel = viewModel(factory = viewModelFactory { AccountViewModel(container.repository) })

    val homeState by homeVm.state.collectAsStateWithLifecycle()
    val exploreState by exploreVm.state.collectAsStateWithLifecycle()
    val authState by accountVm.authState.collectAsStateWithLifecycle()

    var playerFullscreen by remember { mutableStateOf(false) }
    var lastBackPressMs by remember { mutableLongStateOf(0L) }
    var pendingExploreFilter by remember { mutableStateOf<ExploreFilter?>(null) }

    val startDestination = remember { if (appViewModel.initialOffline) Routes.DOWNLOADS else Routes.HOME }

    // Runtime notification permission request (Android 13+) when first download starts.
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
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
      navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
      }
    }

    fun openExploreWith(filter: ExploreFilter) {
      pendingExploreFilter = filter
      exploreVm.applyFilter(filter, force = false)
      navigateToTab(Routes.EXPLORE)
    }

    fun openExternalUrl(url: String) {
      val trimmed = url.trim()
      if (trimmed.isEmpty()) return
      runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(trimmed)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
      }.onFailure {
        appViewModel.emitMessage("Could not open link")
      }
    }

    fun shareText(title: String, url: String) {
      val intent =
          Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, "$title\n$url")
          }
      runCatching { context.startActivity(Intent.createChooser(intent, "Share via")) }
    }

    LaunchedEffect(Unit) {
      appViewModel.openLoginEvents.collect {
        navigateToTab(Routes.ACCOUNT)
      }
    }

    LaunchedEffect(Unit) {
      appViewModel.reconnectedEvents.collect {
        homeVm.load(forceRefresh = true)
        exploreVm.refresh()
      }
    }

    LaunchedEffect(Unit) {
      deepLinks.collect { target ->
        when (target) {
          is DeepLinkTarget.Episode -> navController.navigate(Routes.watch(target.id))
          DeepLinkTarget.Downloads -> navigateToTab(Routes.DOWNLOADS)
        }
      }
    }

    LaunchedEffect(homeState.hostBlocked, exploreState.hostBlocked, authState.hostBlocked) {
      if (homeState.hostBlocked || exploreState.hostBlocked || authState.hostBlocked) {
        appViewModel.markHostBlocked(true)
      }
    }

    LaunchedEffect(authState.successMessage) {
      authState.successMessage?.let { msg ->
        appViewModel.emitMessage(msg)
        accountVm.clearMessages()
      }
    }

    val isTopTab = currentRoute in TOP_TABS.map { it.route }
    val activeDownloadCount =
        remember(downloads) {
          downloads.count { it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED }
        }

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
      if (hostBlocked && currentRoute != Routes.DOWNLOADS && currentRoute != Routes.DIAGNOSTICS && currentRoute != Routes.SETTINGS) {
        HostBlockedScreen(
            onRetry = { appViewModel.retryAfterHostBlock() },
            onOpenDownloads = {
              appViewModel.markHostBlocked(false)
              navigateToTab(Routes.DOWNLOADS)
            },
            modifier = Modifier.fillMaxSize(),
        )
      } else {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
          val useRail = maxWidth >= 640.dp && isTopTab && !playerFullscreen
          val showBottomBar = !useRail && isTopTab && !playerFullscreen

          Scaffold(
              containerColor = MaterialTheme.colorScheme.background,
              contentWindowInsets = WindowInsets(0, 0, 0, 0),
              snackbarHost = { SnackbarHost(snackbarHostState) },
              topBar = {
                if (isTopTab && !playerFullscreen) {
                  Column {
                    BrandTopBar(
                        config = siteConfig,
                        onSearchClick = { navController.navigate(Routes.SEARCH) },
                    )
                    if (!networkState.isOnline) {
                      OfflineBanner(showingCached = currentRoute == Routes.HOME && homeState.fromOfflineCache)
                    }
                    newEpisodes?.let { banner ->
                      NewEpisodesBanner(
                          count = banner.count,
                          onClick = {
                            appViewModel.dismissNewEpisodes()
                            navController.navigate(Routes.watch(banner.firstItem.episodeId))
                          },
                          onDismiss = { appViewModel.dismissNewEpisodes() },
                      )
                    }
                  }
                }
              },
              bottomBar = {
                if (showBottomBar) {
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
                            onClick = { navigateToTab(tab.route) },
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
              },
          ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
              if (useRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxHeight(),
                ) {
                  TOP_TABS.forEach { tab ->
                    val selected = currentRoute == tab.route
                    NavigationRailItem(
                        selected = selected,
                        onClick = { navigateToTab(tab.route) },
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

              NavHost(
                  navController = navController,
                  startDestination = startDestination,
                  modifier = Modifier.weight(1f).fillMaxHeight(),
              ) {
                composable(Routes.HOME) {
                  HomeScreen(
                      uiState = homeState,
                      notice = siteConfig.notice,
                      noticeDismissed = noticeDismissed,
                      continueWatching = continueWatching,
                      onRefresh = {
                        homeVm.load(forceRefresh = true)
                        appViewModel.refreshAppConfig()
                        appViewModel.refreshContinueWatching()
                      },
                      onDismissNotice = { appViewModel.dismissNotice() },
                      onOpenAnime = { id -> navController.navigate(Routes.anime(id)) },
                      onOpenEpisode = { id -> navController.navigate(Routes.watch(id)) },
                      onOpenExternalLink = ::openExternalUrl,
                      onOpenExplore = ::openExploreWith,
                      onOpenDownloads = { navigateToTab(Routes.DOWNLOADS) },
                  )
                }

                composable(Routes.EXPLORE) {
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
                  DownloadsScreen(
                      downloads = downloads,
                      totalStorageBytes = totalStorageBytes,
                      isOnline = networkState.isOnline,
                      isWifi = networkState.isWifi,
                      wifiOnly = wifiOnly,
                      onPlayEpisode = { epId -> navController.navigate(Routes.watch(epId)) },
                      onCancelDownload = { appViewModel.cancelDownload(it) },
                      onRetryDownload = { appViewModel.retryDownload(it) },
                      onDeleteDownload = { appViewModel.deleteDownload(it) },
                      onDeleteAll = { appViewModel.deleteAllDownloads() },
                  )
                }

                composable(Routes.SAVED) {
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
                      onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                      onShareApp = { shareText(siteConfig.siteName, AppConfig.normalizedBaseUrl()) },
                      onLogout = { accountVm.logout() },
                      onToast = { appViewModel.emitMessage(it) },
                  )
                }

                composable(Routes.SEARCH) { entry ->
                  val searchVm: SearchViewModel =
                      viewModel(entry, factory = viewModelFactory { SearchViewModel(container.repository) })
                  val searchState by searchVm.state.collectAsStateWithLifecycle()
                  val recents by searchVm.recentSearches.collectAsStateWithLifecycle()
                  LaunchedEffect(searchState.hostBlocked) {
                    if (searchState.hostBlocked) appViewModel.markHostBlocked(true)
                  }
                  SearchScreen(
                      uiState = searchState,
                      recentSearches = recents,
                      onBack = { navController.popBackStack() },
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
                      viewModel(entry, factory = viewModelFactory { DetailViewModel(animeId, container.repository) })
                  val detailState by detailVm.state.collectAsStateWithLifecycle()
                  val isSaved = savedIds.contains(animeId)
                  val continueItem = remember(continueWatching, animeId) { continueWatching.firstOrNull { it.animeId == animeId } }
                  LaunchedEffect(detailState.hostBlocked) {
                    if (detailState.hostBlocked) appViewModel.markHostBlocked(true)
                  }
                  AnimeDetailScreen(
                      uiState = detailState,
                      isSaved = isSaved,
                      continueItem = continueItem,
                      downloadsByEpisode = downloadsByEpisode,
                      onBack = { navController.popBackStack() },
                      onRetry = { detailVm.load(true) },
                      onSelectSeason = { detailVm.selectSeason(it) },
                      onWatchEpisode = { epId -> navController.navigate(Routes.watch(epId)) },
                      onToggleSave = { appViewModel.toggleSave(animeId, isSaved) },
                      onShare = { title -> shareText(title, AppConfig.shareAnimeUrl(animeId, siteConfig.shareBase)) },
                      onDownloadEpisode = { appViewModel.enqueueDownload(it) },
                      onDownloadSeason = { appViewModel.enqueueSeason(it) },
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
                          factory = viewModelFactory { WatchViewModel(episodeId, container.repository, container.downloads) },
                      )
                  val watchState by watchVm.state.collectAsStateWithLifecycle()
                  LaunchedEffect(watchState.hostBlocked) {
                    if (watchState.hostBlocked) appViewModel.markHostBlocked(true)
                  }
                  WatchScreen(
                      uiState = watchState,
                      isOnline = networkState.isOnline,
                      isFullscreen = playerFullscreen,
                      savedIds = savedIds,
                      downloadsByEpisode = downloadsByEpisode,
                      onFullscreenChange = { playerFullscreen = it },
                      onBack = {
                        playerFullscreen = false
                        navController.popBackStack()
                      },
                      onRetry = {
                        val curId = watchState.data?.episode?.id ?: episodeId
                        watchVm.loadEpisode(curId, forceRefresh = true)
                      },
                      onSelectEpisode = { newId -> watchVm.loadEpisode(newId) },
                      onSelectSeason = { watchVm.selectSeason(it) },
                      onToggleSave = { animeId, currentlySaved ->
                        appViewModel.toggleSave(animeId, currentlySaved) { next -> watchVm.setSaved(next) }
                      },
                      onShareEpisode = { epId, label ->
                        shareText(label, AppConfig.shareEpisodeUrl(epId, siteConfig.shareBase))
                      },
                      onReportProgress = { appViewModel.recordLocalProgressImmediate(it) },
                      onReportView = { watchVm.reportViewOnce(it) },
                      onDownloadEpisode = { appViewModel.enqueueDownload(it) },
                      onCancelDownload = { appViewModel.cancelDownload(it) },
                      onRetryDownload = { appViewModel.retryDownload(it) },
                      onDeleteDownload = { appViewModel.deleteDownload(it) },
                      onOpenAnime = { animeId ->
                        playerFullscreen = false
                        navController.navigate(Routes.anime(animeId))
                      },
                  )
                }

                composable(Routes.SETTINGS) {
                  SettingsScreen(
                      wifiOnly = wifiOnly,
                      totalStorageBytes = totalStorageBytes,
                      onBack = { navController.popBackStack() },
                      onToggleWifiOnly = { appViewModel.setWifiOnly(it) },
                      onDeleteAllDownloads = { appViewModel.deleteAllDownloads() },
                      onClearCache = { appViewModel.clearCache() },
                      onOpenDiagnostics = { navController.navigate(Routes.DIAGNOSTICS) },
                  )
                }

                composable(Routes.DIAGNOSTICS) {
                  val diagLoading by accountVm.diagLoading.collectAsStateWithLifecycle()
                  val diagResult by accountVm.diagResult.collectAsStateWithLifecycle()
                  DiagnosticsScreen(
                      loading = diagLoading,
                      result = diagResult,
                      onBack = { navController.popBackStack() },
                      onRunTest = { accountVm.runDiagnostics() },
                  )
                }
              }
            }
          }
        }
      }

      // App update dialog (dismissible for 24 h).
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
                    openExternalUrl(update.apkUrl)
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

      // Animated splash overlay fading out into the app.
      SplashOverlay(visible = showSplash, config = siteConfig)
    }
  }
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
      if (config.logo.isNotBlank()) {
        AnimeImage(
            model = config.logo,
            contentDescription = config.siteName,
            placeholderRes = R.drawable.ic_anime_launcher_1797555399641,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)),
        )
      } else {
        Image(
            painter = painterResource(R.drawable.ic_anime_launcher_1797555399641),
            contentDescription = config.siteName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)),
        )
      }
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
