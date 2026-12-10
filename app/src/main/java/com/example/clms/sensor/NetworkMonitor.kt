package com.example.clms.sensor

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.example.clms.domain.model.NetworkStatus

/**
 * Observes active network connectivity and maps it to backend [NetworkStatus].
 */
class NetworkMonitor(context: Context) {
    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE)
            as? ConnectivityManager

    private var callback: ConnectivityManager.NetworkCallback? = null
    private var listener: ((NetworkStatus) -> Unit)? = null

    fun setOnNetworkStatusChangedListener(onChanged: (NetworkStatus) -> Unit) {
        listener = onChanged
    }

    fun currentStatus(): NetworkStatus {
        val manager = connectivityManager ?: return NetworkStatus.OFFLINE
        val network = manager.activeNetwork ?: return NetworkStatus.OFFLINE
        val capabilities = manager.getNetworkCapabilities(network) ?: return NetworkStatus.OFFLINE
        return mapCapabilities(capabilities)
    }

    fun startListening() {
        val manager = connectivityManager ?: return
        if (callback != null) {
            return
        }
        val networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                listener?.invoke(currentStatus())
            }

            override fun onLost(network: Network) {
                listener?.invoke(currentStatus())
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) {
                listener?.invoke(mapCapabilities(networkCapabilities))
            }
        }
        callback = networkCallback
        runCatching { manager.registerDefaultNetworkCallback(networkCallback) }
        listener?.invoke(currentStatus())
    }

    fun stopListening() {
        val manager = connectivityManager ?: return
        val activeCallback = callback ?: return
        runCatching { manager.unregisterNetworkCallback(activeCallback) }
        callback = null
    }

    private fun mapCapabilities(capabilities: NetworkCapabilities): NetworkStatus {
        val hasInternet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        if (!hasInternet) {
            return NetworkStatus.OFFLINE
        }
        val isValidated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        return if (isValidated) NetworkStatus.ONLINE else NetworkStatus.DEGRADED
    }
}
