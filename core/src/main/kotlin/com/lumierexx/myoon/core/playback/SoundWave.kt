// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.playback

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.sin

/**
 * Splits the sound into [BANDS] from deep to bright, one-pole filters only. Runs on the audio
 * thread, and only while a screen is looking, so it costs nothing otherwise. Allocates nothing.
 */
class Bands {
    private val keep = FloatArray(BANDS - 1)
    private val low = FloatArray(BANDS - 1)
    private val energy = FloatArray(BANDS)

    fun configure(sampleRate: Int) {
        for (i in keep.indices) keep[i] = (1 - exp(-2 * PI * EDGES_HZ[i] / sampleRate.coerceAtLeast(1))).toFloat()
        reset()
    }

    fun reset() {
        low.fill(0f)
        energy.fill(0f)
    }

    fun sample(x: Float) {
        var below = 0f
        for (i in keep.indices) {
            val l = low[i] + keep[i] * (x - low[i])
            low[i] = l
            val band = l - below
            energy[i] += band * band
            below = l
        }
        val top = x - below
        energy[BANDS - 1] += top * top
    }

    /** Level (0..1) of each band over the last [frames] samples, written to [out]; starts the next window. */
    fun take(frames: Int, out: FloatArray) {
        for (i in energy.indices) {
            out[i] = level(energy[i] / frames, i)
            energy[i] = 0f
        }
    }

    companion object {
        const val BANDS = 6

        /** Where one band ends and the next begins. */
        private val EDGES_HZ = doubleArrayOf(110.0, 280.0, 700.0, 1_800.0, 4_500.0)

        /** Loudest usual level of each band in a loud song (dB): music has less and less energy towards the top. */
        private val FULL_DB = floatArrayOf(-11f, -15f, -18f, -20f, -23f, -25f)

        /** This far below that nothing moves. */
        private const val RANGE_DB = 30f

        /** Absolute, not measured against the song: a soft song moves gently, a loud one is alive. */
        fun level(meanSquare: Float, band: Int): Float {
            if (meanSquare < 1e-9f) return 0f
            return ((10 * log10(meanSquare) - FULL_DB[band] + RANGE_DB) / RANGE_DB).coerceIn(0f, 1f)
        }
    }
}

/**
 * The light along the seek bar as it follows the sound: it swells quickly, sinks slowly, and sways
 * a little so that it seems to breathe. [heights] are [POINTS] places from one end to the other,
 * 0 (a thin line) to 1: the bass lifts the middle, brighter sounds the sides. In silence it lies
 * still. Pure and without a clock of its own; [advance] once per frame.
 */
class SoundWave {
    val heights = FloatArray(POINTS)

    private val swell = FloatArray(Bands.BANDS)
    private var sway = 0.0
    private var gain = 0f

    /** Angle of the slow swaying, 0 to 2 pi; it only goes on while [advance] is called. */
    val phase: Float get() = sway.toFloat()

    /** Nothing left to see: the drawing can stop. */
    val still: Boolean get() = gain == 0f

    /** [levels] of [Bands] sounding now. [on]: the song plays; off, everything sinks to nothing within [SETTLE_S]. */
    fun advance(levels: FloatArray, seconds: Float, on: Boolean) {
        val dt = seconds.coerceIn(0f, 0.1f)
        gain = if (on) (gain + dt / RISE_S).coerceAtMost(1f) else (gain - dt / SETTLE_S).coerceAtLeast(0f)
        // While it sinks after a pause, the shape keeps what it had.
        if (on) for (i in swell.indices) {
            val to = levels[i]
            swell[i] += (to - swell[i]) * (1 - exp(-dt / if (to > swell[i]) ATTACK_S else RELEASE_S))
        }
        sway = (sway + dt * SWAY_PER_S) % (2 * PI)
        val fade = gain * gain * (3 - 2 * gain)
        for (p in 0 until POINTS) {
            val x = p / (POINTS - 1f)
            // 0 in the middle, 1 at the ends; the swaying shifts it, so both sides are never quite the same.
            val out = abs(2 * x - 1 + 0.10f * sin(sway + 2.6 * x).toFloat()).coerceAtMost(1f)
            val at = out * (Bands.BANDS - 1)
            val i = at.toInt().coerceAtMost(Bands.BANDS - 2)
            val part = (at - i).let { it * it * (3 - 2 * it) }
            val level = swell[i] + (swell[i + 1] - swell[i]) * part
            // Rounded at the ends, where the line stops.
            val end = sin(PI * x).toFloat().coerceAtLeast(0f)
            val breath = 0.88f + 0.12f * cos(2 * sway + 7.0 * x).toFloat()
            heights[p] = level * level * breath * fade * (end * (2 - end))
        }
    }

    companion object {
        const val POINTS = 25
        internal const val ATTACK_S = 0.07f
        internal const val RELEASE_S = 0.42f
        internal const val RISE_S = 0.5f
        const val SETTLE_S = 0.6f
        private const val SWAY_PER_S = 0.55
    }
}
