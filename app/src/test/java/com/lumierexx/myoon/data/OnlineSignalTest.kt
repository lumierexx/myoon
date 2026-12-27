// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import android.app.Application
import android.net.NetworkCapabilities.TRANSPORT_CELLULAR
import android.net.NetworkCapabilities.TRANSPORT_VPN
import android.net.NetworkCapabilities.TRANSPORT_WIFI
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.FakeConnection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** What failed is worth asking for again on another internet connection, not whenever Android reports something. */
@RunWith(AndroidJUnit4::class)
class OnlineSignalTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val phone = FakeConnection(app)

    /** The number of the connection whenever a refusal is to be forgotten. */
    private val forgotten = mutableListOf<Int>()
    private val signal: OnlineSignal = OnlineSignal(app) { forgotten += connection }
    private val connection: Int get() = signal.connection.value

    @Test
    fun mobileDataInPlaceOfWifiIsAnotherConnection() {
        phone.wifi()
        assertEquals(1, connection)
        repeat(5) { phone.wifi() }
        assertEquals("only its strength changed", 1, connection)
        phone.mobileData()
        assertEquals(2, connection)
        assertEquals("pictures load again too", 2, signal.count.value)
        assertEquals("the refusal is forgotten before anyone asks", listOf(0, 1), forgotten)
    }

    @Test
    fun soIsTheSameWifiAfterBeingOffline() {
        phone.wifi()
        phone.off()
        assertEquals(1, connection)
        phone.wifi()
        assertEquals(2, connection)
        // Still connected, but without internet for a while.
        phone.on(101, TRANSPORT_WIFI, works = false)
        assertEquals(2, connection)
        phone.wifi()
        assertEquals(3, connection)
    }

    /** With a VPN, the app only sees the VPN's own network. */
    @Test
    fun aVpnMovesFromWifiToMobileDataToo() {
        phone.on(7, TRANSPORT_VPN, TRANSPORT_WIFI)
        phone.on(7, TRANSPORT_VPN, TRANSPORT_WIFI)
        assertEquals(1, connection)
        phone.on(7, TRANSPORT_VPN, TRANSPORT_CELLULAR)
        assertEquals(2, connection)
        phone.mobileData()
        assertEquals("switched off", 3, connection)
    }

    @Test
    fun itKnowsWhenTheInternetComesOverMobileData() {
        val told = mutableListOf(signal.mobileData)
        fun then(change: () -> Unit) {
            change()
            told += signal.mobileData
        }
        then { phone.mobileData() }
        then { phone.wifi() }
        then { phone.on(7, TRANSPORT_VPN, TRANSPORT_CELLULAR) }
        then { phone.on(7, TRANSPORT_VPN, TRANSPORT_WIFI) }
        then { phone.on(7, TRANSPORT_VPN, TRANSPORT_WIFI, TRANSPORT_CELLULAR) }
        then { phone.mobileData() }
        then { phone.off() }
        assertEquals(listOf(false, true, false, true, false, false, true, false), told)
    }

    @Test
    fun itKnowsWhetherThereIsInternet() {
        assertFalse(signal.working.value)
        phone.wifi()
        assertTrue(signal.working.value)
        phone.on(101, TRANSPORT_WIFI, works = false)
        assertFalse("connected, but without internet", signal.working.value)
        phone.mobileData()
        assertTrue(signal.working.value)
        phone.off()
        assertFalse(signal.working.value)
    }

    @Test
    fun accessToTheFilesOnThePhoneIsNoConnection() {
        signal.again()
        assertEquals(1, signal.count.value)
        assertEquals(0, connection)
        assertEquals(emptyList<Int>(), forgotten)
    }
}
