// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.ui.theme.MyoonTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The sheet from the bottom of the screen, opening and leaving. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w393dp-h852dp-mdpi")
class SheetTest {
    @get:Rule val rule = createComposeRule()

    private var what by mutableStateOf<String?>(null)
    private var top = -1f
    private var drawn = 0
    private val taps = mutableListOf<String>()

    private fun start() = rule.setContent {
        MyoonTheme {
            MyoonSheet(what, { what = null }) { shown ->
                Box(Modifier.fillMaxWidth().height(300.dp).onGloballyPositioned { top = it.positionOnScreen().y; drawn++ }.clickable { taps += shown }) { BasicText("isi $shown") }
            }
        }
    }

    private fun set(to: String?) = rule.runOnUiThread {
        what = to
        Snapshot.sendApplyNotifications()
    }

    @Test
    fun itSlidesAwayInsteadOfVanishing() {
        start()
        set("a")
        rule.waitForIdle()
        rule.onNodeWithText("isi a").assertExists()
        val open = top
        rule.mainClock.autoAdvance = false
        set(null)
        val way = List(30) {
            rule.mainClock.advanceTimeByFrame()
            top
        }
        val steps = way.distinct().filter { it > open }
        assertTrue("$open, then $way", steps.size >= 4 && steps == steps.sorted())
        // What leaves is not read out and takes no taps.
        rule.onNodeWithText("isi a").assertDoesNotExist()
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        val before = drawn
        rule.mainClock.advanceTimeBy(500)
        assertEquals("still there", before, drawn)
    }

    @Test
    fun askedForAgainWhileItLeavesItComesBack() {
        start()
        set("a")
        rule.waitForIdle()
        val open = top
        rule.mainClock.autoAdvance = false
        set(null)
        repeat(5) { rule.mainClock.advanceTimeByFrame() }
        set("b")
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        rule.onNodeWithText("isi b").assertExists()
        assertEquals(open, top, 1f)
        rule.onNodeWithText("isi b").performClick()
        assertEquals(listOf("b"), taps)
    }

    @Test
    fun itOpensTheSameWayASecondTime() {
        start()
        repeat(2) {
            set("a$it")
            rule.waitForIdle()
            rule.onNodeWithText("isi a$it").assertExists()
            set(null)
            rule.waitForIdle()
            rule.onNodeWithText("isi a$it").assertDoesNotExist()
        }
    }
}
