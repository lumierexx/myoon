// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.playback

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.sin

/** Sound energy on the equalizer's frequency axis, from bass on the left to treble on the right. */
class EqualizerLight {
    val heights = FloatArray(POINTS)
    private val levels = FloatArray(Bands.BANDS)
    private val positions = floatArrayOf(60f, 175f, 440f, 1120f, 2850f, 8500f)
        .map { (log2(it / EqCurve.CENTERS_HZ.first()) + 0.5f) / 10f }
    private val edge = FloatArray(POINTS) { sin(PI * it / (POINTS - 1)).toFloat().coerceAtLeast(0f) }
        .apply { this[lastIndex] = 0f }
    private var gain = 0f
    val still: Boolean get() = gain == 0f

    /** Compensation per measured band, in units of the 30 dB display range. */
    fun advance(input: FloatArray, compensation: FloatArray, seconds: Float, playing: Boolean) {
        val dt = seconds.coerceIn(0f, 0.1f)
        gain = if (playing) (gain + dt / SoundWave.RISE_S).coerceAtMost(1f)
        else (gain - dt / SoundWave.SETTLE_S).coerceAtLeast(0f)
        if (playing) levels.indices.forEach { i ->
            val level = input[i]
            val target = if (level > 0f) (level + compensation[i]).coerceIn(0f, 1f) else 0f
            val time = if (target > levels[i]) SoundWave.ATTACK_S else SoundWave.RELEASE_S
            levels[i] += (target - levels[i]) * (1 - exp(-dt / time))
        }
        var band = 0
        for (point in heights.indices) {
            val x = point / heights.lastIndex.toFloat()
            while (band < positions.lastIndex - 1 && x > positions[band + 1]) band++
            val fraction = ((x - positions[band]) / (positions[band + 1] - positions[band])).coerceIn(0f, 1f)
            val level = levels[band] + (levels[band + 1] - levels[band]) * smooth(fraction)
            heights[point] = level * level * smooth(gain) * edge[point] * (2 - edge[point])
        }
    }

    private fun smooth(x: Float) = x * x * (3 - 2 * x)

    companion object {
        const val POINTS = 101

        fun frequencyAt(fraction: Float): Float = EqCurve.CENTERS_HZ.first() * 2f.pow(fraction * 10f - 0.5f)

        fun compensation(plan: SoundPlan): FloatArray =
            floatArrayOf(60f, 175f, 440f, 1120f, 2850f, 8500f).apply {
                for (i in indices) this[i] = plan.responseDb(this[i]) / 30f
            }
    }
}
