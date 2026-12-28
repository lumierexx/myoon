// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.widget

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.KeyEvent
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.AppRequest
import com.lumierexx.myoon.R
import com.lumierexx.myoon.core.discover.CoverLight
import com.lumierexx.myoon.playback.PlayButtonReceiver
import kotlin.math.roundToInt
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The widget at every size it can be pulled to: what is on it, whether it can be read and pressed, and what a press does. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h852dp-xhdpi")
class NowPlayingWidgetTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val app = shadowOf(context)
    private val d = 2f
    private val long = NowPlayingState("DJ CONTOH X LAGU X MELODI PELAN BARU", "Kanal Contoh", null, playing = false, id = "a")
    private val short = NowPlayingState("LOUD!", "Beats2Beats", null, playing = true, id = "b")
    private val sizes = listOf(
        // One cell, which only some launchers allow.
        56 to 56, 72 to 168,
        110 to 40, 168 to 48, 168 to 76, 220 to 110, 230 to 76, 250 to 60, 254 to 76, 276 to 110, 290 to 60, 344 to 44, 344 to 76, 344 to 100, 344 to 104, 344 to 130, 344 to 168, 378 to 210,
        140 to 140, 168 to 168, 235 to 140, 254 to 168, 168 to 260, 344 to 260, 344 to 420, 520 to 112, 640 to 220, 640 to 400,
    )

    private fun everywhere(check: (WidgetOnScreen, String) -> Unit) {
        for ((w, h) in sizes) for (font in listOf(0.85f, 1f, 1.3f, 2f)) for (state in listOf(long, short, null)) {
            check(WidgetOnScreen(context, w, h, state, font = font), "$w × $h, font $font, ${state?.title}")
        }
    }

    private fun RectF.dp() = "${left / d}, ${top / d} to ${right / d}, ${bottom / d}"

    @Test
    fun theFormFollowsTheSize() {
        fun at(w: Int, h: Int) = WidgetOnScreen(context, w, h, long).plan
        assertTrue(at(168, 168) is WidgetPlan.Tall)
        assertTrue(at(344, 76) is WidgetPlan.Row)
        assertTrue(at(344, 168) is WidgetPlan.Wide)
        assertTrue("2×1", at(168, 76) is WidgetPlan.Mini)
        assertTrue("3×2", at(254, 168) is WidgetPlan.Tall)
        assertTrue("4×3", (at(344, 260) as WidgetPlan.Tall).big)

        fun shown(w: Int, h: Int) = WidgetOnScreen(context, w, h, long).run { listOfNotNull(title, artist).size to buttons.size }
        assertEquals("2×2: title, play", 1 to 1, shown(168, 168))
        assertEquals("4×1: title, artist, play, next", 2 to 2, shown(344, 76))
        assertEquals("4×2: title, artist, all three", 2 to 3, shown(344, 168))
    }

    @Test
    fun everyButtonIsWholeAndFingerSizedAndNothingLiesOnAnother() = everywhere { widget, at ->
        val whole = RectF(0f, 0f, widget.w * d, widget.h * d)
        val high = minOf(48f, widget.h.toFloat())
        val places = widget.buttons.associateWith(widget::place)
        assertTrue(at, places.isNotEmpty())
        for ((button, place) in places) {
            assertTrue("$at: ${button.contentDescription} at ${place.dp()}", place.width() >= 48 * d - 1 && place.height() >= 48 * d - 1)
            assertTrue("$at: ${button.contentDescription} outside, ${place.dp()}", place.left >= -1 && place.right <= whole.right + 1)
            place.intersect(whole)
            assertTrue("$at: ${button.contentDescription} cut to ${place.dp()}", place.height() >= high * d - 1)
        }
        // The white circle itself, not the invisible rest of its view.
        val circle = widget.find(R.id.widget_play)?.let { play ->
            widget.place(play).apply { inset((width() - (play.width - play.paddingLeft - play.paddingRight)) / 2, (height() - (play.height - play.paddingTop - play.paddingBottom)) / 2) }
        }
        if (circle != null) {
            assertEquals("$at: the circle", widget.plan.button * 2 * d, circle.width(), 1.5f)
            assertEquals("$at: round", circle.width(), circle.height(), 1.5f)
            // The arc of the picture is drawn for a button that is there.
            (widget.plan as? WidgetPlan.Tall)?.let { assertEquals("$at: on the arc", it.low * d, circle.centerY(), 1.5f) }
        }
        if (circle != null) {
            assertTrue("$at: circle at ${circle.dp()}", circle.top >= 1 && circle.bottom <= whole.bottom - 1)
            for ((button, place) in places) if (button.id != R.id.widget_play) assertTrue("$at: circle on ${button.contentDescription}", !RectF.intersects(circle, place))
        }
        for (words in listOfNotNull(widget.title, widget.artist)) {
            val text = place(widget, words)
            assertTrue("$at: ${words.text} at ${text.dp()}", text.left >= 0 && text.right <= whole.right && text.top >= 0 && text.bottom <= whole.bottom)
            for (other in places.values + listOfNotNull(circle)) if (other !in places.values || words !in widget.buttons) {
                val bare = if (circle != null && other == places[widget.find(R.id.widget_play)]) circle else other
                assertTrue("$at: ${words.text} (${text.dp()}) under a button (${bare.dp()})", !RectF.intersects(text, bare))
            }
        }
    }

    /** Where the letters are, without the empty rest of the view. */
    private fun place(widget: WidgetOnScreen, view: TextView): RectF {
        val lines = view.layout
        val at = widget.place(view)
        return RectF(
            at.left + view.totalPaddingLeft + (0 until lines.lineCount).minOf { lines.getLineLeft(it) }, at.top + view.totalPaddingTop,
            at.left + view.totalPaddingLeft + (0 until lines.lineCount).maxOf { lines.getLineRight(it) }, at.top + view.totalPaddingTop + lines.height,
        )
    }

    @Test
    fun wordsAreNeverCutInHalfAndNeverTiny() = everywhere { widget, at ->
        val title = widget.title
        if (widget.plan is WidgetPlan.Mini) return@everywhere assertNull(at, title)
        for (words in listOfNotNull(title, widget.artist)) {
            assertTrue("$at: ${words.text} is ${words.textSize / d} dp", words.textSize / d >= 10f)
            assertTrue("$at: ${words.text} is ${words.layout.height} high in ${words.height}", words.layout.height <= words.height)
        }
        assertEquals(at, if (widget.plan is WidgetPlan.Wide && widget.h >= 150) 2 else 1, title!!.maxLines)
        for (words in listOfNotNull(title.takeIf { widget.state != long }, widget.artist.takeIf { widget.state == null })) {
            assertEquals("$at: ${words.text} is whole", 0, words.layout.run { getEllipsisCount(lineCount - 1) })
        }
        // The artist is never larger than the title.
        widget.artist?.let { assertTrue(at, it.textSize <= title.textSize) }
    }

    /** The font size of the phone counts, up to where there is no more room. */
    @Test
    fun aLargerFontMakesLargerWords() {
        for ((w, h) in listOf(168 to 168, 344 to 76, 344 to 168)) {
            fun size(font: Float) = WidgetOnScreen(context, w, h, short, font = font).title!!.textSize
            assertTrue("$w × $h", size(0.85f) < size(1f) && size(1f) < size(1.3f) && size(1.3f) <= size(2f))
        }
    }

    private fun plain(argb: Long, w: Int = 640, h: Int = 640) = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(argb.toInt()) }

    @Test
    fun wordsAreReadableOnEveryCover() {
        val rainbow = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888).also {
            Canvas(it).drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 640f, 360f, intArrayOf(-0x10000, -0x100, -0xff0001, -0xff01), null, Shader.TileMode.CLAMP) })
        }
        val covers = listOf(
            "white" to plain(0xFFFFFFFF), "black" to plain(0xFF000000), "grey" to plain(0xFF808080), "red" to plain(0xFFFF0000), "yellow" to plain(0xFFFFEE00), "green" to plain(0xFF00FF40),
            "cyan" to plain(0xFF00FFFF), "blue" to plain(0xFF0000FF), "pink" to plain(0xFFFFC0E0), "all colours" to rainbow,
        ).map { (name, bitmap) -> name to WidgetCover.of(bitmap) } + ("none" to WidgetCover.NONE)
        for ((name, cover) in covers) for ((w, h) in listOf(168 to 168, 344 to 76, 344 to 168, 344 to 260)) assertReadable(name, WidgetOnScreen(context, w, h, long, cover))
        for ((w, h) in listOf(168 to 168, 344 to 76, 344 to 168)) assertReadable("no song", WidgetOnScreen(context, w, h, null, WidgetCover.NO_SONG))
    }

    private fun assertReadable(name: String, widget: WidgetOnScreen) {
        for (view in listOfNotNull(widget.title, widget.artist)) {
            val at = place(widget, view)
            val color = view.currentTextColor
            val alpha = (color ushr 24) / 255.0
            var least = 99.0
            for (y in at.top.roundToInt() until at.bottom.roundToInt() step 3) for (x in at.left.roundToInt() until at.right.roundToInt() step 3) {
                val under = widget.picture.getPixel(x.coerceIn(0, widget.picture.width - 1), y.coerceIn(0, widget.picture.height - 1))
                val seen = listOf(16, 8, 0).fold(0) { all, s -> all or ((alpha * (color shr s and 0xFF) + (1 - alpha) * (under shr s and 0xFF)).toInt() shl s) }
                least = minOf(least, (CoverLight.luminance(seen) + 0.05) / (CoverLight.luminance(under) + 0.05))
            }
            assertTrue("$name, ${widget.w} × ${widget.h}: ${view.text} has a contrast of $least", least >= 4.5)
        }
    }

    /** Covers and sizes nobody thought of. */
    @Test
    fun anyCoverCanBeDrawnAtAnySize() {
        val random = Random(11)
        val covers = listOf(1 to 1, 16 to 9, 9 to 16, 1 to 900, 900 to 1, 320 to 180, 480 to 360, 544 to 544, 1280 to 720).map { (w, h) ->
            WidgetCover.of(Bitmap.createBitmap(IntArray(w * h) { 0xFF000000.toInt() or random.nextInt(0x1000000) }, w, h, Bitmap.Config.ARGB_8888))
        } + WidgetCover.NONE + WidgetCover.NO_SONG
        val art = WidgetArt(context, 24f, cut = true)
        repeat(250) {
            val w = random.nextInt(40, 1000).toFloat() + random.nextFloat()
            val h = random.nextInt(30, 600).toFloat() + random.nextFloat()
            val state = if (it % 9 == 0) null else long
            val plan = WidgetPlan.of(w, h, WidgetViews.words(context, state), listOf(0.85f, 1f, 2f)[it % 3], d)
            val picture = art.draw(plan, covers[it % covers.size], 0.4f)
            assertEquals("$w × $h", (w * 0.4f).roundToInt() to (h * 0.4f).roundToInt(), picture.width to picture.height)
        }
    }

    /** Widgets on Android 8 to 11 bring their own corners; later the phone cuts them all alike. */
    @Test
    @Config(sdk = [26, 30, 31, 36])
    fun theCornersAreRound() {
        for ((w, h) in listOf(168 to 168, 344 to 76, 344 to 168, 168 to 76)) {
            val widget = WidgetOnScreen(context, w, h, short, WidgetCover.of(plain(0xFFFFFFFF)))
            val corner = widget.picture.getPixel(0, 0) ushr 24
            if (android.os.Build.VERSION.SDK_INT < 31) assertEquals(0, corner) else {
                assertEquals(255, corner)
                assertTrue(widget.root.clipToOutline)
                // The background gets its size when it is drawn.
                widget.shot(0f)
                val outline = android.graphics.Outline().also { widget.root.outlineProvider.getOutline(widget.root, it) }
                assertEquals(WidgetViews.corner(context) * d, outline.radius, 0.5f)
            }
            assertEquals(255, widget.picture.getPixel(widget.picture.width / 2, widget.picture.height / 2) ushr 24)
        }
    }

    @Test
    fun playStartsLikeAHeadsetAndTheOthersGoToTheWidget() {
        fun pressed(widget: WidgetOnScreen, id: Int): Intent {
            // Only what the button sends: received, it would look for a player, which is not part of this test.
            widget.find(id)!!.performClick()
            return app.broadcastIntents.last()
        }
        val play = pressed(WidgetOnScreen(context, 344, 168, long), R.id.widget_play)
        assertEquals(PlayButtonReceiver::class.java.name, play.component?.className)
        assertEquals(Intent.ACTION_MEDIA_BUTTON, play.action)
        @Suppress("DEPRECATION")
        assertEquals(KeyEvent.KEYCODE_MEDIA_PLAY, play.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT)?.keyCode)

        val playing = WidgetOnScreen(context, 344, 168, short)
        assertEquals(NowPlayingWidget.ACTION_PAUSE, pressed(playing, R.id.widget_play).action)
        assertEquals(NowPlayingWidget.ACTION_NEXT, pressed(playing, R.id.widget_next).action)
        assertEquals(NowPlayingWidget.ACTION_PREVIOUS, pressed(playing, R.id.widget_previous).action)
        assertEquals(NowPlayingWidget::class.java.name, app.broadcastIntents.last().component?.className)
        playing.root.performClick()
        assertEquals(AppRequest.Player, AppRequest.from(app.nextStartedActivity))
    }

    @Test
    fun withoutASongEveryTouchOpensSearch() {
        for ((w, h) in listOf(168 to 168, 344 to 76, 344 to 168, 168 to 76, 344 to 260)) {
            val empty = WidgetOnScreen(context, w, h, null)
            assertEquals("one button", 1, empty.buttons.size)
            for (view in empty.buttons + empty.root) {
                view.performClick()
                assertEquals("$w × $h", AppRequest.Search, AppRequest.from(app.nextStartedActivity))
            }
            assertEquals("Mau dengar apa? Ketuk untuk mencari lagu", empty.root.contentDescription)
            assertTrue(empty.buttons.single().run { contentDescription ?: (this as TextView).text } == "Cari lagu")
        }
    }

    @Test
    fun aScreenReaderHearsTheSongAndEveryButton() {
        val widget = WidgetOnScreen(context, 344, 168, NowPlayingState("Kala Embun - KUPU KUPU KERTAS (Official Lyric Video)", "KalaEmbunVEVO", null, playing = true, id = "c"))
        // The clean name, as everywhere in Myōon.
        assertEquals("KUPU KUPU KERTAS, Kala Embun", widget.root.contentDescription)
        assertEquals("KUPU KUPU KERTAS", widget.title!!.text.toString())
        assertEquals(listOf("Lagu sebelumnya", "Jeda lagu", "Lagu berikutnya"), widget.buttons.map { it.contentDescription })
        assertEquals("Putar lagu", WidgetOnScreen(context, 168, 76, long).find(R.id.widget_play)!!.contentDescription)
        // Where there is no room for the words, they are still heard.
        assertEquals("LOUD!, Beats2Beats", WidgetOnScreen(context, 168, 76, short).root.contentDescription)
        for ((w, h) in listOf(344 to 76, 344 to 168, 344 to 260)) WidgetOnScreen(context, w, h, NowPlayingState("Tanpa artis", "", null, false, "d")).run {
            assertEquals("Tanpa artis", root.contentDescription)
            assertNull("no empty line", artist)
        }
        // It says nothing twice.
        for (view in listOf(widget.title!!, widget.artist!!, widget.find(R.id.widget_picture)!!)) assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, view.importantForAccessibility)
    }

    @Test
    fun aNameWithoutEndIsCut() {
        val widget = WidgetOnScreen(context, 344, 168, NowPlayingState("a".repeat(100_000), "b".repeat(100_000), null, false, "e"))
        assertTrue(widget.title!!.text.length <= 200 && widget.artist!!.text.length <= 200)
    }
}
