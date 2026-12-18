# Sharafat Anime

Native Android anime streaming and offline download client built with **Kotlin**, **Jetpack Compose**, and **Media3 ExoPlayer** — connected directly to your existing PHP + MySQL website JSON API with no separate backend and no Firebase.

> **Note on platform stack:** This Android build environment compiles native Kotlin + Jetpack Compose Gradle apps (rather than React + Vite + Capacitor), so every feature, API endpoint, InfinityFree `slowAES` AES-128-CBC challenge solver, custom video player, private download manager, and offline flow from your specification is implemented natively for smooth performance on 3–4 GB RAM phones.

## Configuration

Edit `app/src/main/java/com/example/AppConfig.kt`:

```kotlin
const val BASE_URL: String = "https://sharafatanimedubber.site.je" // no trailing slash
const val APP_VERSION: String = "1.0.0"
```

If `BASE_URL` contains `YOUR-SITE-URL-HERE`, the app displays a full-screen setup prompt. On launch, the app fetches `GET /api.php?r=app_config&abs=1` and caches `site_name`, `logo`, and `accent` (fallback `#d946ef`) in DataStore Preferences.

## Build & Run Commands

Requires **JDK 17+** and the **Android SDK** (configured via `ANDROID_SDK_ROOT`):

```bash
# Build debug APK
./gradlew assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk

# Build release bundle (AAB)
./gradlew bundleRelease

# Run local unit tests
./gradlew :app:testDebugUnitTest
```

## Permissions (`app/src/main/AndroidManifest.xml`)

- `android.permission.INTERNET`
- `android.permission.ACCESS_NETWORK_STATE`
- `android.permission.POST_NOTIFICATIONS` (requested at runtime on Android 13+ when starting the first download)
- `android:usesCleartextTraffic="false"`
- No broad external storage permissions are required; downloaded videos and thumbnails are stored strictly in private app storage (`filesDir/downloads/`) with a `.nomedia` marker so they never appear in the phone gallery or file manager.

## Key Modules

- `AppConfig.kt` — `BASE_URL`, `APP_VERSION`, timeouts, cache TTLs, share/admin URL helpers.
- `data/network/BrowserCheckSolver.kt` — Native `AES/CBC/NoPadding` (`slowAES.decrypt`) solver producing `__test=<hex>`.
- `data/network/NetworkClient.kt` — OkHttp client sending `&abs=1`, `Accept: application/json`, `X-App: 1`, `X-Auth-Token`, per-origin `__test` cookie reuse, single-retry challenge solve + `HostBlockedException`, 401 session reset, network retries, and Range-probe cookie resolution for free-host downloads.
- `data/local/AppPreferences.kt` & `CacheDatabase.kt` — DataStore Preferences + Room offline cache (`home`, `categories`, `genres`, `anime`, `episode`) and download index.
- `data/download/DownloadManager.kt` — Single-active-item queue, Wi-Fi-only gating, HTML-response validation (`< 50 KB`), cancel/delete cleanup, crash/restart recovery, and completion notifications.
- `ui/player/AnimeVideoPlayer.kt` — Custom Media3 ExoPlayer overlay (no native controls) with buffered seek bar, double-tap seek without revealing controls, speed selector (`0.5x`–`2x`), landscape fullscreen orientation lock, keep-awake, resume, 8 s view reporting, 15 s progress sync, and 5 s next-episode autoplay countdown.
- `ui/screens/SettingsAndDiagnosticsScreens.kt` — Wi-Fi-only toggle, storage used, clear cache, delete all downloads, and hidden **Diagnostics** screen (long-press app version).

## On-Device Test Checklist

1. **Home loads**: Splash fades into Home; hero slider auto-advances every 5 s and opens anime/links on tap.
2. **Top Trending & sections**: Top Trending row displays large outlined rank numbers (`1, 2, 3…`); category, newest, and top-rated rows appear; pull-to-refresh works.
3. **Explore & Search**: Category/genre chips, Type and Sort dropdowns, and infinite scroll work; Search auto-focuses, debounces (350 ms), and saves recent searches.
4. **Account & Saved**: Guest can browse/watch/download; Sign up / Log in works; Save toggles and populates the Saved tab; admin users see the Admin panel link.
5. **Watch & Seek**: `"Episode N"` appears above the sticky 16:9 player; dragging the seek bar updates smoothly and seeks once on release without desync; buffered bar is visible.
6. **Double-tap seek**: Double-tapping left/right thirds seeks `-10 s` / `+10 s` with a flash indicator **without** showing the player controls; double-tapping the center pauses/plays.
7. **Fullscreen & Back**: Fullscreen locks to landscape and hides status/navigation bars; exit button or Android Back restores portrait and bars; double-press Back on Home exits.
8. **Private Download & Offline**: Download an episode (live progress shows); confirm it does **not** appear in the gallery or file manager; enable Airplane Mode, reopen the app (opens directly on Downloads), play the episode offline, and confirm next-episode navigation stays within downloaded episodes.
9. **Delete & Settings**: Delete a single download and test Delete all; toggle Wi-Fi only; long-press App version in Settings to run the `r=ping` Diagnostics check.
10. **Update dialog**: When `app_config.update.version` is higher than `APP_VERSION`, confirm the Update dialog shows `note`, opens `apk_url`, and **Later** dismisses it for 24 h.
