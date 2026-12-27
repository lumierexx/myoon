// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.lyrics

import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.lyrics.LrcParser
import com.lumierexx.myoon.core.lyrics.Lyrics
import com.lumierexx.myoon.core.lyrics.LyricsOption
import com.lumierexx.myoon.core.lyrics.SongLyrics
import com.lumierexx.myoon.ui.components.GlassEnvironment
import com.lumierexx.myoon.ui.components.LocalGlass
import com.lumierexx.myoon.ui.player.QueueEntry
import com.lumierexx.myoon.ui.theme.MyoonTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Words in Lirik light up at their own times, from left to right. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h852dp-xhdpi")
class WordLightTest {
    @get:Rule val rule = createComposeRule()
    private val position = mutableLongStateOf(0L)
    private var clock = 0L
    private val playing = mutableStateOf(false)
    private val song = mutableStateOf(
        SongLyrics(
            Lyrics.Synced(
                LrcParser.parse(
                    """
                    [00:01.00]<00:01.00>Lampu <00:02.00>kamar<00:02.600> <00:03.00>menyala
                    [00:05.00]Baris tanpa waktu kata
                    [00:07.00]<00:07.00>Panjang <00:07.50>sekali <00:08.00>sampai <00:08.50>butuh <00:09.00>dua <00:09.50>baris <00:10.00>penuh
                    """.trimIndent(),
                ),
            ),
        ),
    )

    private val actions = object : LyricsActions {
        override fun close() = Unit
        override fun seekTo(ms: Long) = Unit
        override fun togglePlay() = Unit
        override fun next() = Unit
        override fun previous() = Unit
        override fun retry() = Unit
        override fun shift(ms: Long) = Unit
        override fun openChoice() = Unit
        override fun choose(option: LyricsOption?) = Unit
        override fun closeChoice() = Unit
    }

    private fun show(light: Boolean = false) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            MyoonTheme {
                CompositionLocalProvider(LocalGlass provides GlassEnvironment(hazeState = null, lightMode = light)) {
                    LyricsScreen(QueueEntry("a", "Lampu", "Kertas"), LyricsUiState.Ready("a", song.value), position, 60_000, playing.value, actions, now = { clock })
                }
            }
        }
        rule.mainClock.advanceTimeBy(1_500)
    }

    private fun set(change: () -> Unit) = rule.runOnUiThread {
        change()
        Snapshot.sendApplyNotifications()
    }

    private fun at(ms: Long) {
        set { position.longValue = ms }
        rule.mainClock.advanceTimeBy(1_500)
    }

    /** How bright each word of [line] is drawn, 0..255, in its [from]..[to] share. */
    private fun brightness(line: String, from: Float = 0f, to: Float = 1f, sung: Boolean = true): List<Int> {
        val node = rule.onNodeWithText(line).fetchSemanticsNode()
        val text = mutableListOf<TextLayoutResult>().also { node.config[SemanticsActions.GetTextLayoutResult].action!!(it) }.single()
        val picture: Bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        return Regex("\\S+").findAll(line).map { w ->
            val a = text.getBoundingBox(w.range.first)
            val b = text.getBoundingBox(w.range.last)
            // The sung line is drawn larger, from the middle of its left edge.
            val scale = if (sung) 1.14f else 1f
            val at = node.boundsInRoot
            val xs = (at.left + (a.left + (b.right - a.left) * from) * scale).toInt() + 2..(at.left + (a.left + (b.right - a.left) * to) * scale).toInt() - 2
            val ys = (at.center.y + (a.top - at.height / 2) * scale).toInt() until (at.center.y + (b.bottom - at.height / 2) * scale).toInt()
            xs.maxOf { x -> ys.maxOf { y -> android.graphics.Color.green(picture.getPixel(x.coerceIn(0, picture.width - 1), y.coerceIn(0, picture.height - 1))) } }
        }.toList()
    }

    private fun lit(line: String, sung: Boolean = true) = brightness(line, sung = sung).map { it > 235 }

    private val first = "Lampu kamar menyala"

    @Test
    fun wordsLightUpWhenTheyAreSung() {
        show()
        at(500)
        assertEquals("before the line", listOf(false, false, false), lit(first, sung = false))
        at(1_500)
        assertEquals(listOf(true, false, false), lit(first))
        assertTrue("those to come can be read: ${brightness(first)}", brightness(first).drop(1).all { it in 110..190 })
        at(2_300)
        assertEquals("the light is in the middle of the second word", listOf(true, true, false), brightness(first, to = 0.3f).map { it > 235 })
        assertTrue("${brightness(first, from = 0.7f)}", brightness(first, from = 0.7f)[1] < 190)
        at(2_700)
        assertEquals("to its last letter", listOf(true, true, false), brightness(first, from = 0.92f).map { it > 235 })
        at(4_000)
        assertEquals(listOf(true, true, true), brightness(first, from = 0.7f).map { it > 235 })
        at(5_100)
        assertEquals("a line without word times lights up whole", List(4) { true }, lit("Baris tanpa waktu kata"))
        assertEquals("and the one before is quiet again", listOf(false, false, false), lit(first, sung = false))
    }

    @Test
    fun theLightGoesOnInTheNextRow() {
        val long = "Panjang sekali sampai butuh dua baris penuh"
        show()
        at(9_100)
        assertEquals(listOf(true, true, true, true, true, false, false), brightness(long, to = 0.2f).map { it > 235 })
        at(11_000)
        assertEquals(List(7) { true }, lit(long))
    }

    /** The same shift for the words as for their line. */
    @Test
    fun movedLinesMoveTheirWords() {
        show()
        set { song.value = song.value.copy(shiftMs = 1_000) }
        at(1_500)
        assertEquals(listOf(false, false, false), lit(first, sung = false))
        at(2_500)
        assertEquals(listOf(true, false, false), lit(first))
        at(3_700)
        assertEquals(listOf(true, true, false), lit(first))
        // While it plays too, where the player's own clock counts.
        set { playing.value = true }
        clock = 2_500
        rule.mainClock.advanceTimeBy(500)
        assertEquals(listOf(true, false, false), lit(first))
    }

    /** The position comes a few times a second, the light moves between two of them. */
    @Test
    fun theLightFollowsThePlayersClock() {
        show()
        at(1_500)
        clock = 1_500
        set { playing.value = true }
        rule.mainClock.advanceTimeBy(100)
        assertEquals(listOf(true, false, false), lit(first))
        clock = 2_650
        rule.mainClock.advanceTimeBy(100)
        assertEquals("without a new position", listOf(true, true, false), lit(first))
    }

    @Test
    fun inLightModeAWordIsLitOrNot() {
        show(light = true)
        set { playing.value = true }
        at(2_010)
        assertEquals(listOf(true, true, false), brightness(first, from = 0.7f).map { it > 235 })
        clock = 9_000
        rule.mainClock.advanceTimeBy(500)
        assertEquals("nothing moves by itself", listOf(true, true, false), lit(first))
    }
}
