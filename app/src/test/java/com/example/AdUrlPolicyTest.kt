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

  @Test
  fun sanitizeExternalHttpUrl_normalizesMarketAndValidatedIntentFallbacks() {
    assertEquals(
        "https://play.google.com/store/apps/details?id=com.example.game&referrer=abc",
        AdUrlPolicy.sanitizeExternalHttpUrl("market://details?id=com.example.game&referrer=abc"),
    )
    assertEquals(
        "https://play.google.com/store/search?q=anime",
        AdUrlPolicy.sanitizeExternalHttpUrl("market://search?q=anime"),
    )
    assertNull(AdUrlPolicy.sanitizeExternalHttpUrl("market://details?"))
    assertNull(AdUrlPolicy.sanitizeExternalHttpUrl("market://details?id=bad id"))

    assertEquals(
        "https://play.google.com/store/apps/details?id=com.example.app",
        AdUrlPolicy.sanitizeExternalHttpUrl(
            "intent://details?id=com.example.app#Intent;scheme=market;S.browser_fallback_url=https%3A%2F%2Fplay.google.com%2Fstore%2Fapps%2Fdetails%3Fid%3Dcom.example.app;end"
        ),
    )
    assertNull(
        AdUrlPolicy.sanitizeExternalHttpUrl(
            "intent://evil#Intent;S.browser_fallback_url=javascript%3Aalert(1);end"
        )
    )
    assertNull(
        AdUrlPolicy.sanitizeExternalHttpUrl(
            "intent://evil#Intent;S.browser_fallback_url=http%3A%2F%2F127.0.0.1%2Fadmin;end"
        )
    )
  }

  @Test
  fun upgradeHttpToHttps_andSubframePolicy_behaveSafely() {
    assertEquals("https://example.com/ad?x=1", AdUrlPolicy.upgradeHttpToHttps("http://example.com/ad?x=1"))
    assertNull(AdUrlPolicy.upgradeHttpToHttps("https://example.com/ad"))
    assertNull(AdUrlPolicy.upgradeHttpToHttps("http://192.168.1.1/"))

    assertFalse(AdUrlPolicy.isAllowedInAppUrl("market://details?id=com.example.game"))
    assertTrue(AdUrlPolicy.isAllowedSubframeUrl("about:blank"))
    assertTrue(AdUrlPolicy.isAllowedSubframeUrl("about:srcdoc"))
    assertTrue(AdUrlPolicy.isAllowedSubframeUrl("blob:https://example.com/1234"))
    assertTrue(AdUrlPolicy.isAllowedSubframeUrl("data:text/html,<div>ad</div>"))
    assertTrue(AdUrlPolicy.isAllowedSubframeUrl("https://cdn.example.com/frame"))
    assertFalse(AdUrlPolicy.isAllowedSubframeUrl("javascript:alert(1)"))
    assertFalse(AdUrlPolicy.isAllowedSubframeUrl("file:///etc/passwd"))
    assertFalse(AdUrlPolicy.isAllowedSubframeUrl("http://example.com/insecure"))
  }

  @Test
  fun buildBannerAdHtml_embedsValidatedOptionsAndRejectsInjection() {
    val html = AdUrlPolicy.buildBannerAdHtml(AppConfig.AD_BANNER_KEY, AppConfig.AD_BANNER_SCRIPT_URL, 728, 90)
    assertNotNull(html)
    assertTrue(html!!.contains(AppConfig.AD_BANNER_KEY))
    assertTrue(html.contains(AppConfig.AD_BANNER_SCRIPT_URL))
    assertTrue(html.contains("data-cfasync=\"false\""))

    assertNull(AdUrlPolicy.buildBannerAdHtml("bad-key!", AppConfig.AD_BANNER_SCRIPT_URL))
    assertNull(AdUrlPolicy.buildBannerAdHtml("';alert(1);//", AppConfig.AD_BANNER_SCRIPT_URL))
    assertNull(AdUrlPolicy.buildBannerAdHtml(AppConfig.AD_BANNER_KEY, "http://bauval.org/22/test"))
    assertNull(AdUrlPolicy.buildBannerAdHtml(AppConfig.AD_BANNER_KEY, "https://bauval.org/22/a\" onclick=\"x"))
  }
}
