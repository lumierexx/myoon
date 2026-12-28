// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.search

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonTheme
import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Songs on their way stand where the songs will be. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h800dp-mdpi")
class LoadingRowsTest {
    @get:Rule val rule = createComposeRule()

    @Before
    fun meetABufferOnThisThread() = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).copyPixelsToBuffer(ByteBuffer.allocate(4))

    private var content by mutableStateOf<SearchContent>(SearchContent.Loading)

    /** Top and bottom of what stands at the left edge of the page, below the chips. */
    private fun covers(): List<Pair<Int, Int>> {
        val b = rule.onRoot().captureToImage().asAndroidBitmap()
        // Halfway into a cover, beside the note in its middle.
        val x = 20 + 14
        val page = b.getPixel(4, 700)
        val filled = (0 until 800).filter { b.getPixel(x, it) != page }
        val runs = mutableListOf<Pair<Int, Int>>()
        for (y in filled) if (runs.isNotEmpty() && runs.last().second == y - 1) runs[runs.lastIndex] = runs.last().first to y else runs += y to y
        return runs.filter { it.second - it.first in 50..60 }
    }

    @Test
    fun nothingMovesWhenTheSongsArrive() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            MyoonTheme {
                Box(Modifier.fillMaxSize().background(MyoonColors.Surface)) {
                    SearchScreen(SearchUiState(query = "lagu", content = content), null, {}, {}, {}, {}, {}, { _, _ -> }, {}, 0.dp)
                }
            }
        }
        rule.mainClock.advanceTimeBy(400)
        val waiting = covers()
        assertEquals("$waiting", 5, waiting.size)
        assertTrue("told to TalkBack", rule.onAllNodes(hasContentDescription("Memuat hasil", substring = true)).fetchSemanticsNodes().isNotEmpty())

        rule.runOnUiThread {
            content = SearchContent.Results(List(5) { Track(TrackId("song$it"), "Lagu $it", "Artis $it") })
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        }
        rule.mainClock.advanceTimeBy(400)
        assertEquals(waiting, covers())
    }
}
