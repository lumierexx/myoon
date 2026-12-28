// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * A piece of a circle that stands for a whole song: from [startDeg] over [sweepDeg] degrees
 * (0 points right, clockwise is positive, as in Canvas). A shallow arc and a full ring are the
 * same thing here. Pure geometry, tested on the laptop.
 */
internal data class ArcTrack(val center: Offset, val radius: Float, val startDeg: Float, val sweepDeg: Float) {
    private val closed get() = abs(sweepDeg) >= 360f

    fun angleAt(fraction: Float): Float = startDeg + sweepDeg * fraction.coerceIn(0f, 1f)

    fun pointAt(fraction: Float): Offset {
        val a = angleAt(fraction) / DEG
        return Offset(center.x + radius * cos(a), center.y + radius * sin(a))
    }

    /** How far [p] is from the track, past its ends too. */
    fun distance(p: Offset): Float {
        val turned = turned(p)
        val onTrack = turned <= abs(sweepDeg)
        if (closed || onTrack) return abs(hypot(p.x - center.x, p.y - center.y) - radius)
        return minOf((p - pointAt(0f)).getDistance(), (p - pointAt(1f)).getDistance())
    }

    /** The place on the track nearest to the direction of [p]; past an end it is that end. */
    fun fraction(p: Offset): Float {
        val sweep = abs(sweepDeg)
        if (sweep == 0f || radius <= 0f) return 0f
        val turned = turned(p)
        if (turned <= sweep) return turned / sweep
        // In the gap: whichever end is closer.
        return if (turned - sweep < 360f - turned) 1f else 0f
    }

    /** [fraction] for a finger that was at [last]: on a ring it stops at the ends instead of jumping over them. */
    fun follow(last: Float, p: Offset): Float {
        val f = fraction(p)
        return if (abs(f - last) <= 0.5f) f else if (last > 0.5f) 1f else 0f
    }

    /** True when a finger moving by [move] from [from] goes along the track rather than across it. */
    fun isAlong(from: Offset, move: Offset): Boolean {
        val out = from - center
        val r = out.getDistance()
        if (r == 0f) return false
        val across = abs(move.x * out.x + move.y * out.y) / r
        val along = abs(move.x * out.y - move.y * out.x) / r
        return along > across
    }

    /** Degrees from the start to the direction of [p], the way the song runs, 0..360. */
    private fun turned(p: Offset): Float {
        val angle = atan2(p.y - center.y, p.x - center.x) * DEG
        val d = (if (sweepDeg >= 0) angle - startDeg else startDeg - angle) % 360f
        return if (d < 0) d + 360f else d
    }

    companion object {
        private const val DEG = (180 / PI).toFloat()

        /** The bottom of a circle with its lowest point at ([middle], [bottom]), left to right, [halfWidth] to each side. */
        fun bowl(middle: Float, bottom: Float, radius: Float, halfWidth: Float): ArcTrack {
            val tilt = asin((halfWidth / radius).coerceIn(0f, 1f)) * DEG
            return ArcTrack(Offset(middle, bottom - radius), radius, 90f + tilt, -2 * tilt)
        }

        /** The part of a circle below its [center] that lies between [left] and [right], left to right. */
        fun under(center: Offset, radius: Float, left: Float, right: Float): ArcTrack {
            fun angle(x: Float) = acos(((x - center.x) / radius).coerceIn(-1f, 1f)) * DEG
            return ArcTrack(center, radius, angle(left), angle(right) - angle(left))
        }

        /** A whole circle, from the top and clockwise. */
        fun ring(center: Offset, radius: Float) = ArcTrack(center, radius, -90f, 360f)
    }
}
