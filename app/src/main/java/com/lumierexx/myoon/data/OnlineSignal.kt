// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import com.lumierexx.myoon.kind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Tells when what failed is worth asking for again. [onConnection] runs with each new connection, before anyone
 * who waits for it asks.
 */
class OnlineSignal(context: Context, onConnection: () -> Unit = {}) {
    private val _count = MutableStateFlow(0)
    private val _connection = MutableStateFlow(0)
    private val _working = MutableStateFlow(false)

    /** Changes with [connection] and when audio access was allowed, so pictures that failed load again. */
    val count: StateFlow<Int> = _count.asStateFlow()

    /** Number of the internet connection. The next one comes after being offline, and when mobile data takes over from Wi-Fi. */
    val connection: StateFlow<Int> = _connection.asStateFlow()

    /** Whether there is internet right now. */
    val working: StateFlow<Boolean> = _working.asStateFlow()

    /** The internet comes over mobile data now, also under a VPN. */
    @Volatile
    var mobileData = false
        private set

    /** The phone's own files became readable. */
    fun again() = _count.update { it + 1 }

    init {
        val callback = object : ConnectivityManager.NetworkCallback() {
            private var last: Any? = null

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                // A VPN over both names both; Wi-Fi carries it then.
                mobileData = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) && !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                // A VPN stays the same network when the one under it changes.
                val now = if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) network to TRANSPORTS.filter(caps::hasTransport) else null
                if (now != null && now != last) {
                    onConnection()
                    _connection.update { it + 1 }
                    again()
                }
                last = now
                _working.value = now != null
            }

            override fun onLost(network: Network) {
                mobileData = false
                last = null
                _working.value = false
            }
        }
        runCatching { context.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(callback) }
            .onFailure { Log.w("MyoonOnline", "network callback unavailable: ${it.kind()}") }
    }

    private companion object {
        val TRANSPORTS = listOf(
            NetworkCapabilities.TRANSPORT_CELLULAR, NetworkCapabilities.TRANSPORT_WIFI,
            NetworkCapabilities.TRANSPORT_BLUETOOTH, NetworkCapabilities.TRANSPORT_ETHERNET,
        )
    }
}
