// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.widget

import com.lumierexx.myoon.kind
import com.lumierexx.myoon.ui.components.shownName
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.util.SizeF
import android.view.KeyEvent
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.core.net.toUri
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.lumierexx.myoon.AppRequest
import com.lumierexx.myoon.R
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.core.discover.CoverAccent
import com.lumierexx.myoon.playback.ArtworkBitmapLoader
import com.lumierexx.myoon.playback.PlayButtonReceiver
import com.lumierexx.myoon.playback.PlaybackService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Home-screen widget: the current (or last) song with previous, play/pause and next. */
@UnstableApi
class NowPlayingWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = finishLater(context) {
        draw(context, context.appGraph.nowPlaying.last())
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        // Android 12+ picks the layout for the size by itself.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) onUpdate(context, manager, intArrayOf(id))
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
        private const val ACTION_PREVIOUS = "com.lumierexx.myoon.widget.PREVIOUS"
        private const val ACTION_NEXT = "com.lumierexx.myoon.widget.NEXT"
        private const val ACTION_PAUSE = "com.lumierexx.myoon.widget.PAUSE"
        private const val BROADCAST_MS = 8_000L
        private const val RESTORE_MS = 3_000L
        private const val SETTLE_MS = 400L
        private const val COVER_PX = 256
        private const val SAMPLE_PX = 32
        private const val LARGE_HEIGHT_DP = 110

        suspend fun draw(context: Context, state: NowPlayingState?) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, NowPlayingWidget::class.java))
            if (ids.isEmpty()) return
            // Song and buttons first; the cover may still have to be downloaded.
            val cover = state?.artworkUrl?.let { covers[it] }
            push(context, manager, ids, state, cover)
            if (cover != null || state?.artworkUrl == null) return
            val loaded = loadCover(context, state.artworkUrl) ?: return
            covers = mapOf(state.artworkUrl to loaded)
            push(context, manager, ids, state, loaded)
        }

        internal class Cover(val bitmap: Bitmap, val accent: Int?)

        /** Only the current one. */
        @Volatile private var covers: Map<String, Cover> = emptyMap()

        private suspend fun loadCover(context: Context, url: String): Cover? = try {
            val square = ArtworkBitmapLoader(context).loadBitmap(url.toUri()).await().scale(COVER_PX, COVER_PX)
            val pixels = IntArray(SAMPLE_PX * SAMPLE_PX)
            square.scale(SAMPLE_PX, SAMPLE_PX).getPixels(pixels, 0, SAMPLE_PX, 0, 0, SAMPLE_PX, SAMPLE_PX)
            Cover(rounded(square), CoverAccent.fromPixels(pixels))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }

        private fun rounded(square: Bitmap): Bitmap {
            val out = createBitmap(square.width, square.height)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(square, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
            val radius = square.width * 0.2f
            Canvas(out).drawRoundRect(0f, 0f, square.width.toFloat(), square.height.toFloat(), radius, radius, paint)
            return out
        }

        private fun push(context: Context, manager: AppWidgetManager, ids: IntArray, state: NowPlayingState?, cover: Cover?) {
            val small = views(context, R.layout.widget_small, state, cover)
            val large = views(context, R.layout.widget_large, state, cover)
            for (id in ids) {
                val shown = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    RemoteViews(mapOf(SizeF(120f, 40f) to small, SizeF(230f, LARGE_HEIGHT_DP.toFloat()) to large))
                } else {
                    val height = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
                    if (height >= LARGE_HEIGHT_DP) large else small
                }
                manager.updateAppWidget(id, shown)
            }
        }

        internal fun views(context: Context, layout: Int, state: NowPlayingState?, cover: Cover?): RemoteViews =
            RemoteViews(context.packageName, layout).apply {
                val name = state?.let { shownName(it.title, it.artist) }
                setTextViewText(R.id.widget_title, name?.title ?: context.getString(R.string.app_name))
                setTextViewText(R.id.widget_artist, name?.artist ?: context.getString(R.string.widget_empty))
                if (cover != null) setImageViewBitmap(R.id.widget_cover, cover.bitmap) else setImageViewResource(R.id.widget_cover, R.drawable.widget_no_cover)
                // The cover's colour falls over the dark surface from the left, like Pemutar's.
                setInt(R.id.widget_glow, "setColorFilter", cover?.accent ?: context.getColor(R.color.widget_silver))
                val buttons = if (state == null) View.GONE else View.VISIBLE
                for (id in listOf(R.id.widget_play, R.id.widget_next)) setViewVisibility(id, buttons)
                if (layout == R.layout.widget_large) {
                    setViewVisibility(R.id.widget_previous, buttons)
                    setOnClickPendingIntent(R.id.widget_previous, press(context, ACTION_PREVIOUS))
                }
                setOnClickPendingIntent(R.id.widget_next, press(context, ACTION_NEXT))
                val playing = state?.playing == true
                setImageViewResource(R.id.widget_play, if (playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
                setContentDescription(R.id.widget_play, context.getString(if (playing) R.string.action_pause else R.string.action_play))
                setOnClickPendingIntent(R.id.widget_play, if (playing) press(context, ACTION_PAUSE) else play(context))
                val open = if (state == null) AppRequest.Search else AppRequest.Player
                setOnClickPendingIntent(
                    R.id.widget_root,
                    PendingIntent.getActivity(context, 0, AppRequest.intent(context, open), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
                )
            }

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
    }
}
