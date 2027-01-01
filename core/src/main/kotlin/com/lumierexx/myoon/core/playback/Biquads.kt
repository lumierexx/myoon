// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.playback

import kotlin.math.abs

/**
 * The bass shelf and the ten bands one after the other, for every channel: transposed direct form II. The memory is
 * `Double`, because the lowest bands would turn the rounding of a `Float` into noise. Not thread-safe; nothing here
 * allocates.
 */
internal class Biquads(sampleRate: Int, private val channels: Int) {
    private val filters = Filter.all(sampleRate)

    // What the filters are, what they are on their way to, and how far they move with every frame.
    private val c = DoubleArray(Filter.COUNT * Filter.SIZE)
    private val goal = DoubleArray(c.size)
    private val move = DoubleArray(c.size)
    private val moving = BooleanArray(Filter.COUNT)

    /** Frames since [arrive]. Counted instead of added up, so that the size of the buffers changes nothing. */
    private var moved = 0
    private val memory = DoubleArray(Filter.COUNT * channels * 2)

    /** Filters that are not left out, and those that are at 0 dB or on their way there. */
    private val on = BooleanArray(Filter.COUNT)
    private val flat = BooleanArray(Filter.COUNT) { true }

    init {
        for (i in filters.indices) filters[i].write(0.0, c, i * Filter.SIZE)
    }

    /**
     * Within [frames] the filter moves to [gainDb]; then [arrive] has to be called. Changed at once, its memory would
     * not fit the new formula and make it ring, which is heard as a buzz from the high bands.
     */
    fun glide(filter: Int, gainDb: Double, frames: Int) {
        if (!filters[filter].works) return
        flat[filter] = gainDb == 0.0
        if (!flat[filter]) on[filter] = true
        moving[filter] = true
        filters[filter].write(gainDb, goal, filter * Filter.SIZE)
        for (k in filter * Filter.SIZE until (filter + 1) * Filter.SIZE) move[k] = (goal[k] - c[k]) / frames
    }

    /** Every filter is exactly where it was going. */
    fun arrive() {
        moved = 0
        for (i in moving.indices) {
            if (!moving[i]) continue
            moving[i] = false
            goal.copyInto(c, i * Filter.SIZE, i * Filter.SIZE, (i + 1) * Filter.SIZE)
        }
    }

    /** The first [count] frames of [x], one array per channel, in place. */
    fun run(x: Array<FloatArray>, count: Int) {
        for (i in on.indices) {
            if (!on[i]) continue
            val at = i * Filter.SIZE
            for (ch in 0 until channels) {
                val m = (i * channels + ch) * 2
                if (moving[i]) runMoving(x[ch], count, at, m) else run(x[ch], count, at, m)
            }
        }
        moved += count
    }

    private fun runMoving(x: FloatArray, count: Int, at: Int, m: Int) {
        for (i in 0 until count) {
            val n = moved + i
            val v = x[i].toDouble()
            val y = (c[at] + n * move[at]) * v + memory[m]
            memory[m] = (c[at + 1] + n * move[at + 1]) * v - (c[at + 3] + n * move[at + 3]) * y + memory[m + 1]
            memory[m + 1] = (c[at + 2] + n * move[at + 2]) * v - (c[at + 4] + n * move[at + 4]) * y
            x[i] = y.toFloat()
        }
    }

    private fun run(x: FloatArray, count: Int, at: Int, m: Int) {
        val b0 = c[at]
        val b1 = c[at + 1]
        val b2 = c[at + 2]
        val a1 = c[at + 3]
        val a2 = c[at + 4]
        var s1 = memory[m]
        var s2 = memory[m + 1]
        for (n in 0 until count) {
            val v = x[n].toDouble()
            val y = b0 * v + s1
            s1 = b1 * v - a1 * y + s2
            s2 = b2 * v - a2 * y
            x[n] = y.toFloat()
        }
        memory[m] = s1
        memory[m + 1] = s2
    }

    /**
     * Leaves out the filters that are back at 0 dB, each once its memory has died away: cut off earlier it would click.
     * True when none is left and sound passes unchanged. To be called now and then.
     */
    fun settle(): Boolean {
        var none = true
        for (i in on.indices) {
            if (!on[i]) continue
            val from = i * channels * 2
            val to = from + channels * 2
            val over = flat[i] && !moving[i]
            // While a low band still rings, its memory is small for a moment each time the wave passes zero. Hence a limit
            // this low. For filters in use it is lower still: numbers only silence leads to, which slow some processors down.
            val limit = if (over) 1e-8 else 1e-30
            var quiet = true
            for (k in from until to) if (abs(memory[k]) >= limit) quiet = false
            if (quiet) {
                memory.fill(0.0, from, to)
                if (over) on[i] = false
            }
            if (on[i]) none = false
        }
        return none
    }

    /** Forgets the sound so far, not the gains. */
    fun clear() = memory.fill(0.0)
}
