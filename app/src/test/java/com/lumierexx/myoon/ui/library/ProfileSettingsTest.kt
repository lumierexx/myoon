// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.library

import android.content.Intent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.data.VersionNews
import com.lumierexx.myoon.data.db.SettingEntity
import com.lumierexx.myoon.ui.RealApp
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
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

    private fun set(key: String, value: String) = runBlocking { myoon.graph.database.prefs().putSetting(SettingEntity(key, value)) }

    /** A dot on the account button, a row in Profil, and the release page in the browser. */
    @Test
    fun aNewVersionIsToldAndOpensItsPage() {
        assertFalse(myoon.shows("Profil Myōon, ada versi baru"))
        set(VersionNews.KEY_NEWEST, "9.0.0")
        myoon.waitFor("the dot") { myoon.shows("Profil Myōon, ada versi baru") }
        myoon.press("Profil Myōon, ada versi baru")
        myoon.waitFor("the row") { myoon.shows("Myōon 9.0.0 sudah ada") }
        myoon.press("Myōon 9.0.0 sudah ada")
        val opened = shadowOf(myoon.app).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, opened.action)
        assertEquals("https://github.com/lumierexx/myoon/releases", opened.dataString)
        assertNull("nothing else goes along", opened.extras)

        myoon.press("Kembali")
        myoon.waitFor("seen: the dot is gone") { myoon.shows("Profil Myōon") && !myoon.shows("Profil Myōon, ada versi baru") }
        myoon.press("Profil Myōon")
        myoon.waitFor("the row stays") { myoon.shows("Myōon 9.0.0 sudah ada") }
        myoon.button("Kabar versi baru").assertIsOn()
        myoon.press("Kabar versi baru")
        myoon.waitFor("off: no news") { !myoon.shows("Myōon 9.0.0 sudah ada") && myoon.shows("Mati · tidak pernah cek ke GitHub") }
    }
}
