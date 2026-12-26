// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.widget

import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import kotlin.math.max
import kotlin.math.min

/** The words on the widget. [empty]: no song yet, so there is one button, which opens Cari. */
internal class WidgetWords(val title: String, val artist: String, val empty: Boolean)

/**
 * Where everything is on a widget of [w] × [h], in dp. [WidgetArt] draws the picture and [WidgetViews] puts the
 * words and buttons on it from the same numbers, so the arc ends right behind the button.
 *
 * [title] and [artist]: text sizes, 0 where that line is left out. In dp too, with the font size of the phone
 * already in them: a widget has no room for text that grows without limit.
 */
internal sealed class WidgetPlan(val w: Float, val h: Float, val title: Float, val artist: Float) {
    /** Radius of the play button. */
    abstract val button: Float

    /** 2×2, and all that is taller than wide: the cover above Pemutar's arc. [low]: its lowest point, the middle of the button. */
    class Tall(w: Float, h: Float, title: Float, artist: Float, val big: Boolean, val low: Float) : WidgetPlan(w, h, title, artist) {
        override val button = radius(big)
        val side = side(big)
        val bottom = bottom(big)

        companion object {
            fun radius(big: Boolean) = if (big) 30f else 24f
            fun side(big: Boolean) = if (big) 14f else 13f
            fun bottom(big: Boolean) = if (big) 18f else 12f
        }
    }

    /** 4×2: the cover on the left, the arc along its right edge. [cover]: how far it reaches. */
    class Wide(w: Float, h: Float, title: Float, artist: Float, val cover: Float, val lines: Int, val gap: Float) : WidgetPlan(w, h, title, artist) {
        override val button = if (h < LOW) 24f else 26f
        val left get() = cover + 16f
        val right get() = 14f
        val room get() = w - left - right
    }

    /** 4×1: one row, with a small cover. [next]: there is room for that button beside the title. */
    class Row(w: Float, h: Float, title: Float, artist: Float, val next: Boolean) : WidgetPlan(w, h, title, artist) {
        override val button = min(24f, h / 2 - 3)
        val pad = pad(h)
        val left = left(h)
        val right = right(next)

        companion object {
            fun pad(h: Float) = if (h < 60) 8f else 10f
            fun left(h: Float) = h - pad(h) + 12

            /** What the buttons leave free beside them: 4 dp after "next", 12 dp after "play". */
            fun right(next: Boolean) = if (next) 4f else 12f
            fun room(w: Float, h: Float, next: Boolean) = w - left(h) - TEXT_END - 48 - (if (next) 50 else 0) - right(next)
        }
    }

    /** 2×1: only the cover and the button. Narrower still, the button is in the middle of the cover. */
    class Mini(w: Float, h: Float) : WidgetPlan(w, h, 0f, 0f) {
        val single = w < NARROW
        override val button = min(24f, min(w, h) / 2 - 3)
        val cover = if (single) w else w - 72
        val right = if (single) max(0f, w / 2 - 24) else 12f
    }

    companion object {
        /** Between the words and the first button of a row. */
        const val TEXT_END = 10f

        /** Between title and artist. */
        const val LINE_GAP = 3f
        private const val LOW = 140f
        private const val NARROW = 110f
        private const val SMALLEST = 0.82f
        private const val LEAST_DP = 12f

        fun of(w: Float, h: Float, words: WidgetWords, font: Float, density: Float): WidgetPlan {
            val text = Ruler(density)
            return when {
                w < NARROW -> Mini(w, h)
                h < 104 -> if (w < 250) Mini(w, h) else row(w, h, words, font, text)
                h < 150 -> if (w >= 240) wide(w, h, words, font, text) else if (h < 130) Mini(w, h) else tall(w, h, words, font, text)
                else -> if (w >= 270 && w >= h * 1.4f) wide(w, h, words, font, text) else tall(w, h, words, font, text)
            }
        }

        private fun tall(w: Float, h: Float, words: WidgetWords, font: Float, text: Ruler): WidgetPlan {
            val big = w >= 270
            val f = min(font, 1.6f)
            val title = text.fit(words, (if (big) 19f else 15f) * f, w - 2 * Tall.side(big))
            val artist = if (big && words.artist.isNotBlank()) 14f * f else 0f
            val low = h - Tall.bottom(big) - text.height(words, title, artist) - (if (big) 12 else 6) - Tall.radius(big)
            return Tall(w, h, title, artist, big, low)
        }

        private fun wide(w: Float, h: Float, words: WidgetWords, font: Float, text: Ruler): WidgetPlan {
            val low = h < LOW
            val f = min(font, if (low) 1.15f else 1.6f)
            val cover = min(h * 1.04f, w - 172)
            val lines = if (h >= 150) 2 else 1
            val artist = if (words.empty || words.artist.isBlank()) 0f else (if (low) 13f else 14f) * min(f, 1.3f)
            // Never larger than the title.
            fun plan(title: Float) = Wide(w, h, title, min(artist, title * 0.92f), cover, lines, if (low) 6f else 12f)
            val full = plan((if (low) 15f else 17f) * f)
            if (lines == 1) return plan(text.fit(words, full.title, full.room))
            // Two lines, a little smaller where the room asks for it.
            val others = text.height(words, 0f, artist) + full.gap + 2 * full.button
            var title = full.title
            while (title > full.title * 0.8f && !text.holds(words.title, title, full.room, lines, h - 24 - others)) title -= STEP
            return plan(title)
        }

        private fun row(w: Float, h: Float, words: WidgetWords, font: Float, text: Ruler): WidgetPlan {
            val next = !words.empty && Row.room(w, h, next = true) >= 84
            val room = Row.room(w, h, next)
            var f = min(font, if (h >= 90) 1.6f else 1.3f)
            while (true) {
                val title = text.fit(words, 15f * f, room)
                // Never larger than the title.
                var artist = min(13f * f, title * 0.87f)
                // Half an invitation is none.
                if (words.artist.isBlank() || words.empty && !text.isWhole(words.artist, artist, false, room)) artist = 0f
                if (text.height(words, title, artist) <= h - 4 || f <= 0.8f) return Row(w, h, title, artist, next)
                f -= 0.05f
            }
        }

        private const val STEP = 0.25f

        /** Measures text the way the widget's views lay it out, in the phone's own font: widgets cannot bring one along. */
        private class Ruler(private val pxPerDp: Float) {
            private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)

            private fun paint(size: Float, medium: Boolean) = paint.apply {
                textSize = size * pxPerDp
                typeface = Typeface.create(if (medium) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
            }

            private fun lay(text: String, size: Float, medium: Boolean, width: Float, lines: Int): StaticLayout =
                StaticLayout.Builder.obtain(text, 0, text.length, paint(size, medium), max(1, (width * pxPerDp).toInt()))
                    .setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).setLineSpacing(0f, 1.04f)
                    .apply { if (Build.VERSION.SDK_INT >= 28) setUseLineSpacingFromFallbacks(true) }
                    .build()

            /** Height of the title in one line, and the artist under it. */
            fun height(words: WidgetWords, title: Float, artist: Float): Float {
                fun line(text: String, size: Float, medium: Boolean) = if (size > 0) lay(text, size, medium, 10_000f, 1).height / pxPerDp else 0f
                return line(words.title, title, true) + if (artist > 0) LINE_GAP + line(words.artist, artist, false) else 0f
            }

            fun isWhole(text: String, size: Float, medium: Boolean, width: Float) = paint(size, medium).measureText(text) <= width * pxPerDp

            /** [size], or a little smaller if that shows more of the title in one line; Myōon's own words get as small as they need to. */
            fun fit(words: WidgetWords, size: Float, width: Float): Float {
                val least = if (words.empty) 10.5f else max(size * SMALLEST, LEAST_DP)
                var at = size
                while (at > least && !isWhole(words.title, at, true, width)) at -= STEP
                return at
            }

            /** Whether all of the title is shown in [lines] lines that are no higher than [height]. */
            fun holds(title: String, size: Float, width: Float, lines: Int, height: Float): Boolean =
                lay(title, size, true, width, lines).run { this.height <= height * pxPerDp && getEllipsisCount(lineCount - 1) == 0 }
        }
    }
}
