// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Pages opening over each other, and closing. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h852dp-mdpi")
class PageStackTest {
    @get:Rule val rule = createComposeRule()

    private var pages by mutableStateOf(emptyList<String>())
    private val colors = mapOf("a" to Color.Red, "b" to Color.Green, "c" to Color.Blue)
    private var drawn = 0
    private val taps = mutableListOf<String>()

    private fun show() {
        rule.setContent {
            val pile = remember { PagePile() }
            Box(Modifier.fillMaxSize().under(pile, 0).drawBehind { drawn++; drawRect(Color.White) }.clickable { taps += "menu" })
            PageStack(pages, pile, 1) { p ->
                Box(Modifier.fillMaxSize().background(colors.getValue(p)).clickable { taps += p }) { BasicText("halaman $p") }
            }
        }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
    }

    private fun go(vararg to: String) = rule.runOnUiThread {
        pages = to.toList()
        Snapshot.sendApplyNotifications()
    }

    private fun picture(): Bitmap = rule.onRoot().captureToImage().asAndroidBitmap()

    /** Where the page in [color] begins; the width if it is not there. */
    private fun edge(color: Color, b: Bitmap = picture()): Int =
        (0 until b.width).firstOrNull { b.getPixel(it, b.height / 2) == color.toArgb() } ?: b.width

    @Test
    fun aPageIsSolidFromItsFirstMomentAndSlowsDown() {
        show()
        go("a")
        val way = mutableListOf(393)
        repeat(24) {
            rule.mainClock.advanceTimeByFrame()
            val b = picture()
            val x = edge(Color.Red, b)
            way += x
            // Right of its edge there is only the page, left of it only what was there before.
            for (i in x + 1 until b.width step 7) assertEquals(Color.Red.toArgb(), b.getPixel(i, b.height / 2))
            for (i in 0 until x - 1 step 7) assertTrue(b.getPixel(i, b.height / 2).let { android.graphics.Color.red(it) - android.graphics.Color.green(it) } == 0)
        }
        assertEquals(0, way.last())
        val steps = way.zipWithNext { from, to -> from - to }.filter { it > 0 }
        assertTrue("never back: $way", way.zipWithNext().all { (from, to) -> to <= from })
        assertTrue("fast, then slow: $steps", steps.take(5).sum() > steps.drop(5).sum())
    }

    @Test
    fun closingHalfwayTurnsBackFromThere() {
        show()
        go("a")
        repeat(5) { rule.mainClock.advanceTimeByFrame() }
        val half = edge(Color.Red)
        assertTrue("$half", half in 30..360)
        go()
        var last = half
        repeat(24) {
            rule.mainClock.advanceTimeByFrame()
            val x = edge(Color.Red)
            assertTrue("from $last to $x", x - last in -90..130)
            last = x
        }
        assertEquals("gone", 393, last)
        rule.onNodeWithText("halaman a").assertDoesNotExist()
    }

    @Test
    fun whatIsHiddenIsNotDrawnAndComesBackAsItWas() {
        show()
        go("a")
        rule.mainClock.advanceTimeBy(600)
        val before = drawn
        go("a", "b")
        rule.mainClock.advanceTimeBy(600)
        picture()
        assertTrue("the menu below was drawn ${drawn - before} times", drawn - before <= 1)
        rule.onNodeWithText("halaman a").assertDoesNotExist()
        // Back: a is there at once, under b that leaves.
        go("a")
        repeat(4) { rule.mainClock.advanceTimeByFrame() }
        val b = picture()
        val x = edge(Color.Green, b)
        assertTrue("$x", x in 1..392)
        assertTrue("a is seen beside it", android.graphics.Color.red(b.getPixel(x / 2, b.height / 2)) > 100)
        rule.mainClock.advanceTimeBy(600)
        assertEquals(0, edge(Color.Red))
        go()
        rule.mainClock.advanceTimeBy(600)
        assertEquals(393, edge(Color.Red))
    }

    @Test
    fun closingTwoAtOnceShowsOnlyTheTopOneLeaving() {
        show()
        go("a")
        rule.mainClock.advanceTimeBy(600)
        go("a", "b")
        rule.mainClock.advanceTimeBy(600)
        go()
        repeat(12) {
            rule.mainClock.advanceTimeByFrame()
            assertEquals("a is not seen", 393, edge(Color.Red))
        }
        rule.mainClock.advanceTimeBy(600)
        // A page opened while another one leaves.
        go("b")
        rule.mainClock.advanceTimeBy(600)
        go()
        repeat(4) { rule.mainClock.advanceTimeByFrame() }
        go("c")
        rule.mainClock.advanceTimeBy(600)
        assertEquals(0, edge(Color.Blue))
        rule.onNodeWithText("halaman b").assertDoesNotExist()
    }

    @Test
    fun aPageOnItsWayOutTakesNoTaps() {
        show()
        go("a")
        rule.mainClock.advanceTimeBy(600)
        go()
        repeat(3) { rule.mainClock.advanceTimeByFrame() }
        rule.onRoot().performTouchInput { down(centerRight.copy(x = centerRight.x - 5f)); up() }
        rule.mainClock.advanceTimeBy(600)
        assertTrue("$taps", "a" !in taps)
    }

    @Test
    fun aPageKeepsItsPlaceUnderAnotherOneButNotOnceItIsClosed() {
        lateinit var list: LazyListState
        rule.setContent {
            PageStack(pages, remember { PagePile() }, 1) { p ->
                val state = rememberLazyListState()
                if (p == "a") SideEffect { list = state }
                LazyColumn(Modifier.fillMaxSize().background(Color.Black), state) { items(80) { BasicText("$p $it", Modifier.fillMaxWidth().height(60.dp)) } }
            }
        }
        fun at() = rule.runOnIdle { list.firstVisibleItemIndex }
        go("a")
        rule.waitForIdle()
        rule.runOnIdle { runBlocking { list.scrollToItem(30) } }
        go("a", "b")
        rule.waitForIdle()
        go("a")
        rule.waitForIdle()
        assertEquals(30, at())
        go()
        rule.waitForIdle()
        go("a")
        rule.waitForIdle()
        assertEquals(0, at())
        assertTrue(abs(edge(Color.Black)) == 0)
    }
}
