// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.Motion
import java.io.File
import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** How a cover appears in a list. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w120dp-h120dp-mdpi")
class CoverArrivalTest {
    @get:Rule val rule = createComposeRule()

    @Before
    fun meetABufferOnThisThread() = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).copyPixelsToBuffer(ByteBuffer.allocate(4))

    private val white = File.createTempFile("cover", ".png").also { f ->
        f.outputStream().use { Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }.let { "file://${it.path}" }

    private var url by mutableStateOf<String?>(null)
    private var visit by mutableStateOf(0)

    private fun light(x: Int = 20) = Color.red(rule.onRoot().captureToImage().asAndroidBitmap().getPixel(x, 20))

    private fun set(change: () -> Unit) = rule.runOnUiThread {
        change()
        Snapshot.sendApplyNotifications()
    }

    @Test
    fun aFetchedCoverFadesInAndOneFromMemoryIsThereAtOnce() {
        url = white
        rule.mainClock.autoAdvance = false
        rule.setContent { Box(Modifier.fillMaxSize().background(MyoonColors.Surface)) { key(visit) { Artwork(url, Modifier.size(100.dp), RectangleShape) } } }
        val tile = Color.red(MyoonColors.SurfaceElevated.let { android.graphics.Color.rgb((it.red * 255).toInt(), (it.green * 255).toInt(), (it.blue * 255).toInt()) })
        val seen = mutableListOf<Int>()
        var tries = 0
        while (seen.lastOrNull() != 255 && tries++ < 400) {
            Thread.sleep(3)
            rule.mainClock.advanceTimeByFrame()
            seen += light()
        }
        assertEquals("shown in the end: $seen", 255, seen.last())
        assertTrue("a plain tile before: $seen", seen.first() in tile - 2..tile + 2)
        val between = seen.filter { it in tile + 6..250 }
        assertTrue("on the way: $seen", between.size in 3..Motion.SMALL_MS / 16 + 1)
        assertEquals("only ever brighter", seen.sorted(), seen)

        // The same cover on a page that opens later.
        set { visit++ }
        repeat(2) { rule.mainClock.advanceTimeByFrame() }
        assertEquals(255, light())
    }

    @Test
    fun theNoteStandsOnlyWhereThereIsNoCover() {
        rule.setContent { Box(Modifier.fillMaxSize().background(MyoonColors.Surface)) { Artwork(url, Modifier.size(100.dp), RectangleShape) } }
        rule.waitForIdle()
        val b = rule.onRoot().captureToImage().asAndroidBitmap()
        val edge = b.getPixel(4, 4)
        assertTrue("a note in the middle", (35..65).any { x -> (35..65).any { y -> b.getPixel(x, y) != edge } })
    }
}
