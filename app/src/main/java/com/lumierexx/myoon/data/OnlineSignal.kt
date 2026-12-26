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

/** Counts how often a working connection came (back), or audio access was allowed, so pictures that failed load again. */
class OnlineSignal(context: Context) {
    private val _count = MutableStateFlow(0)
    val count: StateFlow<Int> = _count.asStateFlow()
    private var online = false

    /** The phone's own files became readable. */
    fun again() = _count.update { it + 1 }

    init {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                val now = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                if (now && !online) _count.update { it + 1 }
                online = now
            }

            override fun onLost(network: Network) {
                online = false
            }
        }
        runCatching { context.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(callback) }
            .onFailure { Log.w("MyoonOnline", "network callback unavailable: ${it.kind()}") }
    }
}
