// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.equalizer

import android.graphics.Paint
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.core.playback.Bands
import com.lumierexx.myoon.core.playback.EqCurve
import com.lumierexx.myoon.core.playback.EqSettings
import com.lumierexx.myoon.core.playback.EqualizerLight
import com.lumierexx.myoon.core.playback.SoundPlan
import com.lumierexx.myoon.ui.theme.Motion
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import kotlin.math.abs
import kotlin.math.roundToInt

internal const val BAND_STEP = 50
private const val GRAPH_RATE = 48_000
private val GraphHeight = 216.dp
private val DbHeight = GraphHeight / 30
private val FrequencyLabels = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")

@Composable
internal fun EqualizerGraph(
    settings: EqSettings,
    selected: Int,
    dragging: Boolean,
    still: Boolean,
    playing: Boolean,
    neon: Color,
    glow: Color,
    listen: ((FloatArray) -> Unit)?,
    onSelect: (Int) -> Unit,
    onDrag: (Int, Int) -> Unit,
    onFinish: (Boolean) -> Unit,
    onStep: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val values = EqCurve.points(settings)
    val enabled = settings.enabled
    val callbacks by rememberUpdatedState(GraphControls(values, onSelect, onDrag, onFinish))
    val haptics = LocalHapticFeedback.current
    val drag = if (!enabled) Modifier else Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = true)
            val band = (down.position.x / size.width * FrequencyLabels.size).toInt().coerceIn(FrequencyLabels.indices)
            val initial = callbacks.values[band]
            var originY = down.position.y
            var previous = initial
            var vertical = false
            var finished = false
            try {
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (change.isConsumed) break
                    if (!change.pressed) {
                        if (!vertical) callbacks.select(band)
                        change.consume()
                        finished = true
                        break
                    }
                    if (!vertical) {
                        val delta = change.position - down.position
                        if (abs(delta.x) < viewConfiguration.touchSlop && abs(delta.y) < viewConfiguration.touchSlop) continue
                        change.consume()
                        if (abs(delta.x) >= abs(delta.y)) {
                            // Own this pointer to the end, without selecting or scrolling.
                            while (true) {
                                val next = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                next.consume()
                                if (!next.pressed) break
                            }
                            break
                        }
                        vertical = true
                        originY = change.position.y
                        callbacks.select(band)
                        callbacks.drag(band, initial)
                    } else {
                        change.consume()
                        val deltaDb = (originY - change.position.y) / DbHeight.toPx()
                        val value = ((initial + 100 * deltaDb) / BAND_STEP).roundToInt()
                            .times(BAND_STEP).coerceIn(-EqCurve.LIMIT_MB, EqCurve.LIMIT_MB)
                        if (value != previous) {
                            if (value == 0 || previous < 0 && value > 0 || previous > 0 && value < 0) {
                                haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                            }
                            previous = value
                            callbacks.drag(band, value)
                        }
                    }
                }
            } finally {
                if (vertical) callbacks.finish(finished)
            }
        }
    }
    val target = remember(settings.copy(bass = 0)) {
        val plan = SoundPlan.of(settings.copy(bass = 0), GRAPH_RATE)
        FloatArray(EqualizerLight.POINTS) { plan.responseDb(EqualizerLight.frequencyAt(it / (EqualizerLight.POINTS - 1f))) }
    }
    val curve = remember { CurveMotion(target) }
    LaunchedEffect(target, still, dragging) { curve.move(target, immediate = still || dragging) }
    val light = if (still || listen == null) null else rememberEqualizerLight(settings, playing && enabled, listen)
    val path = remember { Path() }
    val mesh = remember { LightMesh() }
    val graphColor = if (enabled) neon else MyoonColors.TextSecondary
    Box(modifier.fillMaxWidth().height(GraphHeight).then(drag)) {
        Canvas(Modifier.fillMaxSize().clipToBounds()) {
            val width = size.width
            val middle = size.height / 2
            val scale = DbHeight.toPx()
            val progress = curve.progress.value
            fun y(index: Int) = middle - curve.db(index, progress).coerceIn(-15f, 15f) * scale

            drawLine(MyoonColors.TextSecondary.copy(alpha = 0.25f), Offset(0f, middle), Offset(width, middle), 1.dp.toPx())
            if (light != null && light.frame >= 0 && !light.wave.still) {
                mesh.draw(this, light.wave.heights, glow, 90.dp.toPx(), ::y)
            }
            path.rewind()
            for (index in target.indices) {
                val x = width * index / target.lastIndex
                if (index == 0) path.moveTo(x, y(index)) else path.lineTo(x, y(index))
            }
            if (enabled && !still) drawPath(path, glow.copy(alpha = 0.35f), style = Stroke(7.dp.toPx(), cap = StrokeCap.Round))
            drawPath(path, graphColor, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            for (band in FrequencyLabels.indices) {
                val at = (band + 0.5f) / FrequencyLabels.size
                val dot = Offset(at * width, y((at * target.lastIndex).roundToInt()).coerceIn(5.dp.toPx(), size.height - 5.dp.toPx()))
                val radius = if (enabled && selected == band) 8.dp.toPx() else 5.dp.toPx()
                if (enabled && selected == band) drawCircle(MyoonColors.Surface.copy(alpha = 0.64f), radius + 3.dp.toPx(), dot)
                drawCircle(if (enabled) MyoonColors.TextPrimary else graphColor, radius, dot)
            }
        }
        if (enabled) Row(Modifier.fillMaxSize()) {
            values.forEachIndexed { band, value ->
                val description = frequencyName(band)
                val spoken = stringResource(
                    when {
                        value > 0 -> R.string.eq_db_add
                        value < 0 -> R.string.eq_db_subtract
                        else -> R.string.eq_db_zero
                    },
                    gainText(abs(value), sign = false),
                )
                Box(Modifier.weight(1f).fillMaxHeight().semantics {
                    contentDescription = description
                    stateDescription = spoken
                    progressBarRangeInfo = ProgressBarRangeInfo(value / 100f, -15f..15f, 59)
                    setProgress { next ->
                        onSelect(band)
                        onStep(band, (next * 2f).roundToInt() * BAND_STEP)
                        true
                    }
                })
            }
        }
    }
}

@Composable
internal fun FrequencyCaptions(selected: Int, enabled: Boolean, compact: Boolean, large: Boolean, modifier: Modifier = Modifier) {
    val labels = when {
        large -> setOf(1, 5, 9)
        compact -> setOf(1, 3, 5, 7, 9)
        else -> FrequencyLabels.indices.toSet()
    }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        FrequencyLabels.forEachIndexed { index, text ->
            Text(
                if (index in labels) text else "",
                Modifier.weight(1f),
                color = if (enabled && selected == index) MyoonColors.TextPrimary else MyoonColors.TextSecondary,
                style = MyoonType.MetaSm,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

internal fun frequencyName(band: Int): String =
    if (band < 5) "${FrequencyLabels[band]} Hz" else "${FrequencyLabels[band].dropLast(1)} kHz"

internal fun gainText(value: Int, sign: Boolean = true): String {
    if (value == 0) return "0"
    val tenths = (abs(value) / 10f).roundToInt()
    val prefix = if (!sign) "" else if (value < 0) "−" else "+"
    return "$prefix${tenths / 10},${tenths % 10}"
}

private class GraphControls(
    val values: List<Int>,
    val select: (Int) -> Unit,
    val drag: (Int, Int) -> Unit,
    val finish: (Boolean) -> Unit,
)

private class CurveMotion(initial: FloatArray) {
    private var from by mutableStateOf(initial)
    private var to by mutableStateOf(initial)
    val progress = Animatable(1f)

    fun db(index: Int, t: Float): Float = from[index] + (to[index] - from[index]) * t

    suspend fun move(values: FloatArray, immediate: Boolean) {
        from = if (immediate) values else FloatArray(values.size) { db(it, progress.value) }
        to = values
        if (immediate) progress.snapTo(1f) else {
            progress.snapTo(0f)
            progress.animateTo(1f, Motion.screen())
        }
    }
}

private class GraphLight {
    val wave = EqualizerLight()
    val levels = FloatArray(Bands.BANDS)
    var frame by mutableIntStateOf(0)
    var last = 0L
}

@Composable
private fun rememberEqualizerLight(settings: EqSettings, playing: Boolean, listen: (FloatArray) -> Unit): GraphLight {
    val light = remember { GraphLight() }
    val compensation = remember(settings) { EqualizerLight.compensation(SoundPlan.of(settings, GRAPH_RATE)) }
    val liveCompensation by rememberUpdatedState(compensation)
    val hear by rememberUpdatedState(listen)
    LaunchedEffect(playing) {
        light.last = 0
        val advance: (Long) -> Unit = { nanos ->
            if (playing) hear(light.levels)
            val dt = if (light.last == 0L) 0f else (nanos - light.last) / 1e9f
            light.last = nanos
            light.wave.advance(light.levels, liveCompensation, dt, playing)
            light.frame++
        }
        if (playing) while (true) withInfiniteAnimationFrameNanos { advance(it) }
        else while (!light.wave.still) withFrameNanos { advance(it) }
    }
    return light
}

/** Mesh under the bright line, fading away from it with no blur. */
private class LightMesh {
    private val rows = floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f)
    private val columns = EqualizerLight.POINTS
    private val vertices = FloatArray(columns * rows.size * 2)
    private val colors = IntArray(columns * rows.size)
    private val indices = ShortArray((columns - 1) * (rows.size - 1) * 6)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    init {
        var next = 0
        for (col in 0 until columns - 1) for (row in 0 until rows.lastIndex) {
            val left = col * rows.size + row
            val right = left + rows.size
            for (vertex in intArrayOf(left, right, left + 1, right, right + 1, left + 1)) indices[next++] = vertex.toShort()
        }
    }
    fun draw(scope: DrawScope, heights: FloatArray, color: Color, reach: Float, y: (Int) -> Float) {
        val rgb = color.toArgb() and 0xFFFFFF
        for (column in 0 until columns) {
            val x = scope.size.width * column / (columns - 1)
            val base = y(column)
            val strength = heights[column]
            for (row in rows.indices) {
                val index = column * rows.size + row
                vertices[index * 2] = x
                vertices[index * 2 + 1] = base - rows[row] * reach * strength
                val fade = 1 - rows[row]
                val alpha = (255f * fade * fade * strength).roundToInt()
                colors[index] = (alpha shl 24) or rgb
            }
        }
        scope.drawContext.canvas.nativeCanvas.drawVertices(
            android.graphics.Canvas.VertexMode.TRIANGLES, vertices.size, vertices, 0,
            null, 0, colors, 0, indices, 0, indices.size, paint,
        )
    }
}
