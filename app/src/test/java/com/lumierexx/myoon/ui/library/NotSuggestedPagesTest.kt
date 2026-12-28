// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.library

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.discover.Unwanted
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.AccountCatalog
import com.lumierexx.myoon.core.provider.AccountHome
import com.lumierexx.myoon.core.provider.AccountPlaylist
import com.lumierexx.myoon.core.provider.AccountShelf
import com.lumierexx.myoon.data.account.AccountRepository
import com.lumierexx.myoon.data.account.SessionCipher
import com.lumierexx.myoon.data.account.SessionStore
import com.lumierexx.myoon.replace
import com.lumierexx.myoon.ui.RealApp
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** "Jangan sarankan lagi", from the menu of a song to Beranda, the station that is playing, and the list in Profil. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w436dp-h966dp-xhdpi")
class NotSuggestedPagesTest {
    @get:Rule val rule = createComposeRule()
    private val myoon by lazy { RealApp(rule) }

    private fun song(title: String, artist: String) = Track(TrackId("$artist-$title".filter { it.isLetterOrDigit() || it == '-' }), title, artist, durationMs = 200_000)

    @After
    fun close() = myoon.close()

    private fun entries() = runBlocking { myoon.graph.notSuggested.entries.first() }

    private fun play(track: Track) = runBlocking { myoon.graph.library.recordPlay(track) }

    /** Beranda with songs like the one played last. The first of them is the large one, "Mirip Raisa". */
    private fun suggest(vararg songs: Track) {
        myoon.related = { songs.toList() }
        play(song("Dasar", "Raisa"))
        myoon.open()
        myoon.waitFor("suggestions") { myoon.shows("Mirip Raisa") && songs.drop(1).all { myoon.shows("Opsi lagu ${it.title}") } }
    }

    private fun held(title: String) = rule.onAllNodes(SemanticsMatcher("the cover of $title") { it.config.getOrNull(SemanticsActions.OnLongClick)?.label == "Opsi lagu $title" }).onFirst()

    @Test
    fun aSongIsNoLongerSuggestedUntilItIsTakenBack() {
        suggest(song("Pelajaran", "Hindia"), song("Kelinci", "Tulus"), song("Usai", "Tiara"))
        myoon.press("Opsi lagu Kelinci")
        myoon.press("Jangan sarankan lagi")
        myoon.press("Lagu “Kelinci”")
        myoon.waitFor("gone from Beranda") { !myoon.shows("Kelinci") && myoon.shows("Usai") }
        assertTrue(myoon.shows("Tidak disarankan lagi"))
        myoon.press("Urungkan")
        myoon.waitFor("back") { myoon.shows("Opsi lagu Kelinci") }
        assertEquals(emptyList<Unwanted>(), entries())
        myoon.waitFor("nothing left to undo") { !myoon.shows("Urungkan") }
    }

    @Test
    fun anArtistIsOnTheListInProfilAndComesOffIt() {
        suggest(song("Sial", "Mahalini"), song("Kelinci", "Tulus"), song("Pelajaran", "Hindia"), song("Usai", "Tiara"))
        assertFalse("nothing on the list: no row", profil { myoon.shows("Tidak disarankan") })
        for ((title, row) in listOf("Kelinci" to "Semua lagu Tulus", "Pelajaran" to "Lagu “Pelajaran”")) {
            myoon.press("Opsi lagu $title")
            myoon.press("Jangan sarankan lagi")
            myoon.press(row)
            myoon.waitFor("$title is gone") { !myoon.shows("Opsi lagu $title") }
        }
        assertTrue(myoon.shows("Usai"))

        myoon.press("Profil Myōon")
        myoon.press("Lanjutan")
        myoon.waitFor("the row counts them") { myoon.shows("1 lagu · 1 artis") }
        myoon.press("Tidak disarankan")
        myoon.waitFor("the page") { myoon.shows("Sarankan lagi Tulus") && myoon.shows("Artis · semua lagunya") && myoon.shows("Lagu · Hindia") }
        myoon.press("Sarankan lagi Tulus")
        myoon.waitFor("off the list") { !myoon.shows("Sarankan lagi Tulus") && entries().size == 1 }
        // By mistake.
        myoon.press("Urungkan")
        myoon.waitFor("on it again") { myoon.shows("Sarankan lagi Tulus") && entries().size == 2 }
        myoon.press("Sarankan lagi Tulus")
        myoon.press("Sarankan lagi Pelajaran")
        myoon.waitFor("empty") { myoon.shows("Daftarnya kosong") && entries().isEmpty() }
        // The page lies over Lanjutan and Profil, which have ways back of their own.
        rule.onAllNodes(hasContentDescription("Kembali")).onLast().performSemanticsAction(SemanticsActions.OnClick)
        myoon.waitFor("the row is gone, Lanjutan is not") { !myoon.shows("Tidak disarankan") && myoon.shows("Cadangkan data") }
        rule.onAllNodes(hasContentDescription("Kembali")).onLast().performSemanticsAction(SemanticsActions.OnClick)
        myoon.waitFor("Profil is left") { !myoon.shows("Cadangkan data") && myoon.shows("Hemat data") }
        myoon.press("Kembali")
        myoon.waitFor("both are suggested again") { myoon.shows("Opsi lagu Kelinci") && myoon.shows("Opsi lagu Pelajaran") }
    }

    private fun <T> profil(look: () -> T): T {
        myoon.press("Profil Myōon")
        myoon.press("Lanjutan")
        myoon.waitFor("Lanjutan") { myoon.shows("Cadangkan data") }
        return look().also {
            // Closing Profil takes its second page along.
            myoon.press("Kembali")
            myoon.waitFor("closed") { !myoon.shows("Cadangkan data") }
        }
    }

    private val queue get() = with(myoon.real.player) { List(mediaItemCount) { getMediaItemAt(it).mediaMetadata.title.toString() } }

    /** What the station had lined up goes at once. What plays, and what the person queued themselves, stays. */
    @Test
    fun theStationThatPlaysDropsItsOwnSongs() {
        val base = song("Dasar", "Raisa")
        val station = listOf(base, song("Kelinci", "Tulus"), song("Usai", "Tiara"), song("Kelabu", "Tulus"), song("Pelajaran", "Hindia"), song("Duet", "Raisa, Tulus"), song("Lain", "Mahalini"))
        myoon.related = { listOf(song("Sepatu", "Tulus"), song("Sial", "Mahalini"), song("Tak Ingin Usai", "Keisya")) }
        myoon.open()
        myoon.real.screen.playStation(station)
        myoon.graph.autoDj.start(base, null, station)
        myoon.waitFor("playing") { myoon.real.songIsLoaded && queue.size == station.size }
        myoon.real.screen.next()
        myoon.real.screen.enqueue(song("Hujan", "Tulus"))
        myoon.waitFor("a Tulus song plays, another is queued by hand") { queue.size == station.size + 1 && myoon.real.player.currentMediaItemIndex == 1 }

        rule.onNode(SemanticsMatcher("the mini player") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Buka pemutar" }).performSemanticsAction(SemanticsActions.OnClick)
        myoon.press("Opsi lainnya")
        myoon.press("Jangan sarankan lagi")
        myoon.press("Semua lagu Tulus")
        myoon.waitFor("only its own songs, not the one playing") { queue.take(6) == listOf("Dasar", "Kelinci", "Usai", "Pelajaran", "Lain", "Hujan") }
        assertEquals("Kelinci", myoon.real.player.currentMediaItem?.mediaMetadata?.title)
        myoon.waitFor("said over Pemutar") { myoon.shows("Tidak disarankan lagi") }

        myoon.press("Urungkan")
        myoon.waitFor("as it was") { queue.take(8) == station.map { it.title } + "Hujan" }
        assertEquals("Kelinci", myoon.real.player.currentMediaItem?.mediaMetadata?.title)
        assertEquals(emptyList<Unwanted>(), entries())
    }

    /** Auto-DJ does not offer it as the song to begin with either, unless its station is the one playing. */
    @Test
    fun autoDjDoesNotOfferItAsABase() {
        for (track in listOf(song("Kelinci", "Tulus"), song("Pelajaran", "Hindia"), song("Usai", "Tiara"))) play(track)
        myoon.open()
        myoon.press("Auto-DJ")
        fun offered(title: String) = rule.onAllNodes(hasText(title) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)).fetchSemanticsNodes().isNotEmpty()
        myoon.waitFor("three to choose from") { offered("Kelinci") && offered("Pelajaran") && offered("Usai") }
        runBlocking { myoon.graph.notSuggested.add(Unwanted.Artist("Tulus")) }
        myoon.waitFor("two are left") { !offered("Kelinci") && offered("Pelajaran") && offered("Usai") }
        myoon.graph.autoDj.start(song("Kelinci", "Tulus"), null, listOf(song("Kelinci", "Tulus")))
        myoon.waitFor("the running station's own") { offered("Kelinci") }
    }

    /** Rows the account brings are only shown without it, and not at all when too little is left. */
    @Test
    fun theRowsOfTheAccountLeaveItOut() {
        val rows = listOf(
            AccountShelf("Untukmu", listOf(song("Kelinci", "Tulus"), song("Pelajaran", "Hindia"), song("Usai", "Tiara"), song("Sial", "Mahalini"))),
            AccountShelf("Dari Tulus", listOf(song("Kelabu", "Tulus"), song("Sepatu", "Tulus"), song("Merawat", "Hindia"))),
        )
        val catalog = object : AccountCatalog {
            override suspend fun accountName(cookies: String) = "Akun Uji"
            override suspend fun playlists(cookies: String) = emptyList<AccountPlaylist>()
            override suspend fun playlistTracks(cookies: String, id: String) = emptyList<Track>()
            override suspend fun home(cookies: String) = AccountHome(rows)
            override suspend fun setLiked(cookies: String, id: TrackId, liked: Boolean) = Unit
        }
        val open = object : SessionCipher {
            override fun encrypt(plain: ByteArray) = plain
            override fun decrypt(sealed: ByteArray) = sealed
            override fun destroy() = Unit
        }
        val account = AccountRepository(SessionStore(File.createTempFile("session", ".bin"), open), catalog) {}
        assertNull(runBlocking { account.completeLogin("HSID=a; SAPISID=b; SID=c") })
        myoon.graph.replace("account", account)
        myoon.open()
        myoon.waitFor("both rows") { myoon.shows("Untukmu") && myoon.shows("Kelinci") && myoon.shows("Dari Tulus") }
        myoon.press("Opsi lagu Kelinci")
        myoon.press("Jangan sarankan lagi")
        myoon.press("Semua lagu Tulus")
        myoon.waitFor("one row, without Tulus") { !myoon.shows("Kelinci") && !myoon.shows("Dari Tulus") }
        assertTrue(listOf("Untukmu", "Pelajaran", "Usai", "Sial").all(myoon::shows))
    }

    /** The covers in Beranda have no ⋮: holding one opens the same menu, a tap plays. */
    @Test
    fun aCoverIsHeldForItsMenu() {
        suggest(song("Pelajaran", "Hindia"), song("Kelinci", "Tulus"))
        for ((title, artist) in listOf("Pelajaran" to "Hindia", "Dasar" to "Raisa")) {
            held(title).performTouchInput { longClick() }
            myoon.waitFor("the menu") { myoon.shows("Putar berikutnya") && myoon.shows("Jangan sarankan lagi") }
            assertEquals("a hold does not play", 0, myoon.real.player.mediaItemCount)
            myoon.press("Jangan sarankan lagi")
            myoon.press("Semua lagu $artist")
            myoon.waitFor("$artist stored") { entries().first() == Unwanted.Artist(artist) }
        }
        myoon.waitFor("nothing is picked by Raisa's songs anymore") { !myoon.shows("Mirip Raisa") }
        assertTrue("what was played stays in Baru Diputar", myoon.shows("Baru Diputar"))
        held("Dasar").performTouchInput { click() }
        myoon.waitFor("a tap plays") { myoon.real.player.currentMediaItem?.mediaId == "Raisa-Dasar" }
    }
}
