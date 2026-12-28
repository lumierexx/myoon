// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** One page taking another's place. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h852dp-mdpi")
class PageSwapTest {
    @get:Rule val rule = createComposeRule()

    private var page by mutableStateOf("satu")
    private val grey = Color(0xFF808080)

    private fun go(to: String) = rule.runOnUiThread {
        page = to
        Snapshot.sendApplyNotifications()
    }

    private fun light(): Int {
        val b: Bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        return AndroidColor.red(b.getPixel(b.width / 2, b.height / 2))
    }

    @Test
    fun theScreenNeverGetsDarkerBetweenTwoPages() {
        rule.setContent { PageSwap(page) { Box(Modifier.fillMaxSize().background(grey)) } }
        rule.mainClock.autoAdvance = false
        assertEquals(128, light())
        go("dua")
        repeat(26) {
            rule.mainClock.advanceTimeByFrame()
            assertTrue("frame $it: ${light()}", abs(light() - 128) <= 3)
        }
    }

    @Test
    fun turningBackHalfwayGoesOnFromThere() {
        rule.setContent { PageSwap(page) { Box(Modifier.fillMaxSize().background(if (it == "satu") Color.Black else Color.White)) } }
        rule.mainClock.autoAdvance = false
        go("dua")
        repeat(6) { rule.mainClock.advanceTimeByFrame() }
        var last = light()
        assertTrue("halfway: $last", last in 40..235)
        go("satu")
        repeat(4) {
            rule.mainClock.advanceTimeByFrame()
            val now = light()
            // One more step up may still be on its way; then only down, and never at one go.
            assertTrue("$last to $now", now - last < 60 && last - now < 110)
            last = now
        }
        rule.mainClock.advanceTimeBy(600)
        assertEquals(0, light())
    }

    @Test
    fun aPageIsFoundAgainAsItWasLeft() {
        lateinit var list: LazyListState
        rule.setContent {
            PageSwap(page) { shown ->
                if (shown == "satu") {
                    val state = rememberLazyListState()
                    SideEffect { list = state }
                    var count by rememberSaveable { mutableIntStateOf(0) }
                    LazyColumn(Modifier.fillMaxSize(), state) {
                        items(100) { BasicText(if (it == 40) "ketuk $count" else "baris $it", Modifier.fillMaxWidth().height(60.dp).clickable { count++ }) }
                    }
                }
            }
        }
        rule.runOnIdle { kotlinx.coroutines.runBlocking { list.scrollToItem(40, 12) } }
        rule.onNodeWithText("ketuk 0").performClick()
        val first = list
        go("dua")
        rule.waitForIdle()
        rule.onNodeWithText("ketuk 1").assertDoesNotExist()
        go("satu")
        rule.waitForIdle()
        rule.onNodeWithText("ketuk 1").assertExists()
        assertTrue("built anew", first !== list)
        assertEquals(40 to 12, list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset)
    }

    @Test
    fun aPageOnItsWayOutTakesNoTapsAndIsNotReadOut() {
        val taps = mutableListOf<String>()
        rule.setContent { PageSwap(page) { p -> Box(Modifier.fillMaxSize().clickable { taps += p }) { BasicText("isi $p") } } }
        go("dua")
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        go("satu")
        repeat(5) { rule.mainClock.advanceTimeByFrame() }
        go("dua")
        go("satu")
        repeat(3) { rule.mainClock.advanceTimeByFrame() }
        rule.onNodeWithText("isi dua").assertDoesNotExist()
        rule.onNodeWithText("isi satu").assertExists()
        rule.onRoot().performTouchInput { down(center); up() }
        rule.mainClock.advanceTimeBy(600)
        assertTrue("$taps", "dua" !in taps)
    }
}
