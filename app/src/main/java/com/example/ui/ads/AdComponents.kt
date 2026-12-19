package com.example.ui.ads

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Message
import android.os.SystemClock
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.view.ViewGroup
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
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
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.AppConfig
import com.example.R
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.delay

private const val CHROME_PACKAGE = "com.android.chrome"
internal const val RECENT_TAP_WINDOW_MS = 2_500L
internal const val EXTERNAL_OPEN_DEBOUNCE_MS = 1_200L

private val AdBadgeShape = RoundedCornerShape(6.dp)
private val SkipButtonShape = RoundedCornerShape(10.dp)

@Immutable
data class InterstitialAdRequest(
    val id: Long,
    val url: String,
    val countdownSeconds: Int,
    val onComplete: (() -> Unit)? = null,
)

/** Opens a validated HTTP/HTTPS URL in the phone's default browser (with Chrome fallback). */
fun openInExternalBrowser(context: Context, rawUrl: String?): Boolean {
  val safeUrl = AdUrlPolicy.sanitizeExternalHttpUrl(rawUrl) ?: return false
  val uri = Uri.parse(safeUrl)
  val defaultIntent =
      Intent(Intent.ACTION_VIEW, uri).apply {
        addCategory(Intent.CATEGORY_BROWSABLE)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
  if (runCatching { context.startActivity(defaultIntent) }.isSuccess) return true
  val isPlayStore = safeUrl.startsWith("https://play.google.com/store/", ignoreCase = true)
  if (!isPlayStore) {
    val chromeIntent =
        Intent(Intent.ACTION_VIEW, uri).apply {
          addCategory(Intent.CATEGORY_BROWSABLE)
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          setPackage(CHROME_PACKAGE)
        }
    return runCatching { context.startActivity(chromeIntent) }.isSuccess
  }
  return false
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
  data object LaunchFailed : BrowserCheckState
  data class Failed(val elapsedSeconds: Long) : BrowserCheckState
  data class Completed(val elapsedSeconds: Long) : BrowserCheckState
}

/**
 * Opens the Smartlink ad directly in the phone's external browser (no in-app WebView) and checks
 * elapsed away-time on return. Returning before [ad.countdownSeconds] (10s) fails the task;
 * staying at least that long shows completion feedback and unlocks the video/download.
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

  val requiredSeconds = ad.countdownSeconds.coerceAtLeast(1)
  var browserCheckState by remember(ad.id) { mutableStateOf<BrowserCheckState>(BrowserCheckState.Idle) }
  var autoLaunched by remember(ad.id) { mutableStateOf(false) }

  val browserSentAtRealtimeMs = remember(ad.id) { AtomicLong(0L) }
  val appLeftForBrowser = remember(ad.id) { AtomicBoolean(false) }
  val completedNotified = remember(ad.id) { AtomicBoolean(false) }
  val dismissed = remember(ad.id) { AtomicBoolean(false) }

  val canContinue = browserCheckState is BrowserCheckState.Completed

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
    val target = AdUrlPolicy.sanitizeExternalHttpUrl(rawUrl)
    if (target == null) {
      browserCheckState = BrowserCheckState.LaunchFailed
      return false
    }
    val opened = openInExternalBrowser(context, target)
    if (opened) {
      browserSentAtRealtimeMs.set(SystemClock.elapsedRealtime())
      appLeftForBrowser.set(false)
      browserCheckState = BrowserCheckState.WaitingInBrowser
    } else {
      browserSentAtRealtimeMs.set(0L)
      appLeftForBrowser.set(false)
      browserCheckState = BrowserCheckState.LaunchFailed
    }
    return opened
  }

  // Immediately open the phone's browser once online and ready.
  LaunchedEffect(ad.id, splashVisible, isOnline, autoLaunched) {
    if (!splashVisible && isOnline && !autoLaunched && browserCheckState is BrowserCheckState.Idle) {
      autoLaunched = true
      launchBrowserForCheck(ad.url)
    }
  }

  // Auto-proceed briefly after showing the Task Completed confirmation screen.
  LaunchedEffect(ad.id, browserCheckState) {
    if (browserCheckState is BrowserCheckState.Completed) {
      delay(1_200L)
      finishOnce()
    }
  }

  // Enforce the away-time check when the user leaves to the phone's browser and returns.
  DisposableEffect(lifecycleOwner, ad.id) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_PAUSE -> {
          if (browserSentAtRealtimeMs.get() > 0L) {
            appLeftForBrowser.set(true)
          }
        }
        Lifecycle.Event.ON_RESUME -> {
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
    }
  }

  BackHandler(enabled = !splashVisible) {
    if (canContinue) completeAndFinish() else cancelOnce()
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
                  browserCheckState is BrowserCheckState.LaunchFailed -> stringResource(R.string.ad_load_error)
                  !isOnline -> stringResource(R.string.ad_paused_network)
                  else -> stringResource(R.string.ad_browser_checking_title)
                },
            style = MaterialTheme.typography.labelMedium,
            color =
                when {
                  browserCheckState is BrowserCheckState.Completed -> StatusSuccess
                  browserCheckState is BrowserCheckState.Failed -> MaterialTheme.colorScheme.error
                  browserCheckState is BrowserCheckState.LaunchFailed || !isOnline -> StatusWarning
                  else -> StatusWarning
                },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
      }
      Spacer(Modifier.width(8.dp))
      if (canContinue) {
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
                      else -> StatusWarning.copy(alpha = 0.7f)
                    },
                ),
            modifier = Modifier.height(48.dp).widthIn(min = 76.dp).testTag("ad_countdown_badge"),
        ) {
          Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
            Text(
                text =
                    when (browserCheckState) {
                      is BrowserCheckState.Failed -> stringResource(R.string.ad_task_failed_title)
                      else -> "${requiredSeconds}s"
                    },
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                color =
                    if (browserCheckState is BrowserCheckState.Failed) MaterialTheme.colorScheme.error
                    else StatusWarning,
            )
          }
        }
      }
    }

    // Compact notice explaining the 10-second browser check.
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

    Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
      if (!isOnline && browserCheckState !is BrowserCheckState.Completed) {
        Column(
            modifier = Modifier.fillMaxSize().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
          Icon(
              imageVector = Icons.Rounded.WifiOff,
              contentDescription = null,
              tint = StatusWarning,
              modifier = Modifier.size(48.dp),
          )
          Spacer(Modifier.height(14.dp))
          Text(
              text = stringResource(R.string.ad_offline_title),
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onBackground,
              textAlign = TextAlign.Center,
          )
          Spacer(Modifier.height(6.dp))
          Text(
              text = stringResource(R.string.ad_offline_desc),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
          )
          Spacer(Modifier.height(22.dp))
          Row(
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalAlignment = Alignment.CenterVertically,
          ) {
            Button(
                onClick = {
                  onRefreshConnectivity()
                  autoLaunched = false
                  browserCheckState = BrowserCheckState.Idle
                },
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
        }
      } else {
        when (val check = browserCheckState) {
          BrowserCheckState.Idle,
          BrowserCheckState.WaitingInBrowser -> {
            Column(
                modifier = Modifier.fillMaxSize().padding(28.dp).testTag("ad_browser_checking_overlay"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
              Icon(
                  imageVector = Icons.Rounded.Schedule,
                  contentDescription = null,
                  tint = StatusWarning,
                  modifier = Modifier.size(52.dp),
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
              Spacer(Modifier.height(24.dp))
              Button(
                  onClick = { launchBrowserForCheck(ad.url) },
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
          BrowserCheckState.LaunchFailed -> {
            Column(
                modifier = Modifier.fillMaxSize().padding(28.dp).testTag("ad_browser_launch_failed_overlay"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
              Icon(
                  imageVector = Icons.Rounded.ErrorOutline,
                  contentDescription = null,
                  tint = StatusWarning,
                  modifier = Modifier.size(48.dp),
              )
              Spacer(Modifier.height(14.dp))
              Text(
                  text = stringResource(R.string.ad_load_error),
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.onBackground,
                  textAlign = TextAlign.Center,
              )
              Spacer(Modifier.height(22.dp))
              Row(
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
              ) {
                Button(
                    onClick = { launchBrowserForCheck(ad.url) },
                    shape = SkipButtonShape,
                    modifier = Modifier.height(48.dp).testTag("ad_open_browser_button"),
                ) {
                  Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text(stringResource(R.string.ad_open_browser))
                }
                OutlinedButton(
                    onClick = ::cancelOnce,
                    shape = SkipButtonShape,
                    modifier = Modifier.height(48.dp).testTag("ad_close_button"),
                ) {
                  Text(stringResource(R.string.action_close))
                }
              }
            }
          }
          is BrowserCheckState.Failed -> {
            Column(
                modifier = Modifier.fillMaxSize().padding(28.dp).testTag("ad_task_failed_overlay"),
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
                    onClick = { launchBrowserForCheck(ad.url) },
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
                modifier = Modifier.fillMaxSize().padding(28.dp).testTag("ad_task_completed_overlay"),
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
