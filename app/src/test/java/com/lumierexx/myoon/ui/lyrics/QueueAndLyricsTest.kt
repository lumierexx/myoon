// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.lyrics

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.lyrics.Lyrics
import com.lumierexx.myoon.core.lyrics.LyricsOption
import com.lumierexx.myoon.core.lyrics.SongLyrics
import com.lumierexx.myoon.ui.components.PageSwap
import com.lumierexx.myoon.ui.player.QueueEntry
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonTheme
import com.lumierexx.myoon.ui.theme.MyoonType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Antrean and Lirik taking each other's place on one screen. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h852dp-mdpi")
class QueueAndLyricsTest {
    @get:Rule val rule = createComposeRule()

    private val shownQueue = mutableStateOf(true)
    private val actions = object : LyricsActions {
        override fun close() = Unit
        override fun previous() = Unit
        override fun togglePlay() = Unit
        override fun next() = Unit
        override fun seekTo(ms: Long) = Unit
        override fun retry() = Unit
        override fun shift(ms: Long) = Unit
        override fun openChoice() = Unit
        override fun choose(option: LyricsOption?) = Unit
        override fun closeChoice() = Unit
    }

    /** Average brightness of the middle of the screen, 0 to 255. */
    private fun light(): Double {
        val b = rule.onRoot().captureToImage().asAndroidBitmap()
        val px = IntArray(b.width * b.height)
        b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        var sum = 0L
        var n = 0
        for (y in b.height / 4 until b.height * 3 / 4) for (x in 0 until b.width) {
            val p = px[y * b.width + x]
            sum += (p shr 16 and 0xFF) + (p shr 8 and 0xFF) + (p and 0xFF)
            n += 3
        }
        return sum.toDouble() / n
    }

    private fun frames(change: () -> Unit): List<Double> {
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread {
            change()
            Snapshot.sendApplyNotifications()
        }
        return List(26) {
            rule.mainClock.advanceTimeByFrame()
            light()
        }
    }

    @Test
    fun fromTheQueueToTheLyricsNoFrameIsEmpty() {
        val lyrics = Lyrics.Plain((1..40).joinToString("\n") { "Baris lirik nomor $it yang cukup panjang untuk satu layar penuh" })
        val position = mutableLongStateOf(0)
        rule.setContent {
            MyoonTheme {
                LyricsScreen(
                    QueueEntry("a", "Judul", "Artis"),
                    LyricsUiState.Ready("a", SongLyrics(lyrics)),
                    position,
                    200_000,
                    false,
                    actions,
                    queue = { modifier ->
                        Box(modifier) { BasicText(List(40) { "Lagu nomor $it di antrean yang juga cukup panjang" }.joinToString("\n"), style = MyoonType.PlayerTitle.copy(color = MyoonColors.TextPrimary)) }
                    },
                    showQueue = shownQueue.value,
                    onShowQueue = { shownQueue.value = it },
                )
            }
        }
        rule.waitForIdle()
        val before = light()
        val seen = frames { shownQueue.value = false }
        val after = seen.last()
        val floor = minOf(before, after)
        assertTrue("before $before, then ${seen.map { it.toInt() }}", seen.all { it > floor * 0.75 })
    }

    @Test
    fun coveredGroundGetsAtMostALittleDarker() {
        rule.setContent {
            Box(Modifier.background(Color.Black)) {
                PageSwap(shownQueue.value, solid = false) { Box(Modifier.fillMaxSize().background(Color(0xFF808080))) }
            }
        }
        val seen = frames { shownQueue.value = false }
        assertTrue("$seen", seen.all { it in 105.0..130.0 })
    }

    @Test
    fun theOldPartTakesNoTapsWhileItFades() {
        val taps = mutableListOf<Boolean>()
        rule.setContent {
            PageSwap(shownQueue.value, solid = false) { p -> Box(Modifier.fillMaxSize().clickable { taps += p }) { BasicText("isi $p") } }
        }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread {
            shownQueue.value = false
            Snapshot.sendApplyNotifications()
        }
        repeat(4) { rule.mainClock.advanceTimeByFrame() }
        rule.onNodeWithText("isi true").assertDoesNotExist()
        rule.onRoot().performTouchInput { down(center); up() }
        rule.mainClock.advanceTimeBy(600)
        assertEquals(listOf(false), taps)
    }
}
