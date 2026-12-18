package com.example.data.network

import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Solves InfinityFree / Byet-host JavaScript `slowAES.decrypt` browser-check challenges natively
 * using AES-128-CBC with NO padding removal, without spawning a WebView.
 */
object BrowserCheckSolver {
  private val TO_NUMBERS_REGEX = Regex("""toNumbers\("([0-9a-fA-F]+)"\)""")

  fun isCheckPage(body: String): Boolean = body.contains("slowAES.decrypt")

  fun solve(html: String): String? {
    val matches = TO_NUMBERS_REGEX.findAll(html).map { it.groupValues[1] }.toList()
    if (matches.size < 3) return null
    return try {
      val key = hexToBytes(matches[0])
      val iv = hexToBytes(matches[1])
      val ciphertext = hexToBytes(matches[2])
      if (key.size != 16 || iv.size != 16 || ciphertext.isEmpty() || ciphertext.size % 16 != 0) {
        return null
      }
      val cipher = Cipher.getInstance("AES/CBC/NoPadding")
      cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
      val plain = cipher.doFinal(ciphertext)
      "__test=${bytesToLowerHex(plain)}"
    } catch (_: Exception) {
      null
    }
  }

  fun originOf(url: String): String {
    val parsed = url.toHttpUrlOrNull() ?: return url
    val defaultPort = (parsed.scheme == "https" && parsed.port == 443) || (parsed.scheme == "http" && parsed.port == 80)
    return if (defaultPort) "${parsed.scheme}://${parsed.host}" else "${parsed.scheme}://${parsed.host}:${parsed.port}"
  }

  fun hostOf(url: String): String = url.toHttpUrlOrNull()?.host.orEmpty()

  fun withQueryParam(url: String, name: String, value: String): String {
    val parsed = url.toHttpUrlOrNull() ?: return url
    return parsed.newBuilder().setQueryParameter(name, value).build().toString()
  }

  private fun hexToBytes(hex: String): ByteArray {
    if (hex.length % 2 != 0) return ByteArray(0)
    val out = ByteArray(hex.length / 2)
    for (i in out.indices) {
      val hi = Character.digit(hex[i * 2], 16)
      val lo = Character.digit(hex[i * 2 + 1], 16)
      if (hi < 0 || lo < 0) return ByteArray(0)
      out[i] = ((hi shl 4) or lo).toByte()
    }
    return out
  }

  private fun bytesToLowerHex(bytes: ByteArray): String {
    val chars = "0123456789abcdef"
    val sb = StringBuilder(bytes.size * 2)
    for (b in bytes) {
      val v = b.toInt() and 0xFF
      sb.append(chars[v ushr 4])
      sb.append(chars[v and 0x0F])
    }
    return sb.toString()
  }
}
