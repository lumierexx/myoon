// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.player

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.ui.RealApp
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A song taken to the edges of the queue: when the list rolls, how fast, when it stops, and where the song ends up. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w436dp-h966dp-xhdpi")
class QueueDragTest : QueueDragCases(fontScale = 1f)

/** The same with very large text on a small screen: higher rows, and only a few of them in sight. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h640dp-xhdpi")
class QueueDragLargeTextTest : QueueDragCases(fontScale = 2f)

abstract class QueueDragCases(private val fontScale: Float) {
    @get:Rule val rule = createComposeRule()
    private val myoon by lazy { RealApp(rule) }

    @Before
    fun open() {
        RuntimeEnvironment.setFontScale(fontScale)
        // The line that explains it is gone after the first time. From then on the list has its full height.
        myoon.graph.prefs.setQueueMoved()
        myoon.open()
    }

    @After
    fun close() = myoon.close()

    private val queue get() = with(myoon.real.player) { List(mediaItemCount) { getMediaItemAt(it).mediaId.removePrefix("song").toInt() } }

    private fun openQueue(songs: Int, at: Int = 0) {
        myoon.real.screen.playTracks((1..songs).map { Track(TrackId("song%07d".format(it)), "Lagu $it", "Artis $it", durationMs = 200_000) }, at)
        myoon.waitFor("playing") { myoon.real.screen.state.value.queue.size == songs && myoon.real.songIsLoaded }
        rule.onNode(SemanticsMatcher("the mini player") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Buka pemutar" }).performSemanticsAction(SemanticsActions.OnClick)
        myoon.press("Antrean putar")
        myoon.waitFor("the queue") { myoon.shows("Hapus Lagu ${at + 1} dari antrean") && !myoon.shows("Tahan lalu geser lagu untuk mengubah urutan.") }
        myoon.real.screen.togglePlay()
        rule.waitForIdle()
    }

    private val list get() = rule.onNode(hasScrollToIndexAction() and hasAnyDescendant(hasContentDescription("dari antrean", substring = true)))
    private val listBounds get() = list.fetchSemanticsNode().boundsInRoot

    /** The songs in sight with the middle of their rows in the list, from the top. */
    private fun rows(): List<Pair<Int, Float>> {
        val top = listBounds.top
        return rule.onAllNodes(SemanticsMatcher("a row") { it.config.getOrNull(SemanticsProperties.StateDescription).orEmpty().contains("Nomor") })
            .fetchSemanticsNodes().filter { it.boundsInRoot.height > 0 }.map { number(it) to it.positionInRoot.y + it.size.height / 2f - top }.sortedBy { it.second }
    }

    private fun number(row: SemanticsNode) = row.config[SemanticsProperties.Text].first().text.removePrefix("Lagu ").toInt()
    private fun place(n: Int) = rule.onNode(SemanticsMatcher("the row of $n") { it.config.getOrNull(SemanticsProperties.StateDescription).orEmpty().contains("Nomor") && number(it) == n })
        .fetchSemanticsNode().config[SemanticsProperties.StateDescription].substringAfter("Nomor ").substringBefore(" ").toInt()

    private fun middle(n: Int) = rows().first { it.first == n }.second
    private var rowHeight = 0f

    /** How far the list is scrolled. It tells services like TalkBack its first row, times 500, and the pixels of that row gone by. */
    private fun scrolled(): Float {
        val told = list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        return (told / 500).toInt() * rowHeight + told % 500
    }

    private val Int.px get() = with(rule.density) { this@px.dp.toPx() }
    private fun touch(block: TouchInjectionScope.() -> Unit) = list.performTouchInput(block)

    /** Holds the row of [n] in its middle, and stops the clock: time passes only when told from here on. */
    private fun lift(n: Int) {
        rows().let { rowHeight = it[2].second - it[1].second }
        val y = middle(n)
        rule.mainClock.autoAdvance = false
        touch { down(Offset(width / 2f, y)) }
        time(700)
        finger = y
    }

    private var finger = 0f
    private fun moveTo(y: Float, steps: Int = 12) {
        val step = (y - finger) / steps
        repeat(steps) { touch { moveBy(Offset(0f, step), delayMillis = 16) } }
        finger = y
    }

    /** The screen hears of the last touch, then [ms] go by. */
    private fun time(ms: Long) {
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(ms)
    }

    /** Lets go. The song must stay where it was seen, and the list where it stood. */
    private fun dropWhereSeen(n: Int, songs: Int) {
        time(600)
        val seen = middle(n)
        val at = scrolled()
        val slot = (place(n) - 0.5f) * rowHeight - at
        assertTrue("the gap is under it: $slot, $seen", kotlin.math.abs(slot - seen) <= rowHeight / 2 + 1)
        val expected = place(n) - 1
        val neighbours = rows().map { it.first }
        touch { up() }
        rule.mainClock.autoAdvance = true
        myoon.waitFor("the player has the new order") { queue.indexOf(n) == expected }
        assertEquals("the others keep their order", (1..songs).filter { it != n }, queue.filter { it != n })
        time(1_000)
        rule.waitForIdle()
        assertEquals("the same songs around it", neighbours, rows().map { it.first })
        assertTrue("it settles from $seen to ${middle(n)}", kotlin.math.abs(middle(n) - seen) <= rowHeight / 2 + 1)
        assertEquals("the list stands still", at, scrolled(), 1f)
    }

    @Test
    fun awayFromTheEdgesNothingRolls() {
        openQueue(30, at = 10)
        val start = rows()[1].first
        lift(start)
        val at = scrolled()
        assertTrue("there is room above", at > 0)
        moveTo(listBounds.height - rowHeight / 2 - 30.px)
        time(2_000)
        assertEquals("30 dp above the lower edge", at, scrolled(), 1f)
        moveTo(rowHeight / 2 + 30.px)
        time(2_000)
        assertEquals("30 dp below the upper edge", at, scrolled(), 1f)
        moveTo(listBounds.height / 2)
        dropWhereSeen(start, 30)
    }

    @Test
    fun atTheLowerEdgeItRollsGentlyThenFasterAndStopsWhenTheFingerTurns() = rolls(down = true)

    @Test
    fun atTheUpperEdgeItRollsGentlyThenFasterAndStopsWhenTheFingerTurns() = rolls(down = false)

    private fun rolls(down: Boolean) {
        openQueue(100, at = 50)
        val way = if (down) 1 else -1
        val start = rows()[1].first
        lift(start)
        // Beyond the list, as a finger easily is: over the controls, or over the title.
        moveTo(if (down) listBounds.height + 30.px else -30.px)
        val from = scrolled()
        time(500)
        val first = (scrolled() - from) * way
        assertTrue("gently: $first", first in 40.px..130.px)
        time(2_000)
        val before = scrolled()
        time(500)
        val later = (scrolled() - before) * way
        assertTrue("then faster: $later after $first", later > 2.5f * first && later < 400.px)

        moveTo(finger - way * 10.px, steps = 3)
        val turned = scrolled()
        time(1_500)
        assertEquals("stops when the finger turns, still beyond the edge", turned, scrolled(), 1f)
        moveTo(finger + way * 10.px, steps = 3)
        val again = scrolled()
        time(500)
        val anew = (scrolled() - again) * way
        assertTrue("and begins gently again: $anew", anew in 40.px..130.px)

        moveTo(listBounds.height / 2)
        val away = scrolled()
        time(1_000)
        assertEquals("away from the edge it stands still", away, scrolled(), 1f)
        dropWhereSeen(start, 100)
    }

    /** Let go while the list still rolls: the song stays under the finger's place. */
    @Test
    fun letGoWhileItRolls() {
        openQueue(60)
        val start = rows()[1].first
        lift(start)
        moveTo(listBounds.height - rowHeight / 2)
        time(1_800)
        val seen = middle(start)
        touch { up() }
        val at = scrolled()
        rule.mainClock.autoAdvance = true
        myoon.waitFor("moved") { queue != (1..60).toList() }
        time(1_000)
        rule.waitForIdle()
        assertEquals("the list stopped", at, scrolled(), rowHeight / 4)
        assertTrue("in sight, from $seen to ${middle(start)}", kotlin.math.abs(middle(start) - seen) <= rowHeight / 2 + rowHeight / 4)
    }

    @Test
    fun toTheVeryEndAndBackToTheStart() {
        openQueue(14)
        val start = rows()[1].first
        lift(start)
        moveTo(listBounds.height + 60.px)
        time(9_000)
        assertEquals("the last place", 14, place(start))
        val last = middle(start)
        time(500)
        assertEquals("nothing goes on behind it", last, middle(start), 0.5f)
        moveTo(-60.px)
        time(9_000)
        assertEquals("the first place", 1, place(start))
        dropWhereSeen(start, 14)
        assertEquals(start, queue.first())
    }

    /** Three songs need no rolling. A quick finger that jumps past them all still puts the song at the end. */
    @Test
    fun aShortQueueEndsAtItsLastSong() {
        openQueue(3)
        lift(1)
        moveTo(listBounds.height + 200.px, steps = 1)
        time(2_000)
        assertEquals(3, place(1))
        assertEquals("not below the last place", 2.5f * rowHeight - scrolled(), middle(1), 1f)
        moveTo(-200.px, steps = 1)
        time(2_000)
        assertEquals(1, place(1))
        assertEquals("not above the first", rowHeight / 2, middle(1), 1f)
        assertEquals(0f, scrolled(), 1f)
        moveTo(1.5f * rowHeight + 10.px)
        time(600)
        assertEquals(2, place(1))
        dropWhereSeen(1, 3)
        assertEquals(listOf(2, 1, 3), queue)
    }
}
