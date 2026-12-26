// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import kotlin.math.sqrt
import kotlin.math.cos
import kotlin.math.PI
import kotlin.math.abs
import com.lumierexx.myoon.core.playback.SoundShape
import com.lumierexx.myoon.core.playback.SoundPrint
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.runtime.Stable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Spacer
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.util.lerp
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.ui.theme.MyoonColors

/**
 * Seek bar of Pemutar and Lirik, without a thumb: a ribbon as thick as the song is loud at each
 * moment ([print]), silver up to the position. What was never played is a plain thick line, so on
 * the first play the song's shape appears along with the position. It swells under the finger,
 * inside a 48 dp touch band.
 */
@Composable
fun SeekBar(
    progress: Float,
    onSeek: (Float) -> Unit,
    description: String,
    valueText: String,
    modifier: Modifier = Modifier,
    playedColor: Color = MyoonColors.TextPrimary,
    print: SoundPrint? = null,
    durationMs: Long = 0,
    /** The fraction under the finger while dragging, null when the drag ends. */
    onScrub: (Float?) -> Unit = {},
) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val shown = if (dragging) dragValue else progress.coerceIn(0f, 1f)
    val swell = animateFloatAsState(if (dragging) 1f else 0f, spring(0.7f, 500f), label = "seekSwell")
    val seek by rememberUpdatedState(onSeek)
    val scrub by rememberUpdatedState(onScrub)
    val shape = remember(print, durationMs) { Ribbon.thickness(print, durationMs) }
    val ribbon = remember { Ribbon(shape) }
    val still = LocalGlass.current.lightMode || rememberReduceMotion()
    LaunchedEffect(shape) { ribbon.morph(shape, still) }

    Spacer(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .pointerInput(Unit) {
                detectTapGestures { seek(SeekMath.fraction(it.x, size.width.toFloat())) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        dragging = true
                        dragValue = SeekMath.fraction(it.x, size.width.toFloat())
                        scrub(dragValue)
                    },
                    onDragEnd = {
                        dragging = false
                        scrub(null)
                        seek(dragValue)
                    },
                    onDragCancel = {
                        dragging = false
                        scrub(null)
                    },
                ) { change, _ ->
                    dragValue = SeekMath.fraction(change.position.x, size.width.toFloat())
                    scrub(dragValue)
                }
            }
            .semantics {
                contentDescription = description
                stateDescription = valueText
                progressBarRangeInfo = ProgressBarRangeInfo(shown, 0f..1f)
                setProgress { target ->
                    seek(target.coerceIn(0f, 1f))
                    true
                }
            }
            .drawWithCache {
                val outline = ribbon.outline(size, density, swell.value)
                val played = SeekMath.split(size.width, shown).playedEnd
                // Lit along the middle like a band of silver.
                val reach = Ribbon.THICK * density
                fun band(edge: Color, middle: Color) =
                    Brush.verticalGradient(listOf(edge, middle, edge), size.height / 2 - reach, size.height / 2 + reach)
                val ahead = band(MyoonColors.TextPrimary.copy(alpha = 0.10f), MyoonColors.TextPrimary.copy(alpha = 0.30f))
                val done = band(MyoonColors.Primary, playedColor)
                onDrawBehind {
                    clipRect(left = played) { drawPath(outline, ahead) }
                    clipRect(right = played) { drawPath(outline, done) }
                }
            },
    )
}

/** The outline of the seek bar, gliding from one shape to the next (more of the song heard, another song). */
@Stable
private class Ribbon(private var to: FloatArray) {
    private var from = to
    private val way = Animatable(1f)

    /** [still]: Mode ringan or "remove animations", the new shape is simply there. */
    suspend fun morph(next: FloatArray, still: Boolean) {
        // Not for what nobody sees; small steps add up until they show.
        if (next.indices.all { abs(next[it] - to[it]) < 0.3f }) return
        val now = FloatArray(POINTS, ::at)
        from = now
        to = next
        way.snapTo(0f)
        if (still) way.snapTo(1f) else way.animateTo(1f, tween(MORPH_MS))
    }

    /** Half thickness (dp) at point [i]. */
    private fun at(i: Int): Float = lerp(from[i], to[i], way.value)

    fun outline(size: Size, density: Float, swell: Float): Path {
        // Every 1.5 dp, and closer together at the round ends.
        val end = (ROUNDING * density).coerceAtMost(size.width / 2)
        val fine = 16
        val coarse = ((size.width - 2 * end) / (1.5f * density)).toInt().coerceAtLeast(1)
        val steps = 2 * fine + coarse
        val xs = FloatArray(steps + 1) { k ->
            when {
                k <= fine -> end * k / fine
                k < fine + coarse -> end + (size.width - 2 * end) * (k - fine) / coarse
                else -> size.width - end * (steps - k) / fine
            }
        }
        val half = FloatArray(steps + 1) { k ->
            val place = (xs[k] / size.width * POINTS - 0.5f).coerceIn(0f, POINTS - 1f)
            val i = place.toInt()
            val smooth = (1 - cos(PI.toFloat() * (place - i))) / 2
            val dp = lerp(at(i), at((i + 1).coerceAtMost(POINTS - 1)), smooth)
            // Thin places swell most, so the finger always has something to hold.
            val h = (dp + swell * LINE * (1 - (dp - LINE) / THICK).coerceIn(0f, 1f)) * density
            // Round ends.
            val edge = minOf(xs[k], size.width - xs[k])
            if (edge >= h) h else sqrt(h * h - (h - edge) * (h - edge))
        }
        val middle = size.height / 2
        return Path().apply {
            moveTo(0f, middle)
            for (k in 0..steps) lineTo(xs[k], middle - half[k])
            for (k in steps downTo 0) lineTo(xs[k], middle + half[k])
            close()
        }
    }

    companion object {
        private const val POINTS = 80
        private const val MORPH_MS = 450

        /** How far from the ends (dp) the outline may still be rounding off. */
        private const val ROUNDING = 12f

        /** Half thickness in dp: unknown, silent and loudest. */
        private const val LINE = 4f
        private const val THIN = 2.5f
        const val THICK = 15f

        fun thickness(print: SoundPrint?, durationMs: Long): FloatArray {
            if (print == null) return FloatArray(POINTS) { LINE }
            val heights = SoundShape.heights(print, durationMs, POINTS)
            return FloatArray(POINTS) { if (heights[it].isNaN()) LINE else lerp(THIN, THICK, heights[it]) }
        }
    }
}

/** Pure seek-bar geometry, shared by Pemutar and Lirik (tested on the laptop). */
internal object SeekMath {
    /** Where the played part stops and the straight track starts and ends, in px. */
    data class Split(val playedEnd: Float, val lineStart: Float, val lineEnd: Float)

    /** Fraction of the bar under [x] px of a [width] px bar, clamped to 0..1. */
    fun fraction(x: Float, width: Float): Float = if (width <= 0f) 0f else (x / width).coerceIn(0f, 1f)

    /** Song position for a fraction of [durationMs]. */
    fun positionMs(fraction: Float, durationMs: Long): Long =
        if (durationMs <= 0) 0 else Math.round(fraction.coerceIn(0f, 1f).toDouble() * durationMs)

    fun split(width: Float, fraction: Float): Split {
        val x = width * fraction.coerceIn(0f, 1f)
        return Split(playedEnd = x, lineStart = x, lineEnd = width)
    }
}
