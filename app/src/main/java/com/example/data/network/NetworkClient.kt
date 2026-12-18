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
  private val userAgent =
      "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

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
    val url = buildApiUrl(route, params, appendAbs = true)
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
      PingDiagnostics(
          baseUrl = baseUrl,
          success = ping.ok,
          result = ping,
          browserCheckDetected = checkDetected,
          browserCheckSolved = checkSolved,
          cachedCookiePresent = !preferences.getCookie(origin).isNullOrBlank(),
          latencyMs = System.currentTimeMillis() - start,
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
        if (!AppConfig.DOWNLOAD_CHECK_HOST_REGEX.containsMatchIn(host)) {
          return@withContext ResolvedDownloadUrl(url = rawUrl, cookie = existingCookie)
        }
        try {
          val probeBuilder =
              Request.Builder()
                  .url(rawUrl)
                  .get()
                  .header("Range", "bytes=0-1023")
                  .header("User-Agent", userAgent)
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
            .header("User-Agent", userAgent)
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
      builder.get()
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
}
