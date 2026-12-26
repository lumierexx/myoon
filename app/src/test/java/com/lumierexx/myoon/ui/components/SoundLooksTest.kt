// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.playback.SoundPrint
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonTheme
import java.io.File
import kotlin.math.abs
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The two things that make the sound visible: the shape of the seek bar and the light. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h800dp-xhdpi")
class SoundLooksTest {
    @get:Rule val rule = createComposeRule()

    private fun print(vararg sections: Pair<IntRange, Float>) = SoundPrint.Writer().apply {
        for ((seconds, db) in sections) for (ms in seconds.first * 1000L until seconds.last * 1000L step 500) add(ms * 1000, 500_000, 10f.pow(db / 10))
        close()
    }.snapshot()

    private fun shot(tag: String): Bitmap = rule.onNodeWithTag(tag).captureToImage().asAndroidBitmap()

    /** Height of the bar in dp at [share] of its width. */
    private fun Bitmap.thickness(share: Float): Float {
        val x = (width * share).toInt().coerceIn(0, width - 1)
        return (0 until height).count { Color.red(getPixel(x, it)) > 18 } / 2f
    }

    @Test
    fun theBarIsThickWhereTheSongIsLoudAndPlainWhereItWasNeverPlayed() {
        var print by mutableStateOf<SoundPrint?>(null)
        var sought = -1f
        rule.setContent {
            MyoonTheme {
                Box(Modifier.background(MyoonColors.Surface).padding(20.dp).width(360.dp).testTag("bar")) {
                    SeekBar(0.1f, { sought = it }, "Posisi", "", print = print, durationMs = 100_000)
                }
            }
        }
        for (x in listOf(0.05f, 0.5f, 0.95f)) assertEquals("no print yet", 8f, shot("bar").thickness(x), 1f)

        // Soft, loud, never played, medium.
        rule.runOnIdle { print = print(0..25 to -28f, 25..50 to -8f, 75..100 to -15f) }
        rule.waitForIdle()
        val b = shot("bar")
        val soft = b.thickness(0.12f)
        val loud = b.thickness(0.38f)
        val unknown = b.thickness(0.62f)
        val medium = b.thickness(0.88f)
        assertTrue("soft $soft", soft in 4f..12f)
        assertTrue("loud $loud", loud in 24f..31f)
        assertEquals("unknown", 8f, unknown, 1f)
        assertTrue("medium $medium", medium in 12f..24f)
        // Round ends, and played on the left of the position only.
        assertTrue(b.thickness(0f) < 4f && b.thickness(1f) < 8f)
        val mid = b.height / 2
        assertTrue(Color.red(b.getPixel((b.width * 0.08f).toInt(), mid)) > 230)
        assertTrue(Color.red(b.getPixel((b.width * 0.38f).toInt(), mid)) in 40..110)
        // Still a seek bar.
        rule.onNodeWithTag("bar").performTouchInput { down(Offset(width * 0.75f, height / 2f)); up() }
        rule.waitForIdle()
        assertEquals(0.75f, sought, 0.01f)
    }

    @Test
    fun aNewShapeGrowsInAndIsSimplyThereInLightMode() {
        var print by mutableStateOf<SoundPrint?>(null)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            MyoonTheme {
                Column(Modifier.background(MyoonColors.Surface).width(360.dp)) {
                    Box(Modifier.testTag("usual")) { SeekBar(0f, {}, "Posisi", "", print = print, durationMs = 60_000) }
                    CompositionLocalProvider(LocalGlass provides LocalGlass.current.copy(lightMode = true)) {
                        Box(Modifier.testTag("light")) { SeekBar(0f, {}, "Posisi", "", print = print, durationMs = 60_000) }
                    }
                }
            }
        }
        rule.mainClock.advanceTimeBy(500)
        rule.runOnIdle { print = print(0..60 to -9f) }
        rule.waitForIdle()
        repeat(6) { rule.mainClock.advanceTimeByFrame() }
        assertEquals("light mode", 30f, shot("light").thickness(0.5f), 1f)
        val growing = shot("usual").thickness(0.5f)
        assertTrue("growing: $growing", growing in 9f..25f)
        rule.mainClock.advanceTimeBy(600)
        assertEquals(30f, shot("usual").thickness(0.5f), 1f)
    }

    @Test
    fun theLightFollowsTheBassButNeverFlashes() {
        val white = File.createTempFile("white", ".png").also { f ->
            val b = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
            f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        var bass by mutableFloatStateOf(0f)
        var playing by mutableStateOf(true)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            MyoonTheme {
                // As in Pemutar where its veil over the light is thinnest below the cover.
                Box(Modifier.fillMaxSize().background(MyoonColors.Surface).testTag("light")) {
                    CoverGlow("file://${white.path}", playing, Modifier.fillMaxSize(), beat = { bass })
                    Box(Modifier.fillMaxSize().background(MyoonColors.Surface.copy(alpha = 0.42f)))
                }
            }
        }
        fun luminance(): Double {
            rule.mainClock.advanceTimeBy(400)
            val b = shot("light")
            val v = Color.red(b.getPixel(b.width / 2, b.height * 3 / 4)) / 255.0
            return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        repeat(30) { Thread.sleep(20); rule.mainClock.advanceTimeByFrame() }
        val rest = luminance()
        assertTrue("cover loaded: $rest", rest > 0.05)
        bass = 1f
        val kick = luminance()
        assertTrue("visible: $rest -> $kick", kick - rest > 0.04)
        assertTrue("no flash (limit is a change of 0.10): $rest -> $kick", kick - rest < 0.1)
        playing = false
        assertTrue("paused: back to rest", abs(luminance() - rest) < 0.01)
    }
}
