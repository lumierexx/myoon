// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Recent searches and "Mode ringan" persist on the device. */
@RunWith(AndroidJUnit4::class)
class LocalPrefsTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun clean() {
        context.getSharedPreferences("myoon_prefs", 0).edit().clear().commit()
    }

    @Test
    fun historyIsNewestFirstDeduplicatedAndCapped() {
        val prefs = LocalPrefs(context)
        prefs.addSearch("hindia")
        prefs.addSearch("  tulus ")
        prefs.addSearch("HINDIA")
        assertEquals(listOf("HINDIA", "tulus"), prefs.searchHistory.value)
        repeat(30) { prefs.addSearch("q$it") }
        assertEquals(20, prefs.searchHistory.value.size)
        assertEquals("q29", prefs.searchHistory.value.first())
        // Survives a new instance (process restart).
        assertEquals(prefs.searchHistory.value, LocalPrefs(context).searchHistory.value)
    }

    @Test
    fun removeClearAndLightMode() {
        val prefs = LocalPrefs(context)
        prefs.addSearch("a")
        prefs.addSearch("b")
        prefs.removeSearch("a")
        assertEquals(listOf("b"), prefs.searchHistory.value)
        prefs.clearSearches()
        assertEquals(emptyList<String>(), LocalPrefs(context).searchHistory.value)
        prefs.setLightMode(true)
        assertEquals(true, LocalPrefs(context).lightMode.value)
    }
}
