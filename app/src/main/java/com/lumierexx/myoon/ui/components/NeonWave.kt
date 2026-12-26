// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import android.graphics.BlendMode
import android.graphics.Paint
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.core.playback.Bands
import com.lumierexx.myoon.core.playback.SoundWave
import com.lumierexx.myoon.ui.theme.MyoonColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** The moving light of a [NeonSeekBar]: [SoundWave] kept in step with the screen's frames. */
internal class NeonWave {
    val sound = SoundWave()
    private val levels = FloatArray(Bands.BANDS)
    private var last = 0L

    /** Counts drawn changes; reading it while drawing is what makes the light move. */
    var frame by mutableIntStateOf(0)
        private set

    fun start() {
        last = 0L
    }

    fun advance(nanos: Long, listen: ((FloatArray) -> Unit)?) {
        val dt = if (last == 0L) 0f else (nanos - last) / 1e9f
        last = nanos
        listen?.invoke(levels)
        sound.advance(levels, dt, on = listen != null)
        frame++
    }
}

/**
 * Moves with what [listen] hears while [playing]. After that it sinks to nothing and asks for no
 * more frames. Null where nothing may move: Mode ringan and "remove animations".
 */
@Composable
internal fun rememberNeonWave(playing: Boolean, listen: ((FloatArray) -> Unit)?): NeonWave? {
    // Android 8 and 9 cannot draw the mesh on the graphics chip.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
    if (listen == null || LocalGlass.current.lightMode || rememberReduceMotion()) return null
    val wave = remember { NeonWave() }
    val hear by rememberUpdatedState(listen)
    LaunchedEffect(playing) {
        wave.start()
        if (playing) {
            while (true) withInfiniteAnimationFrameNanos { wave.advance(it, hear) }
        } else {
            while (!wave.sound.still) withFrameNanos { wave.advance(it, null) }
        }
    }
    return wave
}

/**
 * Draws the wave on one [arc]: a mesh whose colour fades from the line to nothing at its edge, so
 * it is soft without any blur. The arrays are made once and filled anew for each frame.
 */
@RequiresApi(Build.VERSION_CODES.Q)
internal class WavePen(private val arc: ArcTrack) {
    private val cosines = FloatArray(COLUMNS)
    private val sines = FloatArray(COLUMNS)
    private val lifted = FloatArray(COLUMNS)
    private val points = FloatArray(COLUMNS * ROWS * 2)
    private val colors = IntArray(COLUMNS * ROWS)
    private val indices = ShortArray((COLUMNS - 1) * (ROWS - 1) * 6)
    private val shade = Paint().apply { blendMode = BlendMode.SRC_OVER }
    private val light = Paint().apply { blendMode = BlendMode.PLUS }

    init {
        for (c in 0 until COLUMNS) {
            val a = arc.angleAt(c / (COLUMNS - 1f)) * PI / 180
            cosines[c] = cos(a).toFloat()
            sines[c] = sin(a).toFloat()
        }
        var n = 0
        for (c in 0 until COLUMNS - 1) for (r in 0 until ROWS - 1) {
            val a = c * ROWS + r
            for (i in intArrayOf(a, a + 1, a + ROWS, a + 1, a + ROWS + 1, a + ROWS)) indices[n++] = i.toShort()
        }
    }

    /**
     * [heights] ([SoundWave]) along the arc, mostly to its inside. The light makes way for the dot
     * at [fraction], and lies low while a finger is on the bar ([swell]). On a cover that is
     * bright there ([rim]) light cannot be seen, so its soft shadow moves instead.
     */
    fun draw(scope: DrawScope, heights: FloatArray, fraction: Float, color: Color, swell: Float, rim: Float) {
        val dotRoom = with(scope) { DOT_ROOM.toPx() }
        val inside = with(scope) { INSIDE.toPx() }
        val outside = with(scope) { OUTSIDE.toPx() }
        val along = arc.radius * abs(arc.sweepDeg) * PI.toFloat() / 180
        var top = 0f
        for (c in 0 until COLUMNS) {
            val away = (c / (COLUMNS - 1f) - fraction) * along / dotRoom
            lifted[c] = between(heights, c / (COLUMNS - 1f)) * (1f - 0.8f * exp(-away * away)) * (1f - 0.75f * swell)
            if (lifted[c] > top) top = lifted[c]
        }
        if (top < 0.004f) return
        val canvas = scope.drawContext.canvas.nativeCanvas
        val bright = ((rim - 0.5f) / 0.4f).coerceIn(0f, 1f)
        val bed = BED + (BRIGHT_BED - BED) * bright
        val dark = MyoonColors.Surface.toArgb() and RGB
        mesh(inside * (1.25f - 0.6f * bright), 0f) { _, share -> argb(dark, bed * share) }
        canvas.drawVertices(android.graphics.Canvas.VertexMode.TRIANGLES, points.size, points, 0, null, 0, colors, 0, indices, 0, indices.size, shade)
        val lit = color.toArgb() and RGB
        mesh(inside * (1f - 0.7f * bright), outside) { c, share ->
            // Bright where the song has been, dimmer where it is still going.
            val played = ((fraction - c / (COLUMNS - 1f)) * along / dotRoom + 0.5f).coerceIn(0f, 1f)
            argb(lit, share * (AHEAD + (PLAYED - AHEAD) * played) * (1f - 0.55f * bright))
        }
        canvas.drawVertices(android.graphics.Canvas.VertexMode.TRIANGLES, points.size, points, 0, null, 0, colors, 0, indices, 0, indices.size, light)
    }

    /** Rows from [inside] px above the line, over the line itself, to [outside] px below it. */
    private inline fun mesh(inside: Float, outside: Float, color: (column: Int, share: Float) -> Int) {
        for (c in 0 until COLUMNS) {
            // A low wave is a faint one too, so it comes out of the line instead of standing on it.
            val strength = (lifted[c] * 2.2f).coerceAtMost(1f)
            for (r in 0 until ROWS) {
                val reach = REACH[r]
                val radius = arc.radius + lifted[c] * (if (reach > 0) -inside * reach else -outside * reach)
                val i = c * ROWS + r
                points[2 * i] = arc.center.x + radius * cosines[c]
                points[2 * i + 1] = arc.center.y + radius * sines[c]
                colors[i] = color(c, SHARE[r] * strength)
            }
        }
    }

    /** Over a thousand per frame: whole numbers, without a [Color] for each. */
    private fun argb(rgb: Int, alpha: Float): Int = rgb or ((alpha.coerceIn(0f, 1f) * 255f + 0.5f).toInt() shl 24)

    /** Smoothly between the points of [heights]. */
    private fun between(heights: FloatArray, x: Float): Float {
        val at = x * (heights.size - 1)
        val i = at.toInt().coerceAtMost(heights.size - 2)
        val t = at - i
        val a = heights[(i - 1).coerceAtLeast(0)]
        val b = heights[i]
        val c = heights[i + 1]
        val d = heights[(i + 2).coerceAtMost(heights.size - 1)]
        return (b + 0.5f * t * (c - a + t * (2 * a - 5 * b + 4 * c - d + t * (3 * (b - c) + d - a)))).coerceAtLeast(0f)
    }

    private companion object {
        const val COLUMNS = 73
        const val RGB = 0xFFFFFF

        /** Furthest it may reach over the cover and over the page. */
        val INSIDE = 68.dp
        val OUTSIDE = 14.dp

        /** Half the width of the dip round the dot. */
        val DOT_ROOM = 26.dp

        /** Rows of the mesh: how far out (above the line positive, below it negative), and how strong the light is there. */
        val REACH = floatArrayOf(1f, 0.8f, 0.6f, 0.4f, 0.2f, 0f, -0.35f, -0.7f, -1f)
        val SHARE = floatArrayOf(0f, 0.07f, 0.22f, 0.43f, 0.70f, 1f, 0.50f, 0.16f, 0f)
        val ROWS = REACH.size

        const val BED = 0.35f
        const val BRIGHT_BED = 0.46f
        const val PLAYED = 1f
        const val AHEAD = 0.78f
    }
}
