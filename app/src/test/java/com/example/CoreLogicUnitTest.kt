package com.example

import com.example.data.compareSemver
import com.example.data.formatBytes
import com.example.data.formatDuration
import com.example.data.network.BrowserCheckSolver
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreLogicUnitTest {

  @Test
  fun `browser check solver decrypts AES-128-CBC without padding removal`() {
    val key = ByteArray(16) { (it + 1).toByte() }
    val iv = ByteArray(16) { (0x10 + it).toByte() }
    val plain = ByteArray(16) { (0xA0 + it).toByte() } // ends with 0xAF, not valid PKCS5 padding

    val cipher = Cipher.getInstance("AES/CBC/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
    val ct = cipher.doFinal(plain)

    fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }
    val html =
        """
        <html><body><script>
        var a=toNumbers("${key.toHex().uppercase()}"),b=toNumbers("${iv.toHex()}"),c=toNumbers("${ct.toHex()}");
        document.cookie="__test="+toHex(slowAES.decrypt(c,2,a,b))+"; expires=Thu, 31-Dec-37";
        </script></body></html>
        """.trimIndent()

    assertTrue(BrowserCheckSolver.isCheckPage(html))
    assertEquals("__test=${plain.toHex()}", BrowserCheckSolver.solve(html))
  }

  @Test
  fun `browser check solver ignores normal json`() {
    val json = """{"ok":true,"api":2}"""
    assertFalse(BrowserCheckSolver.isCheckPage(json))
    assertNull(BrowserCheckSolver.solve(json))
  }

  @Test
  fun `query param and origin helpers work`() {
    assertEquals("https://example.com", BrowserCheckSolver.originOf("https://example.com/api.php?r=home"))
    assertEquals("https://example.com:8443", BrowserCheckSolver.originOf("https://example.com:8443/x"))
    assertEquals(
        "https://example.com/api.php?r=home&abs=1&i=1",
        BrowserCheckSolver.withQueryParam("https://example.com/api.php?r=home&abs=1", "i", "1"),
    )
  }

  @Test
  fun `semver comparison and formatters`() {
    assertTrue(compareSemver("1.0.1", "1.0.0") > 0)
    assertTrue(compareSemver("1.2.0", "1.1.9") > 0)
    assertTrue(compareSemver("2.0", "1.9.9") > 0)
    assertEquals(0, compareSemver("v1.0.0", "1.0.0"))
    assertTrue(compareSemver("1.0.0", "1.0.1") < 0)
    assertEquals("24:05", formatDuration(24 * 60 + 5))
    assertEquals("1:02:03", formatDuration(3600 + 120 + 3))
    assertEquals("0 MB", formatBytes(0))
  }

  @Test
  fun `resolveMediaUrl normalizes media URLs safely`() {
    val base = "https://example.site.je"
    assertEquals("", AppConfig.resolveMediaUrl("   ", base))
    assertEquals("https://cdn.example.com/a.jpg", AppConfig.resolveMediaUrl("https://cdn.example.com/a.jpg", base))
    assertEquals("https://example.site.je/img/a.jpg", AppConfig.resolveMediaUrl("http://example.site.je/img/a.jpg", base))
    assertEquals("https://cdn.example.com/a.jpg", AppConfig.resolveMediaUrl("//cdn.example.com/a.jpg", base))
    assertEquals("https://example.site.je/uploads/a.jpg", AppConfig.resolveMediaUrl("/uploads/a.jpg", base))
    assertEquals("https://example.site.je/uploads/my%20poster.jpg", AppConfig.resolveMediaUrl("uploads\\my poster.jpg", base))
    assertEquals("https://example.site.je/uploads/a.png", AppConfig.resolveMediaUrl("./uploads/a.png", base))
    assertEquals("data:image/png;base64,AAA", AppConfig.resolveMediaUrl("data:image/png;base64,AAA", base))
    assertEquals("file:///tmp/a.jpg", AppConfig.resolveMediaUrl("file:///tmp/a.jpg", base))
  }
}
