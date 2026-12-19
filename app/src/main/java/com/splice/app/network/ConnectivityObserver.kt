package com.splice.app.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.CoroutineScope

data class NetworkStatus(
    val isOnline: Boolean,
    val isUnmetered: Boolean,
    val isValidated: Boolean,
) {
    val transportLabel: String
        get() = when {
            !isOnline -> "Offline"
            isUnmetered -> "Wi-Fi"
            else -> "Seluler"
        }

    companion object {
        val Offline = NetworkStatus(isOnline = false, isUnmetered = false, isValidated = false)
    }
}

/**
 * Observes real-time connectivity changes using ConnectivityManager.NetworkCallback.
 * Used both by the UI status indicator and by QueueScheduler to auto-resume offline jobs.
 */
class ConnectivityObserver(
    context: Context,
    scope: CoroutineScope
) {
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    fun currentStatus(): NetworkStatus {
        val activeNetwork = connectivityManager.activeNetwork ?: return NetworkStatus.Offline
        val caps = connectivityManager.getNetworkCapabilities(activeNetwork) ?: return NetworkStatus.Offline
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val isUnmetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        return NetworkStatus(
            isOnline = hasInternet,
            isUnmetered = isUnmetered,
            isValidated = isValidated
        )
    }

    private val rawFlow: Flow<NetworkStatus> = callbackFlow {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(currentStatus())
            }

            override fun onLost(network: Network) {
                trySend(currentStatus())
            }

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                trySend(currentStatus())
            }
        }

        trySend(currentStatus())

        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        connectivityManager.registerNetworkCallback(request, callback)

        awaitClose {
            runCatching { connectivityManager.unregisterNetworkCallback(callback) }
        }
    }.distinctUntilChanged()

    val status: StateFlow<NetworkStatus> = rawFlow.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = currentStatus()
    )
}
