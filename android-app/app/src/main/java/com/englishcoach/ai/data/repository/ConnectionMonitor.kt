package com.englishcoach.ai.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.englishcoach.ai.data.prefs.SettingsStore
import com.englishcoach.ai.data.remote.HealthResponse
import com.englishcoach.ai.data.remote.LocalAiClient
import com.englishcoach.ai.data.remote.UsageResponse
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class PcState { NOT_PAIRED, CHECKING, CONNECTED, UNAVAILABLE }

data class PcStatus(
    val state: PcState = PcState.NOT_PAIRED,
    val health: HealthResponse? = null,
    val usage: UsageResponse? = null,
    val message: String = "",
)

/**
 * Tracks two separate things the blueprint says must never be confused:
 *  - internet (needed for AdMob and Play Billing only)
 *  - the local AI PC on the LAN (needed for the AI tutor only)
 */
class ConnectionMonitor(
    context: Context,
    private val settings: SettingsStore,
    private val client: LocalAiClient,
    private val scope: CoroutineScope,
) {
    private val cm = context.getSystemService(ConnectivityManager::class.java)

    private val _internet = MutableStateFlow(isInternetNow())
    val internet: StateFlow<Boolean> = _internet.asStateFlow()

    private val _pc = MutableStateFlow(PcStatus())
    val pc: StateFlow<PcStatus> = _pc.asStateFlow()

    private var pollJob: Job? = null

    init {
        val request = NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build()
        cm.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { _internet.value = isInternetNow(); refreshPcSoon() }
            override fun onLost(network: Network) { _internet.value = isInternetNow(); refreshPcSoon() }
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) { _internet.value = isInternetNow() }
        })
    }

    private fun isInternetNow(): Boolean {
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    fun startPolling() {
        if (pollJob?.isActive == true) return
        pollJob = scope.launch {
            while (isActive) {
                refreshPc()
                delay(if (_pc.value.state == PcState.CONNECTED) 30_000 else 15_000)
            }
        }
    }

    fun stopPolling() { pollJob?.cancel(); pollJob = null }

    private fun refreshPcSoon() { scope.launch { delay(1500); refreshPc() } }

    suspend fun refreshPc() {
        val s = settings.current()
        if (s.serverUrl.isBlank() || settings.deviceToken == null) {
            _pc.value = PcStatus(PcState.NOT_PAIRED, message = "Local PC not paired")
            return
        }
        if (_pc.value.state != PcState.CONNECTED) _pc.value = _pc.value.copy(state = PcState.CHECKING)
        _pc.value = try {
            val health = client.health()
            val usage = runCatching { client.usage() }.getOrNull()
            PcStatus(PcState.CONNECTED, health, usage, "Local AI connected")
        } catch (e: Exception) {
            PcStatus(PcState.UNAVAILABLE, message = "Local AI unavailable – PC not reachable on this network")
        }
    }

    fun updateUsageRemaining(seconds: Int?) {
        if (seconds == null) return
        val cur = _pc.value
        val u = cur.usage ?: UsageResponse()
        _pc.value = cur.copy(usage = u.copy(secondsRemaining = seconds, secondsUsed = (u.secondsLimit - seconds).coerceAtLeast(0)))
    }
}
