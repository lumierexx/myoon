// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import androidx.compose.ui.util.lerp
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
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
 * Seek bar of Pemutar and Lirik: a thick rounded track without a thumb, filled in silver up to
 * the position. It swells under the finger, inside a 48 dp touch band.
 */
@Composable
fun SeekBar(
    progress: Float,
    onSeek: (Float) -> Unit,
    description: String,
    valueText: String,
    modifier: Modifier = Modifier,
    playedColor: Color = MyoonColors.TextPrimary,
    /** The fraction under the finger while dragging, null when the drag ends. */
    onScrub: (Float?) -> Unit = {},
) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val shown = if (dragging) dragValue else progress.coerceIn(0f, 1f)
    val swell = animateFloatAsState(if (dragging) 1f else 0f, spring(0.7f, 500f), label = "seekSwell")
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
        val h = lerp(8.dp.toPx(), 16.dp.toPx(), swell.value)
        val top = (size.height - h) / 2f
        val corner = CornerRadius(h / 2f)
        drawRoundRect(MyoonColors.TextPrimary.copy(alpha = 0.18f), Offset(0f, top), Size(size.width, h), corner)
        // Clipped, so the first seconds keep the round end of the track instead of a squeezed pill.
        val played = SeekMath.split(size.width, shown).playedEnd
        clipRect(right = played) { drawRoundRect(playedColor, Offset(0f, top), Size(size.width, h), corner) }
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
