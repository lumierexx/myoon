// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.widget

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.R
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * What the picker of widgets shows is the widget itself: this test draws it, and fails when the picture in the app
 * is another one. After a change of the widget, `MYOON_PREVIEW=write` puts the new one in its place.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h852dp-xxhdpi")
class WidgetPreviewTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    /** A cover of our own: hills at dusk. */
    private fun dusk(): Bitmap = Bitmap.createBitmap(720, 720, Bitmap.Config.ARGB_8888).also { bitmap ->
        val canvas = Canvas(bitmap)
        fun fill(top: Float, bottom: Float, vararg colors: Pair<Float, String>) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
            shader = LinearGradient(0f, top, 0f, bottom, colors.map { Color.parseColor(it.second) }.toIntArray(), colors.map { it.first }.toFloatArray(), Shader.TileMode.CLAMP)
        }
        canvas.drawPaint(fill(0f, 560f, 0f to "#1D1650", 0.38f to "#4C2C92", 0.68f to "#B34A8C", 0.88f to "#F4845F", 1f to "#FFC184"))
        val star = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        for ((x, y, r) in listOf(Triple(96, 92, 3f), Triple(210, 168, 2f), Triple(318, 64, 2.5f), Triple(470, 130, 2f), Triple(590, 84, 3f), Triple(652, 214, 2f), Triple(150, 262, 2f))) {
            star.alpha = (110 + r * 45).toInt()
            canvas.drawCircle(x.toFloat(), y.toFloat(), r, star)
        }
        canvas.drawCircle(392f, 424f, 118f, fill(306f, 542f, 0f to "#FFF4DC", 1f to "#FFB676"))
        fun hills(color: String, dark: String, start: Float, vararg curve: Float) = canvas.drawPath(
            Path().apply {
                moveTo(0f, start)
                for (i in curve.indices step 6) cubicTo(curve[i], curve[i + 1], curve[i + 2], curve[i + 3], curve[i + 4], curve[i + 5])
                lineTo(720f, 720f); lineTo(0f, 720f); close()
            },
            fill(430f, 720f, 0f to color, 1f to dark),
        )
        hills("#8A3A86", "#5B2A75", 470f, 90f, 410f, 190f, 430f, 290f, 486f, 400f, 546f, 520f, 420f, 720f, 452f)
        hills("#5A2A78", "#3A1C5C", 560f, 130f, 480f, 250f, 540f, 370f, 566f, 500f, 594f, 610f, 520f, 720f, 540f)
        hills("#2F1A55", "#170D30", 640f, 160f, 600f, 280f, 570f, 420f, 622f, 540f, 666f, 640f, 640f, 720f, 610f)
    }

    private val song = NowPlayingState("Judul lagu", "Nama artis", null, playing = true, id = "x")

    private fun widget(w: Int, h: Int) = WidgetOnScreen(context, w, h, song, WidgetCover.of(dusk()), art = WidgetArt(context, 24f, cut = true)).shot(24f)

    @Test
    fun thePreviewIsTheWidgetItself() {
        val now = widget(344, 168)
        if (System.getenv("MYOON_PREVIEW") == "write") {
            @Suppress("DEPRECATION")
            File("src/main/res/drawable-nodpi/widget_preview.webp").outputStream().use { now.compress(Bitmap.CompressFormat.WEBP, 92, it) }
        }
        val inApp = if (System.getenv("MYOON_PREVIEW") == "write") BitmapFactory.decodeFile("src/main/res/drawable-nodpi/widget_preview.webp")
        else BitmapFactory.decodeResource(context.resources, R.drawable.widget_preview, BitmapFactory.Options().apply { inScaled = false })
        assertEquals("size", now.width to now.height, inApp.width to inApp.height)
        // The file is compressed, so parts are compared, not pixels: 8 × 8 of them make a part of less than 3 dp.
        val other = (0 until now.height / 8).sumOf { y ->
            (0 until now.width / 8).count { x -> listOf(16, 8, 0).any { abs(mean(now, x * 8, y * 8, it) - mean(inApp, x * 8, y * 8, it)) > 10 } }
        }
        assertTrue("$other parts differ: draw the preview again", other == 0)
    }

    private fun mean(b: Bitmap, x: Int, y: Int, shift: Int): Int {
        val part = IntArray(64).also { b.getPixels(it, 0, 8, x, y, 8, 8) }
        // Where the corners are cut the colour does not matter.
        return part.sumOf { (it ushr 24) * (it shr shift and 0xFF) / 255 } / 64
    }
}
