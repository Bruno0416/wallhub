package io.github.bruno0416.app.core.platform

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** State of the default network. [online] means validated internet access, not just a link. */
data class NetworkState(val online: Boolean, val unmetered: Boolean) {
    companion object {
        val Offline = NetworkState(online = false, unmetered = false)

        /** Pure derivation from capability flags, kept free of framework types for unit tests. */
        fun from(hasInternet: Boolean, validated: Boolean, notMetered: Boolean): NetworkState {
            val online = hasInternet && validated
            return NetworkState(online, unmetered = online && notMetered)
        }
    }
}

interface ConnectivityMonitor {
    /** Emits the current state on collection, then every change. Never throws. */
    val state: Flow<NetworkState>

    /** Online state. */
    val isOnline: Flow<Boolean> get() = state.map { it.online }.distinctUntilChanged()

    /** True while connected through an unmetered network (the capability a "Wi-Fi only" setting needs). */
    val isUnmetered: Flow<Boolean> get() = state.map { it.unmetered }.distinctUntilChanged()

    /** Snapshot for one-shot checks. */
    fun current(): NetworkState
}

class AndroidConnectivityMonitor(context: Context) : ConnectivityMonitor {
    private val manager = context.applicationContext.getSystemService(ConnectivityManager::class.java)

    override val state: Flow<NetworkState> = callbackFlow {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                trySend(capabilities.toState())
            }

            override fun onLost(network: Network) {
                trySend(NetworkState.Offline)
            }

            override fun onUnavailable() {
                trySend(NetworkState.Offline)
            }
        }
        trySend(current())
        try {
            manager.registerDefaultNetworkCallback(callback)
        } catch (e: SecurityException) {
            // Permission revoked or too many callbacks: keep the snapshot rather than crash.
        }
        awaitClose { runCatching { manager.unregisterNetworkCallback(callback) } }
    }.distinctUntilChanged()

    override fun current(): NetworkState {
        val network = manager.activeNetwork ?: return NetworkState.Offline
        return manager.getNetworkCapabilities(network)?.toState() ?: NetworkState.Offline
    }

    private fun NetworkCapabilities.toState() = NetworkState.from(
        hasInternet = hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
        validated = hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
        notMetered = hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
    )
}
