// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.playback

import kotlin.math.ln

/** Equalizer presets. [key] is what is stored. */
enum class EqPreset(val key: String) {
    Normal("normal"), Bass("bass"), Vocal("vocal"), Rock("rock"), Pop("pop"), Custom("custom");

    companion object {
        fun of(key: String?): EqPreset = entries.firstOrNull { it.key == key } ?: Normal
    }
}

/** Stored equalizer settings: band levels of the custom preset in millibels, bass boost 0..1000. */
data class EqSettings(
    val enabled: Boolean = false,
    val preset: EqPreset = EqPreset.Normal,
    val custom: List<Int> = emptyList(),
    val bass: Int = 0,
)

object Eq {
    /** Preset curves as (Hz, dB) points; device bands take the value at their centre. */
    private val curves = mapOf(
        EqPreset.Normal to listOf(60f to 0f, 14_000f to 0f),
        EqPreset.Bass to listOf(60f to 6f, 150f to 4f, 400f to 1f, 1_000f to 0f, 14_000f to 0f),
        EqPreset.Vocal to listOf(60f to -2f, 250f to -1f, 1_000f to 3f, 3_000f to 4f, 8_000f to 2f, 14_000f to 0f),
        EqPreset.Rock to listOf(60f to 4f, 250f to 2f, 1_000f to -1f, 3_000f to 2f, 8_000f to 3f, 14_000f to 4f),
        EqPreset.Pop to listOf(60f to -1f, 250f to 2f, 1_000f to 4f, 3_000f to 2f, 8_000f to 0f, 14_000f to -1f),
    )

    /** Band levels (mB) for [settings] on bands centred at [centersHz], limited to [range]. */
    fun levels(settings: EqSettings, centersHz: List<Float>, range: IntRange): List<Int> {
        val raw = if (settings.preset == EqPreset.Custom) {
            centersHz.indices.map { settings.custom.getOrElse(it) { 0 } }
        } else {
            val points = curves.getValue(settings.preset)
            centersHz.map { (at(points, it) * 100).toInt() }
        }
        return raw.map { it.coerceIn(range.first, range.last) }
    }

    /** dB the output is turned down by so raised bands and bass boost do not clip. */
    fun headroomDb(settings: EqSettings, levelsMb: List<Int>): Float {
        if (!settings.enabled) return 0f
        val bands = (levelsMb.maxOrNull() ?: 0).coerceAtLeast(0) / 100f
        return bands + settings.bass.coerceIn(0, 1000) / 1000f * MAX_BASS_HEADROOM_DB
    }

    /** Custom levels as stored ("300,-150,0"). */
    fun encode(levels: List<Int>): String = levels.joinToString(",")

    fun decode(s: String?): List<Int> = s?.split(',')?.mapNotNull { it.trim().toIntOrNull() }.orEmpty()

    private const val MAX_BASS_HEADROOM_DB = 4f

    private fun at(points: List<Pair<Float, Float>>, hz: Float): Float {
        if (hz <= points.first().first) return points.first().second
        if (hz >= points.last().first) return points.last().second
        val i = points.indexOfFirst { it.first >= hz }
        val (f0, g0) = points[i - 1]
        val (f1, g1) = points[i]
        val t = (ln(hz) - ln(f0)) / (ln(f1) - ln(f0))
        return g0 + (g1 - g0) * t
    }
}
