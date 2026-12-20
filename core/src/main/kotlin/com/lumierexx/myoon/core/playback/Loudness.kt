// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.playback

import kotlin.math.pow

/**
 * Volume normalization. YouTube reports, per song, how many dB it is above (positive) or
 * below (negative) its reference loudness. Myōon moves every song towards that reference:
 * loud songs are turned down, quiet ones up a little. Turning down only lowers the
 * player's volume; turning up goes through Android's loudness enhancer, whose limiter
 * keeps the result from clipping, and is capped at [MAX_BOOST_DB].
 *
 * A song without loudness data (or with normalization off) keeps its own level.
 */
object Loudness {
    const val MAX_CUT_DB = 12f
    const val MAX_BOOST_DB = 4f

    /** Gain in dB for one song. */
    fun gainDb(loudnessDb: Float?, enabled: Boolean): Float {
        if (!enabled || loudnessDb == null || loudnessDb.isNaN()) return 0f
        return (-loudnessDb).coerceIn(-MAX_CUT_DB, MAX_BOOST_DB)
    }

    /** How a total gain is applied: a player volume (0..1) and an enhancer gain in millibels (≥ 0). */
    data class Split(val volume: Float, val boostMb: Int)

    /**
     * [gainDb] of the song minus [headroomDb] (kept free for equalizer bands that are raised),
     * split into a volume cut or an enhancer boost.
     */
    fun split(gainDb: Float, headroomDb: Float = 0f): Split {
        val total = gainDb - headroomDb.coerceAtLeast(0f)
        return if (total <= 0f) Split(10f.pow(total / 20f).coerceIn(0f, 1f), 0)
        else Split(1f, (total * 100).toInt())
    }
}
