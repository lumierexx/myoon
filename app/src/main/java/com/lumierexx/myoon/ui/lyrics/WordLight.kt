// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.lyrics

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.ResolvedTextDirection
import com.lumierexx.myoon.core.lyrics.LyricLine
import com.lumierexx.myoon.core.lyrics.WordTimes
import com.lumierexx.myoon.ui.components.LocalGlass
import com.lumierexx.myoon.ui.components.rememberReduceMotion

/** How far the light has come in a line: whole words before [word], and [part] of that one. */
internal data class WordLight(val word: Int, val part: Float) {
    companion object {
        /** [still]: a word is lit or it is not, nothing moves. Null: this line has no times for its words. */
        fun of(line: LyricLine, positionMs: Long, still: Boolean): WordLight? {
            if (line.words.isEmpty()) return null
            val i = WordTimes.at(line, positionMs)
            return WordLight(i, if (i < 0) 0f else if (still) 1f else WordTimes.lit(line, i, positionMs))
        }
    }
}

/** Mode ringan, or "remove animations" in the system: words light up at once. */
@Composable
internal fun wordsStill(): Boolean = LocalGlass.current.lightMode || rememberReduceMotion()

/**
 * [position] for the light in the words. That one comes a few times a second; while the song is [running], [now] is
 * asked for every frame instead. A dragged seek bar or a paused song keep to [position].
 */
@Composable
internal fun wordTime(position: State<Long>, running: Boolean, now: () -> Long): State<Long> {
    val time = remember { mutableLongStateOf(position.value) }
    val ask by rememberUpdatedState(now)
    LaunchedEffect(position, running) {
        if (running) while (true) withInfiniteAnimationFrameNanos { time.longValue = ask() }
        snapshotFlow { position.value }.collect { time.longValue = it }
    }
    return time
}

/** Draws the lit part of [line] over its text in [layout], with a soft edge where the light is now. */
internal fun DrawScope.drawLit(layout: TextLayoutResult, line: LyricLine, light: WordLight, color: Color, alpha: Float) {
    val word = line.words.getOrNull(light.word) ?: return
    if (alpha <= 0f || word.end > layout.layoutInput.text.length) return
    val rows = layout.getLineForOffset(word.start)..layout.getLineForOffset(word.end - 1)
    val sides = rows.map { row ->
        val first = layout.getBoundingBox(maxOf(word.start, layout.getLineStart(row)))
        val last = layout.getBoundingBox(minOf(word.end, layout.getLineEnd(row)) - 1)
        minOf(first.left, last.left) to maxOf(first.right, last.right)
    }
    // A word too long for one row goes on in the next.
    var way = sides.sumOf { (l, r) -> (r - l).toDouble() }.toFloat() * light.part
    var at = 0
    while (at < sides.lastIndex && way > sides[at].second - sides[at].first) {
        way -= sides[at].second - sides[at].first
        at++
    }
    val row = rows.first + at
    val (left, right) = sides[at]
    // The edge is sharp where a word begins and ends, so the ones before it stay lit and the next one stays dark.
    val soft = maxOf(minOf(SOFT_EDGE * layout.layoutInput.style.fontSize.toPx() * (1f - light.part), way), 0.5f)
    val backwards = layout.getBidiRunDirection(word.start) == ResolvedTextDirection.Rtl
    val edge = if (backwards) right - way else left + way
    val brush = Brush.horizontalGradient(listOf(color, color.copy(alpha = 0f)), if (backwards) edge + soft else edge - soft, edge)
    if (row > 0) clipRect(bottom = layout.getLineBottom(row - 1)) { drawText(layout, color, alpha = alpha) }
    clipRect(top = layout.getLineTop(row), bottom = layout.getLineBottom(row)) { drawText(layout, brush, alpha = alpha) }
}

/** Width of the light's edge, in letters' height. */
private const val SOFT_EDGE = 0.4f
