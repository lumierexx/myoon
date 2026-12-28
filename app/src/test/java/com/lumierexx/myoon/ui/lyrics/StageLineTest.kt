// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.lyrics

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.lyrics.LyricLine
import com.lumierexx.myoon.core.lyrics.LyricWord
import com.lumierexx.myoon.ui.player.StageScene.Companion.timed
import com.lumierexx.myoon.ui.theme.MyoonType
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** How large the sung line of Panggung is: as large as it fits, whole, never a word in two pieces. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h852dp-xhdpi")
class StageLineTest {
    @get:Rule val rule = createComposeRule()
    private lateinit var measurer: TextMeasurer

    private fun measure() {
        rule.setContent { measurer = rememberTextMeasurer(cacheSize = 0) }
        rule.waitForIdle()
    }

    private fun lay(line: LyricLine, next: String? = "Baris berikutnya", width: Int = 690, height: Float = 460f) =
        StageLine.of(line, next?.let { LyricLine(line.timeMs + 5_000, it) }, measurer, MyoonType.StageLine, MyoonType.StageNext, width, height)

    private val TextLayoutResult.size0 get() = layoutInput.style.fontSize.value

    private fun assertWhole(line: String, laid: StageLine, width: Int, height: Float) {
        val t = laid.large
        assertTrue("$line: ${t.size}", t.size.width <= width && t.size.height + (laid.next?.size?.height ?: 0) <= height)
        assertTrue("$line is cut", !t.hasVisualOverflow && (0 until t.lineCount).none(t::isLineEllipsized))
        for (row in 0 until t.lineCount - 1) {
            val end = t.getLineEnd(row)
            assertTrue("$line: a word broken at $end", line[end - 1].isWhitespace() || line[end - 1] == '-' || line[end - 1].code > 0x2E7F)
        }
    }

    @Test
    fun linesOfEveryLengthFitWhole() {
        measure()
        for (line in listOf(
            "Oh", "Hujan turun membawa cerita", "Menunggu pagi yang tak buru-buru datang", "Pertanggungjawabkanlah semuanya",
            "Dan aku akan selalu di sini menunggumu walau hujan badai menerjang dan malam tak kunjung usai",
            "I can't pretend that it's all right without you by my side tonight (oh-oh-oh)",
            "가끔 네가 없는 나를 상상해 봐", "夜に駆ける二人の空が静かに明けていく",
        )) {
            val laid = lay(LyricLine(0, line))
            assertWhole(line, laid, 690, 460f)
        }
        assertEquals("short lines as large as can be", 42f, lay(LyricLine(0, "Hujan turun membawa cerita")).large.size0, 0f)
        assertNull("the last line has none after it", lay(LyricLine(0, "Oh"), next = null).next)
    }

    @Test
    fun wherePlaceIsShortTheNextLineGivesWayFirst() {
        measure()
        val long = "Menunggu pagi yang tak buru-buru datang ke kota yang tak pernah tidur"
        val roomy = lay(LyricLine(0, "Hujan turun membawa cerita"), long)
        assertEquals(2, roomy.next!!.lineCount)
        val tight = lay(LyricLine(0, "Hujan turun membawa cerita"), long, height = 215f)
        assertEquals(1, tight.next!!.lineCount)
        assertWhole("Hujan turun membawa cerita", tight, 690, 215f)
    }

    @Test
    fun aWordHeldLongerIsLarger() {
        measure()
        val line = timed("Hujan@0 turun@300 membawa@600 cerita@2000-2200")
        val held = line.words.indices.map { StageLine.held(line.words, it) }
        assertArrayEquals(floatArrayOf(1f, 1f, 1.32f, 1f), held.toFloatArray(), 0.001f)
        // Without an end, and without a next word, nothing is known: no guess.
        assertEquals(1f, StageLine.held(listOf(LyricWord(0, 0, 3)), 0), 0f)
        val laid = lay(line)
        assertWhole(line.text, laid, 690, 460f)
        val h = laid.large.getBoundingBox(line.words[2].start + 1).width / laid.large.getBoundingBox(line.words[3].start + 1).width
        assertEquals("the letter e in both", 1.32f, h, 0.05f)
        // Words of two sizes: the exact width of a row is where they were cut once.
        for (width in 300..1_300 step 7) assertWhole(line.text, lay(line, width = width), width, 460f)
    }
}
