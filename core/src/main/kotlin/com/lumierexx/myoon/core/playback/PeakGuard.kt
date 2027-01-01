// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.playback

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min

/**
 * Keeps peaks below [LIMIT] without cutting them off. Sound leaves [DELAY] frames after it came in, so the volume is
 * already down when a peak arrives, and comes back slowly after it. All channels get the same volume.
 *
 * Every frame needs a gain. The volume follows the smallest need of the last [DELAY] frames and is then averaged over as
 * many, which makes it smooth. Each value in that average has seen the frame that leaves, so none is above its need:
 * no peak can pass the limit. Not thread-safe; nothing here allocates.
 */
internal class PeakGuard(sampleRate: Int, private val channels: Int) {
    private val delay = Array(channels) { FloatArray(DELAY) }
    private var at = 0

    /** Frames that came in and have not left yet. */
    var held = 0
        private set

    // The needs that may still be the smallest: each is smaller than all after it.
    private val needs = DoubleArray(WINDOW)
    private val needFrames = LongArray(WINDOW)
    private var first = 0
    private var waiting = 0
    private var frame = 0L

    private val levels = DoubleArray(WINDOW) { 1.0 }
    private var levelAt = 0
    private var sum = WINDOW.toDouble()
    private var level = 1.0

    /** How many of the last levels were 1, counted to [WINDOW]. */
    private var full = WINDOW

    private val release = 1 - exp(-1 / (RELEASE_S * sampleRate))
    private val calmFrames = CALM_S * sampleRate
    private var rise = 0.0

    /** What comes out is what came in. */
    val still: Boolean get() = full == WINDOW

    /**
     * What comes in is the song itself, which cannot be too loud. Many songs reach past [LIMIT] all the time and would
     * never be let go otherwise. The volume then goes straight back to full.
     */
    var calm = false
        set(value) {
            if (value && !field) rise = (1 - level) / calmFrames
            field = value
        }

    /** Takes the first [count] frames of [x], one array per channel, and puts those that leave in their place. Returns how many. */
    fun run(x: Array<FloatArray>, count: Int): Int {
        var out = 0
        for (n in 0 until count) {
            var peak = 0f
            for (ch in 0 until channels) peak = maxOf(peak, abs(x[ch][n]))
            val gain = next(if (calm || peak <= LIMIT) 1.0 else LIMIT / peak)
            for (ch in 0 until channels) {
                val leaves = delay[ch][at]
                delay[ch][at] = x[ch][n]
                if (held == DELAY) x[ch][out] = (leaves * gain).toFloat()
            }
            if (held == DELAY) out++ else held++
            at = (at + 1) % DELAY
        }
        return out
    }

    /** Puts the frames still held into [x], as if silence followed. Returns how many. */
    fun drain(x: Array<FloatArray>): Int {
        val count = held
        if (count == 0) return 0
        repeat(DELAY - count) { next(1.0) }
        for (n in 0 until count) {
            val gain = next(1.0)
            val from = (at + DELAY - count + n) % DELAY
            for (ch in 0 until channels) x[ch][n] = (delay[ch][from] * gain).toFloat()
        }
        held = 0
        return count
    }

    fun dropHeld() {
        held = 0
    }

    fun clear() {
        held = 0
        waiting = 0
        levels.fill(1.0)
        sum = WINDOW.toDouble()
        level = 1.0
        full = WINDOW
        calm = false
    }

    /** The volume for the frame that came in [DELAY] frames before this one, which needs [need]. */
    private fun next(need: Double): Double {
        if (need == 1.0 && still) return 1.0
        while (waiting > 0 && needs[(first + waiting - 1) % WINDOW] >= need) waiting--
        if (waiting > 0 && needFrames[first] < frame - DELAY) {
            first = (first + 1) % WINDOW
            waiting--
        }
        val last = (first + waiting++) % WINDOW
        needs[last] = need
        needFrames[last] = frame++

        val up = if (calm) level + rise else level + (1 - level) * release
        level = min(needs[first], if (up > 0.99999) 1.0 else up)
        sum += level - levels[levelAt]
        levels[levelAt] = level
        levelAt = (levelAt + 1) % WINDOW
        full = if (level == 1.0) full + 1 else 0
        if (!still) return sum / WINDOW
        // Exactly, without what rounding has left in the sum.
        sum = WINDOW.toDouble()
        return 1.0
    }

    companion object {
        /** Frames. */
        const val DELAY = 64

        /** −0.13 dB. */
        const val LIMIT = 0.985
        private const val WINDOW = DELAY + 1
        private const val RELEASE_S = 0.150
        private const val CALM_S = 0.030
    }
}
