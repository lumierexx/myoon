// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.toBitmap
import com.lumierexx.myoon.core.discover.CoverAccent
import com.lumierexx.myoon.core.discover.CoverCrop
import com.lumierexx.myoon.core.discover.CoverFrame
import com.lumierexx.myoon.core.discover.CoverLight
import com.lumierexx.myoon.core.model.Covers
import com.lumierexx.myoon.ui.components.FRAME_SAMPLE
import com.lumierexx.myoon.ui.components.NoCoverLight
import com.lumierexx.myoon.ui.components.SAMPLE
import com.lumierexx.myoon.ui.components.inkOf
import com.lumierexx.myoon.ui.components.inkShare
import com.lumierexx.myoon.ui.components.neonOf
import com.lumierexx.myoon.ui.components.pixels
import com.lumierexx.myoon.ui.theme.MyoonColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A cover and what Pemutar makes of it: its [light], the colour of the [line] along its arc, and where it may be cut. */
internal class WidgetCover private constructor(
    /** Without bars at its edges; null: drawn by [WidgetArt] itself. */
    val picture: Bitmap?,
    val light: List<CoverLight.Tone>,
    val line: Color,
    /** 0 dark to 1 white along the lower edge, where the line needs less shade. */
    val bright: Float,
    private val crop: CoverCrop? = null,
) {
    /** Where the picture is cut in a box of [aspect], so that writing on it stays whole. */
    fun place(aspect: Float): CoverCrop.Place = crop?.place(aspect) ?: CoverCrop.Place.CENTRE

    companion object {
        /** A song without a cover, or one that could not be had. */
        val NONE = WidgetCover(null, NoCoverLight, MyoonColors.Silver, 0f)

        /** No song yet: Myōon's own light. */
        val NO_SONG = WidgetCover(
            null,
            listOf(CoverLight.Tone(0xFF3A2C78.toInt(), 0f), CoverLight.Tone(0xFF6B3216.toInt(), 1f), CoverLight.Tone(0xFF17375F.toInt(), 0.3f)),
            Color(0xFFB9A2FF), 0f,
        )

        /** The same files the notification loads, so nothing is downloaded twice; null when none can be had. */
        suspend fun load(context: Context, url: String): WidgetCover? {
            for (address in Covers.candidates(url, Covers.LARGE_PX)) {
                val request = ImageRequest.Builder(context).data(address).size(MAX_PX).precision(Precision.INEXACT).allowHardware(false).build()
                val image = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image ?: continue
                // Any file may be there. One that cannot be used must not keep the song from being shown.
                return withContext(Dispatchers.Default) { runCatching { of(image.toBitmap()) }.getOrNull() }
            }
            return null
        }

        fun of(file: Bitmap): WidgetCover {
            val whole = file.pixels(FRAME_SAMPLE)
            val frame = CoverFrame.detect(whole.argb, whole.width, whole.height).takeIf { it != CoverFrame.WHOLE }
                ?: CoverFrame.squareIn(whole.argb, whole.width, whole.height)
            val picture = if (frame == null) file else file.inside(frame)
            val few = picture.pixels(SAMPLE)
            val accent = CoverAccent.fromPixels(few.argb)?.let(::Color) ?: MyoonColors.Silver
            val bright = inkShare(CoverLight.rim(few.argb, few.width))
            return WidgetCover(
                picture, CoverLight.tones(few.argb, few.width).ifEmpty { NoCoverLight }, inkOf(neonOf(accent), bright), bright,
                // As on Pemutar: only a wide picture that fills its file.
                if (frame == null && file.width > file.height) CoverCrop.of(whole.argb, whole.width, whole.height) else null,
            )
        }

        private fun Bitmap.inside(frame: CoverFrame): Bitmap {
            val x = (frame.left * width).toInt()
            val y = (frame.top * height).toInt()
            return Bitmap.createBitmap(this, x, y, (frame.right * width).toInt() - x, (frame.bottom * height).toInt() - y)
        }

        private const val MAX_PX = 1280
    }
}
