// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities

/** The phone's internet connection, told to the app the way Android does. */
class FakeConnection(private val context: Context) {
    private val listeners get() = shadowOf(context.getSystemService(ConnectivityManager::class.java)).networkCallbacks.toList()

    /** The phone uses network number [id] now, or something about it changed. */
    fun on(id: Int, vararg transports: Int, works: Boolean = true) {
        val caps = ShadowNetworkCapabilities.newInstance()
        transports.forEach { shadowOf(caps).addTransportType(it) }
        if (works) shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        listeners.forEach { it.onCapabilitiesChanged(ShadowNetwork.newInstance(id), caps) }
    }

    fun wifi() = on(WIFI, NetworkCapabilities.TRANSPORT_WIFI)

    /** Mobile data takes over, without a moment offline in between. */
    fun mobileData() = on(MOBILE, NetworkCapabilities.TRANSPORT_CELLULAR)

    fun off() = listeners.forEach { it.onLost(ShadowNetwork.newInstance(WIFI)) }

    private companion object {
        const val WIFI = 101
        const val MOBILE = 102
    }
}
