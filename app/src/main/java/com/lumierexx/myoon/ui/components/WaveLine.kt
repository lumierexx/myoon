// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.ui.theme.MyoonColors
import kotlin.math.PI
import kotlin.math.sin

/**
 * Myōon's progress line: a sine wave whose played part is bright and the rest
 * dim. Read-only in the dock (2.5 dp, 5 waves, ~4 dp amplitude).
 */
@Composable
fun WaveProgress(
    progress: Float,
    description: String,
    valueText: String,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 2.5.dp,
    waves: Int = 5,
    amplitude: Dp = 4.dp,
) {
    val p = progress.coerceIn(0f, 1f)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(amplitude * 2 + strokeWidth)
            .semantics {
                contentDescription = description
                stateDescription = valueText
                progressBarRangeInfo = ProgressBarRangeInfo(p, 0f..1f)
            },
    ) {
        drawWave(p, waves, amplitude.toPx(), strokeWidth.toPx())
    }
}

/**
 * Seekable wave for the player (5 dp, 6 waves, ~9 dp amplitude, 48 dp touch
 * area). Tap or drag to pick a position; [onSeek] fires when the gesture ends.
 * TalkBack can adjust it with the standard progress actions.
 */
@Composable
fun WaveSeekBar(
    progress: Float,
    description: String,
    valueText: (Float) -> String,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    strokeWidth: Dp = 5.dp,
    waves: Int = 6,
    amplitude: Dp = 9.dp,
) {
    var dragProgress by remember { mutableStateOf<Float?>(null) }
    var widthPx by remember { mutableFloatStateOf(1f) }
    val currentOnSeek by rememberUpdatedState(onSeek)
    val shown = (dragProgress ?: progress).coerceIn(0f, 1f)
    val edge = strokeWidth / 2

    Box(
        modifier
            .fillMaxWidth()
            .height(maxOf(48.dp, amplitude * 2 + strokeWidth))
            .semantics {
                contentDescription = description
                stateDescription = valueText(shown)
                progressBarRangeInfo = ProgressBarRangeInfo(shown, 0f..1f, steps = 0)
                if (enabled) {
                    setProgress { target ->
                        currentOnSeek(target.coerceIn(0f, 1f))
                        true
                    }
                }
            }
            .then(
                if (!enabled) {
                    Modifier
                } else {
                    Modifier
                        .pointerInput(Unit) {
                            detectTapGestures { offset -> currentOnSeek((offset.x / widthPx).coerceIn(0f, 1f)) }
                        }
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onDragStart = { dragProgress = (it.x / widthPx).coerceIn(0f, 1f) },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    dragProgress = (change.position.x / widthPx).coerceIn(0f, 1f)
                                },
                                onDragEnd = {
                                    dragProgress?.let(currentOnSeek)
                                    dragProgress = null
                                },
                                onDragCancel = { dragProgress = null },
                            )
                        }
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(amplitude * 2 + strokeWidth)
                .padding(horizontal = 0.dp),
        ) {
            widthPx = size.width.coerceAtLeast(1f)
            drawWave(shown, waves, amplitude.toPx(), strokeWidth.toPx())
        }
    }
}

private fun DrawScope.drawWave(
    progress: Float,
    waves: Int,
    amplitudePx: Float,
    strokePx: Float,
    played: Color = MyoonColors.Accent,
    rest: Color = MyoonColors.Track,
) {
    val inset = strokePx / 2
    val w = size.width - strokePx
    val mid = size.height / 2
    val path = Path()
    val steps = (w / 2f).toInt().coerceAtLeast(16)
    for (i in 0..steps) {
        val t = i / steps.toFloat()
        val x = inset + t * w
        val y = mid - amplitudePx * sin(2 * PI * waves * t).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    val stroke = Stroke(width = strokePx, cap = StrokeCap.Round)
    val split = inset + progress * w
    clipRect(left = split, right = size.width + strokePx) { drawPath(path, rest, style = stroke) }
    if (progress > 0f) {
        clipRect(left = -strokePx, right = split) { drawPath(path, played, style = stroke) }
        // Round cap at the play head.
        val t = progress
        val y = mid - amplitudePx * sin(2 * PI * waves * t).toFloat()
        drawCircle(played, radius = strokePx / 2, center = Offset(split, y))
    }
}
