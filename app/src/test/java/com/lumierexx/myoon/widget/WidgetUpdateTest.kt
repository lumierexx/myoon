// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.widget

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.util.SizeF
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.R
import com.lumierexx.myoon.appGraph
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** When the widget is drawn, and when it is not: on a home screen of Robolectric's, through Android's own widget manager. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h852dp-xhdpi")
class WidgetUpdateTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val manager = AppWidgetManager.getInstance(context)
    private val home = shadowOf(manager)
    private val now get() = context.appGraph.nowPlaying
    private val slow = ServerSocket(0, 5, InetAddress.getLoopbackAddress())
    private val slowCover = "http://127.0.0.1:${slow.localPort}/cover.png"

    /** One for everyone who asked for [slowCover], in that order. */
    private val asking = CopyOnWriteArrayList<CountDownLatch>()
    @Volatile private var fast = false

    /** Answers everyone, also those who have yet to ask. */
    private fun answerAll() {
        fast = true
        asking.forEach(CountDownLatch::countDown)
    }

    private fun png(argb: Long): ByteArray =
        ByteArrayOutputStream().also { Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(argb.toInt()) }.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

    private fun song(name: String, cover: String?, playing: Boolean = true) = NowPlayingState(name, "Artis", cover, playing, name)
    private fun file(name: String, argb: Long) = "file://" + File(context.cacheDir, name).apply { writeBytes(png(argb)) }.path

    @Before
    fun prepare() {
        // Robolectric builds the views of a widget on the thread that updates it. Its fonts and pictures must have
        // been used on the main thread before, or the process ends.
        WidgetOnScreen(context, 344, 168, null, WidgetCover.NO_SONG).shot(0f)
        BitmapFactory.decodeByteArray(png(0xFF000000), 0, png(0xFF000000).size)
        NowPlayingWidget().onDisabled(context)
        // Every update makes a view of its own, so one can be told from the next.
        home.setAlwaysRecreateViewsDuringUpdate(true)
        thread(isDaemon = true) {
            while (true) {
                val client = runCatching { slow.accept() }.getOrNull() ?: break
                val answer = CountDownLatch(1).also(asking::add)
                if (fast) answer.countDown()
                thread(isDaemon = true) {
                    client.use {
                        val read = it.getInputStream().bufferedReader()
                        while (!read.readLine().isNullOrEmpty()) Unit
                        answer.await()
                        val body = png(0xFF20C040)
                        it.getOutputStream().run { write("HTTP/1.1 200 OK\r\nContent-Type: image/png\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(body); flush() }
                    }
                }
            }
        }
    }

    @After
    fun close() {
        slow.close()
        answerAll()
    }

    private fun put(id: Int, vararg sizes: SizeF) {
        home.bindAppWidgetId(id, ComponentName(context, NowPlayingWidget::class.java))
        pull(id, *sizes)
    }

    /** Upright first, then sideways. */
    private fun pull(id: Int, vararg sizes: SizeF) {
        val options = Bundle().apply {
            if (Build.VERSION.SDK_INT >= 31) putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(*sizes))
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, sizes.first().width.toInt())
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, sizes.first().height.toInt())
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, sizes.last().width.toInt())
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, sizes.last().height.toInt())
        }
        manager.updateAppWidgetOptions(id, options)
        NowPlayingWidget().onAppWidgetOptionsChanged(context, manager, id, options)
    }

    private fun view(id: Int = 1): View = home.getViewFor(id)
    private fun picture(id: Int = 1): Bitmap? = (view(id).findViewById<ImageView>(R.id.widget_picture)?.drawable as? BitmapDrawable)?.bitmap
    private fun title(id: Int = 1) = view(id).findViewById<TextView>(R.id.widget_title)?.text?.toString()
    private fun button(id: Int = 1) = view(id).findViewById<View>(R.id.widget_play)?.contentDescription

    private fun waitFor(what: String, done: () -> Boolean) {
        repeat(1_000) {
            shadowOf(Looper.getMainLooper()).idle()
            if (runCatching(done).getOrDefault(false)) return
            Thread.sleep(10)
        }
        throw AssertionError(what)
    }

    /** Long enough for an update that should not come. */
    private fun rest() = repeat(40) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(10) }

    @Test
    fun itIsDrawnForAnotherSongAndForPauseAndForNothingElse() {
        put(1, SizeF(344f, 168f))
        waitFor("no song yet") { title() == "Mau dengar apa?" }
        val song = song("Satu", file("red.png", 0xFFD02020))
        now.publish(song)
        waitFor("the song") { title() == "Satu" && button() == "Jeda lagu" }
        val drawn = view()
        val picture = picture()

        repeat(5) { now.publish(song.copy()) }
        rest()
        assertSame("the same song again", drawn, view())

        now.publish(song.copy(playing = false))
        waitFor("paused") { button() == "Putar lagu" }
        val paused = view()
        rest()
        assertSame("updated once", paused, view())
        assertSame("only the button is another one", picture, picture())

        now.publish(song("Dua", file("blue.png", 0xFF2040D0)))
        waitFor("the next song") { title() == "Dua" }
        assertNotSame(picture, picture())
    }

    @Test
    fun everySizeHasItsOwnPicture() {
        put(1, SizeF(168f, 168f))
        put(2, SizeF(344f, 76f))
        now.publish(song("Satu", null))
        waitFor("both show it") { title(1) == "Satu" && title(2) == "Satu" }
        assertEquals(336 to 336, picture(1)!!.run { width to height })
        assertEquals(688 to 152, picture(2)!!.run { width to height })

        pull(1, SizeF(344f, 260f))
        waitFor("pulled larger") { picture(1)!!.width == 688 }
        assertEquals(View.VISIBLE, view(1).findViewById<View>(R.id.widget_previous).visibility)
        assertEquals("the other one is as it was", 688 to 152, picture(2)!!.run { width to height })
    }

    @Test
    fun aSlowCoverHoldsUpNeitherTheNameNorPause() {
        put(1, SizeF(344f, 168f))
        now.publish(song("Satu", file("red.png", 0xFFD02020)))
        waitFor("the first song") { title() == "Satu" }

        val next = song("Dua", slowCover)
        now.publish(next)
        waitFor("its name, without the cover") { title() == "Dua" }
        val without = picture()
        now.publish(next.copy(playing = false))
        val asked = System.nanoTime()
        waitFor("paused") { button() == "Putar lagu" }
        assertTrue("at once", System.nanoTime() - asked < 900_000_000L)
        assertSame(without, picture())

        answerAll()
        waitFor("the cover") { picture() !== without }
        assertEquals("green", 0x20C040, picture()!!.getPixel(60, 60) and 0xFFFFFF)
        assertEquals("Putar lagu", button())
    }

    /** Pulled to another size while the cover still loads: the picture for the old size comes last. */
    @Test
    fun aPictureForAnOldSizeIsNotShown() {
        put(1, SizeF(168f, 168f))
        waitFor("no song yet") { title() == "Mau dengar apa?" }
        now.publish(song("Satu", slowCover))
        waitFor("its name, without the cover") { title() == "Satu" }
        pull(1, SizeF(344f, 168f))
        waitFor("the new size") { picture()!!.width == 688 && asking.size == 2 }

        val without = picture()
        asking[1].countDown()
        waitFor("with the cover") { picture() !== without }
        val drawn = view()
        asking[0].countDown()
        rest()
        assertSame(drawn, view())
        assertEquals(688, picture()!!.width)
    }

    /** Android refuses a widget whose pictures take more than one and a half screens. */
    @Test
    fun hugeWidgetsStayWithinAndroidsLimit() {
        put(1, SizeF(380f, 800f), SizeF(820f, 340f))
        now.publish(song("Satu", file("red.png", 0xFFD02020)))
        waitFor("drawn") { title() == "Satu" }
        val drawn = NowPlayingWidget::class.java.getDeclaredField("drawn").run { isAccessible = true; get(null) }!!
        @Suppress("UNCHECKED_CAST")
        val pictures = drawn.javaClass.getMethod("getPictures").run { isAccessible = true; invoke(drawn) } as Map<SizeF, Bitmap>
        assertEquals(2, pictures.size)
        val screen = context.resources.displayMetrics
        assertTrue(pictures.values.sumOf { it.byteCount } <= 1.5 * 4 * screen.widthPixels * screen.heightPixels)
        for ((size, picture) in pictures) assertEquals("not distorted", size.width / size.height, picture.width / picture.height.toFloat(), 0.01f)
    }

    /** Android 8 to 11 choose by how the phone is held. */
    @Test
    @Config(sdk = [26, 30])
    fun olderPhonesHaveOneUprightAndOneSideways() {
        put(1, SizeF(168f, 168f), SizeF(344f, 76f))
        now.publish(song("Satu", null))
        waitFor("drawn") { title() == "Satu" }
        assertEquals(336 to 336, picture()!!.run { width to height })

        RuntimeEnvironment.setQualifiers("+land")
        now.publish(song("Dua", null))
        waitFor("drawn again") { title() == "Dua" }
        assertEquals(688 to 152, picture()!!.run { width to height })
    }

    /** Some launchers say nothing about the size at first, and some nonsense. */
    @Test
    fun aLauncherThatGivesNoSizeOrAStrangeOneGetsAWidget() {
        home.bindAppWidgetId(1, ComponentName(context, NowPlayingWidget::class.java))
        now.publish(song("Satu", null))
        waitFor("without a size") { title() == "Satu" }
        for (strange in listOf(SizeF(0f, 0f), SizeF(1f, 9_000f), SizeF(100_000f, 100_000f), SizeF(-5f, 80f))) {
            pull(1, strange)
            now.publish(song("$strange", null))
            waitFor("$strange") { view().contentDescription == "$strange, Artis" }
        }
    }

    @Test
    fun withoutWidgetsNothingIsDrawn() {
        now.publish(song("Satu", null))
        rest()
        assertSame(null, NowPlayingWidget::class.java.getDeclaredField("drawn").run { isAccessible = true; get(null) })
    }
}
