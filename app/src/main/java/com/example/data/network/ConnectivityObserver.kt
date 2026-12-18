package com.example.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import com.example.model.NetworkState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ConnectivityObserver(context: Context) {
  private val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

  private val _state = MutableStateFlow(currentState())
  val state: StateFlow<NetworkState> = _state.asStateFlow()

  private val callback =
      object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
          _state.value = currentState()
        }

        override fun onLost(network: Network) {
          _state.value = currentState()
        }

        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
          _state.value = currentState()
        }

        override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
          _state.value = currentState()
        }
      }

  init {
    // registerDefaultNetworkCallback (API 24+) tracks the active default network including VPNs
    // and delivers LinkProperties updates immediately when Private DNS changes.
    runCatching { cm.registerDefaultNetworkCallback(callback) }
  }

  fun currentState(): NetworkState {
    val active = cm.activeNetwork ?: return NetworkState(isOnline = false, isWifi = false)
    val caps = cm.getNetworkCapabilities(active) ?: return NetworkState(isOnline = false, isWifi = false)
    val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    val isVpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    var privateDnsActive = false
    var privateDnsHost: String? = null
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      val lp = runCatching { cm.getLinkProperties(active) }.getOrNull()
      if (lp != null) {
        privateDnsActive = lp.isPrivateDnsActive
        privateDnsHost = lp.privateDnsServerName?.takeIf { it.isNotBlank() }
      }
    }
    return NetworkState(
        isOnline = hasInternet,
        isWifi = isWifi,
        isVpn = isVpn,
        isPrivateDnsActive = privateDnsActive,
        privateDnsHost = privateDnsHost,
    )
  }

  fun refresh() {
    _state.value = currentState()
  }
}
