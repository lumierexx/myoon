// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.discover

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * The light a cover throws on the page behind it: up to three of its colours, kept apart instead
 * of averaged (purple and orange together would only make brown). Each one is as clear and
 * bright as text on it allows: a dark or colourful cover is hardly darkened, a white one a lot.
 */
object CoverLight {
    /** [argb]: opaque and ready to be drawn behind text. [x]: where on the cover it mostly is, 0 left to 1 right. */
    data class Tone(val argb: Int, val x: Float)

    /** Brightest a tone may ever be (WCAG relative luminance); strong reds end lower, see [contrast]. */
    const val MAX_LUMINANCE = 0.072

    /** Opacity of the quietest text that may stand on this light. */
    const val QUIET_TEXT = 0.68

    /**
     * [pixels]: ARGB of a small copy of the cover, [width] to a row. The two that differ most come
     * first (they get the most room), the stronger of them before the other.
     * A cover without colour gives one grey; no pixels give nothing.
     */
    fun tones(pixels: IntArray, width: Int): List<Tone> {
        val hues = Array(BINS) { Hue() }
        var counted = 0
        var colourful = 0
        var grey = 0.0
        pixels.forEachIndexed { i, p ->
            if ((p ushr 24) < 128) return@forEachIndexed
            counted++
            val r = (p shr 16 and 0xFF) / 255.0
            val g = (p shr 8 and 0xFF) / 255.0
            val b = (p and 0xFF) / 255.0
            grey += luminance(r, g, b)
            val value = max(r, max(g, b))
            val chroma = value - min(r, min(g, b))
            if (chroma < MIN_CHROMA) return@forEachIndexed
            colourful++
            val hue = CoverAccent.toHsl(p).first
            // Clear colours count more than large dull areas (skin, wood, shadows).
            hues[(hue / 360 * BINS).toInt().coerceIn(0, BINS - 1)].add(hue, chroma.pow(1.3), chroma, chroma / value, luminance(r, g, b), (i % width + 0.5) / width)
        }
        if (counted == 0) return emptyList()
        if (colourful < counted * MIN_COLOURFUL) {
            val v = min(grey / counted, MAX_LUMINANCE)
            return listOf(Tone(readable(1.0) { v }, 0.5f))
        }
        // A colour rarely keeps to one bin: its neighbours count half.
        val near = List(BINS) { i -> Hue().apply { add(hues[i]); add(hues[(i + 1) % BINS], 0.5); add(hues[(i + BINS - 1) % BINS], 0.5) } }
        val top = near.maxBy { it.weight }
        val candidates = near.filter { it.weight >= top.weight * MIN_SHARE }
        // Purple, pink and orange: the two ends make the cover what it is, pink only lies between
        // them. So the pair counts that is both strong and far apart.
        var pair: Pair<Hue, Hue>? = null
        var best = 0.0
        for (a in candidates) for (b in candidates) {
            val apart = distance(a.hue, b.hue)
            if (a.weight < b.weight || apart < APART) continue
            val score = (b.weight / top.weight).pow(0.5) * (a.weight / top.weight).pow(0.25) * min(apart, FAR)
            if (score > best) {
                best = score
                pair = a to b
            }
        }
        val found = pair?.toList()?.toMutableList() ?: mutableListOf(top)
        candidates.filter { c -> found.all { distance(it.hue, c.hue) >= APART } }.maxByOrNull { it.weight }?.let(found::add)
        return found.map { Tone(lit(it), it.x.toFloat()) }
    }

    /** How bright the lower middle of the cover is, 0 to 1: what lies behind Pemutar's seek bar. */
    fun rim(pixels: IntArray, width: Int): Float {
        val height = if (width > 0) pixels.size / width else 0
        var sum = 0.0
        var n = 0
        for (y in height * 2 / 3 until height) for (x in width / 4 until width * 3 / 4) {
            val p = pixels[y * width + x]
            sum += ((p shr 16 and 0xFF) * 0.2126 + (p shr 8 and 0xFF) * 0.7152 + (p and 0xFF) * 0.0722) / 255
            n++
        }
        return if (n == 0) 0f else (sum / n).toFloat()
    }

    /** Clear and saturated, then darkened in linear light, which keeps the hue. */
    private fun lit(h: Hue): Int {
        // A dark orange or yellow is what we call brown or olive: moved towards a glowing red-orange.
        val warm = h.hue in WARM..WARM_END
        // The eye takes a dark violet for blue: moved a little towards purple it looks like the cover.
        val hue = if (warm) GLOW + (h.hue - WARM) * 0.12 else if (h.hue in VIOLET..VIOLET_END) h.hue + 9 else h.hue
        val saturation = if (warm) 1.0 else h.saturation.coerceIn(clearness(h.chroma), 0.86)
        val full = CoverAccent.fromHsv(hue, saturation, 1.0)
        val own = luminance(full)
        val target = (h.luminance * LIFT).coerceIn(MIN_LUMINANCE, MAX_LUMINANCE)
        fun channel(shift: Int) = toLinear((full shr shift and 0xFF) / 255.0) * target / own
        // Blue is dark even at full strength: held back, or it would glare.
        val top = max(channel(16), max(channel(8), channel(0)))
        return readable(min(1.0, toLinear(MAX_CHANNEL) / top)) { shift -> channel(shift) }
    }

    /** Least saturation of a tone: full colour for clear covers, a softer one for pastel covers. */
    private fun clearness(chroma: Double) = 0.42 + 0.2 * ((chroma - MIN_CHROMA) / 0.12).coerceIn(0.0, 1.0)

    /** The colour of these linear [channel]s (by shift), dimmed from [start] until the quietest text is readable on it. */
    private inline fun readable(start: Double, channel: (shift: Int) -> Double): Int {
        var hold = start
        while (true) {
            val c = argb(toSrgb(channel(16) * hold), toSrgb(channel(8) * hold), toSrgb(channel(0) * hold))
            if (contrast(c) >= MIN_CONTRAST) return c
            hold *= 0.97
        }
    }

    /** WCAG contrast of the quietest text ([QUIET_TEXT] of #F4F4F5) on [argb]. */
    fun contrast(argb: Int): Double {
        fun mixed(shift: Int) = QUIET_TEXT * 244 / 255 + (1 - QUIET_TEXT) * (argb shr shift and 0xFF) / 255.0
        return (luminance(mixed(16), mixed(8), mixed(0)) + 0.05) / (luminance(argb) + 0.05)
    }

    /** WCAG relative luminance of an ARGB colour. */
    fun luminance(argb: Int): Double = luminance((argb shr 16 and 0xFF) / 255.0, (argb shr 8 and 0xFF) / 255.0, (argb and 0xFF) / 255.0)

    private fun luminance(r: Double, g: Double, b: Double) = 0.2126 * toLinear(r) + 0.7152 * toLinear(g) + 0.0722 * toLinear(b)

    private fun toLinear(v: Double) = if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    private fun toSrgb(v: Double) = if (v <= 0.0031308) v * 12.92 else 1.055 * v.pow(1 / 2.4) - 0.055

    /** Rounded down, so a tone never ends up above [MAX_LUMINANCE]. */
    private fun argb(r: Double, g: Double, b: Double): Int {
        fun c(v: Double) = (v * 255).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (c(r) shl 16) or (c(g) shl 8) or c(b)
    }

    private fun distance(a: Double, b: Double) = abs((a - b + 540).mod(360.0) - 180)

    /** Weighted means of the pixels of one hue. */
    private class Hue {
        var weight = 0.0
        private var cosine = 0.0
        private var sine = 0.0
        private var chromas = 0.0
        private var saturations = 0.0
        private var luminances = 0.0
        private var places = 0.0
        val hue get() = (atan2(sine, cosine) * 180 / PI).mod(360.0)
        val chroma get() = chromas / weight
        val saturation get() = saturations / weight
        val luminance get() = luminances / weight
        val x get() = places / weight

        fun add(hue: Double, w: Double, chroma: Double, saturation: Double, luminance: Double, x: Double) {
            weight += w
            cosine += cos(hue * PI / 180) * w
            sine += sin(hue * PI / 180) * w
            chromas += chroma * w
            saturations += saturation * w
            luminances += luminance * w
            places += x * w
        }

        fun add(o: Hue, share: Double = 1.0) {
            weight += o.weight * share
            cosine += o.cosine * share
            sine += o.sine * share
            chromas += o.chromas * share
            saturations += o.saturations * share
            luminances += o.luminances * share
            places += o.places * share
        }
    }

    private const val BINS = 24
    /** Less colour than this is grey with a tint: old photos, paper, JPEG noise. */
    private const val MIN_CHROMA = 0.07
    private const val MIN_COLOURFUL = 0.04
    /** Degrees between two colours that count as different. */
    private const val APART = 42.0
    /** Further apart than this makes two colours no more different. */
    private const val FAR = 120.0
    /** A colour needs this share of the strongest one's weight. */
    private const val MIN_SHARE = 0.2
    /** Hues from orange-red to yellow, all shown close to [GLOW]. */
    private const val WARM = 11.0
    private const val WARM_END = 62.0
    private const val GLOW = 18.0
    private const val VIOLET = 238.0
    private const val VIOLET_END = 282.0
    /** Dark covers shine a little brighter than they are, or nothing would be seen. */
    private const val LIFT = 1.5
    private const val MIN_LUMINANCE = 0.018
    private const val MAX_CHANNEL = 0.66
    /** A little over 4.5 : 1, for the places where two tones mix. */
    private const val MIN_CONTRAST = 4.6
}
