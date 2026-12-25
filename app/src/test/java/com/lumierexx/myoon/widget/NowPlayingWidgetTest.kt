// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.widget

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.AppRequest
import com.lumierexx.myoon.R
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.playback.PlayButtonReceiver
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h852dp-xhdpi")
class NowPlayingWidgetTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val app = shadowOf(context)
    private val song = NowPlayingState("DJ CONTOH X LAGU X MELODI PELAN BARU", "Kanal Contoh", null, playing = false)

    private fun inflate(layout: Int, state: NowPlayingState?, w: Int, h: Int, cover: Bitmap? = null): View {
        val views = NowPlayingWidget.views(context, layout, state, cover?.let { NowPlayingWidget.Companion.Cover(it, Color.rgb(200, 90, 40)) })
        val root = views.apply(context, FrameLayout(context))
        val d = context.resources.displayMetrics.density
        val pw = (w * d).toInt(); val ph = (h * d).toInt()
        root.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, pw, ph)
        System.getenv("MYOON_SHOTS")?.let { dir ->
            val bmp = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888).also { it.eraseColor(Color.DKGRAY); root.draw(Canvas(it)) }
            File(dir).mkdirs()
            File(dir, "w-$w-$h-${state?.playing}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return root
    }

    private val cover get() = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(200, 90, 40)) }

    @Test
    fun playStartsLikeAHeadsetAndPauseGoesToTheWidget() {
        inflate(R.layout.widget_large, song, 340, 130, cover).findViewById<View>(R.id.widget_play).performClick()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        val play = app.broadcastIntents.last { it.component?.className == PlayButtonReceiver::class.java.name }
        assertEquals(Intent.ACTION_MEDIA_BUTTON, play.action)
        @Suppress("DEPRECATION")
        assertEquals(KeyEvent.KEYCODE_MEDIA_PLAY, play.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT)?.keyCode)

        val playing = inflate(R.layout.widget_small, song.copy(playing = true), 340, 64, cover)
        assertEquals("Jeda lagu", playing.findViewById<View>(R.id.widget_play).contentDescription)
    }

    @Test
    fun withoutASongItOnlyOpensSearch() {
        val empty = inflate(R.layout.widget_large, null, 340, 130)
        assertEquals("Ketuk untuk memilih lagu", empty.findViewById<TextView>(R.id.widget_artist).text.toString())
        for (id in listOf(R.id.widget_play, R.id.widget_next, R.id.widget_previous)) assertEquals(View.GONE, empty.findViewById<View>(id).visibility)
        empty.performClick()
        assertEquals(AppRequest.Search, AppRequest.from(app.nextStartedActivity))
    }

    @Test
    fun everyButtonKeepsAFingerSizedTargetInANarrowWidget() {
        val root = inflate(R.layout.widget_large, song, 250, 110, cover)
        val d = context.resources.displayMetrics.density
        for (id in listOf(R.id.widget_previous, R.id.widget_play, R.id.widget_next)) {
            val button = root.findViewById<View>(id)
            assertTrue(button.height >= 48 * d - 1 && button.width >= 40 * d - 1)
            // Whole, not cut off by its row.
            assertTrue(button.right <= (button.parent as View).width)
        }
    }

    @Test
    fun theLastSongIsKeptForAClosedApp() {
        val now = context.appGraph.nowPlaying
        now.publish(song)
        assertEquals(song, now.last())
        now.publish(null)
        assertNull(now.last())
    }
}
