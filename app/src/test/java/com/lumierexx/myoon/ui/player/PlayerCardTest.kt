// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.player

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.lumierexx.myoon.ui.lyrics.peekCard
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.lyrics.LyricLine
import com.lumierexx.myoon.core.lyrics.Lyrics
import com.lumierexx.myoon.core.playback.SoundPrint
import com.lumierexx.myoon.ui.lyrics.LyricsActions
import com.lumierexx.myoon.ui.lyrics.LyricsPeek
import com.lumierexx.myoon.ui.lyrics.LyricsScreen
import com.lumierexx.myoon.ui.lyrics.LyricsUiState
import com.lumierexx.myoon.ui.lyrics.expandFromCard
import com.lumierexx.myoon.ui.theme.MyoonTheme
import java.io.File
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/** The card at the bottom of Pemutar and the options panel, wired as in the shell. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h852dp-xhdpi")
class PlayerCardTest {
    @get:Rule val rule = createComposeRule()

    private lateinit var motion: PlayerMotion
    private lateinit var player: PlayerMotion
    private var open by mutableStateOf(false)
    private var queueShown by mutableStateOf(false)
    private val called = mutableListOf<String>()

    private fun drawn(vararg colors: Int) = Bitmap.createBitmap(640, 640, Bitmap.Config.ARGB_8888).let { b ->
        val p = Paint().apply { shader = LinearGradient(0f, 0f, 640f, 640f, colors, null, Shader.TileMode.CLAMP) }
        Canvas(b).apply { drawPaint(p); drawCircle(320f, 300f, 170f, Paint().apply { color = Color.rgb(25, 30, 45) }) }
        File.createTempFile("cover", ".png").also { f -> f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }.let { "file://${it.path}" }
    private var cover = drawn(Color.rgb(20, 60, 120), Color.rgb(60, 220, 160), Color.rgb(240, 250, 220))
    private val queue get() = listOf("Segala Arah", "DJ Contoh X Lagu X Melodi Pelan Baru 2026", "Merawat")
        .mapIndexed { i, t -> QueueEntry("song$i", t, "Hindia", artworkUrl = cover, durationMs = 200_000, shareUrl = "https://music.youtube.com/watch?v=x") }
    private val lyrics = LyricsUiState.Ready("song0", Lyrics.Synced((0 until 12).map { LyricLine(it * 10_000L, "Baris lirik nomor $it yang dinyanyikan") }))

    private inline fun <reified T> recorder(crossinline on: (String) -> Unit = {}): T =
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(T::class.java)) { proxy, method, args ->
            when (method.name) {
                "equals" -> return@newProxyInstance proxy === args[0]
                "hashCode" -> return@newProxyInstance 1
            }
            called += method.name
            on(method.name)
            null
        } as T

    /** A pop song: soft intro, verse, chorus, verse, break, two choruses, outro. [heardMs]: played so far. */
    private fun soundPrint(heardMs: Long = 200_000): SoundPrint {
        val parts = listOf(0 to -27f, 14 to -16f, 54 to -9.5f, 88 to -15f, 120 to -23f, 136 to -8.5f, 184 to -22f)
        val noise = java.util.Random(4)
        val w = SoundPrint.Writer()
        for (step in 0 until heardMs / 500) {
            val phrase = Math.sin(step * Math.PI / 8).toFloat() * 0.8f + (if (step % 16 >= 14) 1.5f else 0f)
            val db = parts.last { it.first <= step / 2 }.second + phrase + noise.nextGaussian().toFloat() * 1.8f
            w.add(step * 500_000, 500_000, Math.pow(10.0, db / 10.0).toFloat())
        }
        w.close()
        return w.snapshot()
    }

    private fun show(fontScale: Float = 1f, index: Int = 0, print: SoundPrint? = soundPrint(), state: (PlayerUiState) -> PlayerUiState = { it }, words: LyricsUiState = lyrics) {
        val actions = recorder<PlayerActions>()
        val lyricsActions = recorder<LyricsActions> { if (it == "close") open = false }
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                MyoonTheme {
                    val scope = rememberCoroutineScope()
                    val m = remember { PlayerMotion(open, scope).also { motion = it } }
                    LaunchedEffect(open) { m.show(open) }
                    fun release(v: Float) { open = m.settle(open, v, 1_200f) }
                    val p = remember { PlayerMotion(true, scope).also { player = it } }
                    fun releasePlayer(v: Float) { p.settle(true, v, 1_200f) }
                    val density = LocalDensity.current
                    val pullLyrics = remember { PullDown(m) { release(it) } }
                    val position = remember { mutableLongStateOf(52_000L) }
                    val ui = state(PlayerUiState(queue = queue, currentIndex = index, previousIndex = index - 1, nextIndex = index + 1, durationMs = 200_000, isPlaying = false))
                    Box(Modifier.fillMaxSize()) {
                        PlayerScreen(
                            ui, position, liked = true, actions = actions, motion = p, onRelease = ::releasePlayer,
                            soundPrint = remember { mutableStateOf(print) },
                            onCardPlaced = { m.mini = with(density) { peekCard(it) } },
                            bottomCard = {
                                LyricsPeek(
                                    words, position, CARD_HEIGHT, onOpen = { queueShown = false; open = true }, onQueue = { queueShown = true; open = true },
                                    modifier = Modifier.pullCard(p, m, { if (!open) queueShown = false }, ::releasePlayer, ::release).handOver(m),
                                )
                            },
                        )
                        if (open || m.visible) {
                            LyricsScreen(
                                queue[index], words, position, 200_000, false, lyricsActions,
                                Modifier.expandFromCard({ m.progress }, { m.mini }, 24.dp, fadeSpeed = HAND_OVER).nestedScroll(pullLyrics),
                                soundPrint = remember { mutableStateOf(print) },
                                queue = { QueueList(ui, actions, it) }, showQueue = queueShown, onShowQueue = { queueShown = it },
                                pull = Modifier.draggable(rememberDraggableState { m.dragBy(it) }, Orientation.Vertical, onDragStopped = { release(it) }),
                            )
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    /** The options panel is a window of its own, so it is drawn from there. */
    private fun dialogShot(name: String) {
        val dir = System.getenv("MYOON_SHOTS")?.ifEmpty { null } ?: return
        rule.runOnIdle {
            val view = ShadowDialog.getLatestDialog().window!!.decorView
            val b = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(b))
            File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /** How many of these TalkBack can reach: Compose leaves out what lies under something else. */
    private fun reachable(description: String): Int {
        val nodes = rule.onAllNodesWithContentDescription(description).fetchSemanticsNodes()
        return rule.runOnIdle {
            val provider = (nodes.first().root as ViewRootForTest).view.accessibilityNodeProvider
            // A node that is left out still answers, with an empty info that has no class.
            nodes.count { provider.createAccessibilityNodeInfo(it.id)?.className != null }
        }
    }

    private fun shot(name: String) {
        val dir = System.getenv("MYOON_SHOTS")?.ifEmpty { null } ?: return
        repeat(5) { Thread.sleep(60); rule.waitForIdle() }
        File(dir).mkdirs()
        File(dir, "$name.png").outputStream().use { rule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun theCardIsPulledUpIntoLyricsAndTheHeaderPullsItBack() {
        show()
        shot("p1-player")
        val card = motion.mini!!
        assertTrue("card at the bottom: $card", card.bottom >= 852 * 2 - 1f && card.height > 180f)
        rule.onRoot().performTouchInput { down(card.center); moveBy(Offset(0f, -60f)); moveBy(Offset(0f, -600f)); advanceEventTime(500); move() }
        rule.waitForIdle()
        assertTrue("follows the finger: ${motion.progress}", motion.progress in 0.3f..0.6f)
        shot("p2-pulling")
        rule.onRoot().performTouchInput { up() }
        rule.waitForIdle()
        assertTrue(open)
        assertEquals(1f, motion.progress, 0f)
        shot("p3-lyrics")
        rule.onRoot().performTouchInput { swipe(Offset(400f, 80f), Offset(400f, 1_100f), 900) }
        rule.waitForIdle()
        assertFalse(open)
        assertEquals(0f, motion.progress, 0f)
        assertEquals("only Lirik closed", 1f, player.progress, 0f)
    }

    @Test
    fun pullingTheCardDownTakesPemutarAway() {
        show()
        rule.onRoot().performTouchInput { down(motion.mini!!.center); moveBy(Offset(0f, 40f)); moveBy(Offset(0f, 60f)) }
        rule.waitForIdle()
        assertTrue("follows the finger: ${player.progress}", player.progress in 0.9f..0.99f)
        assertEquals(0f, motion.progress, 0f)
        rule.onRoot().performTouchInput { up() }
        rule.waitForIdle()
        assertFalse(open)
    }

    @Test
    fun emptyPlacesOfLyricsDoNotReachPemutarBelow() {
        show()
        rule.onNodeWithContentDescription("Antrean putar").performClick()
        rule.waitForIdle()
        called.clear()
        // Left of the controls of Lirik, but inside Pemutar's card under it.
        val spot = Offset(motion.mini!!.left + 8f, motion.mini!!.center.y)
        rule.onRoot().performTouchInput { down(spot); up() }
        rule.onRoot().performTouchInput { swipe(spot, spot + Offset(0f, 90f), 300) }
        rule.waitForIdle()
        assertTrue(open && queueShown)
        assertEquals(1f, motion.progress, 0f)
        assertEquals(emptyList<String>(), called)
    }

    @Test
    fun talkBackReadsOnlyTheScreenOnTop() {
        show()
        assertEquals(1, reachable("Tutup pemutar"))
        rule.onNodeWithContentDescription("Antrean putar").performClick()
        rule.waitForIdle()
        for (name in listOf("Tutup pemutar", "Opsi lainnya", "Antrean putar")) assertEquals(name, 0, reachable(name))
        assertEquals("play button of Lirik only", 1, reachable("Putar lagu"))
        rule.runOnIdle { open = false }
        rule.waitForIdle()
        assertEquals(1, reachable("Tutup pemutar"))
    }

    @Test
    fun theQueueButtonOpensTheQueueNextToTheLyrics() {
        show()
        rule.onNodeWithContentDescription("Antrean putar").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Merawat").assertIsDisplayed()
        shot("p4-queue")
        rule.onAllNodesWithText("Lirik").onFirst()
        rule.runOnIdle { queueShown = false }
        rule.onNodeWithText("Merawat").assertDoesNotExist()
    }

    @Test
    fun switchesStayVisibleAndTheRestIsInOnePanel() {
        show(index = 1, state = { it.copy(shuffle = true, repeatMode = Player.REPEAT_MODE_ONE, sleepTimer = SleepTimer(SleepTimerOption.EndOfTrack)) }, words = LyricsUiState.Ready("song1", Lyrics.None))
        rule.onNodeWithContentDescription("Putar acak: aktif").assertIsDisplayed()
        rule.onNodeWithContentDescription("Ulangi: satu lagu").assertIsDisplayed()
        shot("p5-long-active")
        rule.onNodeWithContentDescription("Opsi lainnya").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Equalizer").assertIsDisplayed()
        dialogShot("p8-options")
        rule.onNodeWithText("Equalizer").performClick()
        rule.waitForIdle()
        assertTrue("openEqualizer" in called)
        rule.onNodeWithText("Equalizer").assertDoesNotExist()
    }

    @Test
    fun onTheFirstPlayTheShapeEndsAtThePosition() {
        show(print = soundPrint(heardMs = 52_500))
        shot("pa-first-play")
    }

    @Test
    fun titleStaysReadableOnAWhiteCover() {
        cover = drawn(Color.WHITE, Color.WHITE, Color.WHITE)
        show()
        shot("p9-white")
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun smallScreenWithLargeTextStillReachesEverything() {
        show(fontScale = 1.6f)
        shot("p6-small-large")
        rule.onNodeWithContentDescription("Putar lagu").performScrollTo().assertIsDisplayed()
        val play = rule.onNodeWithContentDescription("Putar lagu").fetchSemanticsNode().boundsInRoot
        assertTrue("above the card: $play ${motion.mini}", play.bottom <= motion.mini!!.top + 1f)
        rule.onNodeWithContentDescription("Putar lagu").performClick()
        assertTrue("togglePlay" in called)
        shot("p7-small-scrolled")
    }
}
