// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.player

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.lyrics.LyricLine
import com.lumierexx.myoon.data.PlayerLook
import java.nio.ByteBuffer
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** One sung line after the other, frame by frame. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h852dp-xhdpi")
class LineChangeTest {
    @get:Rule val rule = createComposeRule()

    @Before
    fun meetABufferOnThisThread() = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).copyPixelsToBuffer(ByteBuffer.allocate(4))

    private val scene by lazy { StageScene(rule) }

    /** The light of the words, row by row, on a page that is nearly black. */
    private fun rows(): List<Int> {
        val b = scene.picture()
        val card = scene.card!!
        val page = Color.green(b.getPixel(4, card.center.y.toInt()))
        return (card.top.toInt() + 4 until card.bottom.toInt() - 4 step 3).map { y ->
            (20 until b.width - 20 step 3).sumOf { x -> (Color.green(b.getPixel(x, y)) - page - 12).coerceAtLeast(0) }
        }
    }

    private fun change(look: PlayerLook) {
        scene.look = look
        // Black, so that light on the page is text.
        scene.cover = StageScene.drawn(Color.BLACK, Color.BLACK)
        scene.lyrics = StageScene.ready(
            LyricLine(50_000, "Hujan turun membawa cerita"), LyricLine(54_000, "Tentang kota yang tak pernah tidur malam ini"), LyricLine(58_000, "Dan kita di dalamnya"),
        )
        scene.position.longValue = 53_000
        scene.song()
        scene.show()
        repeat(8) { Thread.sleep(20); rule.mainClock.advanceTimeBy(60); rule.waitForIdle() }
        rule.mainClock.autoAdvance = false
        val still = rows()
        rule.runOnUiThread {
            scene.position.longValue = 54_020
            Snapshot.sendApplyNotifications()
        }
        var began = -1
        val way = mutableListOf(100)
        var last = still
        val whole = still.sum()
        repeat(24) { frame ->
            rule.mainClock.advanceTimeByFrame()
            val now = rows()
            if (began < 0 && now != still) began = frame
            way += now.sum() * 100 / whole
            assertTrue("$look: a step in $way", abs(now.sum() - last.sum()) < whole * 0.4f)
            assertTrue("$look: nearly nothing to read in $way", now.sum() > whole * 0.55f)
            last = now
        }
        assertTrue("$look began in frame $began", began in 0..3)
        // Nothing more moves afterwards.
        rule.mainClock.advanceTimeBy(400)
        assertTrue(rows() == last)
    }

    @Test fun inPanggung() = change(PlayerLook.Stage)

    @Test fun inBusur() = change(PlayerLook.Arc)
}
