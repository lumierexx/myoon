// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.core.graphics.withClip
import androidx.core.graphics.withSave
import com.lumierexx.myoon.R
import com.lumierexx.myoon.core.discover.CoverLight
import com.lumierexx.myoon.ui.theme.MyoonColors
import kotlin.math.asin
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The still picture under the words and buttons of the widget: the cover's light, the cover, and Pemutar's line along
 * its arc. The line is an ornament here, the same for every song and every moment: a place in the song would be wrong
 * a second later.
 *
 * [corner]: radius of the widget's corners in dp. [cut]: they are cut into the picture, where Android does not do it.
 */
internal class WidgetArt(private val context: Context, private val corner: Float, private val cut: Boolean) {

    /** [plan] drawn with [scale] pixels to the dp. */
    fun draw(plan: WidgetPlan, cover: WidgetCover, scale: Float): Bitmap {
        val picture = createBitmap((plan.w * scale).roundToInt().coerceAtLeast(1), (plan.h * scale).roundToInt().coerceAtLeast(1))
        Canvas(picture).run {
            scale(scale, scale)
            when (plan) {
                is WidgetPlan.Tall -> tall(plan, cover)
                is WidgetPlan.Wide -> side(plan, cover, plan.cover, WIDE_LIGHT, band = 24f, end = 6f, glyph = 40f)
                is WidgetPlan.Mini -> if (plan.single) single(plan, cover) else side(plan, cover, plan.cover, MINI_LIGHT, band = 0f, end = 4f, glyph = 28f)
                is WidgetPlan.Row -> row(plan, cover)
            }
            if (cut) drawPath(
                Path().apply { fillType = Path.FillType.INVERSE_WINDING; addRoundRect(0f, 0f, plan.w, plan.h, corner, corner, Path.Direction.CW) },
                Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) },
            )
        }
        return picture
    }

    /** The cover ends in an arc that is lowest in the middle. */
    private fun Canvas.tall(plan: WidgetPlan.Tall, cover: WidgetCover) {
        val w = plan.w
        light(plan, cover.light, TALL_LIGHT)
        val r = w * ARC
        val circle = RectF(w / 2 - r, plan.low - 2 * r, w / 2 + r, plan.low)
        val half = degrees(0.5f / ARC)
        val shape = Path().apply { moveTo(0f, 0f); lineTo(w, 0f); arcTo(circle, 90f - half, 2 * half, false); close() }
        withClip(shape) {
            cover(cover, RectF(0f, 0f, w, plan.low), if (plan.big) 44f else 30f)
            shade(w / 2, plan.low - r, r, if (plan.big) 34f else 24f, cover)
        }
        val span = degrees((w / 2 - 8) / r)
        line(Path().apply { arcTo(circle, 90f - span, 2 * span, true) }, cover.line, 6f to 0f, w - 6 to 0f)
        shadow(w / 2, plan.low, plan.button)
    }

    /** One cell wide: the cover is all there is, with the button on it. */
    private fun Canvas.single(plan: WidgetPlan.Mini, cover: WidgetCover) {
        cover(cover, RectF(0f, 0f, plan.w, plan.h), 0f)
        shadow(plan.w / 2, plan.h / 2, plan.button)
    }

    /** The cover on the left, with the arc along its right edge at [reach]. */
    private fun Canvas.side(plan: WidgetPlan, cover: WidgetCover, reach: Float, pools: List<Pool>, band: Float, end: Float, glyph: Float) {
        val h = plan.h
        light(plan, cover.light, pools)
        val r = h * ARC
        val circle = RectF(reach - 2 * r, h / 2 - r, reach, h / 2 + r)
        val half = degrees(0.5f / ARC)
        val shape = Path().apply { moveTo(0f, 0f); lineTo(reach - r + sqrt(r * r - h * h / 4), 0f); arcTo(circle, -half, 2 * half, false); lineTo(0f, h); close() }
        withClip(shape) {
            cover(cover, RectF(0f, 0f, reach, h), glyph)
            if (band > 0) shade(reach - r, h / 2, r, band, cover)
        }
        val span = degrees((h / 2 - end) / r)
        line(Path().apply { arcTo(circle, -span, 2 * span, true) }, cover.line, 0f to end - 2, 0f to h - end + 2)
    }

    private fun Canvas.row(plan: WidgetPlan.Row, cover: WidgetCover) {
        light(plan, cover.light, ROW_LIGHT)
        val side = plan.h - 2 * plan.pad
        val box = RectF(plan.pad, plan.pad, plan.pad + side, plan.pad + side)
        // In line with the widget's own corners, but never a circle.
        val round = min(max(corner - plan.pad, 8f), side * 0.3f)
        withClip(Path().apply { addRoundRect(box, round, round, Path.Direction.CW) }) { cover(cover, box, side * 0.42f) }
    }

    // ------------------------------------------------------------- the parts

    /** A round pool of light; its place and size in widths and heights of the widget. */
    private class Pool(val x: Float, val y: Float, val r: Float)

    /** The cover's colours, each in a pool of its own, as on Pemutar. */
    private fun Canvas.light(plan: WidgetPlan, tones: List<CoverLight.Tone>, pools: List<Pool>) {
        val main = Color(tones[0].argb)
        drawColor(lerp(MyoonColors.Surface, main, 0.4f).toArgb())
        val rest = if (tones.size > 1) main else lerp(main, MyoonColors.Surface, 0.5f)
        for (i in pools.indices.reversed()) {
            val c = tones.getOrNull(i)?.let { Color(it.argb) } ?: rest
            val p = pools[i]
            drawRect(0f, 0f, plan.w, plan.h, Paint(Paint.DITHER_FLAG).apply {
                shader = RadialGradient(
                    plan.w * p.x, plan.h * p.y, plan.w * p.r,
                    intArrayOf(c.at(0.9f), c.at(0.78f), c.at(0.45f), c.at(0.13f), c.at(0f)), floatArrayOf(0f, 0.35f, 0.6f, 0.82f, 1f), Shader.TileMode.CLAMP,
                )
            })
        }
    }

    /** The cover filling [box]. What does not fit is cut from the sides; from a tall one more at the bottom than at the top. */
    private fun Canvas.cover(cover: WidgetCover, box: RectF, glyph: Float) {
        val picture = cover.picture ?: return noCover(cover, box, glyph)
        val place = cover.place(box.width() / box.height())
        // A picture no wider than the box cannot be smaller.
        val s = max(max(box.width() / picture.width, box.height() / picture.height) * place.scale, box.width() / picture.width)
        val w = picture.width * s
        val open = box.height() - picture.height * s
        val x = (box.left + (box.width() - w) / 2 - place.shift * w).coerceIn(min(box.right - w, box.left), box.left)
        val at = Matrix().apply { setScale(s, s); postTranslate(x, box.top + if (open > 0) open else open * 0.38f) }
        val smooth = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        if (open < 0.5f) return drawBitmap(picture, at, smooth)
        // Smaller, to show more of the sides: it comes in softly from a blurred copy at the top.
        drawBitmap(picture.scale(64, 36).scale(8, 5), null, box, smooth)
        val layer = saveLayer(box, null)
        drawBitmap(picture, at, smooth)
        drawRect(box, Paint().apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            shader = LinearGradient(0f, box.top + open, 0f, box.top + open + box.height() * 0.16f, 0, Color.Black.toArgb(), Shader.TileMode.CLAMP)
        })
        restoreToCount(layer)
    }

    /** In place of a cover: light, and a note. */
    private fun Canvas.noCover(cover: WidgetCover, box: RectF, glyph: Float) {
        val first = cover === WidgetCover.NO_SONG
        val (warm, cool, base) = if (first) Triple(Color(0xFFE2763A), Color(0xFF7A5CF0), Color(0xFF1B1436)) else Triple(Color(0xFF3A3D43), Color(0xFF5C6068), Color(0xFF1C1D20))
        drawRect(box, Paint().apply { color = base.toArgb() })
        fun glow(x: Float, y: Float, r: Float, c: Color) = drawRect(box, Paint(Paint.DITHER_FLAG).apply {
            shader = RadialGradient(
                box.left + box.width() * x, box.top + box.height() * y, box.width() * r,
                intArrayOf(c.toArgb(), c.at(0.55f), c.at(0f)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP,
            )
        })
        glow(0.86f, 0.86f, 0.75f, warm)
        glow(0.18f, 0.18f, 0.8f, cool)
        if (glyph > 0) context.getDrawable(R.drawable.ic_widget_note)?.mutate()?.run {
            setTint(Color.White.at(if (first) 0.9f else 0.62f))
            // Bounds are whole numbers, so the note is drawn large and brought down.
            setBounds(0, 0, NOTE, NOTE)
            withSave {
                translate(box.centerX() - glyph / 2, box.centerY() - glyph * 0.58f)
                scale(glyph / NOTE, glyph / NOTE)
                draw(this)
            }
        }
    }

    /** Soft, under the white button at ([x], [y]): it parts it from a white cover. */
    private fun Canvas.shadow(x: Float, y: Float, button: Float) = drawCircle(x, y, button + 2, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = MyoonColors.Surface.at(0.62f)
        maskFilter = BlurMaskFilter(7f, BlurMaskFilter.Blur.NORMAL)
    })

    /** Darker along the inside of the arc around ([x], [y]), so that the line stands out. */
    private fun Canvas.shade(x: Float, y: Float, r: Float, band: Float, cover: WidgetCover) {
        val most = 0.42f - 0.20f * cover.bright
        drawPaint(Paint(Paint.DITHER_FLAG).apply {
            shader = RadialGradient(
                x, y, r, intArrayOf(0, MyoonColors.Surface.at(most / 4), MyoonColors.Surface.at(most)), floatArrayOf(1 - band / r, 1 - band / 2 / r, 1f), Shader.TileMode.CLAMP,
            )
        })
    }

    /** Light along [path], fading out at both ends. */
    private fun Canvas.line(path: Path, color: Color, from: Pair<Float, Float>, to: Pair<Float, Float>) {
        fun stroke(width: Float, c: Color, blur: Float) = drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = width
            strokeCap = Paint.Cap.ROUND
            shader = LinearGradient(
                from.first, from.second, to.first, to.second,
                intArrayOf(c.at(0f), c.toArgb(), c.toArgb(), c.at(0f)), floatArrayOf(0f, 0.16f, 0.84f, 1f), Shader.TileMode.CLAMP,
            )
            if (blur > 0) maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
        })
        stroke(16f, color.copy(alpha = 0.30f), 9f)
        stroke(7f, color.copy(alpha = 0.62f), 4f)
        stroke(2.6f, lerp(color, Color.White, 0.5f), 0f)
    }

    private fun Color.at(alpha: Float) = copy(alpha = alpha).toArgb()

    private fun degrees(sine: Float) = Math.toDegrees(asin(sine.toDouble())).toFloat()

    private companion object {
        /** Radius of the arc, in lengths of the edge it runs along. */
        const val ARC = 0.85f
        const val NOTE = 192
        val TALL_LIGHT = listOf(Pool(0.02f, 0.72f, 0.85f), Pool(1.02f, 0.86f, 0.8f), Pool(0.2f, 1.08f, 0.6f))
        val WIDE_LIGHT = listOf(Pool(0.42f, 0.2f, 0.5f), Pool(1.02f, 0.7f, 0.5f), Pool(0.55f, 1.15f, 0.35f))
        val ROW_LIGHT = listOf(Pool(0.06f, 0.5f, 0.55f), Pool(1.0f, 0.6f, 0.5f), Pool(0.55f, 1.6f, 0.4f))
        val MINI_LIGHT = listOf(Pool(0.6f, 0.2f, 0.6f), Pool(1.0f, 1.0f, 0.5f), Pool(0.5f, 1.2f, 0.4f))
    }
}
