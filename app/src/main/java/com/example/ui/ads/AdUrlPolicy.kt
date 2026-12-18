package com.example.ui.ads

import java.net.URLDecoder

/** Validates external and in-app ad URLs before loading them or launching an external browser. */
object AdUrlPolicy {
  private val PRIVATE_IPV4_REGEX =
      Regex("""^(127\.|10\.|169\.254\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.|0\.).*""")
  private const val INTENT_FALLBACK_KEY = ";S.browser_fallback_url="

  /**
   * Returns a trimmed `http://` or `https://` URL pointing to a non-local, non-private host, or
   * `null` if the URL uses an unsafe scheme (such as `javascript:`, `file:`, `content:`, or
   * `data:`), contains embedded credentials/control characters, or targets a private address.
   * Safe `market://` links are normalized to `https://play.google.com/store/...`, and `intent://`
   * links are accepted only by extracting and validating their `S.browser_fallback_url` value.
   */
  fun sanitizeExternalHttpUrl(raw: String?): String? =
      sanitizeExternalHttpUrlInternal(raw, allowIntentFallback = true)

  private fun sanitizeExternalHttpUrlInternal(raw: String?, allowIntentFallback: Boolean): String? {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty() || trimmed.any { it.isISOControl() }) return null
    val lower = trimmed.lowercase()

    if (lower.startsWith("market://")) {
      return normalizeMarketUrl(trimmed, lower)
    }
    if (allowIntentFallback && lower.startsWith("intent://")) {
      val idx = trimmed.indexOf(INTENT_FALLBACK_KEY)
      if (idx < 0) return null
      val start = idx + INTENT_FALLBACK_KEY.length
      val end = trimmed.indexOf(';', start).let { if (it < 0) trimmed.length else it }
      val encoded = trimmed.substring(start, end)
      if (encoded.isEmpty()) return null
      val decoded = runCatching { URLDecoder.decode(encoded, "UTF-8") }.getOrNull() ?: return null
      return sanitizeExternalHttpUrlInternal(decoded, allowIntentFallback = false)
    }

    val schemeEnd =
        when {
          lower.startsWith("https://") -> 8
          lower.startsWith("http://") -> 7
          else -> return null
        }
    val rest = trimmed.substring(schemeEnd)
    val authorityEnd =
        rest.indexOfFirst { it == '/' || it == '?' || it == '#' }.let { if (it < 0) rest.length else it }
    val authority = rest.substring(0, authorityEnd)
    if (authority.isEmpty() || authority.contains('@') || authority.any { it.isWhitespace() }) {
      return null
    }
    val host =
        if (authority.startsWith('[')) {
          val close = authority.indexOf(']')
          if (close <= 1) return null
          authority.substring(0, close + 1).lowercase()
        } else {
          authority.substringBefore(':').lowercase()
        }.trimEnd('.')
    if (host.isEmpty()) return null
    if (host == "localhost" || host == "[::1]" || host == "::1" || host.endsWith(".local")) {
      return null
    }
    if (host.startsWith("[fe80:") || host.startsWith("[fc") || host.startsWith("[fd")) {
      return null
    }
    if (PRIVATE_IPV4_REGEX.matches(host)) return null
    return trimmed
  }

  private fun normalizeMarketUrl(trimmed: String, lower: String): String? {
    if (trimmed.any { it.isWhitespace() }) return null
    return when {
      lower.startsWith("market://details?") -> {
        val query = trimmed.substring("market://details?".length)
        if (query.isBlank() || query.contains('@')) null
        else "https://play.google.com/store/apps/details?$query"
      }
      lower.startsWith("market://search?") -> {
        val query = trimmed.substring("market://search?".length)
        if (query.isBlank() || query.contains('@')) null
        else "https://play.google.com/store/search?$query"
      }
      lower.startsWith("market://apps/") -> {
        val path = trimmed.substring("market://apps/".length)
        if (path.isBlank() || path.contains('@')) null
        else "https://play.google.com/store/apps/$path"
      }
      else -> null
    }
  }

  /** Upgrades a validated public `http://` URL to `https://` for in-app loading when cleartext is disabled. */
  fun upgradeHttpToHttps(raw: String?): String? {
    val safe = sanitizeExternalHttpUrl(raw) ?: return null
    return if (safe.startsWith("http://", ignoreCase = true)) "https://${safe.substring(7)}" else null
  }

  /** Allows only direct `https://` public URLs inside the app's sandboxed WebView. */
  fun isAllowedInAppUrl(raw: String?): Boolean {
    val trimmed = raw?.trim().orEmpty()
    if (!trimmed.startsWith("https://", ignoreCase = true)) return false
    return sanitizeExternalHttpUrlInternal(trimmed, allowIntentFallback = false) != null
  }

  /** Allows sandboxed subframe URLs commonly used by ad creatives alongside public HTTPS URLs. */
  fun isAllowedSubframeUrl(raw: String?): Boolean {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty() || trimmed.any { it.isISOControl() }) return false
    val lower = trimmed.lowercase()
    if (lower == "about:blank" ||
        lower == "about:srcdoc" ||
        lower.startsWith("blob:") ||
        lower.startsWith("data:text/html") ||
        lower.startsWith("data:image/") ||
        lower.startsWith("data:video/") ||
        lower.startsWith("data:audio/")
    ) {
      return true
    }
    return isAllowedInAppUrl(trimmed)
  }

  /** Builds a minimal transparent HTML host document for a validated HTTPS social-bar script URL. */
  fun buildSocialBarHtml(scriptUrl: String): String? {
    if (!isAllowedInAppUrl(scriptUrl)) return null
    if (scriptUrl.any { it == '"' || it == '\'' || it == '<' || it == '>' }) return null
    return "<!doctype html><html><head><meta charset=\"utf-8\">" +
        "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no\">" +
        "<style>html,body{margin:0;padding:0;width:100%;height:100%;background:transparent!important;overflow:hidden;}*{box-sizing:border-box;}</style>" +
        "</head><body><script data-cfasync=\"false\" src=\"$scriptUrl\"></script></body></html>"
  }
}
