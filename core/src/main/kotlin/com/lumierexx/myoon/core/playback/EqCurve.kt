// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.playback

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** The equalizer's ten points, an octave apart and the same on every phone. */
object EqCurve {
    val CENTERS_HZ: List<Float> = listOf(31.25f, 62.5f, 125f, 250f, 500f, 1_000f, 2_000f, 4_000f, 8_000f, 16_000f)

    /** A point goes this far up and down (mB). */
    const val LIMIT_MB = 1500

    /** The ten points (mB) as the screen shows them. */
    fun points(s: EqSettings): List<Int> = Eq.levels(s, CENTERS_HZ, -LIMIT_MB..LIMIT_MB)

    /**
     * Ten points that sound like [levelsMb] on a phone's own equalizer, whose bands lie at [centersHz] and go as far as
     * [range]. A missing level is 0. What the phone says is not trusted: a band that cannot be is left out.
     */
    fun fromDeviceBands(levelsMb: List<Int>, centersHz: List<Float>, range: IntRange): List<Int> {
        val db = DoubleArray(CENTERS_HZ.size)
        val c = DoubleArray(Filter.SIZE)
        centersHz.forEachIndexed { i, hz ->
            val filter = Filter(hz.toDouble(), DEVICE_Q, DEVICE_RATE)
            if (!filter.works || range.isEmpty()) return@forEachIndexed
            filter.write(levelsMb.getOrElse(i) { 0 }.coerceIn(range) / 100.0, c, 0)
            for (k in db.indices) db[k] += 10 * log10(Filter.power(c, 2 * PI * CENTERS_HZ[k] / DEVICE_RATE))
        }
        return db.map { (it.coerceIn(-LIMIT_MB / 100.0, LIMIT_MB / 100.0) * 10).roundToInt() * 10 }
    }

    /** Android's own equalizer, which most phones use. */
    private const val DEVICE_Q = 0.96
    private const val DEVICE_RATE = 48_000
}

/**
 * The formula of one filter: a bell around [hz], or with [shelf] everything below it. From the Audio EQ Cookbook by
 * Robert Bristow-Johnson. One that lies too close to the end of what [sampleRate] can hold does not work ([works]).
 */
internal class Filter(hz: Double, q: Double, sampleRate: Int, private val shelf: Boolean = false) {
    val works = hz > 0 && hz <= SoundPlan.TOP * sampleRate
    private val cos = cos(2 * PI * hz / sampleRate)
    private val alpha = sin(2 * PI * hz / sampleRate) / (2 * q)

    /** Its b0, b1, b2, a1 and a2 for [gainDb], from [at] on. At 0 dB b and a are exactly the same. */
    fun write(gainDb: Double, into: DoubleArray, at: Int) {
        val a = 10.0.pow(gainDb / 40)
        if (shelf) {
            val r = 2 * sqrt(a) * alpha
            val a0 = (a + 1) + (a - 1) * cos + r
            into[at] = a * ((a + 1) - (a - 1) * cos + r) / a0
            into[at + 1] = 2 * a * ((a - 1) - (a + 1) * cos) / a0
            into[at + 2] = a * ((a + 1) - (a - 1) * cos - r) / a0
            into[at + 3] = -2 * ((a - 1) + (a + 1) * cos) / a0
            into[at + 4] = ((a + 1) + (a - 1) * cos - r) / a0
        } else {
            val a0 = 1 + alpha / a
            into[at] = (1 + alpha * a) / a0
            into[at + 1] = -2 * cos / a0
            into[at + 2] = (1 - alpha * a) / a0
            into[at + 3] = -2 * cos / a0
            into[at + 4] = (1 - alpha / a) / a0
        }
    }

    companion object {
        const val SIZE = 5

        /** The bass shelf and then the bands of [EqCurve]. */
        const val COUNT = 11
        private const val BASS_HZ = 95.0
        private const val BASS_Q = 0.7071
        private const val BAND_Q = 0.9

        fun all(sampleRate: Int): List<Filter> =
            listOf(Filter(BASS_HZ, BASS_Q, sampleRate, shelf = true)) + EqCurve.CENTERS_HZ.map { Filter(it.toDouble(), BAND_Q, sampleRate) }

        /** How much stronger (as power) a tone gets in all filters of [c] together. [angle] is 2π × its frequency / the sample rate. */
        fun power(c: DoubleArray, angle: Double): Double {
            val cos1 = cos(angle)
            val sin1 = sin(angle)
            val cos2 = cos(2 * angle)
            val sin2 = sin(2 * angle)
            var power = 1.0
            for (i in c.indices step SIZE) {
                val upRe = c[i] + c[i + 1] * cos1 + c[i + 2] * cos2
                val upIm = c[i + 1] * sin1 + c[i + 2] * sin2
                val downRe = 1 + c[i + 3] * cos1 + c[i + 4] * cos2
                val downIm = c[i + 3] * sin1 + c[i + 4] * sin2
                power *= (upRe * upRe + upIm * upIm) / (downRe * downRe + downIm * downIm)
            }
            return power
        }
    }
}

/**
 * Everything [SoundChain] needs to know about the equalizer, worked out once for one sample rate. Nothing in it ever
 * changes, so any thread may use it.
 */
class SoundPlan private constructor(
    val sampleRate: Int,
    /** What each filter of [Filter.all] does, in dB. Neighbours help each other, so this is not what the points say. */
    private val gains: DoubleArray,
    /** The song is turned down by this before anything is raised: 0 or less. */
    val preampDb: Float,
) {
    private val filters = DoubleArray(Filter.COUNT * Filter.SIZE)

    /** Nothing to do: the song can pass as it is. */
    val idle = preampDb == 0f && gains.all { it == 0.0 }

    init {
        Filter.all(sampleRate).forEachIndexed { i, filter ->
            if (filter.works) filter.write(gains[i], filters, i * Filter.SIZE) else filters[i * Filter.SIZE] = 1.0
        }
    }

    /** What equalizer and bass do to a tone of [hz], without the preamp. */
    fun responseDb(hz: Float): Float {
        // Nothing above half the sample rate can be in the song.
        val angle = 2 * PI * hz.coerceIn(0f, sampleRate / 2f) / sampleRate.coerceAtLeast(1)
        return (10 * log10(Filter.power(filters, angle))).toFloat()
    }

    internal fun gainDb(filter: Int): Double = gains[filter]

    companion object {
        /** Filters and the preamp stay below this part of the sample rate. */
        internal const val TOP = 0.45
        private const val BASS_DB = 9.0

        /** With [compare] the curve and the bass are gone but the song stays as loud as the plan makes it. */
        fun of(s: EqSettings, sampleRate: Int, compare: Boolean = false): SoundPlan {
            val gains = DoubleArray(Filter.COUNT)
            if (s.enabled) {
                val filters = Filter.all(sampleRate)
                solve(EqCurve.points(s).map { it / 100.0 }, filters, sampleRate).copyInto(gains, 1)
                if (filters[0].works) gains[0] = BASS_DB * s.bass.coerceIn(0, 1000) / 1000
            }
            val preampDb = 0f - highest(SoundPlan(sampleRate, gains, 0f)).coerceAtLeast(0f)
            return SoundPlan(sampleRate, if (compare) DoubleArray(Filter.COUNT) else gains, preampDb)
        }

        /**
         * The highest place of the whole curve, looked for in steps of 1/24 octave from 20 Hz to 20 kHz and at the
         * points: between two low ones a high one is a peak so narrow that the steps can miss 0.2 dB of it.
         */
        private fun highest(plan: SoundPlan): Float =
            ((0..240).map { 20 * 2f.pow(it / 24f) } + EqCurve.CENTERS_HZ).filter { it <= TOP * plan.sampleRate }
                .maxOfOrNull(plan::responseDb) ?: 0f

        /**
         * Gains for the bands with which the curve really passes through [points] (dB). In dB a filter grows almost in
         * step with its gain, so a few rounds of straight equations get there. Four are enough for ±15 dB.
         */
        private fun solve(points: List<Double>, filters: List<Filter>, sampleRate: Int): DoubleArray {
            val gains = DoubleArray(points.size)
            val n = points.indices.count { filters[it + 1].works }
            if (points.take(n).all { it == 0.0 }) return gains
            for (i in 0 until n) gains[i] = points[i]
            val c = DoubleArray(Filter.SIZE)
            repeat(4) {
                // A row for every point, a column for every band, and the points themselves at the end.
                val m = Array(n) { DoubleArray(n + 1) }
                for (j in 0 until n) {
                    val gain = if (abs(gains[j]) < 1) 1.0 else gains[j]
                    filters[j + 1].write(gain, c, 0)
                    for (i in 0 until n) m[i][j] = 10 * log10(Filter.power(c, 2 * PI * EqCurve.CENTERS_HZ[i] / sampleRate)) / gain
                }
                for (i in 0 until n) m[i][n] = points[i]
                eliminate(m)
                for (i in 0 until n) gains[i] = m[i][n]
            }
            return gains
        }

        /** Leaves the solution of the equations [m] in their last column. */
        private fun eliminate(m: Array<DoubleArray>) {
            for (k in m.indices) {
                val best = (k until m.size).maxBy { abs(m[it][k]) }
                m[k] = m[best].also { m[best] = m[k] }
                for (i in m.indices) {
                    if (i == k) continue
                    val f = m[i][k] / m[k][k]
                    for (j in k..m.size) m[i][j] -= f * m[k][j]
                }
            }
            for (k in m.indices) m[k][m.size] /= m[k][k]
        }
    }
}
