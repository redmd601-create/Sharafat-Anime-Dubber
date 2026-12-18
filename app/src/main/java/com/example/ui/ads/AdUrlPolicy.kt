package com.example.ui.ads

/** Validates external and in-app ad URLs before loading them or launching an external browser. */
object AdUrlPolicy {
  private val PRIVATE_IPV4_REGEX =
      Regex("""^(127\.|10\.|169\.254\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.|0\.).*""")

  /**
   * Returns a trimmed `http://` or `https://` URL pointing to a non-local, non-private host, or
   * `null` if the URL uses an unsafe scheme (such as `javascript:`, `file:`, `content:`, `data:`,
   * or `intent:`), contains embedded credentials/control characters, or targets a private address.
   */
  fun sanitizeExternalHttpUrl(raw: String?): String? {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty() || trimmed.any { it.isISOControl() }) return null
    val lower = trimmed.lowercase()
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

  /** Allows only `https://` public URLs inside the app's sandboxed WebView. */
  fun isAllowedInAppUrl(raw: String?): Boolean {
    val safe = sanitizeExternalHttpUrl(raw) ?: return false
    return safe.startsWith("https://", ignoreCase = true)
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
