// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.nav

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.lyrics.LyricsCandidate
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.data.lyrics.LyricsRepository
import com.lumierexx.myoon.data.lyrics.LyricsSource
import com.lumierexx.myoon.replace
import com.lumierexx.myoon.ui.RealApp
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w436dp-h966dp-xhdpi")
class BackScreenTest {
    @get:Rule val rule = createComposeRule()
    private val myoon by lazy { RealApp(rule) }

    @Before fun open() {
        val lyrics = object : LyricsSource {
            override suspend fun get(title: String, artist: String, durationSec: Long?) = null
            override suspend fun search(title: String, artist: String) = emptyList<LyricsCandidate>()
        }
        myoon.graph.replace("lyrics", LyricsRepository(myoon.graph.database, lyrics))
        myoon.open()
    }

    @After fun close() = myoon.close()

    @Test
    fun fromEqualizerBackReturnsToProfile() {
        myoon.press("Profil Myōon")
        myoon.press("Equalizer")

        myoon.back()
        myoon.waitFor("Profil is still open") { myoon.shows("Hemat data") }

        myoon.back()
        assertFalse(myoon.shows("Hemat data"))
    }

    @Test
    fun fromSignInBackReturnsToProfile() {
        myoon.press("Profil Myōon")
        myoon.press("Masuk ke YouTube Music")
        myoon.press("Lanjut masuk")
        myoon.waitFor("sign-in page is open") { myoon.shows("Tutup") }

        myoon.back()
        myoon.waitFor("only Profil is open") { myoon.shows("Hemat data") && !myoon.shows("Tutup") }
    }

    @Test
    fun fromEqualizerBackReturnsToPlayer() {
        val song = Track(TrackId("back-test"), "Judul", "Artis", artworkUrl = "file:///android_asset/none.png")
        rule.runOnIdle { myoon.real.screen.playTracks(listOf(song), 0) }
        val miniPlayer = SemanticsMatcher("open the mini player") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Buka pemutar" }
        myoon.waitFor("mini player") { myoon.real.songIsLoaded }
        rule.onNode(miniPlayer).performSemanticsAction(SemanticsActions.OnClick)
        myoon.press("Opsi lainnya")
        myoon.press("Equalizer")

        myoon.back()
        myoon.waitFor("Pemutar is still open") { myoon.shows("Tutup pemutar") }
        myoon.back()
        myoon.waitFor("Pemutar is closed") { !myoon.shows("Tutup pemutar") }
    }
}
