// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.lyrics

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.data.PlayerLook
import com.lumierexx.myoon.core.lyrics.LyricsCandidate
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.data.lyrics.LyricsRepository
import com.lumierexx.myoon.data.lyrics.LyricsSource
import com.lumierexx.myoon.replace
import com.lumierexx.myoon.ui.RealApp
import java.io.IOException
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Lyrics that come too early, too late, or belong to another song: put right in Lirik, and right in Pemutar too. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w436dp-h966dp-xhdpi")
class LyricsFixTest {
    @get:Rule val rule = createComposeRule()
    private val myoon by lazy { RealApp(rule) }
    private val kelinci = Track(TrackId("kelinci"), "Kelinci", "Tulus", durationMs = 200_000)
    private val usai = Track(TrackId("usai"), "Usai", "Tiara Andini", durationMs = 200_000)

    /** A line every two seconds. */
    private fun record(track: Track, word: String, artist: String = track.artist, sec: Double = 200.0) =
        LyricsCandidate(track.title, artist, sec, false, null, (0 until 25).joinToString("\n") { "[%02d:%02d.00]%s %d".format(it * 2 / 60, it * 2 % 60, word, it) })

    private var records = listOf(record(kelinci, "Baris"), record(usai, "Usai"))
    private var offline = false

    /** How often the service was searched. */
    private var searches = 0
    private val source = object : LyricsSource {
        override suspend fun get(title: String, artist: String, durationSec: Long?) = records.firstOrNull { it.title == title }
        override suspend fun search(title: String, artist: String): List<LyricsCandidate> {
            searches++
            if (offline) throw IOException("offline")
            return records.filter { it.title == title }
        }
    }

    @After
    fun close() = myoon.close()

    /** Pemutar with [kelinci] paused at [ms], and [usai] after it. */
    private fun paused(ms: Long) {
        myoon.graph.replace("lyrics", LyricsRepository(myoon.graph.database, source))
        myoon.open()
        myoon.real.screen.playTracks(listOf(kelinci, usai), 0)
        myoon.waitFor("the song is loaded") { myoon.real.songIsLoaded && myoon.real.player.isPlaying }
        myoon.real.screen.togglePlay()
        myoon.waitFor("paused") { !myoon.real.player.isPlaying }
        myoon.real.screen.seekTo(ms)
        rule.onNode(SemanticsMatcher("the mini player") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Buka pemutar" }).performSemanticsAction(SemanticsActions.OnClick)
    }

    private val peek = SemanticsMatcher("the sung line in Pemutar") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Buka lirik penuh" }

    /** What Pemutar shows as sung; there it is the only line that is read out. */
    private fun sung() = rule.onAllNodes(peek).fetchSemanticsNodes().firstOrNull()?.config?.getOrNull(SemanticsProperties.Text)?.joinToString()

    private fun openLyrics() {
        rule.onNode(peek).performSemanticsAction(SemanticsActions.OnClick)
        myoon.waitFor("Lirik") { myoon.shows("Kembali ke pemutar") }
    }

    /** Where a line of Lirik stands. The sung one is always held in the same place. */
    private fun top(line: String) = rule.onAllNodes(hasText(line) and !peek).onFirst().getBoundsInRoot().top.value

    @Test
    fun theLinesMoveByATenthOfASecond() {
        paused(10_050)
        myoon.waitFor("the line that begins at 10 s") { sung() == "Baris 5" }
        openLyrics()
        assertFalse("not in the way until asked for", myoon.shows("Waktu asli"))
        myoon.press("Perbaiki lirik")
        myoon.waitFor("as written") { myoon.shows("Waktu asli") }

        myoon.press("Lirik 0,1 detik lebih lambat")
        myoon.waitFor("not begun yet, in Pemutar too") { myoon.shows("0,1 detik lebih lambat") && sung() == "Baris 4" }
        rule.mainClock.advanceTimeBy(1_000)
        val held = top("Baris 4")
        repeat(3) { myoon.press("Lirik 0,1 detik lebih cepat") }
        myoon.waitFor("begun again, in Lirik too") { myoon.shows("0,2 detik lebih cepat") && sung() == "Baris 5" && abs(top("Baris 5") - held) < 1 }
        repeat(18) { myoon.press("Lirik 0,1 detik lebih cepat") }
        myoon.waitFor("the next one") { myoon.shows("2,0 detik lebih cepat") && sung() == "Baris 6" && abs(top("Baris 6") - held) < 1 }

        // A tapped line begins where it now stands.
        rule.onAllNodes(hasText("Baris 8")).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        myoon.waitFor("two seconds earlier than written") { myoon.real.player.currentPosition == 14_000L && sung() == "Baris 8" }
        rule.onAllNodes(hasText("Baris 7")).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        myoon.waitFor("the line before") { myoon.real.player.currentPosition == 12_000L && sung() == "Baris 7" }

        // Another song has its own, and this one keeps it.
        myoon.real.screen.next()
        myoon.waitFor("the other song") { sung() == "Usai 0" && !myoon.shows("2,0 detik lebih cepat") }
        myoon.press("Perbaiki lirik")
        myoon.waitFor("as written") { myoon.shows("Waktu asli") }
        myoon.real.screen.skipTo(0)
        myoon.waitFor("back") { sung() == "Baris 1" }
        myoon.press("Perbaiki lirik")
        myoon.waitFor("kept") { myoon.shows("2,0 detik lebih cepat") }
    }

    @Test
    fun aHeldStepGoesOn() {
        paused(10_050)
        myoon.waitFor("lyrics") { sung() == "Baris 5" }
        openLyrics()
        myoon.press("Perbaiki lirik")
        val later = myoon.button("Lirik 0,1 detik lebih lambat")
        later.performTouchInput { click() }
        myoon.waitFor("a tap is one step") { myoon.shows("0,1 detik lebih lambat") }
        later.performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(1_000)
        later.performTouchInput { up() }
        rule.waitForIdle()
        // After 450 ms, then every 80.
        myoon.waitFor("seven steps, and none for letting go") { myoon.shows("0,8 detik lebih lambat") }
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
        assertTrue("nothing goes on by itself", myoon.shows("0,8 detik lebih lambat"))
        later.performTouchInput { click() }
        myoon.waitFor("the next tap counts") { myoon.shows("0,9 detik lebih lambat") }
    }

    @Test
    fun otherLyricsAreChosenByTheirFirstWords() {
        records = listOf(record(kelinci, "Salah"), record(kelinci, "Benar", artist = "TULUS", sec = 201.0), record(usai, "Usai"))
        paused(10_050)
        myoon.waitFor("the wrong ones") { sung() == "Salah 5" }
        openLyrics()
        myoon.press("Perbaiki lirik")
        myoon.press("Lirik 0,1 detik lebih lambat")
        myoon.press("Bukan lirik ini?")
        myoon.waitFor("both, with what tells them apart") { myoon.shows("Salah 0 / Salah 1") && myoon.shows("Benar 0 / Benar 1") && myoon.shows("03:21 · Kelinci · TULUS") }
        // The ones shown are marked, and choosing them changes nothing.
        myoon.press("Salah 0 / Salah 1")
        myoon.waitFor("closed") { !myoon.shows("Pilih lirik") }
        assertTrue(myoon.shows("0,1 detik lebih lambat"))
        myoon.press("Bukan lirik ini?")
        myoon.press("Benar 0 / Benar 1")
        myoon.waitFor("the right ones, at their own times") { !myoon.shows("Pilih lirik") && myoon.shows("Waktu asli") && sung() == "Benar 5" }

        myoon.press("Bukan lirik ini?")
        myoon.press("Jangan tampilkan lirik")
        myoon.waitFor("none") { myoon.shows("Lirik belum tersedia") && !myoon.shows("Perbaiki lirik") && !myoon.shows("Waktu asli") }
        offline = true
        myoon.press("Cari lirik lain")
        myoon.press("Coba lagi")
        offline = false
        myoon.press("Coba lagi")
        myoon.press("Salah 0 / Salah 1")
        myoon.waitFor("back") { sung() == "Salah 4" || sung() == "Salah 5" }

        // Meant for this song, so gone with it.
        myoon.press("Bukan lirik ini?")
        myoon.waitFor("to choose from") { myoon.shows("Benar 0 / Benar 1") }
        myoon.real.screen.next()
        myoon.waitFor("the next song") { sung() == "Usai 0" }
        assertFalse(myoon.shows("Pilih lirik"))
    }

    /** The time of every word is one more question, so it waits until Lirik shows them. */
    @Test
    fun wordTimesAreAskedForWhenLirikOpens() {
        fun words(shiftMs: Int) = "lines:\n" + (0 until 25).joinToString("\n") {
            "- text: Baris $it\n  start_ms: ${it * 2_000}\n  words:\n  - text: 'Baris '\n    start_ms: ${it * 2_000 + shiftMs}\n  - text: $it\n    start_ms: ${it * 2_000 + 700}"
        }
        // Those of the first answer are not to be trusted; another has better ones.
        records = listOf(record(kelinci, "Baris").copy(words = words(1_500)), record(kelinci, "Baris", sec = 201.0).copy(words = words(100)), record(usai, "Usai"))
        paused(10_050)
        myoon.waitFor("the lines") { sung() == "Baris 5" }
        fun starts() = myoon.real.screen.lineStarts.filter { it in 10_000L until 12_000L }
        assertEquals(listOf(10_000L), starts())
        assertEquals("not for Pemutar", 0, searches)
        openLyrics()
        myoon.waitFor("the words") { starts() == listOf(10_000L, 10_100L, 10_700L) }
        myoon.press("Kembali ke pemutar")
        openLyrics()
        myoon.real.screen.next()
        myoon.waitFor("the next song, with Lirik open") { sung() == "Usai 0" && searches == 2 }
        myoon.real.screen.skipTo(0)
        myoon.waitFor("back") { sung() == "Baris 0" && starts().size == 3 }
        assertEquals("once per song", 2, searches)
    }

    /** Panggung shows single words itself, so it asks as soon as Pemutar is open; and it can be left for Busur in ⋮. */
    @Test
    fun panggungAsksForTheTimeOfEveryWord() {
        records = listOf(
            record(kelinci, "Baris"),
            record(kelinci, "Baris", sec = 201.0).copy(words = "lines:\n" + (0 until 25).joinToString("\n") { "- text: Baris $it\n  start_ms: ${it * 2_000}\n  words:\n  - text: 'Baris '\n    start_ms: ${it * 2_000}\n  - text: $it\n    start_ms: ${it * 2_000 + 700}" }),
        )
        myoon.graph.prefs.setPlayerLook(PlayerLook.Stage)
        paused(10_050)
        myoon.waitFor("the words") { myoon.real.screen.lineStarts.filter { it in 10_000L until 12_000L } == listOf(10_000L, 10_700L) }
        assertEquals(1, searches)
        myoon.waitFor("the line, large") { sung() == "Baris 5" }
        // The names of its switches are under ⋮ only there.
        myoon.press("Opsi lainnya")
        myoon.waitFor("the panel") { myoon.shows("Perangkat pemutaran") && myoon.shows("Panggung") }
        myoon.press("Busur")
        myoon.waitFor("Busur, and the panel gone") { !myoon.shows("Panggung") && myoon.shows("Antrean putar") }
        assertEquals(PlayerLook.Arc, myoon.graph.prefs.playerLook.value)
    }

    /** A line appears when it begins, not at the next half second. */
    @Test
    fun linesBeginOnTime() {
        paused(5_900)
        myoon.waitFor("lyrics") { sung() == "Baris 2" }
        val seen = mutableListOf<Long>()
        val scope = CoroutineScope(Dispatchers.Main.immediate + Job())
        scope.launch { myoon.real.screen.position.collect { seen += it } }
        openLyrics()
        myoon.press("Perbaiki lirik")
        repeat(3) { myoon.press("Lirik 0,1 detik lebih lambat") }
        myoon.press("Kembali ke pemutar")
        myoon.real.screen.togglePlay()
        for (at in listOf(8_500L, 12_500L)) myoon.waitFor("$at ms") { (seen.lastOrNull() ?: 0) > at }
        scope.cancel()
        // Without that they would all be late by the same, up to 500 ms. One may be, on a busy computer.
        val late = listOf(6_300L, 8_300L, 10_300L, 12_300L).map { start -> seen.first { it >= start } - start }.sorted()
        assertTrue("late by $late ms", late[2] <= 60 && late[3] <= 150)
    }
}
