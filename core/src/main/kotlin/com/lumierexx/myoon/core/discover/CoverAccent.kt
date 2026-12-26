// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.discover

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * The atmosphere colour of a cover: its dominant hue, toned to the design's muted
 * range (e.g. #D4945A, #6CA6A0, #C25963). Grey or black-and-white covers give null,
 * and the app stays silver.
 */
object CoverAccent {

    /** [pixels] are ARGB ints of a small (e.g. 32 × 32) copy of the cover. Returns an opaque ARGB int or null. */
    fun fromPixels(pixels: IntArray): Int? {
        val bins = DoubleArray(BINS)
        val satSum = DoubleArray(BINS)
        var colourful = 0
        var counted = 0
        for (p in pixels) {
            if ((p ushr 24) < 128) continue
            val hsl = toHsl(p)
            counted++
            val (h, s, l) = hsl
            // Ignore near-grey, near-black and near-white pixels.
            if (s < 0.18 || l < 0.12 || l > 0.9) continue
            colourful++
            val weight = s * (1 - abs(l - 0.5) * 1.4)
            val bin = ((h / 360.0) * BINS).toInt().coerceIn(0, BINS - 1)
            bins[bin] += weight
            satSum[bin] += s * weight
        }
        if (counted == 0 || colourful < counted * MIN_COLOURFUL_SHARE) return null
        // Smooth neighbouring bins so a hue split across a boundary still wins.
        val smooth = DoubleArray(BINS) { i -> bins[(i + BINS - 1) % BINS] * 0.5 + bins[i] + bins[(i + 1) % BINS] * 0.5 }
        val best = smooth.indices.maxBy { smooth[it] }
        if (bins[best] <= 0.0) return null
        val hue = (best + 0.5) * 360.0 / BINS
        val sat = (satSum[best] / bins[best]).coerceIn(MIN_SAT, MAX_SAT)
        return fromHsl(hue, sat, LIGHTNESS)
    }

    internal fun toHsl(argb: Int): Triple<Double, Double, Double> {
        val r = (argb shr 16 and 0xFF) / 255.0
        val g = (argb shr 8 and 0xFF) / 255.0
        val b = (argb and 0xFF) / 255.0
        val mx = max(r, max(g, b))
        val mn = min(r, min(g, b))
        val l = (mx + mn) / 2
        val d = mx - mn
        if (d == 0.0) return Triple(0.0, 0.0, l)
        val s = d / (1 - abs(2 * l - 1))
        val h = when (mx) {
            r -> 60 * (((g - b) / d).mod(6.0))
            g -> 60 * ((b - r) / d + 2)
            else -> 60 * ((r - g) / d + 4)
        }
        return Triple(h, s.coerceIn(0.0, 1.0), l)
    }

    internal fun fromHsl(h: Double, s: Double, l: Double): Int {
        val c = (1 - abs(2 * l - 1)) * s
        val x = c * (1 - abs((h / 60).mod(2.0) - 1))
        val m = l - c / 2
        val (r, g, b) = when {
            h < 60 -> Triple(c, x, 0.0)
            h < 120 -> Triple(x, c, 0.0)
            h < 180 -> Triple(0.0, c, x)
            h < 240 -> Triple(0.0, x, c)
            h < 300 -> Triple(x, 0.0, c)
            else -> Triple(c, 0.0, x)
        }
        fun ch(v: Double) = ((v + m) * 255).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
    }

    internal fun fromHsv(h: Double, s: Double, v: Double): Int {
        val l = v * (1 - s / 2)
        return fromHsl(h, if (l <= 0.0 || l >= 1.0) 0.0 else (v - l) / min(l, 1 - l), l)
    }

    private const val BINS = 24
    private const val MIN_COLOURFUL_SHARE = 0.08
    private const val MIN_SAT = 0.25
    private const val MAX_SAT = 0.55
    private const val LIGHTNESS = 0.58
}
