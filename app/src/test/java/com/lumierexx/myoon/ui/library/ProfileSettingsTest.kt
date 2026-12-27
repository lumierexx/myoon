// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.library

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.ui.RealApp
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The switches in Profil, from the row to the stored setting and back. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w436dp-h966dp-xhdpi")
class ProfileSettingsTest {
    @get:Rule val rule = createComposeRule()
    private val myoon by lazy { RealApp(rule) }

    @Before
    fun open() = myoon.open()

    @After
    fun close() = myoon.close()

    @Test
    fun hematDataIsTurnedOnAndOff() {
        val saver = myoon.graph.prefs.dataSaver
        myoon.press("Profil Myōon")
        myoon.waitFor("the row") { myoon.shows("Hemat data") }
        myoon.button("Hemat data").assertIsOff().assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
        myoon.press("Hemat data")
        myoon.waitFor("stored") { saver.value }
        myoon.waitFor("the row says so") { myoon.shows("Aktif · suara lebih ringan di data seluler") }
        myoon.button("Hemat data").assertIsOn()
        myoon.press("Hemat data")
        myoon.waitFor("off again") { !saver.value && myoon.shows("Mati · suara terbaik di semua jaringan") }
    }
}
