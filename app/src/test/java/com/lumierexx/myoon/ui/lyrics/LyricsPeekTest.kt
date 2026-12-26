// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.lyrics

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.lyrics.LyricLine
import com.lumierexx.myoon.core.lyrics.Lyrics
import com.lumierexx.myoon.ui.theme.MyoonTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h852dp-xhdpi")
class LyricsPeekTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun theSungLineIsNeverCutOnlySetSmaller() {
        val lines = listOf(
            "Oh",
            "Ever since I was a jit, knew I was the one",
            "If you wanna hear the truth, then I'd pulang dulu to you tonight, girl, all night long",
            "Dan bila nanti kau tak lagi di sini, biar kunyanyikan semua yang pernah kita simpan berdua di rumah itu",
        )
        lateinit var measurer: TextMeasurer
        rule.setContent { measurer = rememberTextMeasurer() }
        rule.waitForIdle()
        val width = 353 * 2
        for (size in PeekSize.entries) {
            val quiet = size.style.copy(fontSize = size.style.fontSize * (2 / 3f))
            fun set(l: String) = SetLine.of(l, measurer, size.style, quiet, width)
            val room = set("Ab\nAb").height
            for (l in lines) {
                assertFalse("$size $l", set(l).large.hasVisualOverflow)
                assertTrue("$size $l: ${set(l).height} in $room", set(l).height <= room + 1)
            }
            assertEquals("a short line at full size", size.style.fontSize, set(lines[0]).large.layoutInput.style.fontSize)
        }
    }

    @Test
    fun itKeepsItsHeightAndTalkBackHearsTheSungLine() {
        val position = mutableLongStateOf(0L)
        val state = mutableStateOf<LyricsUiState>(LyricsUiState.Idle)
        rule.setContent {
            MyoonTheme {
                CompositionLocalProvider(LocalDensity provides Density(2f, 1.3f)) { LyricsPeek(state.value, position, PeekSize.Large, onOpen = {}) }
            }
        }
        fun peek() = rule.onRoot().fetchSemanticsNode().children.single()
        val before = peek().size.height
        val words = listOf("Satu", "", "Dua yang jauh lebih panjang sehingga butuh dua baris penuh", "Tiga", "Empat")
        rule.runOnIdle { state.value = LyricsUiState.Ready("a", Lyrics.Synced(words.mapIndexed { i, t -> LyricLine(i * 1_000L, t) })) }
        for ((at, line) in listOf(0L to words[0], 2_100L to words[2], 3_100L to words[3], 0L to words[0], 9_000L to words[4])) {
            rule.runOnIdle { position.longValue = at }
            rule.waitForIdle()
            assertEquals(line, peek().config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text })
            assertEquals(before, peek().size.height)
        }
        for (other in listOf(Lyrics.None, Lyrics.Plain("a\nb\nc\nd"), Lyrics.Synced(emptyList()))) {
            rule.runOnIdle { state.value = LyricsUiState.Ready("b", other) }
            rule.waitForIdle()
            assertEquals("$other", before, peek().size.height)
        }
    }
}
