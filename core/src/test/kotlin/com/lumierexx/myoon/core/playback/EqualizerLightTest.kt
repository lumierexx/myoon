// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.playback

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

class EqualizerLightTest {
    @Test
    fun bassLiftsTheLeftAndFadesAfterPlaybackPauses() {
        val light = EqualizerLight()
        val levels = FloatArray(Bands.BANDS).apply { this[0] = 1f }
        repeat(10) { light.advance(levels, FloatArray(Bands.BANDS), 0.1f, playing = true) }
        assertTrue(light.heights.slice(1..30).max() > 0.1f)
        assertEquals(0f, light.heights.slice(50..99).max(), 0f)
        assertEquals(0f, light.heights.first(), 0f)
        assertEquals(0f, light.heights.last(), 0f)
        repeat(7) { light.advance(levels, FloatArray(Bands.BANDS), 0.1f, playing = false) }
        assertTrue(light.still)
        assertTrue(light.heights.all { it == 0f })
    }
}
