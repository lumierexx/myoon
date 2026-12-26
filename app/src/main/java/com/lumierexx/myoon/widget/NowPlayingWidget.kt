// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.util.SizeF
import android.widget.RemoteViews
import androidx.core.os.BundleCompat
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.kind
import com.lumierexx.myoon.playback.PlaybackService
import kotlin.math.min
import kotlin.math.sqrt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Home-screen widget: the current (or last) song with previous, play/pause and next. It is drawn when the song,
 * "playing" or its own size changes, and at no other time.
 */
@UnstableApi
class NowPlayingWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = finishLater(context) { draw(context) }

    /** Pulled to another size, which has a picture of its own. */
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = finishLater(context) { draw(context) }

    /** The last widget is gone. */
    override fun onDisabled(context: Context) {
        drawn = null
    }

    override fun onReceive(context: Context, intent: Intent) {
        val press: (Player) -> Unit = when (intent.action) {
            ACTION_PREVIOUS -> Player::seekToPrevious
            ACTION_NEXT -> Player::seekToNext
            ACTION_PAUSE -> Player::pause
            else -> return super.onReceive(context, intent)
        }
        finishLater(context) { withContext(Dispatchers.Main) { control(context.applicationContext, press) } }
    }

    private fun finishLater(context: Context, work: suspend CoroutineScope.() -> Unit) {
        // Null only when called directly, outside a broadcast.
        val pending: PendingResult? = goAsync()
        context.appGraph.appScope.launch {
            try {
                withTimeoutOrNull(BROADCAST_MS, work)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "widget: ${e.kind()}")
            } finally {
                pending?.finish()
            }
        }
    }

    /** Presses a button through a short-lived controller; a closed service first gets its queue back. */
    private suspend fun control(app: Context, press: (Player) -> Unit) {
        val future = MediaController.Builder(app, SessionToken(app, ComponentName(app, PlaybackService::class.java))).buildAsync()
        try {
            val controller = future.await()
            withTimeoutOrNull(RESTORE_MS) { while (controller.mediaItemCount == 0) delay(50) }
            press(controller)
            // Let the service act and save before it may close again.
            delay(SETTLE_MS)
            // The process may have ended while playing: then "pause" only corrects the button.
            app.appGraph.nowPlaying.run { last()?.let { publish(it.copy(playing = controller.isActive)) } }
        } finally {
            MediaController.releaseFuture(future)
        }
    }

    companion object {
        private const val TAG = "MyoonWidget"
        internal const val ACTION_PREVIOUS = "com.lumierexx.myoon.widget.PREVIOUS"
        internal const val ACTION_NEXT = "com.lumierexx.myoon.widget.NEXT"
        internal const val ACTION_PAUSE = "com.lumierexx.myoon.widget.PAUSE"
        private const val BROADCAST_MS = 8_000L
        private const val RESTORE_MS = 3_000L
        private const val SETTLE_MS = 400L

        /** How long the last song stays on the widget while the cover of the next one loads. */
        private const val COVER_WAIT_MS = 1_200L

        /** Android lets the pictures of a widget take one and a half times the pixels of the screen; a bit less to be safe. */
        private const val SCREENS = 1.2f
        private const val MAX_SIZES = 6

        /** The pictures of the current song: "play" and "pause" need no new ones. [final]: with its cover, if it has one. */
        private class Drawn(val key: Any, val pictures: Map<SizeF, Bitmap>, val final: Boolean)

        @Volatile private var drawn: Drawn? = null

        /** Shows the current song on every widget there is. */
        suspend fun draw(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val widgets = manager.getAppWidgetIds(ComponentName(context, NowPlayingWidget::class.java)).associateWith { manager.sizes(it) }
            if (widgets.isEmpty()) return
            val state = context.appGraph.nowPlaying.shown()
            val words = WidgetViews.words(context, state)
            val sizes = widgets.values.flatten().distinct()
            val font = context.resources.configuration.fontScale
            val metrics = context.resources.displayMetrics
            val plans = sizes.associateWith { WidgetPlan.of(it.width.coerceIn(40f, 1000f), it.height.coerceIn(30f, 1000f), words, font, metrics.density) }
            val key = listOf(state?.copy(playing = false), sizes.toSet(), font, metrics.density)

            suspend fun pictures(cover: WidgetCover): Map<SizeF, Bitmap> = withContext(Dispatchers.Default) {
                val most = SCREENS * metrics.widthPixels * metrics.heightPixels / widgets.values.maxOf { it.size }
                val art = WidgetViews.art(context)
                plans.mapValues { (_, plan) -> art.draw(plan, cover, min(metrics.density, sqrt(most / (plan.w * plan.h)))) }
            }

            fun push(drawing: Drawn) = synchronized(this) {
                // The song or the size of a widget changed meanwhile: that is drawn next, and must not be drawn over.
                val current = widgets.filter { (id, own) -> manager.sizes(id) == own }
                if (current.isEmpty() || context.appGraph.nowPlaying.last() != state) return@synchronized
                drawn = drawing
                val views = plans.mapValues { (size, plan) -> WidgetViews.of(context, state, words, plan, drawing.pictures.getValue(size)) }
                for ((id, own) in current) manager.updateAppWidget(id, together(own.associateWith(views::getValue)))
            }

            suspend fun show(cover: WidgetCover, final: Boolean) = push(Drawn(key, pictures(cover), final))

            val known = drawn?.takeIf { it.key == key }
            if (known != null) push(known)
            if (known?.final == true) return
            val address = state?.artworkUrl ?: return show(if (state == null) WidgetCover.NO_SONG else WidgetCover.NONE, final = true)
            coroutineScope {
                val loading = async { WidgetCover.load(context, address) }
                if (known == null) {
                    val soon = withTimeoutOrNull(COVER_WAIT_MS) { loading.await() }
                    show(soon ?: WidgetCover.NONE, final = soon != null)
                    if (soon != null) return@coroutineScope
                }
                loading.await()?.let { show(it, final = true) }
            }
        }

        /** The sizes the widget has upright and sideways, in dp. */
        private fun AppWidgetManager.sizes(id: Int): List<SizeF> {
            val options = getAppWidgetOptions(id)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val exact = BundleCompat.getParcelableArrayList(options, AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
                if (!exact.isNullOrEmpty()) return exact.distinct().take(MAX_SIZES)
            }
            fun size(width: String, height: String) = SizeF(options.getInt(width).toFloat(), options.getInt(height).toFloat())
            return listOf(
                size(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT),
                size(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT),
            ).distinct().filter { it.width > 0 && it.height > 0 }.ifEmpty { listOf(SizeF(320f, 150f)) }
        }

        /** One widget for all its sizes: Android shows the one that fits. */
        private fun together(views: Map<SizeF, RemoteViews>): RemoteViews = when {
            views.size == 1 -> views.values.first()
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> RemoteViews(views)
            else -> RemoteViews(views.maxBy { it.key.width / it.key.height }.value, views.minBy { it.key.width / it.key.height }.value)
        }
    }
}
