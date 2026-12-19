package com.example.ui.ads

import android.graphics.Color as AndroidColor
import android.net.http.SslError
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.AppConfig
import com.example.viewmodel.AppViewModel
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.hypot
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private const val BANNER_REFRESH_MIN_MS = 60_000L

/**
 * Single shared, responsively scaled 728x90 banner ad slot anchored unobtrusively at the bottom of
 * every screen (above the navigation bar). Reuses one sandboxed WebView across routes to avoid
 * scroll jank and memory spikes, and hides automatically when offline, fullscreen, or during an
 * interstitial ad or splash screen.
 */
@Composable
fun BannerAdHost(
    appViewModel: AppViewModel,
    currentRoute: String?,
    isFullscreen: Boolean,
    includeNavBarPadding: Boolean,
    modifier: Modifier = Modifier,
) {
  val html =
      remember {
        AdUrlPolicy.buildBannerAdHtml(
            key = AppConfig.AD_BANNER_KEY,
            scriptUrl = AppConfig.AD_BANNER_SCRIPT_URL,
            width = AppConfig.AD_BANNER_WIDTH,
            height = AppConfig.AD_BANNER_HEIGHT,
        )
      } ?: return

  val isOnline by
      remember(appViewModel) { appViewModel.networkState.map { it.isOnline }.distinctUntilChanged() }
          .collectAsStateWithLifecycle(initialValue = appViewModel.networkState.value.isOnline)
  val showSplash by appViewModel.showSplash.collectAsStateWithLifecycle()
  val hasActiveAd by
      remember(appViewModel) { appViewModel.activeAd.map { it != null }.distinctUntilChanged() }
          .collectAsStateWithLifecycle(initialValue = appViewModel.activeAd.value != null)
  val isAdBlocked by
      remember(appViewModel) { appViewModel.adBlockStatus.map { it.blocked }.distinctUntilChanged() }
          .collectAsStateWithLifecycle(initialValue = appViewModel.adBlockStatus.value.blocked)
  val isPremiumActive by appViewModel.isPremiumActive.collectAsStateWithLifecycle()

  var everAllowed by remember { mutableStateOf(false) }
  var rendererFailed by remember { mutableStateOf(false) }
  var lastLoadedMs by remember { mutableLongStateOf(0L) }

  LaunchedEffect(rendererFailed, isOnline, showSplash, hasActiveAd, isAdBlocked, isPremiumActive) {
    if (!everAllowed && !rendererFailed && isOnline && !showSplash && !hasActiveAd && !isAdBlocked && !isPremiumActive) {
      delay(600L)
      if (!rendererFailed && isOnline && !showSplash && !hasActiveAd && !isAdBlocked && !isPremiumActive) {
        everAllowed = true
      }
    }
  }
  if (!everAllowed || rendererFailed || isPremiumActive) return

  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val webViewRef = remember { AtomicReference<WebView?>(null) }
  val isDestroyed = remember { AtomicBoolean(false) }
  val mainHandler = remember { Handler(Looper.getMainLooper()) }
  val handlerToken = remember { Any() }

  val shouldPause = !isOnline || isFullscreen || showSplash || hasActiveAd || isAdBlocked || isPremiumActive
  val latestShouldPause by rememberUpdatedState(shouldPause)
  val shouldShow = !shouldPause

  LaunchedEffect(shouldPause) {
    val wv = webViewRef.get() ?: return@LaunchedEffect
    if (!isDestroyed.get()) {
      runCatching { if (shouldPause) wv.onPause() else wv.onResume() }
    }
  }

  // Periodically refresh the banner when navigating to a new page (at most once per 60 seconds).
  LaunchedEffect(currentRoute, shouldShow) {
    if (!shouldShow || currentRoute == null) return@LaunchedEffect
    val wv = webViewRef.get() ?: return@LaunchedEffect
    if (isDestroyed.get()) return@LaunchedEffect
    val now = SystemClock.elapsedRealtime()
    if (lastLoadedMs > 0L && now - lastLoadedMs >= BANNER_REFRESH_MIN_MS) {
      lastLoadedMs = now
      runCatching {
        wv.loadDataWithBaseURL("${AppConfig.normalizedBaseUrl()}/", html, "text/html", "UTF-8", null)
      }
    }
  }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      val wv = webViewRef.get() ?: return@LifecycleEventObserver
      if (isDestroyed.get()) return@LifecycleEventObserver
      when (event) {
        Lifecycle.Event.ON_PAUSE -> runCatching { wv.onPause() }
        Lifecycle.Event.ON_RESUME -> if (!latestShouldPause) runCatching { wv.onResume() }
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      mainHandler.removeCallbacksAndMessages(handlerToken)
    }
  }

  Column(
      modifier =
          modifier
              .fillMaxWidth()
              .background(MaterialTheme.colorScheme.surface)
              .then(if (shouldShow && includeNavBarPadding) Modifier.navigationBarsPadding() else Modifier)
              .then(if (!shouldShow) Modifier.height(0.dp).clipToBounds() else Modifier)
              .testTag("banner_ad_host"),
  ) {
    if (shouldShow) {
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
    BoxWithConstraints(
        modifier =
            Modifier.fillMaxWidth()
                .padding(horizontal = if (shouldShow) 6.dp else 0.dp, vertical = if (shouldShow) 3.dp else 0.dp),
        contentAlignment = Alignment.Center,
    ) {
      val aspectHeight = (maxWidth.value * AppConfig.AD_BANNER_HEIGHT / AppConfig.AD_BANNER_WIDTH.toFloat())
      val slotHeight = if (shouldShow) aspectHeight.coerceIn(48f, AppConfig.AD_BANNER_HEIGHT.toFloat()).dp else 0.dp
      Box(
          modifier = Modifier.fillMaxWidth().height(slotHeight).clipToBounds(),
          contentAlignment = Alignment.Center,
      ) {
        AndroidView(
            factory = { ctx ->
              val lastTapMs = AtomicLong(0L)
              val lastOpenMs = AtomicLong(0L)
              val touchSlop = ViewConfiguration.get(ctx).scaledTouchSlop.toFloat()
              var downX = 0f
              var downY = 0f

              fun wasRecentlyTapped(): Boolean {
                val t = lastTapMs.get()
                return t > 0L && (SystemClock.uptimeMillis() - t) <= RECENT_TAP_WINDOW_MS
              }

              fun openClickUrl(url: String?) {
                val now = SystemClock.uptimeMillis()
                if (now - lastOpenMs.get() < EXTERNAL_OPEN_DEBOUNCE_MS) return
                if (openInExternalBrowser(context, url)) lastOpenMs.set(now)
              }

              WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                setBackgroundColor(AndroidColor.TRANSPARENT)
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false
                configureSandboxedAdSettings(settings)
                enableAdCookies(this)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                  setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_BOUND, true)
                }
                setDownloadListener { _, _, _, _, _ -> /* Ignore automatic unsolicited downloads. */ }

                setOnTouchListener { _, event ->
                  when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                      downX = event.x
                      downY = event.y
                    }
                    MotionEvent.ACTION_UP -> {
                      if (hypot(event.x - downX, event.y - downY) <= touchSlop) {
                        lastTapMs.set(SystemClock.uptimeMillis())
                      }
                    }
                  }
                  false
                }

                webViewClient =
                    object : WebViewClient() {
                      override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        val url = request.url?.toString() ?: return true
                        if (request.hasGesture() || wasRecentlyTapped()) {
                          openClickUrl(url)
                          return true
                        }
                        return if (!request.isForMainFrame) !AdUrlPolicy.isAllowedSubframeUrl(url) else true
                      }

                      override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                        handler.cancel()
                      }

                      @RequiresApi(Build.VERSION_CODES.O)
                      override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                        mainHandler.removeCallbacksAndMessages(handlerToken)
                        if (webViewRef.get() === view) webViewRef.set(null)
                        destroyWebViewCleanly(view, isDestroyed)
                        rendererFailed = true
                        return true
                      }
                    }

                webChromeClient =
                    createSandboxedAdChromeClient(
                        mainHandler = mainHandler,
                        handlerToken = handlerToken,
                        wasRecentlyTapped = ::wasRecentlyTapped,
                        onPopupUrl = ::openClickUrl,
                    )

                webViewRef.set(this)
                lastLoadedMs = SystemClock.elapsedRealtime()
                loadDataWithBaseURL("${AppConfig.normalizedBaseUrl()}/", html, "text/html", "UTF-8", null)
              }
            },
            onRelease = { wv ->
              mainHandler.removeCallbacksAndMessages(handlerToken)
              if (webViewRef.get() === wv) webViewRef.set(null)
              destroyWebViewCleanly(wv, isDestroyed)
            },
            modifier = Modifier.fillMaxSize(),
        )
      }
    }
  }
}
