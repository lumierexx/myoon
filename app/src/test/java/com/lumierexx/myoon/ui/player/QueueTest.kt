// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.player

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.ui.RealApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The queue in the hands of a person: songs held and dragged, removed and put back, with the real player behind it. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w436dp-h966dp-xhdpi")
class QueueTest {
    @get:Rule val rule = createComposeRule()
    private val myoon by lazy { RealApp(rule) }
    private val screen get() = myoon.real.screen

    @Before
    fun open() = myoon.open()

    @After
    fun close() = myoon.close()

    private val opensPlayer = SemanticsMatcher("the mini player") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Buka pemutar" }

    private fun song(n: Int) = Track(TrackId("song%07d".format(n)), "Lagu $n", "Artis $n", durationMs = 200_000)

    /** The numbers of the songs, as the player has them. */
    private val queue get() = with(myoon.real.player) { List(mediaItemCount) { getMediaItemAt(it).mediaId.removePrefix("song").toInt() } }
    private val playing get() = myoon.real.player.currentMediaItem?.mediaId?.removePrefix("song")?.toInt()

    private fun openQueue(songs: Int, at: Int = 0) {
        screen.playTracks((1..songs).map(::song), at)
        myoon.waitFor("playing") { screen.state.value.queue.size == songs && myoon.real.songIsLoaded }
        rule.onNode(opensPlayer).performSemanticsAction(SemanticsActions.OnClick)
        myoon.press("Antrean putar")
        myoon.waitFor("the queue") { myoon.shows("Hapus Lagu ${at + 1} dari antrean") }
    }

    /** The menus under Pemutar have lists too. */
    private val list get() = rule.onNode(hasScrollToIndexAction() and hasAnyDescendant(hasContentDescription("dari antrean", substring = true)))

    private fun row(n: Int) = rule.onNode(hasText("Lagu $n") and SemanticsMatcher("a row of the queue") { it.config.getOrNull(SemanticsProperties.StateDescription).orEmpty().contains("Nomor") })

    /** The middle of a song's row, in the list. */
    private fun rowOf(n: Int): Offset = row(n).fetchSemanticsNode().boundsInRoot.center - list.fetchSemanticsNode().boundsInRoot.topLeft

    /** The cover, and the room above and below it. */
    private val rowHeight get() = with(rule.density) { 72.dp.toPx() }

    private fun touch(block: TouchInjectionScope.() -> Unit) {
        list.performTouchInput(block)
        rule.waitForIdle()
    }

    /** Held for longer than a tap, then moved by [rows], a little at a time like a finger. */
    private fun drag(from: Offset, rows: Float, hold: Long = 700) {
        val step = Offset(0f, rowHeight * rows / 12)
        touch {
            down(from)
            advanceEventTime(hold)
            repeat(12) { moveBy(step, delayMillis = 16) }
            advanceEventTime(50)
            up()
        }
    }

    @Test
    fun aSongIsHeldAndDraggedToItsPlace() {
        openQueue(6)
        assertTrue(myoon.shows("Tahan lalu geser lagu untuk mengubah urutan."))
        drag(rowOf(5), rows = -3f)
        myoon.waitFor("the player has the new order") { queue == listOf(1, 5, 2, 3, 4, 6) }
        assertEquals("the music goes on", 1, playing)
        assertTrue("the page stays", myoon.shows("Hapus Lagu 5 dari antrean"))
        // The rows stand where they were put.
        myoon.waitFor("shown so") { rowOf(1).y < rowOf(5).y && rowOf(5).y < rowOf(2).y && rowOf(4).y < rowOf(6).y }
        myoon.waitFor("the hint is not needed anymore") { !myoon.shows("Tahan lalu geser lagu untuk mengubah urutan.") }
        // Down, and the song playing itself.
        drag(rowOf(1), rows = 2f)
        myoon.waitFor("moved down") { queue == listOf(5, 2, 1, 3, 4, 6) }
        assertEquals(1, playing)
        assertEquals(2, screen.state.value.currentIndex)
        assertTrue("pulling a song down at the top does not close the page", myoon.shows("Hapus Lagu 1 dari antrean"))
        // As it is kept for the next start.
        myoon.waitFor("stored") { runBlocking { myoon.graph.queueStore.load() }?.tracks?.map { it.id.value.removePrefix("song").toInt() } == listOf(5, 2, 1, 3, 4, 6) }
    }

    /** None of these moves a song. */
    @Test
    fun aTapPlaysAScrollScrollsAndAHoldAloneDoesNothing() {
        openQueue(30)
        val before = rowOf(8).y
        drag(rowOf(8), rows = -4f, hold = 0)
        assertTrue("scrolled", rowOf(8).y < before - 2 * rowHeight)
        assertEquals((1..30).toList(), queue)
        drag(rowOf(8), rows = 0f)
        assertEquals((1..30).toList(), queue)
        assertEquals("a hold is no tap", 1, playing)
        row(8).performTouchInput { down(center); advanceEventTime(60); up() }
        myoon.waitFor("a tap is") { playing == 8 }
    }

    /** Auto-DJ may add songs at any time, and a song may be removed from the widget's or another app's side. */
    @Test
    fun theQueueMayChangeWhileASongIsHeld() {
        openQueue(5)
        fun lift(n: Int, rows: Int) {
            val from = rowOf(n)
            touch {
                down(from)
                advanceEventTime(700)
                repeat(10) { moveBy(Offset(0f, rowHeight * rows / 10), delayMillis = 16) }
            }
        }
        lift(4, rows = -2)
        screen.enqueue(song(9))
        myoon.waitFor("one more at the end") { queue == listOf(1, 2, 3, 4, 5, 9) && myoon.shows("Lagu 9") }
        touch { up() }
        myoon.waitFor("still moved") { queue == listOf(1, 4, 2, 3, 5, 9) }

        lift(3, rows = -2)
        screen.removeQueueItem(5)
        screen.removeQueueItem(2)
        myoon.waitFor("another queue") { queue == listOf(1, 4, 3, 5) }
        touch { up() }
        myoon.waitFor("let go of: shown as it is") { rowOf(1).y < rowOf(4).y && rowOf(4).y < rowOf(3).y && rowOf(3).y < rowOf(5).y }
        assertEquals(listOf(1, 4, 3, 5), queue)
    }

    /** A list keeps its first row in sight. When that row is the one in hand, it must not run after it. */
    @Test
    fun theListKeepsStillWhenItsFirstRowIsTaken() {
        openQueue(30)
        val first = rowOf(1).y
        drag(rowOf(1), rows = 3f)
        myoon.waitFor("three places down") { queue.take(5) == listOf(2, 3, 4, 1, 5) }
        myoon.waitFor("the list stands where it was") { rowOf(2).y == first && rowOf(1).y == first + 3 * rowHeight }
    }

    /** Held at the edge, the list rolls on, so a song can go further than the screen. */
    @Test
    fun atTheEdgeTheListRollsOn() {
        openQueue(40)
        val from = rowOf(3)
        touch {
            down(from)
            advanceEventTime(700)
            repeat(20) { moveBy(Offset(0f, (height - 4f - from.y) / 20), delayMillis = 16) }
            repeat(60) { advanceEventTime(16); moveBy(Offset.Zero) }
            up()
        }
        myoon.waitFor("moved") { queue != (1..40).toList() }
        val at = queue.indexOf(3)
        assertTrue("further than the screen shows at once: $at", at > 14)
        assertEquals("the others keep their order", (1..40).filter { it != 3 }, queue.filter { it != 3 })
        assertTrue("still in sight", myoon.shows("Hapus Lagu 3 dari antrean"))
    }

    @Test
    fun talkBackMovesSongsWithoutDragging() {
        openQueue(4)
        fun actions(n: Int) = row(n).fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf("Pindah ke bawah"), actions(1).map { it.label })
        assertEquals(listOf("Pindah ke atas"), actions(4).map { it.label })
        row(3).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Nomor 3 dari 4"))
        rule.runOnIdle { actions(3).first { it.label == "Pindah ke atas" }.action() }
        myoon.waitFor("moved up") { queue == listOf(1, 3, 2, 4) }
        myoon.waitFor("told") { row(3).fetchSemanticsNode().config[SemanticsProperties.StateDescription] == "Nomor 2 dari 4" }
        row(1).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Sedang diputar, Nomor 1 dari 4"))
    }

    /** Shuffled, the songs play in another order than the list. Moving them there would do nothing. */
    @Test
    fun shuffledThereIsNothingToArrange() {
        openQueue(5)
        screen.toggleShuffle()
        myoon.waitFor("told") { myoon.shows("Acak menyala, jadi urutan ini tidak dipakai.") }
        drag(rowOf(4), rows = -2f)
        assertEquals(listOf(1, 2, 3, 4, 5), queue)
        assertFalse(SemanticsActions.CustomActions in row(4).fetchSemanticsNode().config)
    }

    @Test
    fun aRemovedSongComesBackToItsPlace() {
        openQueue(5)
        myoon.press("Hapus Lagu 3 dari antrean")
        myoon.waitFor("removed") { queue == listOf(1, 2, 4, 5) && myoon.shows("Dihapus dari antrean") }
        myoon.press("Urungkan")
        myoon.waitFor("back") { queue == listOf(1, 2, 3, 4, 5) && !myoon.shows("Urungkan") }
        assertEquals("the music went on", 1, playing)
    }

    /** Removed by mistake while it plays: the music returns to it, to the same moment. */
    @Test
    fun theSongPlayingComesBackWithTheMusic() {
        openQueue(4, at = 1)
        screen.seekTo(4_000)
        myoon.waitFor("in the song") { myoon.real.player.currentPosition >= 4_000 }
        myoon.press("Hapus Lagu 2 dari antrean")
        myoon.waitFor("the next one plays") { playing == 3 && myoon.shows("Urungkan") }
        myoon.press("Urungkan")
        myoon.waitFor("back") { queue == listOf(1, 2, 3, 4) && playing == 2 }
        assertTrue("where it was: ${myoon.real.player.currentPosition}", myoon.real.player.currentPosition in 3_900..7_000)
        assertTrue(myoon.real.player.playWhenReady)
    }

    /** The only song: the queue and Pemutar close, and it can still be put back from the menus. */
    @Test
    fun theOnlySongComesBackToo() {
        openQueue(1)
        myoon.press("Hapus Lagu 1 dari antrean")
        myoon.waitFor("nothing left") { queue.isEmpty() && screen.state.value.current == null && myoon.shows("Urungkan") }
        myoon.press("Urungkan")
        myoon.waitFor("back and playing") { playing == 1 && myoon.real.player.isPlaying }
    }

    /** What cannot be put back exactly is no longer offered. */
    @Test
    fun theOfferEndsWithTheQueueOrAfterAWhile() {
        openQueue(5)
        myoon.press("Hapus Lagu 3 dari antrean")
        myoon.waitFor("offered") { myoon.shows("Urungkan") }
        screen.moveQueueItem(0, 2)
        myoon.waitFor("moved: its place is gone") { queue == listOf(2, 4, 1, 5) && !myoon.shows("Urungkan") }
        myoon.press("Hapus Lagu 5 dari antrean")
        myoon.waitFor("offered") { myoon.shows("Urungkan") }
        screen.enqueue(song(9))
        myoon.waitFor("added at the end: still offered") { queue == listOf(2, 4, 1, 9) }
        assertTrue(myoon.shows("Urungkan"))
        rule.mainClock.advanceTimeBy(8_000)
        myoon.waitFor("a while later") { !myoon.shows("Urungkan") }
        assertEquals(listOf(2, 4, 1, 9), queue)
    }

    @Test
    fun aSongRemovedFromAPlaylistComesBackToItsPlace() {
        val library = myoon.graph.library
        val id = runBlocking { library.createPlaylistWith("Malam", (1..4).map(::song))!! }
        fun songs() = runBlocking { library.playlistTracks(id).first() }.map { it.title }
        myoon.press("Koleksi")
        myoon.press("Malam")
        myoon.waitFor("its songs") { myoon.shows("Lagu 2") }
        myoon.press("Opsi lagu Lagu 2")
        myoon.press("Hapus dari playlist")
        myoon.waitFor("removed") { songs() == listOf("Lagu 1", "Lagu 3", "Lagu 4") && myoon.shows("Dihapus dari playlist") }
        myoon.press("Urungkan")
        myoon.waitFor("back in its place") { songs() == listOf("Lagu 1", "Lagu 2", "Lagu 3", "Lagu 4") && !myoon.shows("Urungkan") }
    }
}
