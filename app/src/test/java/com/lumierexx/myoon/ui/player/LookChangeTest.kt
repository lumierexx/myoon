// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.player

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.data.PlayerLook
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

/** From Busur to Panggung and back. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h852dp-xhdpi")
class LookChangeTest {
    @get:Rule val rule = createComposeRule()

    @Before
    fun meetABufferOnThisThread() = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).copyPixelsToBuffer(ByteBuffer.allocate(4))

    private val scene by lazy { StageScene(rule) }

    private fun show(look: PlayerLook) {
        scene.look = look
        scene.show()
        repeat(12) { Thread.sleep(20); rule.mainClock.advanceTimeBy(60); rule.waitForIdle() }
        rule.mainClock.autoAdvance = false
    }

    private fun turnTo(look: PlayerLook) = rule.runOnUiThread {
        scene.look = look
        Snapshot.sendApplyNotifications()
    }

    /** Brightness of the cover (middle, high up) and of the page as a whole. */
    private fun light(b: Bitmap): Pair<Int, Int> {
        fun at(x: Float, y: Float) = b.getPixel((b.width * x).toInt(), (b.height * y).toInt()).let { Color.red(it) + Color.green(it) + Color.blue(it) } / 3
        var sum = 0
        for (x in 1..19) for (y in 1..39) sum += at(x / 20f, y / 40f)
        return at(0.5f, 0.2f) to sum / (19 * 39)
    }

    private fun steady(frames: Int) {
        var (cover, page) = light(scene.picture())
        val first = cover
        repeat(frames) {
            rule.mainClock.advanceTimeByFrame()
            val (c, p) = light(scene.picture())
            assertTrue("frame $it: the page went from $page to $p", abs(p - page) <= 12)
            assertTrue("frame $it: the cover went from $first to $c", abs(c - first) <= 26)
            cover = c
            page = p
        }
    }

    @Test
    fun theCoverStaysAndNothingFlashes() {
        show(PlayerLook.Arc)
        turnTo(PlayerLook.Stage)
        steady(24)
        assertEquals("only one set of buttons is left", 1, rule.onAllNodesWithContentDescription("Tutup pemutar").fetchSemanticsNodes().size)
        turnTo(PlayerLook.Arc)
        steady(24)
    }

    @Test
    fun choosingTheOldLookAgainHalfwayTurnsBackFromThere() {
        show(PlayerLook.Arc)
        val before = scene.picture()
        turnTo(PlayerLook.Stage)
        steady(5)
        turnTo(PlayerLook.Arc)
        steady(24)
        val after = scene.picture()
        for (x in 1..9) for (y in 1..19) {
            assertEquals("at $x, $y", before.getPixel(before.width * x / 10, before.height * y / 20), after.getPixel(after.width * x / 10, after.height * y / 20))
        }
    }

    @Test
    fun meanwhileOnlyTheChosenLookCanBeTouched() {
        show(PlayerLook.Arc)
        turnTo(PlayerLook.Stage)
        repeat(4) { rule.mainClock.advanceTimeByFrame() }
        assertEquals(1, rule.onAllNodesWithContentDescription("Tutup pemutar").fetchSemanticsNodes().size)
    }
}
