// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The list below the chips when another chip is chosen. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h852dp-mdpi")
class FilterSwapTest {
    @get:Rule val rule = createComposeRule()

    private var chip by mutableStateOf(0)
    private lateinit var swap: FilterSwap<Int>
    private lateinit var list: LazyListState

    /** A head and a bar in blue, and under it rows of the grey the chip stands for, each a layer of its own. */
    private fun show(vararg greys: Int, rows: Int = 30) = rule.setContent {
        list = rememberLazyListState()
        swap = rememberFilterSwap(chip, { it }, list)
        LazyColumn(Modifier.fillMaxSize().background(Color.Black).filterSwap(swap, list, "bar"), list) {
            item(key = "head") { Box(Modifier.fillMaxWidth().height(100.dp).background(Color.Blue)) }
            item(key = "bar") { Box(Modifier.fillMaxWidth().height(50.dp).background(Color.Blue)) }
            val grey = greys[swap.shown]
            items(rows, key = { "$grey:$it" }) { Box(Modifier.fillMaxWidth().height(60.dp).graphicsLayer { alpha = 0.99f }.background(Color(grey, grey, grey))) }
        }
    }

    private fun go(to: Int) = rule.runOnUiThread {
        chip = to
        Snapshot.sendApplyNotifications()
    }

    private fun light(y: Int = 500): Int {
        val b = rule.onRoot().captureToImage().asAndroidBitmap()
        return AndroidColor.red(b.getPixel(b.width / 2, y))
    }

    private fun frames(count: Int): List<Int> = List(count) {
        rule.mainClock.advanceTimeByFrame()
        light()
    }

    @Test
    fun theListNeverGetsDarkInBetween() {
        show(128, 128)
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        go(1)
        val seen = frames(20)
        assertTrue("$seen", seen.all { it in 105..130 })
        assertEquals(1, swap.shown)
        rule.mainClock.advanceTimeBy(300)
        assertNull("the photo is kept", swap.old)
    }

    @Test
    fun oneBecomesTheOtherWithoutAJump() {
        show(60, 200)
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        go(1)
        val seen = listOf(60) + frames(20)
        assertTrue("$seen", seen.zipWithNext().all { (a, b) -> b - a in -12..60 })
        assertTrue("$seen", abs(seen.last() - 200) <= 4 && seen.distinct().size >= 6)
    }

    @Test
    fun anotherChipHalfwayGoesOnFromThere() {
        show(60, 200, 120)
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        go(1)
        val first = frames(6)
        go(2)
        val seen = listOf(first.last()) + frames(24)
        assertTrue("$first, then $seen", seen.zipWithNext().all { (a, b) -> abs(b - a) <= 60 })
        assertTrue("$seen", abs(seen.last() - 120) <= 4)
        rule.mainClock.advanceTimeBy(300)
        assertNull(swap.old)
        assertNull(swap.taking)
    }

    @Test
    fun theHeadIsLeftAloneAndTheListGoesBackToTheTop() {
        show(60, 200)
        rule.runOnIdle { runBlocking { list.scrollToItem(0, 40) } }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        go(1)
        repeat(12) {
            rule.mainClock.advanceTimeByFrame()
            val b = rule.onRoot().captureToImage().asAndroidBitmap()
            assertEquals(AndroidColor.BLUE, b.getPixel(b.width / 2, 30))
        }
        rule.mainClock.advanceTimeBy(300)
        assertEquals(0 to 0, list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset)
    }
}
