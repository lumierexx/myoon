// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import com.lumierexx.myoon.R

/** The widget at [w] × [h] dp, laid out the way a launcher does it. Without a [cover] its picture is left out. */
internal class WidgetOnScreen(
    context: Context,
    val w: Int,
    val h: Int,
    val state: NowPlayingState?,
    cover: WidgetCover? = null,
    font: Float = 1f,
    art: WidgetArt = WidgetViews.art(context),
) {
    private val d = context.resources.displayMetrics.density
    private val words = WidgetViews.words(context, state)
    val plan = WidgetPlan.of(w.toFloat(), h.toFloat(), words, font, d)
    val picture: Bitmap = if (cover == null) Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888) else art.draw(plan, cover, d)
    val root: View = WidgetViews.of(context, state, words, plan, picture).apply(context, FrameLayout(context)).apply {
        measure(exactly(w), exactly(h))
        layout(0, 0, measuredWidth, measuredHeight)
    }

    private fun exactly(dp: Int) = View.MeasureSpec.makeMeasureSpec((dp * d).toInt(), View.MeasureSpec.EXACTLY)

    /** Null when it is not there at this size. */
    fun find(id: Int): View? = root.findViewById<View>(id)?.takeIf { it.visibility == View.VISIBLE && (it.parent as View).visibility == View.VISIBLE }
    val title get() = find(R.id.widget_title) as TextView?
    val artist get() = find(R.id.widget_artist) as TextView?
    val buttons get() = listOf(R.id.widget_previous, R.id.widget_play, R.id.widget_next, R.id.widget_search).mapNotNull(::find)

    /** Where [view] is on the widget, in pixels. */
    fun place(view: View): RectF {
        var x = 0f
        var y = 0f
        var at = view
        while (at !== root) { x += at.left; y += at.top; at = at.parent as ViewGroup }
        return RectF(x, y, x + view.width, y + view.height)
    }

    /** As it looks, with corners of [corner] dp. */
    fun shot(corner: Float): Bitmap {
        val all = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
        val cut = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        Canvas(cut).drawRoundRect(
            0f, 0f, all.width.toFloat(), all.height.toFloat(), corner * d, corner * d,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(all, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) },
        )
        return cut
    }
}
