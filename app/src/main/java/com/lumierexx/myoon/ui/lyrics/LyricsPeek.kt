// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.lyrics

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.core.discover.CoverLight
import com.lumierexx.myoon.core.lyrics.LrcParser
import com.lumierexx.myoon.core.lyrics.LyricLine
import com.lumierexx.myoon.core.lyrics.Lyrics
import com.lumierexx.myoon.ui.components.OneLine
import com.lumierexx.myoon.ui.components.PressScale
import com.lumierexx.myoon.ui.components.SkeletonBlock
import com.lumierexx.myoon.ui.components.pressClickable
import com.lumierexx.myoon.ui.theme.Motion
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Radius
import com.lumierexx.myoon.ui.theme.Space
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * The sung line in Pemutar, large, between the one before and the one after it, or what there is
 * to say about the lyrics. A tap or a pull opens Lirik out of it. It keeps its height whatever it
 * shows, so nothing around it moves while lyrics load.
 */
@Composable
fun LyricsPeek(state: LyricsUiState, position: State<Long>, size: PeekSize, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val quietStyle = remember(size) { size.style.copy(fontSize = size.style.fontSize * QUIET_SIZE) }
    val height = with(LocalDensity.current) { (rowPx(size.style) * SUNG_ROWS + rowPx(quietStyle) * 2 + size.gap.toPx() * 2).toDp() }
    Box(
        // Text lines up with the page edge; the press highlight reaches a little further.
        modifier
            .fillMaxWidth()
            .padding(horizontal = Space.page - INSET)
            .pressClickable(pressedScale = PressScale.Wide, role = Role.Button, onClickLabel = stringResource(R.string.card_open), onClick = onOpen)
            .padding(horizontal = INSET, vertical = Space.xs)
            .height(height),
        contentAlignment = Alignment.CenterStart,
    ) {
        val quiet = MyoonColors.TextPrimary.copy(alpha = QUIET)
        when (state) {
            is LyricsUiState.Loading, LyricsUiState.Idle -> SkeletonBlock(Modifier.fillMaxWidth(0.7f).height(24.dp), RoundedCornerShape(Radius.sm))
            is LyricsUiState.Failed -> OneLine(stringResource(R.string.lyrics_failed_title), MyoonType.PlayerArtist, quiet)
            is LyricsUiState.Ready -> when (val l = state.song.lyrics) {
                // A new song starts afresh (fades in).
                is Lyrics.Synced -> key(state.trackId) { SungLines(l.lines, lyricsTime(position, state.song.shiftMs), size, quietStyle) }
                is Lyrics.Plain -> Column(verticalArrangement = Arrangement.spacedBy(size.gap)) {
                    remember(l) { l.text.lines().filter { it.isNotBlank() }.take(3) }.forEach { OneLine(it, quietStyle, quiet) }
                }
                Lyrics.None -> OneLine(stringResource(R.string.lyrics_empty_title), MyoonType.PlayerArtist, quiet)
            }
        }
    }
}

/** Text of [LyricsPeek]: small on short screens and with very large text, large on tall ones. */
enum class PeekSize(val style: TextStyle, val gap: Dp) {
    Small(MyoonType.LyricLineSmall, Space.xs),
    Medium(MyoonType.LyricLine, Space.sm),
    Large(MyoonType.LyricLineLarge, Space.md),
}

/**
 * The sung line, whole and on up to two rows; a long one is set smaller instead of cut. Its
 * neighbours stand around it, small, on one row each. When the song moves on, all of it glides
 * by one line while the next one grows and the last one shrinks back. Everything is drawn in
 * one place, in the draw phase: the position tick reaches nothing.
 */
@Composable
private fun SungLines(lines: List<LyricLine>, position: State<Long>, size: PeekSize, quietStyle: TextStyle) {
    val shown = remember(lines) { lines.filter { it.text.isNotBlank() } }
    if (shown.isEmpty()) return
    val active by remember(shown) { derivedStateOf { LrcParser.activeIndex(shown, position.value).coerceAtLeast(0) } }
    val place = remember(shown) { Animatable(active.toFloat()) }
    val veil = remember(shown) { Animatable(0f) }
    LaunchedEffect(shown) {
        snapshotFlow { active }.collectLatest { target -> coroutineScope {
            if (abs(target - place.value) <= 1.5f) {
                // Nothing to wait for: the line moves in the moment it is sung.
                if (veil.value < 1f) launch { veil.animateTo(1f, Motion.small()) }
                place.animateTo(target.toFloat(), Motion.screen())
            } else {
                // Too far to glide (a seek): out, over and in again.
                veil.animateTo(0f, Motion.small())
                place.snapTo(target.toFloat())
                veil.animateTo(1f, Motion.small())
            }
        } }
    }
    val measurer = rememberTextMeasurer(cacheSize = 0)
    Spacer(
        Modifier
            .fillMaxSize()
            .semantics { text = AnnotatedString(shown[active].text) }
            .graphicsLayer { alpha = veil.value }
            .drawWithCache {
                val set = HashMap<Int, SetLine>()
                val width = this.size.width.roundToInt().coerceAtLeast(1)
                val gap = size.gap.toPx()
                val small = rowPx(quietStyle)
                val near = SUNG_ROWS * rowPx(size.style)
                fun at(i: Int) = set.getOrPut(i) { SetLine.of(shown[i].text, measurer, size.style, quietStyle, width) }
                onDrawBehind {
                    val now = place.value
                    val before = floor(now).toInt().coerceIn(shown.indices)
                    val after = (before + 1).coerceAtMost(shown.lastIndex)
                    val tall = lerp(at(before).height, at(after).height, (now - before).coerceIn(0f, 1f)).coerceAtMost(near)
                    val step = tall / 2 + gap + small / 2
                    for (i in (before - 1).coerceAtLeast(0)..(after + 1).coerceAtMost(shown.lastIndex)) {
                        val d = i - now
                        val far = abs(d)
                        // One row further than the neighbours is gone before the edge cuts it.
                        val there = (1f - (far - 1f) * 3f).coerceIn(0f, 1f)
                        if (there == 0f) continue
                        val y = this.size.height / 2 + sign(d) * if (far <= 1f) far * step else step + (far - 1f) * (small + gap)
                        draw(at(i), y, (1f - far).coerceIn(0f, 1f), there)
                    }
                }
            },
    )
}

/** One lyric line laid out both ways: [large] while it is sung, [small] around that. */
internal class SetLine(val large: TextLayoutResult, val small: TextLayoutResult) {
    val height = large.size.height.toFloat()

    /** Both show the same words on one row, so one can grow into the other. */
    val same = large.lineCount == 1 && !small.hasVisualOverflow
    val ratio = small.layoutInput.style.fontSize.value / large.layoutInput.style.fontSize.value

    companion object {
        fun of(text: String, measurer: TextMeasurer, style: TextStyle, quiet: TextStyle, width: Int): SetLine {
            fun lay(s: TextStyle, rows: Int) = measurer.measure(text, s, TextOverflow.Ellipsis, maxLines = rows, constraints = Constraints(maxWidth = width))
            var large = lay(style, 2)
            for ((size, rows) in SMALLER) {
                if (!large.hasVisualOverflow) break
                large = lay(style.copy(fontSize = style.fontSize * size), rows)
            }
            return SetLine(large, lay(quiet, 1))
        }

        /** Tried in turn for a line that does not fit: size, and rows that fit in the same height. */
        private val SMALLER = listOf(0.88f to 2, 0.77f to 2, 0.65f to 3, 0.5f to 4)
    }
}

/** [line] centred on [y]; [lit]: 0 a neighbour, 1 being sung. */
private fun DrawScope.draw(line: SetLine, y: Float, lit: Float, alpha: Float) {
    fun text(t: TextLayoutResult, scale: Float, alpha: Float, y: Float) {
        if (alpha <= 0f) return
        scale(scale, Offset(0f, y)) { drawText(t, MyoonColors.TextPrimary, Offset(0f, y - t.size.height / 2f), alpha) }
    }
    val grown = lerp(line.ratio, 1f, lit)
    if (line.same) {
        text(line.large, grown, alpha * lerp(QUIET, 1f, lit), y)
    } else {
        // The small row grows into the first of the large ones: same size, same place, so its
        // words never lie on others. What the large text has on further rows goes at the edge.
        val further = (line.large.lineCount - 1) / 2f * line.large.size.height / line.large.lineCount
        val first = y - further * lit
        clipRect { text(line.small, grown / line.ratio, alpha * QUIET * (1f - lit), first) }
        text(line.large, grown, alpha * lit, first + further * grown)
    }
}

/** Height of one row of text in this style. */
private fun Density.rowPx(style: TextStyle): Float = style.fontSize.toPx() * style.lineHeight.value

private val INSET = Space.sm

/** Rows kept free for the sung line. */
private const val SUNG_ROWS = 2

/** The neighbours beside the sung line: this much of its size, and 4.5 : 1 on Pemutar's light. */
private const val QUIET_SIZE = 2 / 3f
private const val QUIET = CoverLight.QUIET_TEXT.toFloat()

