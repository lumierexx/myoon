// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.lyrics

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.lumierexx.myoon.core.discover.CoverLight
import com.lumierexx.myoon.core.lyrics.LrcParser
import com.lumierexx.myoon.core.lyrics.LyricLine
import com.lumierexx.myoon.core.lyrics.LyricWord
import com.lumierexx.myoon.core.lyrics.Lyrics
import com.lumierexx.myoon.core.lyrics.SongLyrics
import com.lumierexx.myoon.ui.theme.Motion
import com.lumierexx.myoon.ui.theme.MyoonColors
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.roundToInt

/** Lines that can be sung along with; empty where the lyrics have no times. */
internal val SongLyrics.sung: List<LyricLine>
    get() = (lyrics as? Lyrics.Synced)?.lines.orEmpty().filter { it.text.isNotBlank() }

/**
 * The sung line in Panggung: very large, over the next one. Its words light up as they are sung
 * if their times are known, otherwise the line lights up as a whole when it begins. A word that
 * is held longer is larger. The old line rises and fades while the next one grows into its place.
 * Everything is drawn in one place, in the draw phase: the moving light recomposes nothing.
 */
@Composable
internal fun StageLines(
    song: SongLyrics,
    position: State<Long>,
    now: () -> Long,
    running: Boolean,
    style: TextStyle,
    nextStyle: TextStyle,
    modifier: Modifier = Modifier,
) {
    val lines = remember(song.lyrics) { song.sung }
    if (lines.isEmpty()) return
    val still = wordsStill()
    val shift = song.shiftMs
    val byWord = remember(lines) { lines.any { it.words.isNotEmpty() } }
    val time = wordTime(lyricsTime(position, shift), running = running && byWord && !still) { now() - shift }
    // Before the first line begins, it waits there.
    val active by remember(lines, time) { derivedStateOf { LrcParser.activeIndex(lines, time.value).coerceAtLeast(0) } }
    var at by remember(lines) { mutableIntStateOf(active) }
    var gone by remember(lines) { mutableIntStateOf(-1) }
    // How bright the old line was when it was relieved: less than full if lines follow very fast.
    var left by remember(lines) { mutableFloatStateOf(1f) }
    val turn = remember(lines) { Animatable(1f) }
    LaunchedEffect(lines, still) {
        snapshotFlow { active }.collectLatest { next ->
            if (next == at) return@collectLatest
            Snapshot.withMutableSnapshot {
                left = turn.value
                gone = at
                at = next
            }
            turn.snapTo(if (still) 1f else 0f)
            turn.animateTo(1f, Motion.screen())
        }
    }
    val measurer = rememberTextMeasurer(cacheSize = 0)
    Spacer(
        modifier
            .fillMaxSize()
            .semantics { text = AnnotatedString(lines[active].text) }
            .drawWithCache {
                val width = size.width.roundToInt().coerceAtLeast(1)
                val gap = GAP.toPx()
                val set = HashMap<Int, StageLine>()
                fun line(i: Int) = set.getOrPut(i) { StageLine.of(lines[i], lines.getOrNull(i + 1), measurer, style, nextStyle, width, size.height - gap) }
                onDrawBehind {
                    val t = turn.value
                    // The new line gets as bright as the old one gets dark.
                    val come = t * (2f - t)
                    val ms = time.value
                    val sung = line(at)
                    // A little above the middle, as large text looks centred there.
                    fun top(l: StageLine) = ((size.height - l.large.size.height - if (l.next != null) gap + l.next.size.height else 0f) * 0.42f).coerceAtLeast(0f)
                    val top = top(sung)
                    val light = WordLight.of(sung.line, ms, still) ?: if (ms >= sung.line.timeMs) Whole else Dark
                    if (t < 1f && gone in lines.indices) {
                        val old = line(gone)
                        val was = top(old)
                        translate(top = was - RISE.toPx() * t) { draw(old, Whole, left * (1f - t) * (1f - t)) }
                        val waited = old.next.takeIf { at == gone + 1 }
                        if (waited != null) {
                            // It was there already, small: it grows into the first row of the new line,
                            // same size and same baseline, so its words never lie on others.
                            val y = lerp(was + old.large.size.height + gap, top, t)
                            val small = waited.layoutInput.style.fontSize.value / sung.large.layoutInput.style.fontSize.value
                            val grown = lerp(small, 1f, t)
                            val apart = waited.firstBaseline * grown / small - sung.large.firstBaseline * grown
                            clipRect(top = -size.height, bottom = size.height * 2) {
                                translate(top = y - apart * t) {
                                    scale(grown / small, Offset.Zero) { drawText(waited, MyoonColors.TextPrimary, alpha = CoverLight.QUIET_TEXT.toFloat() * left * (1f - come)) }
                                }
                            }
                            translate(top = y + apart * (1f - t)) { scale(grown, Offset.Zero) { draw(sung, light, come) } }
                        } else {
                            translate(top = top + COME.toPx() * (1f - t)) { draw(sung, light, come) }
                        }
                    } else {
                        translate(top = top) { draw(sung, light, 1f) }
                    }
                    sung.next?.let {
                        drawText(it, MyoonColors.TextPrimary, topLeft = Offset(0f, top + sung.large.size.height + gap + COME.toPx() * (1f - t)), alpha = CoverLight.QUIET_TEXT.toFloat() * t)
                    }
                }
            },
    )
}

private val Whole = WordLight(Int.MAX_VALUE, 1f)
private val Dark = WordLight(-1, 0f)

private fun DrawScope.draw(line: StageLine, light: WordLight, alpha: Float) {
    val whole = light.word > line.line.words.lastIndex
    drawText(line.large, MyoonColors.TextPrimary, alpha = alpha * if (whole) 1f else WAITING)
    if (!whole && light.word >= 0) drawLit(line.large, line.line, light, MyoonColors.TextPrimary, alpha)
}

/** [line] as it is sung, and the one after it, small. */
internal class StageLine(val line: LyricLine, val large: TextLayoutResult, val next: TextLayoutResult?) {
    companion object {
        /**
         * Both within [height] and [width]: as large as it fits on two rows. If need be the next
         * line gets one row, and a very long line is set smaller on more rows instead of cut.
         */
        fun of(line: LyricLine, next: LyricLine?, measurer: TextMeasurer, style: TextStyle, nextStyle: TextStyle, width: Int, height: Float): StageLine {
            // As wide as the page, whatever the text needs: with words of several sizes that is not told exactly.
            val across = Constraints.fixedWidth(width)
            fun quiet(rows: Int) = next?.let { measurer.measure(it.text, nextStyle, TextOverflow.Ellipsis, maxLines = rows, constraints = across) }
            fun sung(share: Float, rows: Int): TextLayoutResult {
                val size = style.fontSize * share
                val text = AnnotatedString(line.text, line.words.mapIndexedNotNull { i, w ->
                    val grown = held(line.words, i)
                    if (grown == 1f) null else AnnotatedString.Range(SpanStyle(fontSize = size * grown), w.start, w.end)
                })
                return measurer.measure(text, style.copy(fontSize = size), TextOverflow.Ellipsis, maxLines = rows, constraints = across)
            }
            var best: StageLine? = null
            for ((quietRows, sizes) in listOf(2 to LARGE, 1 to LARGE + SMALL)) {
                val small = quiet(quietRows)
                for ((share, rows) in sizes) {
                    val large = sung(share, rows)
                    best = StageLine(line, large, small)
                    // Never a word broken over two rows.
                    val whole = !large.hasVisualOverflow && large.multiParagraph.minIntrinsicWidth <= width
                    if (whole && large.size.height + (small?.size?.height ?: 0) <= height) return best
                }
            }
            return best!!
        }

        /** Tried in turn: share of the size, and rows. */
        private val LARGE = listOf(1f to 2, 0.93f to 2, 0.86f to 2, 0.79f to 2, 0.72f to 2)
        private val SMALL = listOf(0.64f to 3, 0.54f to 4, 0.44f to 5)

        /** How much larger word [i] is: by the time until it ends, or until the next one begins. */
        internal fun held(words: List<LyricWord>, i: Int): Float {
            val until = words[i].endMs ?: words.getOrNull(i + 1)?.timeMs ?: return 1f
            return 1f + GROW * ((until - words[i].timeMs - 320f) / 900f).coerceIn(0f, 1f)
        }

        private const val GROW = 0.32f
    }
}

private val GAP = 14.dp
private val RISE = 74.dp
private val COME = 18.dp

