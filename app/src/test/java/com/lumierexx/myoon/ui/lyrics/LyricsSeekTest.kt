// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.lyrics

import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.lyrics.Lyrics
import com.lumierexx.myoon.core.lyrics.LyricsOption
import com.lumierexx.myoon.core.lyrics.SongLyrics
import com.lumierexx.myoon.ui.player.QueueEntry
import com.lumierexx.myoon.ui.theme.MyoonTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w393dp-h852dp-xhdpi")
class LyricsSeekTest {
    @get:Rule val rule = createComposeRule()

    private val moves = mutableListOf<Long>()
    private val actions = object : LyricsActions {
        override fun close() = Unit
        override fun previous() = Unit
        override fun togglePlay() = Unit
        override fun next() = Unit
        override fun seekTo(ms: Long) { moves += ms }
        override fun retry() = Unit
        override fun shift(ms: Long) = Unit
        override fun openChoice() = Unit
        override fun choose(option: LyricsOption?) = Unit
        override fun closeChoice() = Unit
    }

    /** Before a song is loaded its length may be unknown: half of nothing is not its beginning. */
    @Test
    fun theBarMovesOnlyASongOfKnownLength() {
        val position = mutableLongStateOf(30_000)
        val length = mutableLongStateOf(0)
        rule.setContent {
            MyoonTheme { LyricsScreen(QueueEntry("a", "Judul", "Artis"), LyricsUiState.Ready("a", SongLyrics(Lyrics.None)), position, length.longValue, false, actions) }
        }
        fun toTheMiddle() {
            rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)).performSemanticsAction(SemanticsActions.SetProgress) { it(0.5f) }
            rule.waitForIdle()
        }
        toTheMiddle()
        assertEquals(emptyList<Long>(), moves)
        length.longValue = 200_000
        toTheMiddle()
        assertEquals(listOf(100_000L), moves)
    }
}
