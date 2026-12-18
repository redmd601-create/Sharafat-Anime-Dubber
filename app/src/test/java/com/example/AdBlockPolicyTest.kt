package com.example

import com.example.data.network.AdBlockPolicy
import com.example.data.network.AdBlockReason
import com.example.data.network.DnsProbeResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdBlockPolicyTest {

  @Test
  fun `recognizes known ad-blocking private dns hosts`() {
    val blocked =
        listOf(
            "dns.adguard.com",
            "dns.adguard-dns.com",
            "family.adguard-dns.com",
            "abc123.dns.nextdns.io",
            "p2.freedns.controld.com",
            "adblock.dns.mullvad.net",
            "base.dns.mullvad.net",
            "dnsforge.de",
            "sky.rethinkdns.com",
            "dot.libredns.gr",
            "zero.dns0.eu",
            "my-pihole.example.com",
        )
    blocked.forEach { host ->
      assertTrue("Expected $host to be flagged", AdBlockPolicy.isKnownAdBlockDns(host))
    }
  }

  @Test
  fun `allows unfiltered public dns hosts`() {
    val allowed =
        listOf(
            "dns.google",
            "one.one.one.one",
            "cloudflare-dns.com",
            "dns.quad9.net",
            "unfiltered.adguard-dns.com",
            "dns-unfiltered.adguard.com",
            "p0.freedns.controld.com",
            "p1.freedns.controld.com",
            "dns.mullvad.net",
            "dns.sb",
            "dns.alidns.com",
        )
    allowed.forEach { host ->
      assertFalse("Expected $host to be allowed", AdBlockPolicy.isKnownAdBlockDns(host))
    }
  }

  @Test
  fun `allows normal vpn and offline usage`() {
    assertNull(
        AdBlockPolicy.evaluate(
            isOnline = false,
            isVpnActive = true,
            isPrivateDnsActive = true,
            privateDnsHost = "dns.adguard.com",
            controlResolved = false,
            adResults = listOf(DnsProbeResult.SINKHOLE, DnsProbeResult.SINKHOLE),
        )
    )
    assertNull(
        AdBlockPolicy.evaluate(
            isOnline = true,
            isVpnActive = true,
            isPrivateDnsActive = false,
            privateDnsHost = null,
            controlResolved = true,
            adResults = listOf(DnsProbeResult.RESOLVED_PUBLIC, DnsProbeResult.RESOLVED_PUBLIC),
        )
    )
    // Slow VPN causing timeouts must not falsely block any country.
    assertNull(
        AdBlockPolicy.evaluate(
            isOnline = true,
            isVpnActive = true,
            isPrivateDnsActive = false,
            privateDnsHost = null,
            controlResolved = true,
            adResults = listOf(DnsProbeResult.ERROR_OR_TIMEOUT, DnsProbeResult.ERROR_OR_TIMEOUT),
        )
    )
  }

  @Test
  fun `blocks ad-blocking vpn and custom private dns`() {
    assertEquals(
        AdBlockReason.VPN_AD_BLOCK,
        AdBlockPolicy.evaluate(
            isOnline = true,
            isVpnActive = true,
            isPrivateDnsActive = false,
            privateDnsHost = null,
            controlResolved = true,
            adResults = listOf(DnsProbeResult.SINKHOLE, DnsProbeResult.SINKHOLE),
        ),
    )
    assertEquals(
        AdBlockReason.VPN_AD_BLOCK,
        AdBlockPolicy.evaluate(
            isOnline = true,
            isVpnActive = true,
            isPrivateDnsActive = false,
            privateDnsHost = null,
            controlResolved = true,
            adResults = listOf(DnsProbeResult.NXDOMAIN, DnsProbeResult.NXDOMAIN),
        ),
    )
    assertEquals(
        AdBlockReason.VPN_AD_BLOCK,
        AdBlockPolicy.evaluate(
            isOnline = true,
            isVpnActive = true,
            isPrivateDnsActive = false,
            privateDnsHost = null,
            controlResolved = true,
            adResults = listOf(DnsProbeResult.REFUSED, DnsProbeResult.REFUSED),
        ),
    )
    assertEquals(
        AdBlockReason.PRIVATE_DNS,
        AdBlockPolicy.evaluate(
            isOnline = true,
            isVpnActive = false,
            isPrivateDnsActive = true,
            privateDnsHost = "custom.myserver.example",
            controlResolved = true,
            adResults = listOf(DnsProbeResult.NXDOMAIN, DnsProbeResult.NXDOMAIN),
        ),
    )
  }

  @Test
  fun `avoids false positives on normal isp or single domain failure`() {
    assertNull(
        AdBlockPolicy.evaluate(
            isOnline = true,
            isVpnActive = false,
            isPrivateDnsActive = false,
            privateDnsHost = null,
            controlResolved = true,
            adResults = listOf(DnsProbeResult.NXDOMAIN, DnsProbeResult.NXDOMAIN),
        )
    )
    assertNull(
        AdBlockPolicy.evaluate(
            isOnline = true,
            isVpnActive = true,
            isPrivateDnsActive = false,
            privateDnsHost = null,
            controlResolved = true,
            adResults = listOf(DnsProbeResult.NXDOMAIN, DnsProbeResult.RESOLVED_PUBLIC),
        )
    )
  }
}
