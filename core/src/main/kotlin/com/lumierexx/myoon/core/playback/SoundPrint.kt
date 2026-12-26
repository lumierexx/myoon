// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.playback

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * How loud a song is over time, one value per [STEP_MS]: what the seek bar draws. It holds no
 * sound, only two numbers per second, and is noted down while the song plays ([Writer]).
 */
class SoundPrint(private val levels: ByteArray) {
    val steps: Int get() = levels.size

    /** Loudness of step [i] in dB below full scale; NaN where the song was never played. */
    fun db(i: Int): Float {
        val v = levels.getOrElse(i) { 0 }.toInt() and 0xFF
        return if (v == 0) Float.NaN else FLOOR_DB + (v - 1) * STEP_DB
    }

    /** Steps with a value. */
    fun known(): Int = levels.count { it != 0.toByte() }

    fun toBytes(): ByteArray = levels.copyOf()

    /**
     * Measures the loudness of each step while the sound goes by. A step counts once at least
     * half of it was heard. Not thread-safe; allocates nothing.
     */
    class Meter(private val onStep: Listener) {
        fun interface Listener {
            fun onStep(step: Int, level: Byte)
        }

        private var step = -1
        private var energy = 0.0
        private var heardUs = 0L

        /** A stretch of the song starting at [timeUs]. */
        fun add(timeUs: Long, durationUs: Long, meanSquare: Float) {
            if (timeUs < 0 || durationUs <= 0) return
            val at = (timeUs / STEP_US).coerceAtMost(MAX_STEPS.toLong()).toInt()
            if (at != step) close()
            step = at
            energy += meanSquare.toDouble() * durationUs
            heardUs += durationUs
        }

        /** The sound stops here (song change, seek, pause): reports the step so far. */
        fun close() {
            val i = step
            val us = heardUs
            val mean = if (us > 0) energy / us else 0.0
            step = -1
            energy = 0.0
            heardUs = 0
            if (i in 0 until MAX_STEPS && us * 2 >= STEP_US) onStep.onStep(i, encode(mean))
        }
    }

    /** Puts a song's print together from its steps, in the order they are played, seeks included. Not thread-safe. */
    class Writer {
        private var levels = ByteArray(0)
        private var news = false
        private val meter = Meter { step, level -> news = put(step, level) }

        /**
         * Step [i] sounds like this. True when that is news; a song heard again is known already
         * and needs no drawing or saving.
         */
        fun put(i: Int, level: Byte): Boolean {
            if (i >= levels.size) levels = levels.copyOf(i + 1)
            val new = levels[i] == 0.toByte() || abs((level.toInt() and 0xFF) - (levels[i].toInt() and 0xFF)) > SAME
            if (new) levels[i] = level
            return new
        }

        /** Measures and puts in one go: a stretch of the song starting at [timeUs]. True when that finished a step and it was news. */
        fun add(timeUs: Long, durationUs: Long, meanSquare: Float): Boolean {
            news = false
            meter.add(timeUs, durationUs, meanSquare)
            return news
        }

        fun close(): Boolean {
            news = false
            meter.close()
            return news
        }

        /** Fills what was not heard this time with what [stored] knows from before. */
        fun fillFrom(stored: SoundPrint) {
            if (stored.levels.size > levels.size) levels = levels.copyOf(stored.levels.size)
            stored.levels.forEachIndexed { i, v -> if (levels[i] == 0.toByte()) levels[i] = v }
        }

        fun snapshot(): SoundPrint = SoundPrint(levels.copyOf())
    }

    companion object {
        const val STEP_MS = 500L
        private const val STEP_US = STEP_MS * 1000

        /** Four hours; what comes after stays unknown. */
        private const val MAX_STEPS = 4 * 60 * 60 * 2
        private const val FLOOR_DB = -60f
        private const val STEP_DB = 60f / 254

        /** Stored values this close (one decibel) are the same sound, cut at slightly other places. */
        private const val SAME = 4

        private fun encode(meanSquare: Double): Byte {
            val db = 10 * log10(meanSquare.coerceAtLeast(1e-9))
            return (1 + ((db - FLOOR_DB) / STEP_DB).roundToInt().coerceIn(0, 254)).toByte()
        }
    }
}

/**
 * Turns a [SoundPrint] into the outline of the seek bar. Every song gets its own scale: most are
 * squeezed to nearly one level and would be a solid block on a fixed one, others range from a
 * whisper to a wall of sound.
 */
object SoundShape {
    /**
     * Loudness at [count] evenly spread places of a song of [durationMs]; NaN where it was never
     * played. Half average, half loudest moment, so single beats still show in a long song.
     */
    fun points(print: SoundPrint, durationMs: Long, count: Int): FloatArray {
        if (durationMs <= 0) return FloatArray(count) { Float.NaN }
        val steps = durationMs.toDouble() / SoundPrint.STEP_MS
        return FloatArray(count) { i ->
            val from = (i * steps / count).toInt()
            val to = ((i + 1) * steps / count).toInt().coerceAtLeast(from + 1)
            var sum = 0f
            var max = Float.NEGATIVE_INFINITY
            var n = 0
            for (s in from until to) {
                val db = print.db(s)
                if (db.isNaN()) continue
                sum += db
                if (db > max) max = db
                n++
            }
            if (n == 0) Float.NaN else (sum / n + max) / 2
        }
    }

    /**
     * What is drawn at [count] places: 0 (a thin line) to 1 (the loudest), NaN where it was never
     * played.
     *
     * Going down from the loudest place, each one is drawn lower than the one before by its equal
     * share, so verse and chorus both get room. But a step is never steeper than [STEEPEST] (tiny
     * differences do not become hills), and what it leaves over goes to the next real gap.
     */
    fun heights(print: SoundPrint, durationMs: Long, count: Int): FloatArray {
        val points = points(print, durationMs, count)
        val loudest = points.filterNot(Float::isNaN).maxOrNull() ?: return points
        for (i in points.indices) if (points[i] < loudest - DEEPEST_DB) points[i] = loudest - DEEPEST_DB
        // Slightly smoothed, with single beats and phrases standing out from what surrounds them.
        val levels = FloatArray(count) { i ->
            val own = points[i]
            own + SMOOTHING * (around(points, i, 1) - own) + EMPHASIS * (own - around(points, i, 3)).coerceIn(-3f, 3f)
        }
        val order = levels.indices.filterNot { levels[it].isNaN() }.sortedByDescending { levels[it] }

        val down = FloatArray(count) { Float.NaN }
        // With only the first part known, a soft intro must not be drawn as the loudest part:
        // until more is heard, something louder is expected to come.
        val sure = ((order.size.toFloat() / count - FIRST_PART) / FIRST_PART).coerceIn(0f, 1f)
        var depth = (USUAL_TOP_DB - levels[order[0]]).coerceAtLeast(0f) / USUAL_RANGE_DB * (1 - sure)
        var above = levels[order[0]]
        var room = 0f
        for (i in order) {
            val gap = above - levels[i]
            val step = room.coerceAtLeast(gap * FLATTEST).coerceAtMost(gap * STEEPEST)
            room = (room - step).coerceAtLeast(0f) + 1f / order.size
            depth += step
            down[i] = depth
            above = levels[i]
        }
        // The softest few (silence before and after the song) take no room from the rest.
        val bottom = down[order[((order.size - 1) * 0.93f).toInt()]].coerceAtLeast(1f)
        return FloatArray(count) { (1 - down[it] / bottom).coerceAtLeast(0f).pow(CONTRAST) }
    }

    /** Average of the known places up to [reach] away from [i]. */
    private fun around(points: FloatArray, i: Int, reach: Int): Float {
        var sum = 0f
        var n = 0
        for (j in maxOf(0, i - reach)..minOf(points.lastIndex, i + reach)) if (!points[j].isNaN()) {
            sum += points[j]
            n++
        }
        return sum / n
    }

    /** Softer than this below the loudest place counts as silent. */
    private const val DEEPEST_DB = 24f
    private const val SMOOTHING = 0.3f
    private const val EMPHASIS = 0.8f

    /** Share of the height per dB: at most and at least. */
    private const val STEEPEST = 1 / 4f
    private const val FLATTEST = 1 / 40f
    private const val CONTRAST = 1.5f

    /** Up to this share of the song something louder is expected, from twice as much no longer. */
    private const val FIRST_PART = 0.35f
    private const val USUAL_TOP_DB = -11f
    private const val USUAL_RANGE_DB = 20f
}
