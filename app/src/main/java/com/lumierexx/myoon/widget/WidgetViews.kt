// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.util.TypedValue
import android.view.KeyEvent
import android.view.View
import android.widget.RemoteViews
import androidx.media3.common.util.UnstableApi
import com.lumierexx.myoon.AppRequest
import com.lumierexx.myoon.R
import com.lumierexx.myoon.playback.PlayButtonReceiver
import com.lumierexx.myoon.ui.components.shownName
import kotlin.math.min
import kotlin.math.roundToInt

/** Words and buttons of the widget, on top of its picture ([WidgetArt]). */
@UnstableApi
internal object WidgetViews {
    /** Radius of the widget's corners in dp: the phone's own from Android 12 on. */
    fun corner(context: Context): Float =
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) 24f
        else context.resources.run { getDimension(android.R.dimen.system_app_widget_background_radius) / displayMetrics.density }

    /** Before Android 12 nothing cuts the corners of a widget but the widget. */
    fun art(context: Context) = WidgetArt(context, corner(context), cut = Build.VERSION.SDK_INT < Build.VERSION_CODES.S)

    fun words(context: Context, state: NowPlayingState?): WidgetWords {
        if (state == null) return WidgetWords(context.getString(R.string.widget_empty_title), context.getString(R.string.widget_empty), empty = true)
        val name = shownName(state.title, state.artist)
        return WidgetWords(name.title.take(MAX_TEXT), name.artist.take(MAX_TEXT), empty = false)
    }

    fun of(context: Context, state: NowPlayingState?, words: WidgetWords, plan: WidgetPlan, picture: Bitmap): RemoteViews {
        val layout = when (plan) {
            is WidgetPlan.Tall -> R.layout.widget_tall
            is WidgetPlan.Wide -> R.layout.widget_wide
            is WidgetPlan.Row, is WidgetPlan.Mini -> R.layout.widget_row
        }
        return RemoteViews(context.packageName, layout).apply {
            val density = context.resources.displayMetrics.density
            fun pad(id: Int, left: Float, top: Float, right: Float, bottom: Float) =
                setViewPadding(id, (left * density).roundToInt(), (top * density).roundToInt(), (right * density).roundToInt(), (bottom * density).roundToInt())
            fun show(id: Int, visible: Boolean) = setViewVisibility(id, if (visible) View.VISIBLE else View.GONE)
            fun text(id: Int, words: String, size: Float) {
                show(id, size > 0)
                if (size > 0) setTextViewText(id, words)
                if (size > 0) setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, size)
            }
            /** The button's image fills a view of [view] dp; it is as large as the plan says. */
            fun button(view: Float) = (view / 2 - plan.button).let { pad(R.id.widget_play, it, it, it, it) }

            setImageViewBitmap(R.id.widget_picture, picture)
            text(R.id.widget_title, words.title, plan.title)
            text(R.id.widget_artist, words.artist, plan.artist)
            var previous = !words.empty
            var next = !words.empty
            when (plan) {
                is WidgetPlan.Tall -> {
                    pad(R.id.widget_words, plan.side, 0f, plan.side, plan.bottom)
                    // The outer buttons are 16 dp lower than the middle one, and 48 dp high.
                    pad(R.id.widget_controls, 0f, 0f, 0f, plan.h - plan.low - 40)
                    button(60f)
                    previous = previous && plan.big
                    next = previous
                }
                is WidgetPlan.Wide -> {
                    setInt(R.id.widget_title, "setMaxLines", plan.lines)
                    pad(R.id.widget_words, plan.left - 12, 0f, plan.right - 12, 0f)
                    // On a tablet the three stay together.
                    pad(R.id.widget_controls, 0f, plan.gap, (plan.room - MAX_SPREAD).coerceAtLeast(0f), 0f)
                    button(52f)
                    show(R.id.widget_play, !words.empty)
                    text(R.id.widget_search, context.getString(R.string.shortcut_search), if (words.empty) min(plan.title * 0.82f, 18f) else 0f)
                }
                is WidgetPlan.Row -> {
                    pad(R.id.widget_controls, plan.left, 0f, plan.right, 0f)
                    button(48f)
                    next = plan.next
                }
                is WidgetPlan.Mini -> {
                    pad(R.id.widget_controls, 0f, 0f, plan.right, 0f)
                    button(48f)
                    next = false
                }
            }
            if (plan !is WidgetPlan.Row && plan !is WidgetPlan.Mini) show(R.id.widget_previous, previous)
            show(R.id.widget_next, next)

            setOnClickPendingIntent(android.R.id.background, open(context, if (words.empty) AppRequest.Search else AppRequest.Player))
            if (words.empty) {
                setContentDescription(android.R.id.background, "${words.title} ${words.artist}")
                setImageViewResource(R.id.widget_play, R.drawable.ic_widget_search)
                setContentDescription(R.id.widget_play, context.getString(R.string.shortcut_search))
                for (id in listOf(R.id.widget_play) + if (plan is WidgetPlan.Wide) listOf(R.id.widget_search) else emptyList()) {
                    setOnClickPendingIntent(id, open(context, AppRequest.Search))
                }
            } else {
                setContentDescription(android.R.id.background, if (words.artist.isBlank()) words.title else context.getString(R.string.widget_song, words.title, words.artist))
                val playing = state?.playing == true
                setImageViewResource(R.id.widget_play, if (playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
                setContentDescription(R.id.widget_play, context.getString(if (playing) R.string.action_pause else R.string.action_play))
                setOnClickPendingIntent(R.id.widget_play, if (playing) press(context, NowPlayingWidget.ACTION_PAUSE) else play(context))
                if (previous) setOnClickPendingIntent(R.id.widget_previous, press(context, NowPlayingWidget.ACTION_PREVIOUS))
                if (next) setOnClickPendingIntent(R.id.widget_next, press(context, NowPlayingWidget.ACTION_NEXT))
            }
        }
    }

    private fun open(context: Context, request: AppRequest): PendingIntent =
        PendingIntent.getActivity(context, 0, AppRequest.intent(context, request), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun press(context: Context, action: String): PendingIntent =
        PendingIntent.getBroadcast(context, 0, Intent(context, NowPlayingWidget::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE)

    /** The way a headset starts playback: it may start the service while Myōon is closed. */
    private fun play(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(Intent.ACTION_MEDIA_BUTTON)
            .setClass(context, PlayButtonReceiver::class.java)
            .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY)),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Longer than any widget shows; the words come from outside. */
    private const val MAX_TEXT = 200

    /** Farthest the outer buttons of 4×2 are apart. */
    private const val MAX_SPREAD = 200f
}
