// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import android.graphics.Paint
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.ui.theme.MyoonColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Between the cover and the rays, and from there to the track that is touched: it runs through their middle. */
internal val RAY_GAP = 5.dp
internal val RAY_BASE = 12.dp

/**
 * A seek bar of light that comes out from under the cover: thin rays that are bright where they
 * leave it and fade into the page. The part already played shines in the cover's colour, the rest
 * is faint, and the white ray is the place in the song. With [wave] the rays reach out with the
 * music, bass in the middle and brighter sounds to the sides; without it they lie still and short.
 */
internal fun CacheDrawScope.rays(arc: ArcTrack, shown: () -> Float, swell: () -> Float, color: () -> Color, wave: NeonWave?): DrawResult {
    val beams = Beams(arc, density)
    // Android 8 and 9 cannot draw a mesh on the graphics chip: plain short lines there.
    val pen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) RayPen(beams, density) else null
    return onDrawBehind {
        val at = shown()
        beams.reach(wave?.takeIf { it.frame > 0 }?.sound?.let { sound -> { x: Float -> between(sound.heights, x) } }, wave?.sound?.phase ?: 0f, at, swell())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pen != null) pen.draw(this, color()) else lines(beams, color())
        place(arc, at, color(), swell())
    }
}

/** Where every ray is, and how long and how bright it is now. Plain numbers, tested on the laptop. */
internal class Beams(private val arc: ArcTrack, private val density: Float) {
    val radius = arc.radius - RAY_BASE.value * density
    private val along = arc.radius * abs(arc.sweepDeg) * PI.toFloat() / 180

    /** The number of gaps; there is one ray more. */
    val gaps = (along / (GAP * density)).roundToInt().coerceIn(12, 160)
    val cosines = FloatArray(gaps + 1) { cos(arc.angleAt(it / gaps.toFloat()) * PI / 180).toFloat() }
    val sines = FloatArray(gaps + 1) { sin(arc.angleAt(it / gaps.toFloat()) * PI / 180).toFloat() }
    val centre get() = arc.center

    /** Length in px. */
    val lengths = FloatArray(gaps + 1)

    /** 1: played, 0: still to come. The ray at the position is on its way from one to the other. */
    val played = FloatArray(gaps + 1)

    /** 0 where the white ray stands instead. */
    val there = FloatArray(gaps + 1)

    fun reach(loud: ((Float) -> Float)?, phase: Float, fraction: Float, swell: Float) {
        val here = fraction.coerceIn(0f, 1f) * gaps
        for (i in 0..gaps) {
            val f = i / gaps.toFloat()
            val away = i - here
            played[i] = (0.5f - away).coerceIn(0f, 1f)
            there[i] = (abs(away) - 0.6f).coerceIn(0f, 1f)
            var long = 0f
            if (loud != null) {
                // Neighbours differ, and each changes on its own; whole turns of [phase], so it never jumps.
                val own = 0.5f + 0.5f * sin(61 * f + 13 * phase) * cos(23 * f - 9 * phase)
                // Low around the place in the song, which has to stay easy to see.
                val calm = 1f - 0.75f * exp(-away * away / 18f)
                long = LONG * loud(f).pow(0.8f) * (0.4f + 0.6f * own) * calm * (1f - 0.6f * swell)
            }
            lengths[i] = (SHORT + long * (AHEAD + (1f - AHEAD) * played[i])) * density
        }
    }

    companion object {
        /** From one ray to the next, the shortest and what the loudest adds to it, in dp. */
        const val GAP = 6.4f
        const val SHORT = 6f
        const val LONG = 40f

        /** What is still to come reaches this much of it. */
        const val AHEAD = 0.5f
    }
}

/** Draws [beams] as one mesh whose colours fade to nothing at every edge: soft without any blur. */
@RequiresApi(Build.VERSION_CODES.Q)
private class RayPen(private val beams: Beams, private val density: Float) {
    private val rays = beams.gaps + 1
    private val points = FloatArray((rays * ROWS * COLUMNS + rays * SHEEN.size) * 2)
    private val colors = IntArray(points.size / 2)
    private val indices = ShortArray(rays * (ROWS - 1) * (COLUMNS - 1) * 6 + (rays - 1) * (SHEEN.size - 1) * 6)
    private val paint = Paint()

    init {
        var n = 0
        fun square(a: Int, b: Int) {
            for (i in intArrayOf(a, a + 1, b, a + 1, b + 1, b)) indices[n++] = i.toShort()
        }
        val sheen = rays * ROWS * COLUMNS
        for (i in 0 until rays - 1) for (r in 0 until SHEEN.size - 1) square(sheen + i * SHEEN.size + r, sheen + (i + 1) * SHEEN.size + r)
        for (i in 0 until rays) for (r in 0 until ROWS - 1) for (c in 0 until COLUMNS - 1) {
            val a = (i * ROWS + r) * COLUMNS + c
            square(a, a + COLUMNS)
        }
    }

    fun draw(scope: DrawScope, color: Color) {
        val halo = color.toArgb() and RGB
        val core = lerp(color, Color.White, 0.38f).toArgb() and RGB
        var v = 0
        fun put(i: Int, out: Float, side: Float, rgb: Int, alpha: Float) {
            val r = beams.radius + out
            points[2 * v] = beams.centre.x + r * beams.cosines[i] - side * beams.sines[i]
            points[2 * v + 1] = beams.centre.y + r * beams.sines[i] + side * beams.cosines[i]
            colors[v++] = rgb or ((alpha.coerceIn(0f, 1f) * 255f + 0.5f).toInt() shl 24)
        }
        for (i in 0 until rays) {
            val played = beams.played[i]
            val there = beams.there[i]
            val inner = mix(WHITE, core, played)
            val outer = mix(WHITE, halo, played)
            for (r in 0 until ROWS) {
                val bright = STRENGTH[r] * there
                // The light spreads a little on its way.
                val wide = 1f + 0.35f * REACH[r]
                val out = if (r == 0) -density else beams.lengths[i] * REACH[r]
                for (c in 0 until COLUMNS) {
                    val inside = c in 2..3
                    put(i, out, SIDE[c] * wide * density, if (inside) inner else outer, bright * if (inside) FAINT + (1f - FAINT) * played else EDGE[c] * played)
                }
            }
        }
        // The light under the cover itself, where the rays come from.
        for (i in 0 until rays) {
            val lit = beams.played[i] * (0.14f + 0.42f * (beams.lengths[i] / (Beams.LONG * density)).coerceAtMost(1f))
            val end = (minOf(i, rays - 1 - i) / 5f).coerceAtMost(1f)
            for (r in SHEEN.indices) put(i, (SHEEN[r] - RAY_GAP.value) * density, 0f, halo, lit * SHEEN_STRENGTH[r] * end)
        }
        scope.drawContext.canvas.nativeCanvas.drawVertices(android.graphics.Canvas.VertexMode.TRIANGLES, points.size, points, 0, null, 0, colors, 0, indices, 0, indices.size, paint)
    }

    /** Hundreds per frame: whole numbers, without a [Color] for each. */
    private fun mix(a: Int, b: Int, share: Float): Int {
        if (share <= 0f) return a
        if (share >= 1f) return b
        fun part(shift: Int): Int {
            val from = a shr shift and 0xFF
            return (from + ((b shr shift and 0xFF) - from) * share).toInt() shl shift
        }
        return part(16) or part(8) or part(0)
    }

    private companion object {
        const val RGB = 0xFFFFFF
        const val WHITE = 0xFFFFFF

        /** Along a ray: how far out, and how bright it still is there. The first row softens where it starts. */
        val REACH = floatArrayOf(0f, 0f, 0.35f, 0.65f, 0.85f, 1f)
        val STRENGTH = floatArrayOf(0f, 1f, 0.92f, 0.62f, 0.28f, 0f)
        val ROWS = REACH.size

        /** Across it, in dp: a glow, the bright middle, a glow. */
        val SIDE = floatArrayOf(-4.4f, -1.4f, -0.9f, 0.9f, 1.4f, 4.4f)
        val EDGE = floatArrayOf(0f, 0.42f, 0f, 0f, 0.42f, 0f)
        val COLUMNS = SIDE.size

        /** Strength of what is still to come. */
        const val FAINT = 0.28f

        /** The light along the cover: how far from it, in dp, and how strong. */
        val SHEEN = floatArrayOf(0f, 9f, 30f)
        val SHEEN_STRENGTH = floatArrayOf(1f, 0.42f, 0f)
    }
}

private fun DrawScope.lines(beams: Beams, color: Color) {
    for (i in 0..beams.gaps) {
        val out = Offset(beams.cosines[i], beams.sines[i])
        val from = beams.centre + out * beams.radius
        val to = from + out * beams.lengths[i]
        val shade = lerp(Color.White.copy(alpha = 0.28f), lerp(color, Color.White, 0.45f), beams.played[i])
        drawLine(shade.copy(alpha = shade.alpha * beams.there[i]), from, to, 2.dp.toPx(), StrokeCap.Round)
    }
}

/** The white ray: the place in the song. It grows a little under a finger. */
private fun DrawScope.place(arc: ArcTrack, fraction: Float, color: Color, swell: Float) {
    val angle = arc.angleAt(fraction) * PI / 180
    val out = Offset(cos(angle).toFloat(), sin(angle).toFloat())
    val half = (12f + 3f * swell).dp.toPx()
    val middle = arc.pointAt(fraction)
    fun ray(width: Float, color: Color) = drawLine(color, middle - out * half, middle + out * half, width.dp.toPx(), StrokeCap.Round)
    // Dark, then light around it: it stands apart from the rays beside it.
    ray(11f + 2f * swell, MyoonColors.Surface.copy(alpha = 0.22f))
    ray(9f + 2f * swell, color.copy(alpha = 0.32f))
    ray(4.5f + swell, Color.White)
}
