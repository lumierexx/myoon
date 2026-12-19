// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
 * The Pemutar seek bar ("Material 3 Expressive wavy"): a straight 3 dp
 * #242427 track, the played part drawn as a wave (period 18 units, ±4) in
 * silver, and a 4 × 20 dp pill thumb with a 2 dp surface ring.
 *
 * The design's 32 dp scrubber sits in a 48 dp touch band (the extra 8 dp
 * above and below replace the design's `pt-sm` and `gap-sm`).
 */
@Composable
fun WavySeekBar(
    progress: Float,
    onSeek: (Float) -> Unit,
    description: String,
    valueText: String,
    modifier: Modifier = Modifier,
    playedColor: Color = MyoonColors.Primary,
    /** The fraction under the finger while dragging, null when the drag ends. */
    onScrub: (Float?) -> Unit = {},
) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val shown = if (dragging) dragValue else progress.coerceIn(0f, 1f)
    val seek by rememberUpdatedState(onSeek)
    val scrub by rememberUpdatedState(onScrub)

    Canvas(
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
            },
    ) {
        val cy = size.height / 2f
        val unit = size.width / 353f
        val stroke = 3.dp.toPx()

        // The wave runs from the left edge to the thumb, the straight track from the thumb to the
        // right edge: both meet at the thumb, nothing is drawn twice (flat ends there).
        val split = SeekMath.split(size.width, shown)
        if (split.lineEnd > split.lineStart) {
            drawLine(MyoonColors.SurfaceElevated, Offset(split.lineStart, cy), Offset(split.lineEnd, cy), stroke, StrokeCap.Butt)
        }

        // Played wave: M0 14 Q9 6 18 14 T36 14 …, clipped at the progress.
        val wave = Path().apply {
            moveTo(0f, cy)
            var x = 0f
            var up = true
            while (x < 353f) {
                val ctrlY = if (up) -8f else 8f
                quadraticTo((x + 9f) * unit, cy + ctrlY * unit, (x + 18f) * unit, cy)
                x += 18f
                up = !up
            }
        }
        val playedX = split.waveEnd
        if (playedX > 0f) {
            clipRect(left = 0f, right = playedX) {
                drawPath(wave, playedColor, style = Stroke(width = stroke, cap = StrokeCap.Butt))
            }
        }

        // Pill thumb 4 × 20 with a 2 dp ring in the surface colour.
        val w = 4.dp.toPx()
        val h = 20.dp.toPx()
        val ring = 2.dp.toPx()
        drawRoundRect(
            MyoonColors.Surface,
            topLeft = Offset(playedX - w / 2 - ring, cy - h / 2 - ring),
            size = Size(w + ring * 2, h + ring * 2),
            cornerRadius = CornerRadius(w / 2 + ring),
        )
        drawRoundRect(
            playedColor,
            topLeft = Offset(playedX - w / 2, cy - h / 2),
            size = Size(w, h),
            cornerRadius = CornerRadius(w / 2),
        )
    }
}

/** Pure seek-bar geometry, shared by Pemutar and Lirik (tested on the laptop). */
internal object SeekMath {
    /** Where the wave stops and the straight track starts and ends, in px. */
    data class Split(val waveEnd: Float, val lineStart: Float, val lineEnd: Float)

    /** Fraction of the bar under [x] px of a [width] px bar, clamped to 0..1. */
    fun fraction(x: Float, width: Float): Float = if (width <= 0f) 0f else (x / width).coerceIn(0f, 1f)

    /** Song position for a fraction of [durationMs]. */
    fun positionMs(fraction: Float, durationMs: Long): Long =
        if (durationMs <= 0) 0 else Math.round(fraction.coerceIn(0f, 1f).toDouble() * durationMs)

    fun split(width: Float, fraction: Float): Split {
        val x = width * fraction.coerceIn(0f, 1f)
        return Split(waveEnd = x, lineStart = x, lineEnd = width)
    }
}
