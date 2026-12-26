// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.discover

import kotlin.math.abs
import kotlin.math.max

/**
 * The part of a cover image that holds the picture, when dark bars are baked into the file
 * (letterboxed video stills). Shares of the image, 0..1.
 */
data class CoverFrame(val left: Float, val top: Float, val right: Float, val bottom: Float) {

    /** Extra enlargement and shift (px) of an image that already fills its box by cropping. */
    data class Zoom(val scale: Float, val dx: Float, val dy: Float)

    /** What makes the picture itself, without the bars, fill a [boxW] × [boxH] box showing an [imageW] × [imageH] image. */
    fun zoom(imageW: Float, imageH: Float, boxW: Float, boxH: Float): Zoom {
        if (this == WHOLE || imageW <= 0 || imageH <= 0) return Zoom(1f, 0f, 0f)
        val before = max(boxW / imageW, boxH / imageH)
        val after = max(boxW / (imageW * (right - left)), boxH / (imageH * (bottom - top)))
        return Zoom(
            after / before,
            (0.5f - (left + right) / 2) * imageW * after,
            (0.5f - (top + bottom) / 2) * imageH * after,
        )
    }

    companion object {
        val WHOLE = CoverFrame(0f, 0f, 1f, 1f)

        /**
         * Finds bars above and below, or left and right. A bar is evenly dark across the whole
         * image, has a similar one opposite, and ends in a straight edge where the picture
         * starts over (almost) the full length. Artwork on a black background has no such edge:
         * what stands on it begins at different heights, or leaves the sides black.
         */
        fun detect(pixels: IntArray, width: Int, height: Int): CoverFrame {
            if (width < 16 || height < 16 || pixels.size < width * height) return WHOLE
            val light = IntArray(width * height) { i ->
                val p = pixels[i]
                ((p shr 16 and 0xFF) * 54 + (p shr 8 and 0xFF) * 183 + (p and 0xFF) * 19) shr 8
            }
            bars(height, width) { line, i -> light[line * width + i] }?.let { (a, b) -> return CoverFrame(0f, a, 1f, 1f - b) }
            bars(width, height) { line, i -> light[i * width + line] }?.let { (a, b) -> return CoverFrame(a, 0f, 1f - b, 1f) }
            return WHOLE
        }

        /**
         * The square cover in the middle of a wide file whose sides are filled with one plain colour, or null. Many
         * songs only have such a file. Nothing is lost without the sides, but in a wide box they would be in sight.
         */
        fun squareIn(pixels: IntArray, width: Int, height: Int): CoverFrame? {
            if (height < 16 || width < height * 1.2f || pixels.size < width * height) return null
            val side = (width - height) / 2
            val plain = pixels[height / 2 * width]
            fun isPlain(x: Int, y: Int): Boolean {
                val p = pixels[y * width + x]
                return listOf(16, 8, 0).all { abs((p shr it and 0xFF) - (plain shr it and 0xFF)) <= EVEN }
            }
            // Scaling and JPEG have mixed the cover into the last pixels of the sides.
            for (x in 0 until side - height / 36) for (y in 0 until height) if (!isPlain(x, y) || !isPlain(width - 1 - x, y)) return null
            // A cover on a background of the same colour has no edge there, and is left alone.
            fun begun(edge: Int, step: Int) = (0 until height).count { y -> (0..3).any { !isPlain(edge + it * step, y) } } >= height * EDGE_EACH
            if (!begun(side, 1) || !begun(width - 1 - side, -1)) return null
            return CoverFrame((side + 1f) / width, 0f, 1 - (side + 1f) / width, 1f)
        }

        /** Shares taken by the bars at both ends of [lines] lines of [length] pixels, or null. */
        private fun bars(lines: Int, length: Int, at: (line: Int, i: Int) -> Int): Pair<Float, Float>? {
            fun dark(line: Int): Boolean {
                var low = 255
                var high = 0
                for (i in 0 until length) {
                    val v = at(line, i)
                    if (v < low) low = v
                    if (v > high) high = v
                }
                return high <= DARK && high - low <= EVEN
            }
            var first = 0
            while (first < lines && dark(first)) first++
            var last = 0
            while (last < lines - first && dark(lines - 1 - last)) last++
            val most = (lines * MAX_BAR).toInt()
            if (first == 0 || last == 0 || first > most || last > most) return null
            if (minOf(first, last) + 1 < maxOf(first, last) * SIMILAR) return null

            /** Share of the length along which the picture has begun a few lines into it. */
            fun begun(edge: Int, step: Int): Float {
                var n = 0
                for (i in 0 until length) {
                    if ((0..3).any { at((edge + it * step).coerceIn(0, lines - 1), i) > DARK + EVEN }) n++
                }
                return n / length.toFloat()
            }
            val a = begun(first, 1)
            val b = begun(lines - 1 - last, -1)
            if (minOf(a, b) < EDGE_EACH || (a + b) / 2 < EDGE) return null
            // One line more: scaling has mixed the bar into the picture there.
            return (first + 1f) / lines to (last + 1f) / lines
        }

        /** Brightest a bar may be, and how much it may vary (0..255). */
        private const val DARK = 30
        private const val EVEN = 12
        private const val MAX_BAR = 0.3f
        private const val SIMILAR = 0.6f
        private const val EDGE = 0.9f
        private const val EDGE_EACH = 0.8f
    }
}
