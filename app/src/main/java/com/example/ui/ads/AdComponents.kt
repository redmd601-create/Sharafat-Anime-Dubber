package com.example.ui.ads

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.annotation.RequiresApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.AppConfig
import com.example.R
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.viewmodel.AppViewModel
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.hypot
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private const val CHROME_PACKAGE = "com.android.chrome"
internal const val RECENT_TAP_WINDOW_MS = 2_500L
private const val FALLBACK_TAP_DELAY_MS = 750L
internal const val EXTERNAL_OPEN_DEBOUNCE_MS = 1_200L
private const val SOCIAL_BAR_INITIAL_DELAY_MS = 60_000L
private const val SOCIAL_BAR_REPEAT_COOLDOWN_MS = 240_000L
private const val SOCIAL_BAR_MAX_PER_SESSION = 4

private val AdBadgeShape = RoundedCornerShape(6.dp)
private val SkipButtonShape = RoundedCornerShape(10.dp)
private val SocialBarCloseBg = Color(0xCC0B0B12)

private const val MEASURE_SOCIAL_BAR_JS =
    "(function(){" +
        "var m=0;var sel='div,iframe,a,aside,section,ins,span,img,article,button';" +
        "function scan(root){if(!root||!root.querySelectorAll)return;" +
        "var list=root.querySelectorAll(sel);" +
        "for(var i=0;i<list.length;i++){var el=list[i];" +
        "if(el.shadowRoot)scan(el.shadowRoot);" +
        "var r=el.getBoundingClientRect();var s=window.getComputedStyle(el);" +
        "if(r.width>=60&&r.height>=24&&s.display!=='none'&&s.visibility!=='hidden'&&parseFloat(s.opacity||'1')>0.05){" +
        "if(r.height>m)m=r.height;}}}" +
        "scan(document.documentElement);" +
        "var roots=window.__sbRoots||[];" +
        "for(var j=0;j<roots.length;j++){scan(roots[j]);}" +
        "if(m===0&&window.__sbErr===1)return -1;" +
        "return Math.round(m);})();"

@Immutable
data class InterstitialAdRequest(
    val id: Long,
    val url: String,
    val countdownSeconds: Int,
    val onComplete: (() -> Unit)? = null,
)

/** Opens a validated HTTP/HTTPS URL in Chrome first, or directly via Android for Play Store links. */
fun openInExternalBrowser(context: Context, rawUrl: String?): Boolean {
  val safeUrl = AdUrlPolicy.sanitizeExternalHttpUrl(rawUrl) ?: return false
  val uri = Uri.parse(safeUrl)
  val isPlayStore = safeUrl.startsWith("https://play.google.com/store/", ignoreCase = true)
  if (!isPlayStore) {
    val chromeIntent =
        Intent(Intent.ACTION_VIEW, uri).apply {
          addCategory(Intent.CATEGORY_BROWSABLE)
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          setPackage(CHROME_PACKAGE)
        }
    if (runCatching { context.startActivity(chromeIntent) }.isSuccess) return true
  }
  val defaultIntent =
      Intent(Intent.ACTION_VIEW, uri).apply {
        addCategory(Intent.CATEGORY_BROWSABLE)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
  return runCatching { context.startActivity(defaultIntent) }.isSuccess
}

@SuppressLint("SetJavaScriptEnabled")
internal fun configureSandboxedAdSettings(settings: WebSettings) {
  settings.javaScriptEnabled = true
  settings.domStorageEnabled = true
  settings.allowFileAccess = false
  settings.allowContentAccess = false
  @Suppress("DEPRECATION")
  settings.setGeolocationEnabled(false)
  settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
  settings.mediaPlaybackRequiresUserGesture = false
  settings.cacheMode = WebSettings.LOAD_DEFAULT
  settings.setSupportMultipleWindows(true)
  settings.javaScriptCanOpenWindowsAutomatically = false
  settings.loadWithOverviewMode = true
  settings.useWideViewPort = true
  settings.setSupportZoom(false)
  settings.builtInZoomControls = false
  settings.displayZoomControls = false
  settings.userAgentString = AppConfig.USER_AGENT
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
    settings.safeBrowsingEnabled = true
  }
}

internal fun enableAdCookies(webView: WebView) {
  runCatching {
    val cm = CookieManager.getInstance()
    cm.setAcceptCookie(true)
    cm.setAcceptThirdPartyCookies(webView, true)
  }
}

private val SafeDetachedWebViewClient =
    object : WebViewClient() {
      @RequiresApi(Build.VERSION_CODES.O)
      override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean = true
    }

internal fun destroyWebViewCleanly(webView: WebView, destroyed: AtomicBoolean = AtomicBoolean(false)) {
  if (!destroyed.compareAndSet(false, true)) return
  runCatching {
    webView.setOnTouchListener(null)
    webView.setDownloadListener(null)
    webView.stopLoading()
    webView.onPause()
    webView.webChromeClient = null
    webView.webViewClient = SafeDetachedWebViewClient
    (webView.parent as? ViewGroup)?.removeView(webView)
    webView.removeAllViews()
    webView.destroy()
  }
}

internal fun createSandboxedAdChromeClient(
    mainHandler: Handler,
    handlerToken: Any,
    wasRecentlyTapped: () -> Boolean,
    onPopupUrl: (String?) -> Unit,
    onProgress: ((Int) -> Unit)? = null,
): WebChromeClient =
    object : WebChromeClient() {
      override fun onProgressChanged(view: WebView, newProgress: Int) {
        onProgress?.invoke(newProgress)
      }

      override fun onCreateWindow(
          view: WebView,
          isDialog: Boolean,
          isUserGesture: Boolean,
          resultMsg: Message?,
      ): Boolean {
        if ((!isUserGesture && !wasRecentlyTapped()) || resultMsg == null) return false
        val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
        val temp = runCatching { WebView(view.context) }.getOrNull() ?: return false
        val cleaned = AtomicBoolean(false)
        fun cleanupTemp() = destroyWebViewCleanly(temp, cleaned)
        temp.settings.allowFileAccess = false
        temp.settings.allowContentAccess = false
        temp.webViewClient =
            object : WebViewClient() {
              override fun shouldOverrideUrlLoading(v: WebView, req: WebResourceRequest): Boolean {
                onPopupUrl(req.url?.toString())
                mainHandler.post { cleanupTemp() }
                return true
              }

              @RequiresApi(Build.VERSION_CODES.O)
              override fun onRenderProcessGone(v: WebView, detail: RenderProcessGoneDetail): Boolean {
                cleanupTemp()
                return true
              }
            }
        transport.webView = temp
        resultMsg.sendToTarget()
        mainHandler.postDelayed({ cleanupTemp() }, 2_000L)
        return true
      }

      override fun onJsAlert(view: WebView, url: String?, message: String?, result: JsResult): Boolean {
        result.cancel()
        return true
      }

      override fun onJsConfirm(view: WebView, url: String?, message: String?, result: JsResult): Boolean {
        result.cancel()
        return true
      }

      override fun onJsPrompt(
          view: WebView,
          url: String?,
          message: String?,
          defaultValue: String?,
          result: JsPromptResult,
      ): Boolean {
        result.cancel()
        return true
      }

      override fun onPermissionRequest(request: PermissionRequest) = request.deny()

      override fun onGeolocationPermissionsShowPrompt(origin: String?, callback: GeolocationPermissions.Callback?) {
        callback?.invoke(origin, false, false)
      }
    }

private sealed interface BrowserCheckState {
  data object Idle : BrowserCheckState
  data object WaitingInBrowser : BrowserCheckState
  data class Failed(val elapsedSeconds: Long) : BrowserCheckState
  data class Completed(val elapsedSeconds: Long) : BrowserCheckState
}

/**
 * Full-screen in-app browser interstitial for the Smartlink URL with a 15-second check.
 * Initial HTTPS redirects stay inside the WebView; when sent to the external browser, returning
 * before 15 seconds fails the task while staying 15+ seconds completes it and notifies the user.
 */
@Composable
fun SmartlinkAdOverlay(
    ad: InterstitialAdRequest,
    splashVisible: Boolean,
    isOnline: Boolean,
    onRefreshConnectivity: () -> Unit,
    onDismiss: () -> Unit,
    onCancel: () -> Unit,
    onTaskCompleted: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val latestOnDismiss by rememberUpdatedState(onDismiss)
  val latestOnCancel by rememberUpdatedState(onCancel)
  val latestOnTaskCompleted by rememberUpdatedState(onTaskCompleted)
  val latestSplashVisible by rememberUpdatedState(splashVisible)
  val latestIsOnline by rememberUpdatedState(isOnline)
  val bgArgb = MaterialTheme.colorScheme.background.toArgb()

  val requiredSeconds = ad.countdownSeconds.coerceAtLeast(1)
  var remainingSec by remember(ad.id) { mutableIntStateOf(requiredSeconds) }
  var loadProgress by remember(ad.id) { mutableIntStateOf(0) }
  var isLoading by remember(ad.id) { mutableStateOf(isOnline) }
  var pageReady by remember(ad.id) { mutableStateOf(false) }
  var loadFailed by remember(ad.id) { mutableStateOf(false) }
  var rendererFailed by remember(ad.id) { mutableStateOf(false) }
  var browserCheckState by remember(ad.id) { mutableStateOf<BrowserCheckState>(BrowserCheckState.Idle) }
  var lastOpenedExternalUrl by remember(ad.id) { mutableStateOf(ad.url) }
  var retryKey by remember(ad.id) { mutableIntStateOf(0) }
  var isLifecycleResumed by remember(ad.id) {
    mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
  }

  val webViewRef = remember(ad.id) { AtomicReference<WebView?>(null) }
  val browserSentAtRealtimeMs = remember(ad.id) { AtomicLong(0L) }
  val appLeftForBrowser = remember(ad.id) { AtomicBoolean(false) }
  val completedNotified = remember(ad.id) { AtomicBoolean(false) }
  val dismissed = remember(ad.id) { AtomicBoolean(false) }
  val handlerToken = remember(ad.id) { Any() }
  val mainHandler = remember { Handler(Looper.getMainLooper()) }

  val canSkip =
      browserCheckState is BrowserCheckState.Completed ||
          (browserCheckState is BrowserCheckState.Idle && remainingSec <= 0)
  val hasNetworkIssue = browserCheckState is BrowserCheckState.Idle && (!isOnline || loadFailed || rendererFailed)
  val canCountDown =
      !splashVisible &&
          isOnline &&
          isLifecycleResumed &&
          pageReady &&
          !loadFailed &&
          !rendererFailed &&
          browserCheckState is BrowserCheckState.Idle

  fun isValidRenderedAdUrl(url: String?): Boolean {
    return !url.isNullOrBlank() &&
        (url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true))
  }

  fun finishOnce() {
    if (dismissed.compareAndSet(false, true)) latestOnDismiss()
  }

  fun completeAndFinish() {
    if (completedNotified.compareAndSet(false, true)) {
      latestOnTaskCompleted()
    }
    finishOnce()
  }

  fun cancelOnce() {
    if (dismissed.compareAndSet(false, true)) latestOnCancel()
  }

  fun launchBrowserForCheck(rawUrl: String?): Boolean {
    val target = AdUrlPolicy.sanitizeExternalHttpUrl(rawUrl) ?: return false
    runCatching { CookieManager.getInstance().flush() }
    val opened = openInExternalBrowser(context, target)
    if (opened) {
      lastOpenedExternalUrl = target
      browserSentAtRealtimeMs.set(SystemClock.elapsedRealtime())
      appLeftForBrowser.set(false)
      browserCheckState = BrowserCheckState.WaitingInBrowser
    }
    return opened
  }

  fun triggerRetry() {
    onRefreshConnectivity()
    loadFailed = false
    rendererFailed = false
    pageReady = false
    browserCheckState = BrowserCheckState.Idle
    browserSentAtRealtimeMs.set(0L)
    appLeftForBrowser.set(false)
    isLoading = latestIsOnline
    loadProgress = 5
    retryKey++
  }

  // Keep loading/ready state aligned with live connectivity; auto-retry transient failures on reconnect.
  LaunchedEffect(ad.id, isOnline, splashVisible) {
    if (!isOnline) {
      isLoading = false
      pageReady = false
    } else if (!splashVisible && loadFailed && !rendererFailed && browserCheckState is BrowserCheckState.Idle) {
      triggerRetry()
    } else if (!splashVisible && !pageReady && !rendererFailed && !loadFailed && browserCheckState is BrowserCheckState.Idle) {
      isLoading = true
      loadProgress = 5
    }
  }

  // Fail over cleanly if a connection is stalled (e.g., Wi-Fi with no internet) so the screen never hangs forever.
  LaunchedEffect(ad.id, retryKey, splashVisible, isOnline, pageReady, loadFailed, rendererFailed, browserCheckState) {
    if (splashVisible || !isOnline || pageReady || loadFailed || rendererFailed || browserCheckState !is BrowserCheckState.Idle) {
      return@LaunchedEffect
    }
    delay(15_000L)
    if (!pageReady && !loadFailed && !rendererFailed && browserCheckState is BrowserCheckState.Idle) {
      loadFailed = true
      isLoading = false
    }
  }

  // Tick the in-app countdown only while the ad is visibly rendered, online, and in the foreground.
  LaunchedEffect(ad.id, canCountDown) {
    if (!canCountDown) return@LaunchedEffect
    while (remainingSec > 0) {
      delay(1_000L)
      remainingSec = (remainingSec - 1).coerceAtLeast(0)
    }
  }

  // Auto-proceed briefly after showing the Task Completed confirmation screen.
  LaunchedEffect(ad.id, browserCheckState) {
    if (browserCheckState is BrowserCheckState.Completed) {
      delay(1_200L)
      finishOnce()
    }
  }

  // Pause/resume WebView with lifecycle and enforce the 15-second away-time check on browser return.
  DisposableEffect(lifecycleOwner, ad.id) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_PAUSE -> {
          isLifecycleResumed = false
          if (browserSentAtRealtimeMs.get() > 0L) {
            appLeftForBrowser.set(true)
          }
          runCatching { webViewRef.get()?.onPause() }
        }
        Lifecycle.Event.ON_RESUME -> {
          isLifecycleResumed = true
          runCatching { webViewRef.get()?.onResume() }
          val sentAt = browserSentAtRealtimeMs.get()
          if (sentAt > 0L && appLeftForBrowser.compareAndSet(true, false)) {
            browserSentAtRealtimeMs.set(0L)
            val elapsedSec = ((SystemClock.elapsedRealtime() - sentAt) / 1000L).coerceAtLeast(0L)
            if (elapsedSec >= requiredSeconds.toLong()) {
              browserCheckState = BrowserCheckState.Completed(elapsedSec)
              if (completedNotified.compareAndSet(false, true)) {
                latestOnTaskCompleted()
              }
            } else {
              browserCheckState = BrowserCheckState.Failed(elapsedSec)
            }
          }
        }
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      mainHandler.removeCallbacksAndMessages(handlerToken)
    }
  }

  BackHandler(enabled = !splashVisible) {
    when {
      canSkip -> completeAndFinish()
      browserCheckState is BrowserCheckState.Failed ||
          browserCheckState is BrowserCheckState.WaitingInBrowser ||
          hasNetworkIssue -> cancelOnce()
    }
  }

  Column(
      modifier =
          modifier
              .fillMaxSize()
              .background(MaterialTheme.colorScheme.background)
              .pointerInput(Unit) {}
              .statusBarsPadding()
              .navigationBarsPadding()
              .testTag("smartlink_ad_overlay"),
  ) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
        Box(
            modifier =
                Modifier.clip(AdBadgeShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), AdBadgeShape)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
          Text(
              text = stringResource(R.string.ad_label).uppercase(),
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.primary,
          )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text =
                when {
                  browserCheckState is BrowserCheckState.Completed -> stringResource(R.string.ad_task_completed_title)
                  browserCheckState is BrowserCheckState.Failed -> stringResource(R.string.ad_task_failed_title)
                  browserCheckState is BrowserCheckState.WaitingInBrowser -> stringResource(R.string.ad_browser_checking_title)
                  !isOnline -> stringResource(R.string.ad_paused_network)
                  loadFailed || rendererFailed -> stringResource(R.string.ad_waiting_network)
                  !pageReady -> stringResource(R.string.ad_loading)
                  else -> stringResource(R.string.ad_sponsored)
                },
            style = MaterialTheme.typography.labelMedium,
            color =
                when {
                  browserCheckState is BrowserCheckState.Completed -> StatusSuccess
                  browserCheckState is BrowserCheckState.Failed -> MaterialTheme.colorScheme.error
                  browserCheckState is BrowserCheckState.WaitingInBrowser || hasNetworkIssue -> StatusWarning
                  else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
      }
      Spacer(Modifier.width(8.dp))
      if (canSkip) {
        Button(
            onClick = ::completeAndFinish,
            shape = SkipButtonShape,
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
            modifier = Modifier.height(48.dp).widthIn(min = 96.dp).testTag("ad_skip_button"),
        ) {
          Text(
              text = stringResource(R.string.ad_continue),
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
          )
          Spacer(Modifier.width(2.dp))
          Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
        }
      } else {
        Surface(
            shape = SkipButtonShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border =
                BorderStroke(
                    1.dp,
                    when {
                      browserCheckState is BrowserCheckState.Failed -> MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                      hasNetworkIssue || browserCheckState is BrowserCheckState.WaitingInBrowser ->
                          StatusWarning.copy(alpha = 0.7f)
                      !canCountDown -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                      else -> MaterialTheme.colorScheme.outlineVariant
                    },
                ),
            modifier = Modifier.height(48.dp).widthIn(min = 96.dp).testTag("ad_countdown_badge"),
        ) {
          Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
            Text(
                text =
                    when (browserCheckState) {
                      is BrowserCheckState.Failed -> stringResource(R.string.ad_task_failed_title)
                      is BrowserCheckState.WaitingInBrowser -> "${requiredSeconds}s"
                      else -> stringResource(R.string.ad_skip_in, remainingSec)
                    },
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                color =
                    when {
                      browserCheckState is BrowserCheckState.Failed -> MaterialTheme.colorScheme.error
                      hasNetworkIssue || browserCheckState is BrowserCheckState.WaitingInBrowser -> StatusWarning
                      !canCountDown -> MaterialTheme.colorScheme.onSurfaceVariant
                      else -> MaterialTheme.colorScheme.onSurface
                    },
            )
          }
        }
      }
    }

    // Compact rule strip explaining the 15s check and download-only app rule.
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().testTag("ad_rule_notice"),
    ) {
      Text(
          text = stringResource(R.string.ad_rule_notice),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
      )
    }

    if (isOnline && isLoading && !loadFailed && !rendererFailed && browserCheckState is BrowserCheckState.Idle) {
      LinearProgressIndicator(
          progress = { loadProgress.coerceIn(5, 100) / 100f },
          modifier = Modifier.fillMaxWidth().height(2.dp),
          color = MaterialTheme.colorScheme.primary,
          trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
      )
    } else {
      Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
      key(ad.id, retryKey) {
        val lastTapMs = remember { AtomicLong(0L) }
        val lastExternalOpenMs = remember { AtomicLong(0L) }
        val tapHandledByNav = remember { AtomicBoolean(false) }
        val currentUrl = remember { AtomicReference(ad.url) }
        val isDestroyed = remember { AtomicBoolean(false) }
        val mainFrameErrorSinceStart = remember { AtomicBoolean(false) }
        val upgradedHttpUrls = remember { ConcurrentHashMap.newKeySet<String>() }
        val pendingFallbackRef = remember { AtomicReference<Runnable?>(null) }

        fun wasRecentlyTapped(): Boolean {
          val t = lastTapMs.get()
          return t > 0L && (SystemClock.uptimeMillis() - t) <= RECENT_TAP_WINDOW_MS
        }

        fun cancelPendingFallback() {
          pendingFallbackRef.getAndSet(null)?.let { mainHandler.removeCallbacks(it) }
        }

        fun triggerExternalOpen(rawUrl: String?): Boolean {
          val now = SystemClock.uptimeMillis()
          if (now - lastExternalOpenMs.get() < EXTERNAL_OPEN_DEBOUNCE_MS) return true
          val target = AdUrlPolicy.sanitizeExternalHttpUrl(rawUrl) ?: return false
          lastExternalOpenMs.set(now)
          tapHandledByNav.set(true)
          cancelPendingFallback()
          return launchBrowserForCheck(target)
        }

        if (!splashVisible && !rendererFailed && isOnline) {
          AndroidView(
              factory = { ctx ->
                val touchSlop = ViewConfiguration.get(ctx).scaledTouchSlop.toFloat()
                var downX = 0f
                var downY = 0f
                var downTime = 0L

                WebView(ctx).apply {
                  layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                  setBackgroundColor(bgArgb)
                  configureSandboxedAdSettings(settings)
                  enableAdCookies(this)
                  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                  }
                  setDownloadListener { _, _, _, _, _ -> /* Ignore automatic unsolicited downloads. */ }

                  setOnTouchListener { v, event ->
                    when (event.actionMasked) {
                      MotionEvent.ACTION_DOWN -> {
                        downX = event.x
                        downY = event.y
                        downTime = SystemClock.uptimeMillis()
                      }
                      MotionEvent.ACTION_UP -> {
                        val elapsed = SystemClock.uptimeMillis() - downTime
                        val moved = hypot(event.x - downX, event.y - downY)
                        if (!latestSplashVisible && moved <= touchSlop && elapsed <= 500L) {
                          lastTapMs.set(SystemClock.uptimeMillis())
                          tapHandledByNav.set(false)
                          val hitUrl =
                              runCatching { (v as? WebView)?.hitTestResult?.extra }
                                  .getOrNull()
                                  ?.takeIf { AdUrlPolicy.sanitizeExternalHttpUrl(it) != null }
                          val fallbackUrl = hitUrl ?: runCatching { (v as? WebView)?.url }.getOrNull() ?: currentUrl.get()
                          cancelPendingFallback()
                          val runnable = Runnable {
                            if (!isDestroyed.get() &&
                                !tapHandledByNav.get() &&
                                !latestSplashVisible &&
                                browserCheckState is BrowserCheckState.Idle
                            ) {
                              triggerExternalOpen(fallbackUrl)
                            }
                          }
                          pendingFallbackRef.set(runnable)
                          mainHandler.postAtTime(runnable, handlerToken, SystemClock.uptimeMillis() + FALLBACK_TAP_DELAY_MS)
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
                            triggerExternalOpen(url)
                            return true
                          }
                          if (!request.isForMainFrame) {
                            return !AdUrlPolicy.isAllowedSubframeUrl(url)
                          }
                          if (AdUrlPolicy.isAllowedInAppUrl(url)) {
                            currentUrl.set(url)
                            return false
                          }
                          val upgraded = AdUrlPolicy.upgradeHttpToHttps(url)
                          if (upgraded != null) {
                            if (upgradedHttpUrls.add(upgraded)) {
                              currentUrl.set(upgraded)
                              view.loadUrl(upgraded)
                              return true
                            }
                            currentUrl.set(url)
                            mainFrameErrorSinceStart.set(true)
                            pageReady = false
                            loadFailed = true
                            isLoading = false
                            return true
                          }
                          val normalized = AdUrlPolicy.sanitizeExternalHttpUrl(url)
                          if (normalized != null && AdUrlPolicy.isAllowedInAppUrl(normalized)) {
                            currentUrl.set(normalized)
                            view.loadUrl(normalized)
                            return true
                          }
                          if (normalized != null) {
                            currentUrl.set(normalized)
                            mainFrameErrorSinceStart.set(true)
                            pageReady = false
                            loadFailed = true
                            isLoading = false
                          }
                          return true
                        }

                        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                          mainFrameErrorSinceStart.set(false)
                          if (!url.isNullOrBlank()) currentUrl.set(url)
                          isLoading = true
                          pageReady = false
                        }

                        override fun onPageCommitVisible(view: WebView, url: String?) {
                          if (!mainFrameErrorSinceStart.get() && latestIsOnline && isValidRenderedAdUrl(url)) {
                            pageReady = true
                            loadFailed = false
                          }
                        }

                        override fun onPageFinished(view: WebView, url: String?) {
                          if (!url.isNullOrBlank()) currentUrl.set(url)
                          isLoading = false
                          loadProgress = 100
                          if (!mainFrameErrorSinceStart.get() && latestIsOnline && isValidRenderedAdUrl(url)) {
                            pageReady = true
                            loadFailed = false
                            runCatching { CookieManager.getInstance().flush() }
                          } else if (mainFrameErrorSinceStart.get() || !latestIsOnline) {
                            pageReady = false
                            loadFailed = true
                          }
                        }

                        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                          if (request.isForMainFrame && browserCheckState is BrowserCheckState.Idle) {
                            mainFrameErrorSinceStart.set(true)
                            pageReady = false
                            loadFailed = true
                            isLoading = false
                          }
                        }

                        override fun onReceivedHttpError(
                            view: WebView,
                            request: WebResourceRequest,
                            errorResponse: WebResourceResponse,
                        ) {
                          if (request.isForMainFrame && errorResponse.statusCode >= 400 && browserCheckState is BrowserCheckState.Idle) {
                            mainFrameErrorSinceStart.set(true)
                            pageReady = false
                            loadFailed = true
                            isLoading = false
                          }
                        }

                        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                          handler.cancel()
                          val errUrl = error.url
                          if (errUrl.isNullOrBlank() || errUrl == view.url || errUrl == currentUrl.get()) {
                            mainFrameErrorSinceStart.set(true)
                            pageReady = false
                            loadFailed = true
                            isLoading = false
                          }
                        }

                        @RequiresApi(Build.VERSION_CODES.O)
                        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                          cancelPendingFallback()
                          mainHandler.removeCallbacksAndMessages(handlerToken)
                          if (webViewRef.get() === view) webViewRef.set(null)
                          destroyWebViewCleanly(view, isDestroyed)
                          rendererFailed = true
                          pageReady = false
                          loadFailed = true
                          isLoading = false
                          return true
                        }
                      }

                  webChromeClient =
                      createSandboxedAdChromeClient(
                          mainHandler = mainHandler,
                          handlerToken = handlerToken,
                          wasRecentlyTapped = ::wasRecentlyTapped,
                          onPopupUrl = { triggerExternalOpen(it) },
                          onProgress = { loadProgress = it },
                      )

                  webViewRef.set(this)
                  if (AdUrlPolicy.isAllowedInAppUrl(ad.url)) {
                    loadUrl(ad.url)
                  } else {
                    pageReady = false
                    loadFailed = true
                    isLoading = false
                  }
                }
              },
              onRelease = { wv ->
                cancelPendingFallback()
                mainHandler.removeCallbacksAndMessages(handlerToken)
                if (webViewRef.get() === wv) webViewRef.set(null)
                destroyWebViewCleanly(wv, isDestroyed)
              },
              modifier = Modifier.fillMaxSize(),
          )
        }

        // Cover blank WebView while loading so users never see an empty black screen or tap blindly.
        if (!splashVisible && isOnline && !pageReady && !loadFailed && !rendererFailed && browserCheckState is BrowserCheckState.Idle) {
          Column(
              modifier =
                  Modifier.fillMaxSize()
                      .background(MaterialTheme.colorScheme.background)
                      .pointerInput(Unit) {}
                      .padding(28.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center,
          ) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp),
                strokeWidth = 3.dp,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.ad_loading),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
          }
        }

        // Strict 15-second browser check overlays: Waiting, Failed (<15s), and Completed (>=15s).
        when (val check = browserCheckState) {
          BrowserCheckState.Idle -> Unit
          BrowserCheckState.WaitingInBrowser -> {
            Column(
                modifier =
                    Modifier.fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .pointerInput(Unit) {}
                        .padding(28.dp)
                        .testTag("ad_browser_checking_overlay"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
              Icon(
                  imageVector = Icons.Rounded.Schedule,
                  contentDescription = null,
                  tint = StatusWarning,
                  modifier = Modifier.size(48.dp),
              )
              Spacer(Modifier.height(14.dp))
              Text(
                  text = stringResource(R.string.ad_browser_checking_title),
                  style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                  color = MaterialTheme.colorScheme.onBackground,
                  textAlign = TextAlign.Center,
              )
              Spacer(Modifier.height(10.dp))
              Text(
                  text = stringResource(R.string.ad_browser_checking_desc, requiredSeconds),
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  textAlign = TextAlign.Center,
              )
              Spacer(Modifier.height(22.dp))
              Button(
                  onClick = { launchBrowserForCheck(lastOpenedExternalUrl) },
                  shape = SkipButtonShape,
                  modifier = Modifier.height(48.dp).testTag("ad_reopen_browser_button"),
              ) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.ad_open_browser))
              }
              Spacer(Modifier.height(8.dp))
              TextButton(
                  onClick = ::cancelOnce,
                  modifier = Modifier.height(48.dp).testTag("ad_checking_cancel_button"),
              ) {
                Text(stringResource(R.string.action_cancel))
              }
            }
          }
          is BrowserCheckState.Failed -> {
            Column(
                modifier =
                    Modifier.fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .pointerInput(Unit) {}
                        .padding(28.dp)
                        .testTag("ad_task_failed_overlay"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
              Icon(
                  imageVector = Icons.Rounded.ErrorOutline,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.error,
                  modifier = Modifier.size(52.dp),
              )
              Spacer(Modifier.height(14.dp))
              Text(
                  text = stringResource(R.string.ad_task_failed_title),
                  style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                  color = MaterialTheme.colorScheme.error,
                  textAlign = TextAlign.Center,
              )
              Spacer(Modifier.height(10.dp))
              Text(
                  text = stringResource(R.string.ad_task_failed_desc, check.elapsedSeconds, requiredSeconds),
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  textAlign = TextAlign.Center,
              )
              Spacer(Modifier.height(24.dp))
              Row(
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
              ) {
                Button(
                    onClick = { launchBrowserForCheck(lastOpenedExternalUrl) },
                    shape = SkipButtonShape,
                    modifier = Modifier.height(48.dp).testTag("ad_task_retry_browser_button"),
                ) {
                  Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text(stringResource(R.string.ad_task_retry_browser))
                }
                OutlinedButton(
                    onClick = ::cancelOnce,
                    shape = SkipButtonShape,
                    modifier = Modifier.height(48.dp).testTag("ad_task_failed_close_button"),
                ) {
                  Text(stringResource(R.string.action_close))
                }
              }
            }
          }
          is BrowserCheckState.Completed -> {
            Column(
                modifier =
                    Modifier.fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .pointerInput(Unit) {}
                        .padding(28.dp)
                        .testTag("ad_task_completed_overlay"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
              Icon(
                  imageVector = Icons.Rounded.CheckCircle,
                  contentDescription = null,
                  tint = StatusSuccess,
                  modifier = Modifier.size(56.dp),
              )
              Spacer(Modifier.height(14.dp))
              Text(
                  text = stringResource(R.string.ad_task_completed_title),
                  style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                  color = StatusSuccess,
                  textAlign = TextAlign.Center,
              )
              Spacer(Modifier.height(10.dp))
              Text(
                  text = stringResource(R.string.ad_task_completed_desc, check.elapsedSeconds),
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  textAlign = TextAlign.Center,
              )
              Spacer(Modifier.height(22.dp))
              Button(
                  onClick = ::finishOnce,
                  shape = SkipButtonShape,
                  modifier = Modifier.height(48.dp).testTag("ad_task_completed_continue_button"),
              ) {
                Text(stringResource(R.string.ad_continue))
              }
            }
          }
        }

        if (hasNetworkIssue) {
          Column(
              modifier =
                  Modifier.fillMaxSize()
                      .background(MaterialTheme.colorScheme.background)
                      .pointerInput(Unit) {}
                      .padding(28.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center,
          ) {
            Icon(
                imageVector = if (!isOnline) Icons.Rounded.WifiOff else Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = StatusWarning,
                modifier = Modifier.size(44.dp),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text =
                    if (!isOnline) stringResource(R.string.ad_offline_title)
                    else stringResource(R.string.ad_load_error),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            if (!isOnline) {
              Spacer(Modifier.height(6.dp))
              Text(
                  text = stringResource(R.string.ad_offline_desc),
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  textAlign = TextAlign.Center,
              )
            }
            Spacer(Modifier.height(22.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
              Button(
                  onClick = ::triggerRetry,
                  shape = SkipButtonShape,
                  modifier = Modifier.height(48.dp).testTag("ad_retry_button"),
              ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_retry))
              }
              OutlinedButton(
                  onClick = ::cancelOnce,
                  shape = SkipButtonShape,
                  modifier = Modifier.height(48.dp).testTag("ad_close_button"),
              ) {
                Text(stringResource(R.string.action_close))
              }
            }
            if (isOnline && (loadFailed || rendererFailed)) {
              Spacer(Modifier.height(10.dp))
              TextButton(
                  onClick = { triggerExternalOpen(currentUrl.get() ?: ad.url) },
                  modifier = Modifier.height(48.dp).testTag("ad_open_browser_button"),
              ) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.ad_open_browser))
              }
            }
          }
        }
      }
    }
  }
}

/**
 * Lightweight, sandboxed Social Bar script host mounted once after splash & launch ad finish.
 * Stays 0.dp tall until the script renders visible content, pauses while hidden or in fullscreen,
 * routes ad clicks to Chrome/default browser, and provides a native close button.
 */
@Composable
fun SocialBarAdHost(
    appViewModel: AppViewModel,
    isFullscreen: Boolean,
    includeNavBarPadding: Boolean,
    modifier: Modifier = Modifier,
) {
  val html = remember { AdUrlPolicy.buildSocialBarHtml(AppConfig.AD_SOCIAL_BAR_SCRIPT_URL) } ?: return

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

  var dismissed by remember { mutableStateOf(false) }
  var showCount by remember { mutableIntStateOf(0) }
  var rendererFailed by remember { mutableStateOf(false) }
  var everAllowed by remember { mutableStateOf(false) }
  var hasContent by remember { mutableStateOf(false) }
  var measuredHeightDp by remember { mutableIntStateOf(96) }

  val isActiveForSocialBar =
      !rendererFailed && isOnline && !showSplash && !hasActiveAd && !isAdBlocked && !isFullscreen

  // Wait for genuine active browsing (60s first time, 4m cooldown after close, max 4 times per session)
  // so users are never bombarded right on app launch.
  LaunchedEffect(isActiveForSocialBar, dismissed, showCount) {
    if (!isActiveForSocialBar || showCount >= SOCIAL_BAR_MAX_PER_SESSION) return@LaunchedEffect
    if (everAllowed && !dismissed) return@LaunchedEffect
    val waitMs = if (!everAllowed) SOCIAL_BAR_INITIAL_DELAY_MS else SOCIAL_BAR_REPEAT_COOLDOWN_MS
    delay(waitMs)
    if (!rendererFailed && isOnline && !showSplash && !hasActiveAd && !isAdBlocked && !isFullscreen) {
      dismissed = false
      hasContent = false
      everAllowed = true
      showCount++
    }
  }
  if (!everAllowed || dismissed || rendererFailed) return

  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val webViewRef = remember { AtomicReference<WebView?>(null) }
  val isDestroyed = remember { AtomicBoolean(false) }
  val mainHandler = remember { Handler(Looper.getMainLooper()) }
  val handlerToken = remember { Any() }

  val shouldPause = !isOnline || isFullscreen || showSplash || hasActiveAd || isAdBlocked
  val latestShouldPause by rememberUpdatedState(shouldPause)
  val shouldBeVisible = !shouldPause && hasContent

  LaunchedEffect(shouldPause) {
    val wv = webViewRef.get() ?: return@LaunchedEffect
    if (!isDestroyed.get()) {
      runCatching { if (shouldPause) wv.onPause() else wv.onResume() }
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

  // Continuously probe (including Shadow DOM roots) without a JS bridge, retrying once on failure/timeout.
  LaunchedEffect(shouldPause) {
    if (shouldPause) return@LaunchedEffect
    var ticks = 0
    var retries = 0
    val baseUrl = "${AppConfig.normalizedBaseUrl()}/"
    while (true) {
      delay(
          when {
            ticks < 10 -> 1_500L
            !hasContent -> 4_000L
            else -> 6_000L
          }
      )
      if (latestShouldPause || isDestroyed.get()) break
      ticks++
      val wv = webViewRef.get() ?: continue
      runCatching {
        wv.evaluateJavascript(MEASURE_SOCIAL_BAR_JS) { raw ->
          if (isDestroyed.get()) return@evaluateJavascript
          val h = raw?.trim()?.trim('"')?.toIntOrNull() ?: 0
          when {
            h > 20 -> {
              measuredHeightDp = (h + 12).coerceIn(72, 180)
              hasContent = true
            }
            h == -1 && retries < 2 -> {
              retries++
              hasContent = false
              runCatching { wv.loadDataWithBaseURL(baseUrl, html, "text/html", "UTF-8", null) }
            }
            hasContent -> {
              hasContent = false
            }
          }
        }
      }
      if (!hasContent && ticks == 14 && retries < 1) {
        retries++
        runCatching { wv.loadDataWithBaseURL(baseUrl, html, "text/html", "UTF-8", null) }
      }
    }
  }

  // Keep a 1.dp invisible strip while probing so Chromium keeps JS timers and IntersectionObserver active.
  val containerHeight = if (shouldBeVisible) measuredHeightDp.dp else if (!shouldPause) 1.dp else 0.dp
  val webViewHeight = if (shouldBeVisible) measuredHeightDp.dp else 280.dp
  Box(
      modifier =
          modifier
              .fillMaxWidth()
              .then(if (shouldBeVisible && includeNavBarPadding) Modifier.navigationBarsPadding() else Modifier)
              .height(containerHeight)
              .alpha(if (shouldBeVisible) 1f else 0.01f)
              .clipToBounds()
              .testTag("social_bar_ad_host"),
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
            setDownloadListener { _, _, _, _, _ -> /* Ignore automatic downloads. */ }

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
                    hasContent = false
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
            loadDataWithBaseURL("${AppConfig.normalizedBaseUrl()}/", html, "text/html", "UTF-8", null)
          }
        },
        onRelease = { wv ->
          mainHandler.removeCallbacksAndMessages(handlerToken)
          if (webViewRef.get() === wv) webViewRef.set(null)
          destroyWebViewCleanly(wv, isDestroyed)
        },
        modifier = Modifier.fillMaxWidth().requiredHeight(webViewHeight),
    )

    if (shouldBeVisible) {
      IconButton(
          onClick = { dismissed = true },
          modifier = Modifier.align(Alignment.TopEnd).testTag("social_bar_close_button"),
      ) {
        Box(
            modifier =
                Modifier.size(22.dp)
                    .clip(CircleShape)
                    .background(SocialBarCloseBg)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
          Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = stringResource(R.string.ad_close),
              tint = Color.White,
              modifier = Modifier.size(13.dp),
          )
        }
      }
    }
  }
}

@Composable
fun AdOrPremiumDialog(
    onWatchAd: () -> Unit,
    onGetPremium: () -> Unit,
    onDismiss: () -> Unit,
) {
  AlertDialog(
      onDismissRequest = onDismiss,
      icon = {
        Icon(
            imageVector = Icons.Rounded.WorkspacePremium,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(30.dp),
        )
      },
      title = {
        Text(
            text = stringResource(R.string.ad_choice_title),
            textAlign = TextAlign.Center,
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text(
              text = stringResource(R.string.ad_choice_desc),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
              modifier = Modifier.fillMaxWidth(),
          )
          Button(
              onClick = onWatchAd,
              shape = RoundedCornerShape(12.dp),
              colors =
                  ButtonDefaults.buttonColors(
                      containerColor = MaterialTheme.colorScheme.primary,
                      contentColor = MaterialTheme.colorScheme.onPrimary,
                  ),
              modifier = Modifier.fillMaxWidth().height(50.dp).testTag("ad_choice_watch_ad_button"),
          ) {
            Icon(Icons.Rounded.PlayCircle, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.ad_choice_watch_ad),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            )
          }
          OutlinedButton(
              onClick = onGetPremium,
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
              modifier = Modifier.fillMaxWidth().height(50.dp).testTag("ad_choice_get_premium_button"),
          ) {
            Icon(
                Icons.Rounded.WorkspacePremium,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.ad_choice_get_premium),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            )
          }
        }
      },
      confirmButton = {},
      dismissButton = {
        TextButton(onClick = onDismiss, modifier = Modifier.testTag("ad_choice_cancel_button")) {
          Text(stringResource(R.string.action_cancel))
        }
      },
  )
}

@Composable
fun LoginRequiredForPremiumDialog(
    onGoLogin: () -> Unit,
    onDismiss: () -> Unit,
) {
  AlertDialog(
      onDismissRequest = onDismiss,
      icon = {
        Icon(
            imageVector = Icons.Rounded.Login,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(28.dp),
        )
      },
      title = { Text(stringResource(R.string.ad_choice_login_title)) },
      text = { Text(stringResource(R.string.ad_choice_login_desc)) },
      confirmButton = {
        TextButton(onClick = onGoLogin, modifier = Modifier.testTag("premium_login_prompt_confirm")) {
          Text(stringResource(R.string.ad_choice_go_login))
        }
      },
      dismissButton = {
        TextButton(onClick = onDismiss, modifier = Modifier.testTag("premium_login_prompt_cancel")) {
          Text(stringResource(R.string.action_cancel))
        }
      },
  )
}
