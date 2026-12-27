// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.player

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.ui.components.DockTab
import com.lumierexx.myoon.ui.components.FloatingDock
import com.lumierexx.myoon.ui.components.MiniPlayerState
import com.lumierexx.myoon.ui.lyrics.expandFromCard
import com.lumierexx.myoon.ui.theme.MyoonColors
import java.io.File
import java.nio.ByteBuffer
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Real touches on the mini player and Pemutar, wired as in the shell. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h852dp-xhdpi")
class PlayerGestureTest {
    @get:Rule val rule = createComposeRule()

    /** The drawing library looks for it on whichever thread copies a picture first; it is found only on this one. */
    @Before
    fun meetABufferOnThisThread() = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).copyPixelsToBuffer(ByteBuffer.allocate(4))

    private lateinit var motion: PlayerMotion
    private var open by mutableStateOf(false)
    private var index by mutableStateOf(1)
    private val skipped = mutableListOf<Int>()

    private fun cover(n: Int, color: Int): String {
        val b = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
        Canvas(b).apply {
            drawColor(color)
            drawCircle(200f, 200f, 120f, Paint().apply { this.color = Color.WHITE })
        }
        val f = File.createTempFile("cover$n", ".png")
        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return "file://${f.path}"
    }

    private val queue = listOf(Color.RED, Color.rgb(230, 140, 20), Color.BLUE)
        .mapIndexed { i, c -> QueueEntry("song$i", "Lagu $i", "Artis", artworkUrl = cover(i, c), durationMs = 200_000) }

    private val actions = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(PlayerActions::class.java)) { proxy, method, args ->
        when (method.name) {
            "equals" -> return@newProxyInstance proxy === args[0]
            "hashCode" -> return@newProxyInstance 1
            "skipTo" -> { skipped += args[0] as Int; index = args[0] as Int }
            "close" -> open = false
        }
        null
    } as PlayerActions

    private fun show() {
        rule.setContent {
            val scope = rememberCoroutineScope()
            val m = remember { PlayerMotion(open, scope).also { motion = it } }
            LaunchedEffect(open) { m.show(open) }
            fun release(v: Float) { open = m.settle(open, v, 1_200f) }
            val state = PlayerUiState(
                queue = queue, currentIndex = index, previousIndex = index - 1, nextIndex = if (index < 2) index + 1 else -1, durationMs = 200_000,
            )
            Box(Modifier.fillMaxSize().background(MyoonColors.Surface)) {
                Box(Modifier.align(Alignment.BottomCenter).padding(12.dp)) {
                    FloatingDock(
                        DockTab.entries, DockTab.Home, {},
                        MiniPlayerState(queue[index].title, "Artis", queue[index].artworkUrl, isPlaying = false, isBuffering = false),
                        {}, {}, { open = true },
                        miniModifier = Modifier
                            .onGloballyPositioned { m.mini = Rect(it.positionInWindow(), it.size.toSize()) }
                            .draggable(rememberDraggableState { m.dragBy(it) }, Orientation.Vertical, onDragStopped = { release(it) })
                            .handOver(m),
                        miniCoverModifier = Modifier.onGloballyPositioned { m.cover = Rect(it.positionInWindow(), it.size.toSize()) },
                    )
                }
                if (open || m.visible) {
                    PlayerScreen(
                        state, remember { mutableLongStateOf(0L) }, liked = false, actions = actions,
                        modifier = Modifier.expandFromCard({ m.progress }, { m.mini }, 32.dp, fadeSpeed = HAND_OVER),
                        motion = m, onRelease = ::release,
                    )
                }
            }
        }
        rule.waitForIdle()
    }

    /** For looking at the shapes: set MYOON_SHOTS to a folder. */
    private fun shot(name: String) {
        val dir = System.getenv("MYOON_SHOTS") ?: return
        repeat(5) { Thread.sleep(60); rule.waitForIdle() }
        File(dir).mkdirs()
        File(dir, "$name.png").outputStream().use { rule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun theMiniPlayerIsPulledUpIntoPemutarAndBackDown() {
        show()
        shot("0-dock")
        val start = motion.mini!!.center
        rule.onRoot().performTouchInput { down(start); moveBy(Offset(0f, -40f)); moveBy(Offset(0f, -200f)) }
        rule.waitForIdle()
        shot("1-pull")
        assertTrue("follows the finger: ${motion.progress}", motion.progress in 0.1f..0.2f)
        rule.onRoot().performTouchInput { moveBy(Offset(0f, -500f)); advanceEventTime(500); move() }
        rule.waitForIdle()
        shot("2-half")
        rule.onRoot().performTouchInput { up() }
        rule.waitForIdle()
        assertTrue(open)
        assertEquals(1f, motion.progress, 0f)
        shot("3-open")

        // A short pull springs back, a long one closes.
        rule.onRoot().performTouchInput { swipe(Offset(centerX, 500f), Offset(centerX, 650f), 900) }
        rule.waitForIdle()
        assertTrue(open)
        assertEquals(1f, motion.progress, 0f)
        rule.onRoot().performTouchInput { swipe(Offset(centerX, 500f), Offset(centerX, 1_300f), 900) }
        rule.waitForIdle()
        assertFalse(open)
        assertEquals(0f, motion.progress, 0f)
    }

    @Test
    fun aTapOpensAndTheArrowCloses() {
        show()
        rule.onRoot().performTouchInput { down(motion.mini!!.center); up() }
        rule.waitForIdle()
        assertTrue(open)
        assertEquals(1f, motion.progress, 0f)
        rule.onNodeWithContentDescription("Tutup pemutar").performClick()
        rule.waitForIdle()
        assertEquals(0f, motion.progress, 0f)
    }

    @Test
    fun swipingTheCoverChangesTheSongAndStopsAtTheEnd() {
        open = true
        show()
        rule.onRoot().performTouchInput { down(Offset(600f, 400f)); moveBy(Offset(-60f, 0f)); moveBy(Offset(-250f, 0f)) }
        rule.waitForIdle()
        shot("4-swipe")
        rule.onRoot().performTouchInput { advanceEventTime(500); move(); up() }
        rule.waitForIdle()
        assertEquals(listOf(2), skipped)
        shot("5-next")
        // The last song has none after it.
        rule.onRoot().performTouchInput { swipe(Offset(700f, 400f), Offset(100f, 400f), 600) }
        rule.waitForIdle()
        assertEquals(listOf(2), skipped)
        rule.onRoot().performTouchInput { swipe(Offset(100f, 400f), Offset(700f, 400f), 300) }
        rule.waitForIdle()
        assertEquals(listOf(2, 1), skipped)
        assertTrue(open)
    }
}
