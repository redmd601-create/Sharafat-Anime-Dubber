package com.example.data.network

import com.example.AppConfig
import com.example.data.JsonParsers
import com.example.data.local.AppPreferences
import com.example.model.PingDiagnostics
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

class HostBlockedException(
    message: String =
        "The server is blocking the app (browser check). Ask the site owner to host the API on a server without a browser check."
) : IOException(message)

class ApiException(
    override val message: String,
    val code: String? = null,
    val httpStatus: Int = 0,
) : IOException(message)

data class ResolvedDownloadUrl(
    val url: String,
    val cookie: String?,
)

class NetworkClient(
    private val preferences: AppPreferences,
    private val onUnauthorized: () -> Unit,
) {
  private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
  private val imageSolveLock = Any()

  val httpClient: OkHttpClient =
      OkHttpClient.Builder()
          .connectTimeout(AppConfig.CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)
          .readTimeout(AppConfig.READ_TIMEOUT_SEC, TimeUnit.SECONDS)
          .writeTimeout(AppConfig.WRITE_TIMEOUT_SEC, TimeUnit.SECONDS)
          .followRedirects(true)
          .followSslRedirects(true)
          .build()

  val downloadClient: OkHttpClient =
      httpClient
          .newBuilder()
          .readTimeout(60L, TimeUnit.SECONDS)
          .build()

  /**
   * Dedicated OkHttp client for Coil images and offline artwork caching. Uses the exact same
   * Chrome User-Agent as API requests (InfinityFree binds `__test` cookies to IP + User-Agent),
   * sends a same-site Referer only for the app's own host, solves `slowAES.decrypt` HTML responses
   * on the fly with synchronized single-retry, handles CDN 403 Referer fallback, and rejects final
   * HTML responses so Coil never caches an error page as a valid image.
   */
  val imageClient: OkHttpClient =
      OkHttpClient.Builder()
          .dispatcher(
              Dispatcher().apply {
                maxRequests = 24
                maxRequestsPerHost = 10
              }
          )
          .connectionPool(ConnectionPool(10, 2, TimeUnit.MINUTES))
          .connectTimeout(10L, TimeUnit.SECONDS)
          .readTimeout(15L, TimeUnit.SECONDS)
          .followRedirects(true)
          .followSslRedirects(true)
          .addInterceptor { chain ->
            val req = chain.request()
            val originalUrl = req.url.toString()
            val origin = BrowserCheckSolver.originOf(originalUrl)
            val host = BrowserCheckSolver.hostOf(originalUrl)
            val baseHost = BrowserCheckSolver.hostOf(AppConfig.normalizedBaseUrl())
            val isSameSite =
                host.equals(baseHost, ignoreCase = true) ||
                    (baseHost.isNotEmpty() && host.endsWith(".$baseHost", ignoreCase = true))

            fun buildImageReq(url: String, cookie: String?, referer: String?): Request {
              val b =
                  req.newBuilder()
                      .url(url)
                      .header("User-Agent", AppConfig.USER_AGENT)
                      .header("Accept", "image/webp,image/png,image/jpeg,image/gif,image/*,*/*;q=0.8")
                      .header("Accept-Language", "en-US,en;q=0.9")
              if (!referer.isNullOrBlank()) b.header("Referer", referer) else b.removeHeader("Referer")
              if (!cookie.isNullOrBlank()) b.header("Cookie", cookie) else b.removeHeader("Cookie")
              return b.build()
            }

            val initialReferer = if (isSameSite) "${AppConfig.normalizedBaseUrl()}/" else null
            val initialCookie = preferences.getCookieBlocking(origin)
            var activeUrl = originalUrl
            var activeCookie = initialCookie
            var resp = chain.proceed(buildImageReq(activeUrl, activeCookie, initialReferer))

            val ct = resp.header("Content-Type").orEmpty().lowercase()
            val looksNonImage =
                ct.contains("html") ||
                    ct.contains("text/") ||
                    (!ct.startsWith("image/") && !ct.contains("octet-stream") && resp.isSuccessful)
            if (looksNonImage) {
              val snippet = runCatching { resp.peekBody(16_384).string() }.getOrDefault("")
              if (BrowserCheckSolver.isCheckPage(snippet)) {
                val solvedCookie =
                    synchronized(imageSolveLock) {
                      val latest = preferences.getCookieBlocking(origin)
                      if (!latest.isNullOrBlank() && latest != initialCookie) {
                        latest
                      } else {
                        BrowserCheckSolver.solve(snippet)?.also { preferences.setCookieAsync(origin, it) }
                      }
                    }
                resp.close()
                if (solvedCookie.isNullOrBlank()) {
                  throw IOException("Image blocked by host browser check")
                }
                activeCookie = solvedCookie
                activeUrl = BrowserCheckSolver.withQueryParam(originalUrl, "i", "1")
                resp = chain.proceed(buildImageReq(activeUrl, activeCookie, initialReferer))
              }
            }

            if ((resp.code == 403 || resp.code == 401) && !isSameSite) {
              resp.close()
              resp = chain.proceed(buildImageReq(activeUrl, activeCookie, "$origin/"))
            } else if (resp.code == 403 && isSameSite && initialReferer != null) {
              resp.close()
              resp = chain.proceed(buildImageReq(activeUrl, activeCookie, null))
            }

            val finalCt = resp.header("Content-Type").orEmpty().lowercase()
            if (resp.isSuccessful && finalCt.contains("html")) {
              resp.close()
              throw IOException("Server returned HTML instead of image")
            }
            resp
          }
          .build()

  fun buildApiUrl(route: String, params: Map<String, String?> = emptyMap(), appendAbs: Boolean = true): String {
    val base = "${AppConfig.normalizedBaseUrl()}/api.php"
    val parsed = base.toHttpUrlOrNull() ?: throw ApiException("Invalid BASE_URL configuration")
    val builder = parsed.newBuilder().addQueryParameter("r", route)
    params.forEach { (k, v) ->
      if (v != null && v.isNotEmpty()) {
        builder.addQueryParameter(k, v)
      }
    }
    if (appendAbs) {
      builder.setQueryParameter("abs", "1")
    }
    return builder.build().toString()
  }

  suspend fun get(route: String, params: Map<String, String?> = emptyMap()): String {
    val freshParams = params + ("_t" to System.currentTimeMillis().toString())
    val url = buildApiUrl(route, freshParams, appendAbs = true)
    return executeWithRetries(url = url, method = "GET", jsonBody = null).first
  }

  suspend fun post(route: String, body: JSONObject): String {
    val url = buildApiUrl(route, emptyMap(), appendAbs = false)
    return executeWithRetries(url = url, method = "POST", jsonBody = body.toString()).first
  }

  suspend fun pingWithDiagnostics(): PingDiagnostics {
    val baseUrl = AppConfig.normalizedBaseUrl()
    val origin = BrowserCheckSolver.originOf(baseUrl)
    val start = System.currentTimeMillis()
    return try {
      val url = buildApiUrl("ping", emptyMap(), appendAbs = true)
      val (body, checkDetected, checkSolved) = executeWithRetries(url = url, method = "GET", jsonBody = null)
      val ping = JsonParsers.parsePing(body)
      val latency = System.currentTimeMillis() - start
      val (imgUrl, imgStatus) = probeSampleImage()
      PingDiagnostics(
          baseUrl = baseUrl,
          success = ping.ok,
          result = ping,
          browserCheckDetected = checkDetected,
          browserCheckSolved = checkSolved,
          cachedCookiePresent = !preferences.getCookie(origin).isNullOrBlank(),
          latencyMs = latency,
          sampleImageUrl = imgUrl,
          sampleImageStatus = imgStatus,
      )
    } catch (e: HostBlockedException) {
      PingDiagnostics(
          baseUrl = baseUrl,
          success = false,
          errorMessage = e.message,
          hostBlocked = true,
          browserCheckDetected = true,
          browserCheckSolved = false,
          cachedCookiePresent = !preferences.getCookie(origin).isNullOrBlank(),
          latencyMs = System.currentTimeMillis() - start,
      )
    } catch (e: Exception) {
      PingDiagnostics(
          baseUrl = baseUrl,
          success = false,
          errorMessage = e.message ?: "Request failed",
          cachedCookiePresent = !preferences.getCookie(origin).isNullOrBlank(),
          latencyMs = System.currentTimeMillis() - start,
      )
    }
  }

  /**
   * For download URLs hosted on free-host domains that inject InfinityFree's slowAES check, probe
   * with a tiny Range GET (bytes=0-1023) so real media responds 206 while a check page returns the
   * small HTML challenge which we solve and cache.
   */
  suspend fun resolveDownloadUrl(rawUrl: String): ResolvedDownloadUrl =
      withContext(Dispatchers.IO) {
        val host = BrowserCheckSolver.hostOf(rawUrl)
        val origin = BrowserCheckSolver.originOf(rawUrl)
        val existingCookie = preferences.getCookie(origin)
        val baseHost = BrowserCheckSolver.hostOf(AppConfig.normalizedBaseUrl())
        val needsProbe =
            host.equals(baseHost, ignoreCase = true) ||
                AppConfig.DOWNLOAD_CHECK_HOST_REGEX.containsMatchIn(host)
        if (!needsProbe) {
          return@withContext ResolvedDownloadUrl(url = rawUrl, cookie = existingCookie)
        }
        try {
          val probeBuilder =
              Request.Builder()
                  .url(rawUrl)
                  .get()
                  .header("Range", "bytes=0-1023")
                  .header("User-Agent", AppConfig.USER_AGENT)
          if (!existingCookie.isNullOrBlank()) {
            probeBuilder.header("Cookie", existingCookie)
          }
          httpClient.newCall(probeBuilder.build()).execute().use { resp ->
            val contentType = resp.header("Content-Type").orEmpty()
            val snippetBytes =
                resp.body?.byteStream()?.use { stream -> readUpTo(stream, 16_384) } ?: ByteArray(0)
            val snippet = snippetBytes.decodeToString()
            if ((resp.code == 200 || contentType.contains("html", ignoreCase = true)) &&
                BrowserCheckSolver.isCheckPage(snippet)
            ) {
              val solved = BrowserCheckSolver.solve(snippet)
              if (solved != null) {
                preferences.setCookie(origin, solved)
                val updatedUrl = BrowserCheckSolver.withQueryParam(rawUrl, "i", "1")
                return@withContext ResolvedDownloadUrl(url = updatedUrl, cookie = solved)
              }
            }
          }
        } catch (_: Exception) {
          // Fall through and let the download call report a clean error if unreachable.
        }
        val finalUrl =
            if (!existingCookie.isNullOrBlank()) BrowserCheckSolver.withQueryParam(rawUrl, "i", "1") else rawUrl
        ResolvedDownloadUrl(url = finalUrl, cookie = existingCookie)
      }

  private suspend fun executeWithRetries(
      url: String,
      method: String,
      jsonBody: String?,
  ): Triple<String, Boolean, Boolean> {
    var lastError: Throwable? = null
    val delays = longArrayOf(0L, 600L, 1400L)
    for (attempt in delays.indices) {
      if (delays[attempt] > 0L) delay(delays[attempt])
      try {
        return executeWithBrowserCheck(url, method, jsonBody)
      } catch (e: HostBlockedException) {
        throw e
      } catch (e: ApiException) {
        // Do not retry 4xx client errors.
        if (e.httpStatus in 400..499) throw e
        lastError = e
      } catch (e: IOException) {
        lastError = e
      }
    }
    throw (lastError ?: IOException("Network request failed"))
  }

  private suspend fun executeWithBrowserCheck(
      url: String,
      method: String,
      jsonBody: String?,
  ): Triple<String, Boolean, Boolean> =
      withContext(Dispatchers.IO) {
        val origin = BrowserCheckSolver.originOf(url)
        val token = preferences.getToken()
        val storedCookie = preferences.getCookie(origin)

        var response = performSingleRequest(url, method, jsonBody, token, storedCookie)
        var checkDetected = false
        var checkSolved = false

        if (BrowserCheckSolver.isCheckPage(response.body)) {
          checkDetected = true
          val solvedCookie = BrowserCheckSolver.solve(response.body) ?: throw HostBlockedException()
          preferences.setCookie(origin, solvedCookie)
          val retryUrl = BrowserCheckSolver.withQueryParam(url, "i", "1")
          response = performSingleRequest(retryUrl, method, jsonBody, token, solvedCookie)
          if (BrowserCheckSolver.isCheckPage(response.body)) {
            preferences.clearCookie(origin)
            throw HostBlockedException()
          }
          checkSolved = true
        }

        if (response.code == 401) {
          preferences.clearSession()
          onUnauthorized()
          val (errMsg, errCode) = JsonParsers.parseErrorMessage(response.body)
          throw ApiException(errMsg ?: "Session expired. Please log in again.", errCode, 401)
        }

        if (response.code !in 200..299) {
          val (errMsg, errCode) = JsonParsers.parseErrorMessage(response.body)
          throw ApiException(errMsg ?: "Server error (${response.code})", errCode, response.code)
        }

        val trimmed = response.body.trimStart()
        if (trimmed.startsWith("<")) {
          // Non-slowAES HTML error or blocked page.
          if (BrowserCheckSolver.isCheckPage(trimmed)) throw HostBlockedException()
          throw ApiException("Unexpected response from server.", null, response.code)
        }

        Triple(response.body, checkDetected, checkSolved)
      }

  private data class RawResponse(val code: Int, val body: String)

  private fun performSingleRequest(
      url: String,
      method: String,
      jsonBody: String?,
      token: String?,
      cookie: String?,
  ): RawResponse {
    val builder =
        Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("X-App", "1")
            .header("User-Agent", AppConfig.USER_AGENT)
    if (!token.isNullOrBlank()) {
      builder.header("X-Auth-Token", token)
    }
    if (!cookie.isNullOrBlank()) {
      builder.header("Cookie", cookie)
    }
    if (method == "POST") {
      builder.header("Content-Type", "application/json")
      builder.post((jsonBody ?: "{}").toRequestBody(jsonMediaType))
    } else {
      builder
          .cacheControl(CacheControl.FORCE_NETWORK)
          .header("Cache-Control", "no-cache, no-store, must-revalidate")
          .header("Pragma", "no-cache")
          .get()
    }
    httpClient.newCall(builder.build()).execute().use { resp ->
      return RawResponse(code = resp.code, body = resp.body?.string().orEmpty())
    }
  }

  private fun readUpTo(stream: InputStream, maxBytes: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(4096)
    var total = 0
    while (total < maxBytes) {
      val toRead = minOf(buf.size, maxBytes - total)
      val n = stream.read(buf, 0, toRead)
      if (n <= 0) break
      out.write(buf, 0, n)
      total += n
    }
    return out.toByteArray()
  }

  private suspend fun probeSampleImage(): Pair<String?, String?> =
      withContext(Dispatchers.IO) {
        var resolvedUrl: String? = null
        try {
          val homeRaw = get("home")
          val home = JsonParsers.parseHome(homeRaw)
          val rawUrl =
              home.hero.firstOrNull { it.image.isNotBlank() }?.image
                  ?: home.trending.firstOrNull { it.poster.isNotBlank() }?.poster
                  ?: home.sections.flatMap { it.items }.firstOrNull { it.poster.isNotBlank() }?.poster
                  ?: return@withContext (null to "No image URL returned in r=home")
          val resolved = AppConfig.resolveMediaUrl(rawUrl)
          resolvedUrl = resolved
          val req = Request.Builder().url(resolved).get().build()
          imageClient.newCall(req).execute().use { resp ->
            val ct = resp.header("Content-Type").orEmpty().ifBlank { "unknown" }
            val len = resp.body?.contentLength() ?: -1L
            val sizeLabel = if (len > 0L) " • ${len / 1024} KB" else ""
            val status =
                if (resp.isSuccessful) "OK (${resp.code}) • $ct$sizeLabel"
                else "Failed (${resp.code}) • $ct"
            resolved to status
          }
        } catch (e: Exception) {
          resolvedUrl to "Error: ${e.message ?: e::class.java.simpleName}"
        }
      }
}
