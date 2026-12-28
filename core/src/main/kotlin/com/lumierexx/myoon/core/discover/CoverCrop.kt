// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.discover

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Where to cut a wide picture (a video still) that fills a narrower box, so that the writing on
 * it stays whole. Writing is found as thin strokes that stand out on both sides; how many there
 * are in each column says what a cut would hit. In doubt the picture stays centred.
 */
class CoverCrop private constructor(
    private val height: Int,
    /** Strokes left of each column. */
    private val before: IntArray,
    /** The picture itself, between straight full-height edges in the file (a square cover on a wide canvas). */
    private val from: Int,
    private val to: Int,
) {
    /** [shift]: of the middle of the box over the picture, as a share of the picture's width. [scale]: 1 fills the box, less shows more of the sides. */
    data class Place(val shift: Float, val scale: Float) {
        companion object {
            val CENTRE = Place(0f, 1f)
        }
    }

    private val width get() = before.size - 1

    /** The best place in a box of [aspect] (width by height). */
    fun place(aspect: Float): Place {
        val total = before[width]
        val visible = aspect * height
        if (total < MIN_STROKES || visible <= 0 || visible >= width) return Place.CENTRE
        fun strokes(a: Int, b: Int) = (before[b.coerceIn(0, width)] - before[a.coerceIn(0, width)]) / total.toFloat()
        fun window(shift: Int, scale: Float) = ((width - visible / scale) / 2 + shift).roundToInt() to ((width + visible / scale) / 2 + shift).roundToInt()
        fun cut(w: Pair<Int, Int>) = strokes(w.first - 3, w.first + 5) + strokes(w.second - 4, w.second + 4)
        fun price(w: Pair<Int, Int>, shift: Int, scale: Float): Float {
            val far = shift / (width * MAX_SHIFT)
            return cut(w) * 4 - strokes(w.first, w.second) * 0.8f + far * far * 0.1f + (1 - scale) * 0.6f
        }

        val centre = window(0, 1f)
        val now = price(centre, 0, 1f)
        val most = (width * MAX_SHIFT).toInt()
        var best = Place.CENTRE
        var lowest = now - MIN_GAIN
        for (scale in SCALES) for (shift in -most..most) {
            val w = window(shift, scale)
            if (w.first < min(from, centre.first) || w.second > max(to, centre.second)) continue
            // Still cut, or moved for hardly more writing: not worth leaving the middle.
            if (cut(w) > MAX_CUT || (shift != 0 && strokes(w.first, w.second) < strokes(centre.first, centre.second) + MIN_MORE)) continue
            val p = price(w, shift, scale)
            if (p < lowest) {
                lowest = p
                best = Place(shift / width.toFloat(), scale)
            }
        }
        return best
    }

    companion object {
        /** [pixels]: ARGB of a copy of the picture some 256 pixels wide; null if it is too small to tell. */
        fun of(pixels: IntArray, width: Int, height: Int): CoverCrop? {
            if (width < 64 || height < 32 || pixels.size < width * height) return null
            val light = IntArray(width * height) { val p = pixels[it]; ((p shr 16 and 0xFF) * 54 + (p shr 8 and 0xFF) * 183 + (p and 0xFF) * 19) shr 8 }
            // Red writing on black is hardly light, but it is strong.
            val strong = IntArray(width * height) { val p = pixels[it]; max(p shr 16 and 0xFF, max(p shr 8 and 0xFF, p and 0xFF)) }
            fun stroke(of: IntArray, at: Int, step: Int): Boolean {
                val c = of[at]
                val a = of[at - step]
                val b = of[at + step]
                return min(c - a, c - b) > STANDS_OUT || min(a - c, b - c) > STANDS_OUT
            }
            val before = IntArray(width + 1)
            // Not the corners at the bottom, where labels put their logos.
            val rows = max(5, height / 10) until min(height - 5, height * 3 / 4)
            for (x in 0 until width) {
                var n = 0
                if (x in 5 until width - 5) for (y in rows) {
                    val i = y * width + x
                    if (STEPS.any { s -> stroke(light, i, s) || stroke(light, i, s * width) || stroke(strong, i, s) || stroke(strong, i, s * width) }) n++
                }
                before[x + 1] = before[x] + n
            }
            fun edge(x: Int) = (0 until height).count { y -> abs(light[y * width + x + 1] - light[y * width + x - 1]) > EDGE_STEP } > height * EDGE_SHARE
            val from = (1 until width * 2 / 5).lastOrNull(::edge) ?: -1
            val to = (width * 3 / 5 until width - 1).firstOrNull(::edge) ?: width
            // Only as a pair: one alone is a wall or a door in the picture.
            return if (from >= 0 && to < width) CoverCrop(height, before, from + 2, to - 1) else CoverCrop(height, before, 0, width)
        }

        private val STEPS = intArrayOf(3, 5)
        private const val STANDS_OUT = 60
        private const val EDGE_STEP = 14
        private const val EDGE_SHARE = 0.75f
        private val SCALES = floatArrayOf(1f, 0.94f, 0.88f)
        private const val MAX_SHIFT = 0.14f
        private const val MIN_STROKES = 950
        private const val MAX_CUT = 0.055f
        private const val MIN_GAIN = 0.05f
        private const val MIN_MORE = 0.035f
    }
}
