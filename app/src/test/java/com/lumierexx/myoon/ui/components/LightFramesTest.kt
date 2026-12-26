// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-xhdpi")
class LightFramesTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun theBackgroundLightMovesThirtyTimesASecond() {
        val frames = mutableListOf<Long>()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            LaunchedEffect(Unit) {
                var last = 0L
                while (true) nextGlowFrame(last).let { last = it; frames += it }
            }
        }
        rule.mainClock.advanceTimeBy(100)
        frames.clear()
        rule.mainClock.advanceTimeBy(2_000)
        assertTrue("${frames.size} in two seconds", frames.size in 55..64)
        // Even steps, or the light would stutter.
        assertEquals(1, frames.zipWithNext { a, b -> (b - a) / 1_000_000 }.toSet().size)
    }

    @Test
    fun whatIsHiddenIsNotDrawnAndComesBack() {
        var hidden by mutableStateOf(false)
        rule.setContent { Box(Modifier.testTag("page").notDrawnWhile { hidden }.size(40.dp).drawBehind { drawRect(Color.Red) }) }
        fun pixel() = rule.onNodeWithTag("page").captureToImage().asAndroidBitmap().getPixel(20, 20)
        assertEquals(android.graphics.Color.RED, pixel())
        hidden = true
        rule.waitForIdle()
        assertTrue(pixel() != android.graphics.Color.RED)
        hidden = false
        rule.waitForIdle()
        assertEquals(android.graphics.Color.RED, pixel())
    }
}
