package com.example

import com.example.ui.ads.AdUrlPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdUrlPolicyTest {
  @Test
  fun sanitizeExternalHttpUrl_allowsPublicHttpAndHttps() {
    assertEquals(
        "https://araplhn.org/4/ae421ed7ffbfc13e1226099ffb39483e",
        AdUrlPolicy.sanitizeExternalHttpUrl("  https://araplhn.org/4/ae421ed7ffbfc13e1226099ffb39483e  "),
    )
    assertEquals(
        "http://example.com/offer?a=[1]&b=2|3",
        AdUrlPolicy.sanitizeExternalHttpUrl("http://example.com/offer?a=[1]&b=2|3"),
    )
  }

  @Test
  fun sanitizeExternalHttpUrl_blocksDangerousSchemesAndPrivateHosts() {
    val blocked =
        listOf(
            "",
            "javascript:alert(1)",
            "JAVASCRIPT:void(0)",
            "file:///etc/passwd",
            "content://com.example/secret",
            "data:text/html,<script>alert(1)</script>",
            "intent://scan/#Intent;scheme=zxing;end",
            "tel:+123456",
            "mailto:test@example.com",
            "https://user:pass@example.com",
            "https://localhost/admin",
            "http://127.0.0.1:8080/",
            "http://10.0.0.1/",
            "http://192.168.1.1/",
            "http://172.16.0.5/",
            "http://169.254.169.254/latest/meta-data/",
            "https://[::1]/",
            "https://example.com\r\nX-Injected: 1",
        )
    blocked.forEach { url ->
      assertNull("Expected blocked URL: $url", AdUrlPolicy.sanitizeExternalHttpUrl(url))
    }
  }

  @Test
  fun isAllowedInAppUrl_requiresHttps() {
    assertTrue(AdUrlPolicy.isAllowedInAppUrl(AppConfig.AD_SMARTLINK_URL))
    assertTrue(AdUrlPolicy.isAllowedInAppUrl(AppConfig.AD_SOCIAL_BAR_SCRIPT_URL))
    assertFalse(AdUrlPolicy.isAllowedInAppUrl("http://example.com/ad"))
    assertFalse(AdUrlPolicy.isAllowedInAppUrl("javascript:alert(1)"))
  }

  @Test
  fun buildSocialBarHtml_embedsValidatedScriptAndRejectsInjection() {
    val html = AdUrlPolicy.buildSocialBarHtml(AppConfig.AD_SOCIAL_BAR_SCRIPT_URL)
    assertNotNull(html)
    assertTrue(html!!.contains(AppConfig.AD_SOCIAL_BAR_SCRIPT_URL))
    assertTrue(html.contains("data-cfasync=\"false\""))

    assertNull(AdUrlPolicy.buildSocialBarHtml("https://bauval.org/a\" onclick=\"alert(1)"))
    assertNull(AdUrlPolicy.buildSocialBarHtml("http://bauval.org/script.js"))
    assertNull(AdUrlPolicy.buildSocialBarHtml("javascript:alert(1)"))
  }
}
