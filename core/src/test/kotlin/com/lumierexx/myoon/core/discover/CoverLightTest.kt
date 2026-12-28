// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.discover

import kotlin.math.abs
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverLightTest {
    private val size = 32
    private fun cover(at: (x: Int, y: Int) -> Int) = IntArray(size * size) { (0xFF shl 24) or at(it % size, it / size) }
    private fun tones(at: (x: Int, y: Int) -> Int) = CoverLight.tones(cover(at), size)
    private fun hue(argb: Int) = CoverAccent.toHsl(argb).first
    private fun near(a: Double, b: Double) = abs((a - b + 540).mod(360.0) - 180)

    /** Contrast of the quietest text (68 % of #F4F4F5) on [argb], worked out here once more. */
    private fun contrast(argb: Int): Double {
        fun mixed(shift: Int) = 0.68 * 244 / 255 + 0.32 * (argb shr shift and 0xFF) / 255.0
        fun linear(v: Double) = ((v + 0.055) / 1.055).pow(2.4)
        val text = 0.2126 * linear(mixed(16)) + 0.7152 * linear(mixed(8)) + 0.0722 * linear(mixed(0))
        return (text + 0.05) / (CoverLight.luminance(argb) + 0.05)
    }

    private fun mix(a: Int, b: Int, part: Double): Int =
        listOf(16, 8, 0).fold(0xFF shl 24) { c, shift -> c or (((a shr shift and 0xFF) * (1 - part) + (b shr shift and 0xFF) * part).toInt() shl shift) }

    @Test
    fun purpleAndOrangeStayTwoColoursOnTheirOwnSides() {
        val t = tones { x, _ -> if (x < 18) 0x7A3FC4 else 0xF58A2C }
        assertEquals(2, t.size)
        val purple = t.first { near(hue(it.argb), 267.0) < 12 }
        val orange = t.first { near(hue(it.argb), 20.0) < 6 }
        assertTrue("$purple $orange", purple.x < 0.4f && orange.x > 0.6f)
        // Clear, not muddy; purple about as much as on the cover.
        for (tone in t) assertTrue("${CoverAccent.toHsl(tone.argb)}", CoverAccent.toHsl(tone.argb).second > 0.5)
    }

    @Test
    fun pinkBetweenPurpleAndOrangeDoesNotTakeTheirPlace() {
        val t = tones { x, _ -> if (x < 9) 0x7A3FC4 else if (x < 24) 0xF0609A else 0xF58A2C }.map { hue(it.argb) }
        assertEquals(3, t.size)
        assertTrue("$t", t.take(2).any { near(it, 267.0) < 12 } && t.take(2).any { near(it, 20.0) < 6 })
    }

    @Test
    fun aPastelCoverHasColourButATintedPhotoStaysGrey() {
        // Lavender and mint stripes beside a black and white photo.
        val pastel = tones { x, y -> if (y < 14) (if (x % 8 < 4) 0xCDC3E1 else 0xBEDCD6) else grey(20 + (x * 37 + y * 11) % 200) }
        assertTrue("$pastel", pastel.size >= 2)
        assertTrue(pastel.any { near(hue(it.argb), 260.0) < 15 } && pastel.any { near(hue(it.argb), 168.0) < 15 })
        val old = tones { x, y -> val v = 30 + (x * 37 + y * 11) % 190; (v + 6 shl 16) or (v shl 8) or v - 5 }
        assertEquals(1, old.size)
        assertEquals(old[0].argb shr 16 and 0xFF, old[0].argb and 0xFF)
    }

    private fun grey(v: Int) = v * 0x010101

    @Test
    fun darkYellowIsNotOlive() {
        assertTrue(hue(tones { _, _ -> 0xE8C020 }.single().argb) in 12.0..24.0)
    }

    @Test
    fun aSmallClearColourBeatsALargeDullOne() {
        val t = tones { x, y -> if (x < 8 && y < 12) 0xE02060 else 0x5A4A40 }
        assertTrue("${t[0]}", near(hue(t[0].argb), 340.0) < 12)
    }

    @Test
    fun darkCoversAreLiftedAndBrightOnesHeldBack() {
        val dark = tones { _, _ -> 0x0A3038 }.single()
        val white = tones { _, _ -> 0xFFFFFF }.single()
        val black = tones { _, _ -> 0x000000 }.single()
        assertTrue(CoverLight.luminance(dark.argb) > 0.015)
        assertTrue("held back", CoverLight.luminance(white.argb) in 0.055..CoverLight.MAX_LUMINANCE)
        assertEquals(0.0, CoverLight.luminance(black.argb), 0.0)
        assertEquals("a grey cover stays grey", white.argb shr 16 and 0xFF, white.argb and 0xFF)
    }

    @Test
    fun theQuietestTextIsReadableOnEveryColour() {
        val covers = (0 until 360 step 5).flatMap { h -> listOf(0.2, 0.5, 1.0).flatMap { s -> listOf(0.15, 0.5, 1.0).map { v -> CoverAccent.fromHsv(h.toDouble(), s, v) and 0xFFFFFF } } } + 0xFFFFFF
        for (c in covers) for (t in tones { _, _ -> c }) {
            assertTrue("%06x -> %06x %.2f".format(c, t.argb and 0xFFFFFF, contrast(t.argb)), contrast(t.argb) >= 4.5)
        }
    }

    @Test
    fun andWhereTwoColoursMix() {
        val hues = (0 until 360 step 15).map { CoverAccent.fromHsv(it.toDouble(), 1.0, 1.0) and 0xFFFFFF }
        for (a in hues) for (b in hues) {
            val t = tones { x, _ -> if (x < 16) a else b }
            if (t.size == 2) for (part in 1..9) mix(t[0].argb, t[1].argb, part / 10.0).let {
                assertTrue("%06x + %06x %.2f".format(a, b, contrast(it)), contrast(it) >= 4.5)
            }
        }
    }

    @Test
    fun atMostThreeAndNothingFromNothing() {
        assertEquals(3, tones { x, _ -> listOf(0xFF0000, 0x00FF00, 0x0000FF, 0xFFFF00, 0xFF00FF)[x * 5 / size] }.size)
        assertEquals(emptyList<Any>(), CoverLight.tones(IntArray(0), 32))
        assertEquals("transparent", emptyList<Any>(), CoverLight.tones(IntArray(64), 8))
    }
}
