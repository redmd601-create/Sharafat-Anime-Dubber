package com.example.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Immutable
import com.example.AppConfig
import java.net.ConnectException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

enum class AdBlockReason {
  PRIVATE_DNS,
  VPN_AD_BLOCK,
  AD_BLOCKER,
}

@Immutable
data class AdBlockStatus(
    val checking: Boolean = false,
    val blocked: Boolean = false,
    val reason: AdBlockReason? = null,
    val detectedDnsHost: String? = null,
)

internal enum class DnsProbeResult {
  RESOLVED_PUBLIC,
  SINKHOLE,
  NXDOMAIN,
  REFUSED,
  ERROR_OR_TIMEOUT,
}

/**
 * Pure, country-neutral ad-blocker evaluation rules.
 *
 * Plain public DNS resolvers (e.g. Google DNS, Cloudflare 1.1.1.1, Quad9, unfiltered AdGuard) and
 * normal VPNs are explicitly allowed. A user is only blocked when an ad-blocking Private DNS is
 * configured or when the app's ad domains are actively sinkholed/blocked while normal internet
 * resolution succeeds.
 */
internal object AdBlockPolicy {
  private val UNFILTERED_DNS_HOSTS =
      setOf(
          "dns.google",
          "dns.google.com",
          "dns64.dns.google",
          "one.one.one.one",
          "1dot1dot1dot1.cloudflare-dns.com",
          "cloudflare-dns.com",
          "security.cloudflare-dns.com",
          "dns64.cloudflare-dns.com",
          "dns.cloudflare.com",
          "dns.quad9.net",
          "dns9.quad9.net",
          "dns10.quad9.net",
          "dns11.quad9.net",
          "unfiltered.adguard-dns.com",
          "dns-unfiltered.adguard.com",
          "p0.freedns.controld.com",
          "dns.mullvad.net",
          "dns.sb",
          "dot.sb",
          "dns.opendns.com",
          "doh.opendns.com",
          "wikimedia-dns.org",
          "dns.alidns.com",
          "dot.pub",
          "dns.twnic.tw",
          "ordns.he.net",
          "anycast.censurfridns.dk",
          "unicast.censurfridns.dk",
      )

  private val KNOWN_ADBLOCK_EXACT_HOSTS =
      setOf(
          "dns.adguard.com",
          "dns.adguard-dns.com",
          "dns-family.adguard.com",
          "family.adguard-dns.com",
          "p2.freedns.controld.com",
          "p3.freedns.controld.com",
          "family.freedns.controld.com",
          "adblock.dns.mullvad.net",
          "base.dns.mullvad.net",
          "extended.dns.mullvad.net",
          "family.dns.mullvad.net",
          "all.dns.mullvad.net",
          "zero.dns0.eu",
          "kids.dns0.eu",
          "dot.libredns.gr",
          "noads.libredns.gr",
          "adblock.mydns.network",
      )

  private val KNOWN_ADBLOCK_SUFFIXES =
      listOf(
          ".dns.nextdns.io",
          ".dns.controld.com",
          ".freedns.controld.com",
          ".adguard-dns.com",
          ".adguard-dns.io",
          ".dnsforge.de",
          "dnsforge.de",
          ".rethinkdns.com",
          "rethinkdns.com",
          ".ahadns.net",
          ".ahadns.com",
          ".blokada.org",
          "blokada.org",
          ".decloudus.com",
          "decloudus.com",
          ".tiar.app",
      )

  private val KNOWN_ADBLOCK_LABEL_TOKENS =
      listOf("adguard", "adblock", "pihole", "pi-hole", "blokada", "hagezi", "oisd", "noads", "no-ads")

  fun normalizeHost(raw: String?): String? =
      raw?.trim()
          ?.lowercase()
          ?.substringBefore(':')
          ?.trimEnd('.')
          ?.takeIf { it.isNotEmpty() }

  fun extractHost(url: String?): String? {
    val trimmed = url?.trim().orEmpty()
    val schemeIdx = trimmed.indexOf("://")
    if (schemeIdx < 0) return null
    val rest = trimmed.substring(schemeIdx + 3)
    val end = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }.let { if (it < 0) rest.length else it }
    val authority = rest.substring(0, end)
    if (authority.isEmpty() || authority.contains('@')) return null
    return normalizeHost(authority)
  }

  fun isUnfilteredDns(hostname: String?): Boolean {
    val host = normalizeHost(hostname) ?: return false
    return host in UNFILTERED_DNS_HOSTS
  }

  fun isKnownAdBlockDns(hostname: String?): Boolean {
    val host = normalizeHost(hostname) ?: return false
    if (host in UNFILTERED_DNS_HOSTS) return false
    if (host in KNOWN_ADBLOCK_EXACT_HOSTS) return true
    if (KNOWN_ADBLOCK_SUFFIXES.any { suffix ->
          if (suffix.startsWith(".")) host.endsWith(suffix) else host == suffix
        }
    ) {
      // Allow ControlD p1 (malware-only, not ad blocking) unless active probe proves ads are blocked.
      if (host == "p1.freedns.controld.com") return false
      return true
    }
    return KNOWN_ADBLOCK_LABEL_TOKENS.any { token -> host.contains(token) }
  }

  fun isSinkholeIp(ip: String?): Boolean {
    val clean = ip?.trim()?.lowercase()?.substringBefore('%') ?: return false
    return clean == "0.0.0.0" ||
        clean == "127.0.0.1" ||
        clean == "::" ||
        clean == "::1" ||
        clean == "0:0:0:0:0:0:0:0" ||
        clean == "0:0:0:0:0:0:0:1"
  }

  fun evaluate(
      isOnline: Boolean,
      isVpnActive: Boolean,
      isPrivateDnsActive: Boolean,
      privateDnsHost: String?,
      controlResolved: Boolean,
      adResults: List<DnsProbeResult>,
  ): AdBlockReason? {
    if (!isOnline) return null

    if (isKnownAdBlockDns(privateDnsHost)) {
      return AdBlockReason.PRIVATE_DNS
    }

    if (adResults.isEmpty()) return null

    val isStrictCustomDns =
        isPrivateDnsActive && !normalizeHost(privateDnsHost).isNullOrEmpty() && !isUnfilteredDns(privateDnsHost)
    val resolvedCount = adResults.count { it == DnsProbeResult.RESOLVED_PUBLIC }
    val sinkholeCount = adResults.count { it == DnsProbeResult.SINKHOLE }
    val nxdomainCount = adResults.count { it == DnsProbeResult.NXDOMAIN }
    val refusedCount = adResults.count { it == DnsProbeResult.REFUSED }
    val hardBlockedCount = sinkholeCount + nxdomainCount + refusedCount

    fun classifyReason(): AdBlockReason =
        when {
          isStrictCustomDns -> AdBlockReason.PRIVATE_DNS
          isVpnActive -> AdBlockReason.VPN_AD_BLOCK
          else -> AdBlockReason.AD_BLOCKER
        }

    // Sinkhole IPs (0.0.0.0 / 127.0.0.1 / ::) on all probed ad hosts (or multiple) strongly indicate
    // an active ad-blocker (AdGuard, Blokada, Pi-hole, hosts file, NextDNS).
    if (sinkholeCount >= 1 && (resolvedCount == 0 || sinkholeCount >= 2)) {
      return classifyReason()
    }

    // Explicit TCP/connection refusal on all ad hosts while behind a VPN or custom DNS.
    if (refusedCount >= 1 && resolvedCount == 0 && controlResolved && (isVpnActive || isStrictCustomDns)) {
      return classifyReason()
    }

    // NXDOMAIN/hard-block on ALL configured ad domains (at least 2 distinct domains) while the
    // app's own domain resolves normally AND a VPN or custom strict Private DNS is active.
    // Requiring VPN/custom DNS (or sinkhole above) prevents false blocks on any country's ISP.
    if (controlResolved &&
        resolvedCount == 0 &&
        adResults.size >= 2 &&
        hardBlockedCount == adResults.size &&
        (isVpnActive || isStrictCustomDns || sinkholeCount >= 1)
    ) {
      return classifyReason()
    }

    return null
  }
}

class AdBlockDetector(context: Context) {
  private val appContext = context.applicationContext
  private val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

  private val controlHost: String? = AdBlockPolicy.extractHost(AppConfig.normalizedBaseUrl())
  private val adHosts: List<String> =
      listOf(
              AppConfig.AD_SMARTLINK_URL,
              AppConfig.AD_SOCIAL_BAR_SCRIPT_URL,
              AppConfig.AD_BANNER_SCRIPT_URL,
          )
          .mapNotNull(AdBlockPolicy::extractHost)
          .distinct()

  /** Fast synchronous check used on launch to block known ad-blocking Private DNS without flicker. */
  fun quickCheck(isOnline: Boolean): AdBlockStatus {
    if (!isOnline) return AdBlockStatus()
    val (_, dnsHost) = readPrivateDnsInfo()
    return if (AdBlockPolicy.isKnownAdBlockDns(dnsHost)) {
      AdBlockStatus(blocked = true, reason = AdBlockReason.PRIVATE_DNS, detectedDnsHost = dnsHost)
    } else {
      AdBlockStatus()
    }
  }

  suspend fun check(isOnline: Boolean, isVpnHint: Boolean? = null): AdBlockStatus =
      withContext(Dispatchers.IO) {
        if (!isOnline) return@withContext AdBlockStatus()

        val (privateDnsActive, dnsHost) = readPrivateDnsInfo()
        val isVpn = isVpnHint ?: isVpnCurrentlyActive()

        // Known ad-blocking Private DNS is detected immediately without waiting on DNS probes.
        if (AdBlockPolicy.isKnownAdBlockDns(dnsHost)) {
          return@withContext AdBlockStatus(
              blocked = true,
              reason = AdBlockReason.PRIVATE_DNS,
              detectedDnsHost = dnsHost,
          )
        }

        val probeOutcome =
            withTimeoutOrNull(3_200L) {
              coroutineScope {
                val controlDeferred = async {
                  val host = controlHost ?: return@async false
                  resolveHost(host, checkTcpRefusal = false) == DnsProbeResult.RESOLVED_PUBLIC
                }
                val adDeferreds = adHosts.map { host ->
                  async { resolveHost(host, checkTcpRefusal = isVpn) }
                }
                controlDeferred.await() to adDeferreds.awaitAll()
              }
            } ?: return@withContext AdBlockStatus()

        val (controlResolved, adResults) = probeOutcome
        val reason =
            AdBlockPolicy.evaluate(
                isOnline = true,
                isVpnActive = isVpn,
                isPrivateDnsActive = privateDnsActive,
                privateDnsHost = dnsHost,
                controlResolved = controlResolved,
                adResults = adResults,
            )

        if (reason != null) {
          AdBlockStatus(
              blocked = true,
              reason = reason,
              detectedDnsHost = dnsHost.takeIf { !it.isNullOrBlank() && reason == AdBlockReason.PRIVATE_DNS },
          )
        } else {
          AdBlockStatus()
        }
      }

  private fun isVpnCurrentlyActive(): Boolean {
    val active = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(active) ?: return false
    return caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
  }

  private fun readPrivateDnsInfo(): Pair<Boolean, String?> {
    var linkActive = false
    var linkHost: String? = null
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      val active = cm.activeNetwork
      val lp = active?.let { runCatching { cm.getLinkProperties(it) }.getOrNull() }
      if (lp != null) {
        linkActive = lp.isPrivateDnsActive
        linkHost = lp.privateDnsServerName?.takeIf { it.isNotBlank() }
        if (linkHost != null) return true to linkHost
      }
    }
    // Supplement via Settings.Global when LinkProperties hides the hostname (e.g., VPN overlay).
    val mode = runCatching { Settings.Global.getString(appContext.contentResolver, "private_dns_mode") }.getOrNull()
    val specifier =
        runCatching { Settings.Global.getString(appContext.contentResolver, "private_dns_specifier") }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
    return when (mode?.lowercase()) {
      "hostname" -> true to (linkHost ?: specifier)
      "opportunistic" -> (linkActive || true) to null
      "off" -> false to null
      else -> linkActive to linkHost
    }
  }

  private fun resolveHost(host: String, checkTcpRefusal: Boolean): DnsProbeResult {
    val addresses =
        try {
          InetAddress.getAllByName(host)
        } catch (_: UnknownHostException) {
          return DnsProbeResult.NXDOMAIN
        } catch (_: Exception) {
          return DnsProbeResult.ERROR_OR_TIMEOUT
        }

    if (addresses.isEmpty()) return DnsProbeResult.NXDOMAIN
    if (addresses.any { it.isAnyLocalAddress || it.isLoopbackAddress || AdBlockPolicy.isSinkholeIp(it.hostAddress) }) {
      return DnsProbeResult.SINKHOLE
    }

    if (checkTcpRefusal) {
      // Only treat explicit connection refusal (RST) as blocked; timeouts are treated as allowed
      // so users on slow VPNs or distant networks are never falsely blocked.
      val firstAddr = addresses.first()
      try {
        Socket().use { socket ->
          socket.connect(InetSocketAddress(firstAddr, 443), 1_600)
        }
      } catch (_: ConnectException) {
        return DnsProbeResult.REFUSED
      } catch (_: SocketTimeoutException) {
        return DnsProbeResult.RESOLVED_PUBLIC
      } catch (_: Exception) {
        return DnsProbeResult.RESOLVED_PUBLIC
      }
    }

    return DnsProbeResult.RESOLVED_PUBLIC
  }
}
