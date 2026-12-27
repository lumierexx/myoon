// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.player

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.data.PlayerLook
import com.lumierexx.myoon.ui.theme.Motion
import java.nio.ByteBuffer
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** One song after another: covers, title and colours. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h852dp-xhdpi")
class CoverStripTest {
    @get:Rule val rule = createComposeRule()

    private var state by mutableStateOf(at(1))
    private lateinit var strip: CoverStrip
    private var places = emptyList<CoverPlace>()
    private var heard: Pair<String?, Int>? = null

    private fun at(index: Int, ids: String = "ABCDE") = PlayerUiState(
        queue = ids.map { QueueEntry("$it", "Lagu $it", "Artis", null) },
        currentIndex = index,
        previousIndex = index - 1,
        nextIndex = if (index < ids.lastIndex) index + 1 else -1,
    )

    private fun show() {
        rule.setContent { rememberCoverStrip(state).let { (s, p) -> strip = s; places = p; heard = state.current?.mediaId to state.currentIndex } }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
    }

    private fun song(id: Char) = places.first { it.song?.mediaId == "$id" }

    /** Where a cover is, in covers from the middle of the screen. */
    private fun where(id: Char) = song(id).slot - strip.at

    private fun frames(n: Int, each: () -> Unit = {}) = repeat(n) { rule.mainClock.advanceTimeByFrame(); each() }

    /** Everything that is on the screen moves on by a little from one frame to the next. */
    private fun smooth(n: Int) {
        var last = strip.at
        frames(n) {
            assertTrue("from $last to ${strip.at}", abs(strip.at - last) < 0.3f)
            last = strip.at
        }
    }

    /** Another state; the row has heard of it, but not moved yet. */
    private fun change(to: PlayerUiState) {
        val was = strip.at
        val wanted = to.current?.mediaId to to.currentIndex
        rule.runOnUiThread {
            state = to
            Snapshot.sendApplyNotifications()
        }
        rule.mainClock.advanceTimeUntil { heard == wanted }
        assertEquals("nothing jumps", was, strip.at, 0.3f)
    }

    private fun arrived(id: Char, covers: Int = 3) {
        smooth(40)
        assertEquals("$id", places.first().song?.mediaId)
        assertEquals(0f, where(id), 0f)
        assertEquals(covers, places.size)
    }

    @Test
    fun aButtonMovesTheRowAsAFingerWould() {
        show()
        change(at(2))
        assertEquals("the old cover has not jumped away", 0f, where('B'), 0.01f)
        assertEquals(1f, where('C'), 0.01f)
        smooth(6)
        assertTrue(where('C') in 0.05f..0.9f)
        assertEquals(-1f, where('B') - where('C'), 0.001f)
        arrived('C')
        change(at(1))
        smooth(6)
        assertTrue("back comes from the left", where('B') in -0.9f..-0.05f)
        arrived('B')
    }

    @Test
    fun anotherChangeHalfwayGoesOnFromThere() {
        show()
        change(at(2))
        smooth(6)
        change(at(3))
        assertTrue("both are still on their way: ${where('B')} ${where('C')}", strip.shows(song('B').slot) && strip.shows(song('C').slot))
        smooth(4)
        // And back again.
        change(at(2))
        smooth(4)
        arrived('C')
    }

    @Test
    fun aSongFromElsewhereInTheQueueComesNextToTheOldOne() {
        show()
        change(at(4))
        assertEquals(1f, where('E') - where('B'), 0f)
        assertTrue("not two covers in one place", places.map { it.slot }.let { it.size == it.toSet().size })
        arrived('E', covers = 2)
    }

    @Test
    fun aSwipeAsksForTheSongAtOnceAndNeverStops() {
        show()
        strip.start()
        strip.dragBy(-0.4f, hasPrevious = true, hasNext = true)
        frames(1)
        assertEquals(-0.4f, where('B'), 0.001f)
        assertEquals(1, strip.release(-2f, 1.5f, hasPrevious = true, hasNext = true))
        // The player answers a little later.
        smooth(3)
        val before = where('C')
        change(at(2))
        smooth(1)
        assertTrue("goes on: $before, ${where('C')}", where('C') < before && where('C') > 0f)
        arrived('C')
    }

    @Test
    fun theCoverComesBackIfThePlayerStays() {
        show()
        strip.start()
        strip.dragBy(0.5f, hasPrevious = true, hasNext = true)
        assertEquals(-1, strip.release(0f, 1.5f, hasPrevious = true, hasNext = true))
        frames(40)
        assertEquals(1f, where('B'), 0f)
        frames(80)
        assertEquals(0f, where('B'), 0f)
    }

    @Test
    fun withoutANeighbourItOnlyGivesALittle() {
        show()
        strip.start()
        strip.dragBy(-0.1f, hasPrevious = true, hasNext = false)
        assertEquals(-0.02f, strip.offset, 0.0001f)
        strip.dragBy(0.2f, hasPrevious = true, hasNext = false)
        assertEquals(0.1f, strip.offset, 0.0001f)
        assertEquals(0, strip.release(0f, 1.5f, hasPrevious = true, hasNext = true))
        frames(40)
        assertEquals(0f, strip.offset, 0f)
    }

    @Test
    fun aChangeOfTheQueueMovesNothing() {
        show()
        // The song goes on in another place: something before it was taken out.
        change(at(0, "BCDE"))
        frames(3) { assertEquals(0f, where('B'), 0f) }
        assertEquals(listOf("B", "C"), places.map { it.song?.mediaId })
    }
}

/** On the whole of Pemutar. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h852dp-xhdpi")
class SongChangeTest {
    @get:Rule val rule = createComposeRule()

    // Hardware pictures need the class that copies them to be there before the first one.
    @Before fun meetABuffer() = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).copyPixelsToBuffer(ByteBuffer.allocate(4))

    private val scene by lazy { StageScene(rule) }

    @Test
    fun coverTitleAndColoursChangeInOneMovement() {
        val blue = StageScene.drawn(Color.rgb(20, 40, 160), Color.rgb(30, 80, 220))
        val red = StageScene.drawn(Color.rgb(160, 30, 20), Color.rgb(230, 70, 40))
        scene.look = PlayerLook.Arc
        val queue = listOf(QueueEntry("a", "Biru", "Artis", artworkUrl = blue, durationMs = 200_000), QueueEntry("b", "Merah", "Artis", artworkUrl = red, durationMs = 200_000))
        scene.ui = PlayerUiState(queue = queue, currentIndex = 0, nextIndex = 1, durationMs = 200_000)
        scene.show()
        // The pictures, and the colours of both, come from other threads.
        repeat(20) { Thread.sleep(20); rule.mainClock.advanceTimeBy(60); rule.waitForIdle() }
        rule.mainClock.autoAdvance = false
        scene.ui = scene.ui.copy(currentIndex = 1, previousIndex = 0, nextIndex = -1)
        rule.mainClock.advanceTimeByFrame()

        fun redness(b: Bitmap, x: Float, y: Float) = b.getPixel((b.width * x).toInt(), (b.height * y).toInt()).let { Color.red(it) - Color.blue(it) }
        var halfCover = -1
        var halfLight = -1
        val before = scene.picture()
        assertTrue("the old song is still there", redness(before, 0.5f, 0.2f) < 0 && redness(before, 0.05f, 0.9f) < 0)
        for (ms in 16..(Motion.SCREEN_MS + 64) step 16) {
            rule.mainClock.advanceTimeByFrame()
            val b = scene.picture()
            if (halfCover < 0 && redness(b, 0.5f, 0.2f) > 0) halfCover = ms
            if (halfLight < 0 && redness(b, 0.05f, 0.9f) > 0) halfLight = ms
        }
        assertTrue("cover $halfCover ms, light $halfLight ms", halfCover > 0 && halfLight > 0 && abs(halfCover - halfLight) <= 100)
        rule.onNodeWithText("Merah").fetchSemanticsNode().config[SemanticsProperties.Text]
        // Nothing comes after that.
        val then = scene.picture()
        rule.mainClock.advanceTimeBy(600)
        val later = scene.picture()
        for (x in listOf(0.05f, 0.5f, 0.95f)) for (y in listOf(0.1f, 0.3f, 0.55f, 0.75f, 0.95f)) {
            assertEquals("at $x, $y", redness(then, x, y).toFloat(), redness(later, x, y).toFloat(), 6f)
        }
    }
}
