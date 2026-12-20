package com.englishcoach.ai.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Internet is only needed for AdMob, Play Billing and the one-time AI model download. */
class ConnectionMonitor(context: Context) {
    private val cm = context.getSystemService(ConnectivityManager::class.java)

    private val _internet = MutableStateFlow(isInternetNow())
    val internet: StateFlow<Boolean> = _internet.asStateFlow()

    init {
        val request = NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build()
        cm.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { _internet.value = isInternetNow() }
            override fun onLost(network: Network) { _internet.value = isInternetNow() }
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) { _internet.value = isInternetNow() }
        })
    }

    private fun isInternetNow(): Boolean {
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
}
