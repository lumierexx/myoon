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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.performSemanticsAction
import com.lumierexx.myoon.ui.components.ArcTrack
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
import com.lumierexx.myoon.core.lyrics.SongLyrics
import com.lumierexx.myoon.core.playback.SoundPrint
import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import com.lumierexx.myoon.ui.lyrics.LyricsActions
import com.lumierexx.myoon.ui.components.GlassEnvironment
import com.lumierexx.myoon.ui.components.LocalGlass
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
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/** Pemutar with its sung lines, the seek bar along the cover and the capsule, wired as in the shell. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h852dp-xhdpi")
class PlayerCardTest {
    @get:Rule val rule = createComposeRule()

    /** Robolectric aborts when the first buffer it meets is on a background thread (a cover being decoded). */
    @Before
    fun meetABufferOnThisThread() = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).copyPixelsToBuffer(java.nio.ByteBuffer.allocate(4))

    private lateinit var motion: PlayerMotion
    private lateinit var player: PlayerMotion
    private var open by mutableStateOf(false)
    private var queueShown by mutableStateOf(false)
    private val called = mutableListOf<String>()
    private val sought = mutableListOf<Float>()

    private fun drawn(vararg colors: Int, circle: Boolean = true) = Bitmap.createBitmap(640, 640, Bitmap.Config.ARGB_8888).let { b ->
        val p = Paint().apply { shader = LinearGradient(0f, 0f, 640f, 640f, colors, null, Shader.TileMode.CLAMP) }
        Canvas(b).apply { drawPaint(p); if (circle) drawCircle(320f, 300f, 170f, Paint().apply { color = Color.rgb(25, 30, 45) }) }
        File.createTempFile("cover", ".png").also { f -> f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }.let { "file://${it.path}" }
    private var cover = drawn(Color.rgb(20, 60, 120), Color.rgb(60, 220, 160), Color.rgb(240, 250, 220))
    private val queue get() = listOf("Segala Arah", "DJ Contoh X Lagu X Melodi Pelan Baru 2026", "Merawat")
        .mapIndexed { i, t -> QueueEntry("song$i", t, "Hindia", artworkUrl = cover, durationMs = 200_000, shareUrl = "https://music.youtube.com/watch?v=x") }
    private val lyrics = LyricsUiState.Ready("song0", SongLyrics(Lyrics.Synced((0 until 12).map { LyricLine(it * 10_000L, "Baris lirik nomor $it yang dinyanyikan") })))

    private inline fun <reified T> recorder(crossinline on: (String) -> Unit = {}): T =
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(T::class.java)) { proxy, method, args ->
            when (method.name) {
                "equals" -> return@newProxyInstance proxy === args[0]
                "hashCode" -> return@newProxyInstance 1
            }
            called += method.name
            if (method.name == "seekToFraction") sought += args[0] as Float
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

    private fun show(fontScale: Float = 1f, index: Int = 0, print: SoundPrint? = soundPrint(), state: (PlayerUiState) -> PlayerUiState = { it }, words: LyricsUiState = lyrics, beat: (() -> Float)? = null, wave: ((FloatArray) -> Unit)? = null, lightMode: Boolean = false) {
        val actions = recorder<PlayerActions> { if (it == "openQueue") { queueShown = true; open = true } }
        val lyricsActions = recorder<LyricsActions> { if (it == "close") open = false }
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale), LocalGlass provides GlassEnvironment(null, lightMode)) {
                MyoonTheme {
                    val scope = rememberCoroutineScope()
                    val m = remember { PlayerMotion(open, scope).also { motion = it } }
                    LaunchedEffect(open) { m.show(open) }
                    fun release(v: Float) { open = m.settle(open, v, 1_200f) }
                    val p = remember { PlayerMotion(true, scope).also { player = it } }
                    fun releasePlayer(v: Float) { p.settle(true, v, 1_200f) }
                    val pullLyrics = remember { PullDown(m) { release(it) } }
                    val position = remember { mutableLongStateOf(52_000L) }
                    val ui = state(PlayerUiState(queue = queue, currentIndex = index, previousIndex = index - 1, nextIndex = index + 1, durationMs = 200_000, isPlaying = false))
                    Box(Modifier.fillMaxSize()) {
                        PlayerScreen(
                            ui, position, liked = true, actions = actions, motion = p, onRelease = ::releasePlayer,
                            beat = beat,
                            wave = wave,
                            onLyricsPlaced = { m.mini = it },
                            lyrics = { size ->
                                LyricsPeek(
                                    words, position, size, onOpen = { queueShown = false; open = true },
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
    fun theLinesArePulledUpIntoLyricsAndTheHeaderPullsThemBack() {
        show()
        shot("p1-player")
        val card = motion.mini!!
        assertTrue("three lines below the title: $card", card.top > 852 && card.height > 180f)
        rule.onRoot().performTouchInput { down(card.center); moveBy(Offset(0f, -60f)); moveBy(Offset(0f, -600f)); advanceEventTime(500); move() }
        rule.waitForIdle()
        assertTrue("follows the finger: ${motion.progress}", motion.progress in 0.3f..0.75f)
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
    fun pullingTheLinesDownTakesPemutarAway() {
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
        // At the edge of Lirik's own list, but on Pemutar's lines under it.
        val spot = Offset(motion.mini!!.left + 20f, motion.mini!!.center.y)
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
    fun switchesAreInTheCapsuleAndTheRestInOnePanel() {
        show(index = 1, state = { it.copy(shuffle = true, repeatMode = Player.REPEAT_MODE_ONE, sleepTimer = SleepTimer(SleepTimerOption.EndOfTrack)) }, words = LyricsUiState.Ready("song1", SongLyrics(Lyrics.None)))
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
    fun onTheFirstPlayTheShapeInLyricsEndsAtThePosition() {
        show(print = soundPrint(heardMs = 52_500))
        rule.runOnIdle { open = true }
        rule.waitForIdle()
        shot("pa-first-play")
    }

    /** Where the seek bar is at [f], on the root: its ends are 24 dp from the sides, half its touch band below the cover. */
    private fun arcPoint(f: Float): Offset {
        val bar = rule.onNodeWithContentDescription("Posisi pemutaran").fetchSemanticsNode().boundsInRoot
        val d = rule.density.density
        val arc = ArcTrack.bowl(bar.width / 2, bar.height - 24 * d, bar.width * 0.85f, bar.width / 2 - 24 * d)
        return arc.pointAt(f) + bar.topLeft
    }

    @Test
    fun theArcSeeksByTapAndDragAndLeavesOtherGesturesAlone() {
        show()
        rule.onRoot().performTouchInput { down(arcPoint(0.8f)); up() }
        rule.waitForIdle()
        assertEquals(0.8f, sought.single(), 0.01f)

        // Along the arc: seeks once, on release, and shows the time meanwhile.
        rule.onRoot().performTouchInput { down(arcPoint(0.26f)); for (i in 3..6) moveTo(arcPoint(i / 10f)) }
        rule.waitForIdle()
        shot("pb-scrub")
        assertEquals("nothing sought yet", 1, sought.size)
        rule.onNodeWithText("02:00", useUnmergedTree = true).assertExists()
        rule.onRoot().performTouchInput { up() }
        rule.waitForIdle()
        assertEquals(0.6f, sought.last(), 0.02f)
        rule.onNodeWithText("02:00", useUnmergedTree = true).assertDoesNotExist()

        // Straight down from the arc: Pemutar follows, the song does not move.
        val from = arcPoint(0.5f)
        rule.onRoot().performTouchInput { down(from); moveBy(Offset(0f, 60f)); moveBy(Offset(0f, 60f)) }
        rule.waitForIdle()
        assertTrue("pulled down: ${player.progress}", player.progress < 1f)
        rule.onRoot().performTouchInput { up() }
        rule.waitForIdle()
        assertEquals(2, sought.size)

        // Sideways on the cover, away from the arc: another song, no seeking and no Lirik.
        called.clear()
        rule.onRoot().performTouchInput { swipe(Offset(600f, 300f), Offset(100f, 320f), 250) }
        rule.waitForIdle()
        assertEquals(listOf("skipTo"), called)
        assertEquals(0f, motion.progress, 0f)
    }

    @Test
    fun pullingTheLinesNeverSeeksOrChangesTheSong() {
        show()
        // Crooked, as thumbs pull.
        val at = motion.mini!!.center
        rule.onRoot().performTouchInput { swipe(at, at + Offset(180f, -700f), 400) }
        rule.waitForIdle()
        assertTrue(open)
        assertEquals(emptyList<String>(), called)
    }

    @Test
    fun theSeekBarReadsAndMovesForTalkBack() {
        show()
        val bar = rule.onNodeWithContentDescription("Posisi pemutaran")
        bar.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "00:52 dari 03:20"))
        bar.assert(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo(0.26f, 0f..1f)))
        bar.performSemanticsAction(SemanticsActions.SetProgress) { check(it(0.5f)) }
        rule.waitForIdle()
        assertEquals(0.5f, sought.single(), 0f)
        assertEquals(1, reachable("Posisi pemutaran"))
    }

    @Test
    fun everyButtonIsAtLeast48Dp() {
        show()
        val small = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().filter { it.size.width < 96 || it.size.height < 96 }
            .map { it.config.getOrNull(SemanticsProperties.ContentDescription) to it.size }
        assertEquals(emptyList<Any>(), small)
    }

    /** Brightest place in a strip without text, as WCAG luminance. */
    private fun brightest(b: Bitmap, x: IntRange, y: IntRange): Double {
        fun channel(v: Int) = (v / 255.0).let { if (it <= 0.04045) it / 12.92 else Math.pow((it + 0.055) / 1.055, 2.4) }
        return x.step(3).maxOf { px -> y.step(5).maxOf { py ->
            val c = b.getPixel(px, py)
            0.2126 * channel(Color.red(c)) + 0.7152 * channel(Color.green(c)) + 0.0722 * channel(Color.blue(c))
        } }
    }

    @Test
    fun textStaysReadableOnAWhiteCover() {
        cover = drawn(Color.WHITE, Color.WHITE, Color.WHITE, circle = false)
        rule.mainClock.autoAdvance = false
        show(state = { it.copy(isPlaying = true) }, beat = { 1f })
        repeat(15) { Thread.sleep(40); rule.mainClock.advanceTimeBy(100) }
        val b = rule.onRoot().captureToImage().asAndroidBitmap()
        System.getenv("MYOON_SHOTS")?.ifEmpty { null }?.let { dir -> File(dir, "p9-white.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        val light = brightest(b, 2..14, (b.height * 0.52f).toInt()..b.height - 10)
        assertTrue("the light is there at all: $light", light > 0.003)
        // The quietest text: lines before and after the sung one, 68 % of the text colour over that light.
        val back = Math.pow(light, 1 / 2.4) * 1.055 - 0.055
        val quiet = 0.68 * (244 / 255.0) + 0.32 * back
        val text = Math.pow((quiet + 0.055) / 1.055, 2.4)
        val contrast = (text + 0.05) / (light + 0.05)
        assertTrue("contrast $contrast", contrast >= 4.5)
    }

    private fun playing(name: String, fontScale: Float = 1f, wave: ((FloatArray) -> Unit)? = null): Bitmap {
        rule.mainClock.autoAdvance = false
        show(fontScale, state = { it.copy(isPlaying = true) }, wave = wave)
        repeat(15) { Thread.sleep(40); rule.mainClock.advanceTimeBy(100) }
        val b = rule.onRoot().captureToImage().asAndroidBitmap()
        System.getenv("MYOON_SHOTS")?.ifEmpty { null }?.let { dir -> File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        return b
    }

    private fun hsv(c: Int) = FloatArray(3).also { Color.colorToHSV(c, it) }

    @Test
    fun aPurpleAndOrangeCoverLightsThePagePurpleAndOrange() {
        cover = drawn(Color.rgb(110, 60, 200), Color.rgb(110, 60, 200), Color.rgb(250, 140, 50), Color.rgb(250, 140, 50), circle = false)
        val b = playing("p10-purple-orange")
        val left = hsv(b.getPixel(6, (b.height * 0.60f).toInt()))
        val right = hsv(b.getPixel(b.width - 6, (b.height * 0.76f).toInt()))
        assertTrue("purple on the left: ${left.toList()}", left[0] in 245f..285f)
        assertTrue("orange on the right: ${right.toList()}", right[0] in 10f..40f)
        assertTrue("clear colours", left[1] > 0.5f && right[1] > 0.5f)
    }

    @Test
    fun blackBarsInTheCoverFileAreNotSeen() {
        val b = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888)
        Canvas(b).apply { drawColor(Color.BLACK); drawRect(0f, 14f, 640f, 346f, Paint().apply { color = Color.rgb(90, 200, 240) }) }
        cover = "file://" + File.createTempFile("bars", ".png").also { f -> f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }.path
        val shown = playing("p11-bars")
        // Just inside the lowest point of the bowl, where the bar used to cut it straight.
        val rim = shown.getPixel(shown.width / 2, 852 - 24)
        assertTrue("picture up to the rim: ${hsv(rim).toList()}", Color.blue(rim) > 60)
    }

    @Test
    fun pauseStaysWhileLoadingAndALongWaitIsShown() {
        rule.mainClock.autoAdvance = false
        show(state = { it.copy(isPlaying = false, isBuffering = true, isLoading = true) })
        rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithContentDescription("Jeda lagu").assertExists()
        fun around() = rule.onRoot().captureToImage().asAndroidBitmap().let { b ->
            val r = rule.onNodeWithContentDescription("Jeda lagu").fetchSemanticsNode().boundsInRoot
            // On the ring, 5 dp outside the white disc.
            val radius = r.width / 2 + 10f
            (0 until 360 step 5).maxOf { a -> Color.green(b.getPixel((r.center.x + radius * Math.cos(Math.toRadians(a.toDouble()))).toInt(), (r.center.y + radius * Math.sin(Math.toRadians(a.toDouble()))).toInt())) }
        }
        val before = around()
        repeat(8) { rule.mainClock.advanceTimeBy(100) }
        val after = around()
        assertTrue("nothing at first ($before), then a thin ring ($after)", before < 90 && after > 140)
    }

    @Test
    @Config(qualifiers = "w436dp-h966dp-420dpi")
    fun onATallScreenTheCoverTakesHalf() {
        playing("p12-tall", fontScale = 1.15f)
        val height = rule.onRoot().fetchSemanticsNode().size.height
        // The arc's lowest point is the cover's lower edge; its band reaches 24 dp further.
        val band = rule.onNodeWithContentDescription("Posisi pemutaran").fetchSemanticsNode().boundsInRoot
        val cover = (band.bottom - 24 * rule.density.density) / height
        assertTrue("cover $cover", cover in 0.48f..0.51f)
    }

    @Test
    fun withoutACoverAndWithAnErrorNothingOverlaps() {
        cover = "file:///does/not/exist.png"
        show(state = { it.copy(failure = PlaybackFailure(Reason.NETWORK)) }, words = LyricsUiState.Ready("song0", SongLyrics(Lyrics.None)))
        shot("pc-no-cover-error")
        rule.onNodeWithText("Coba lagi").performScrollTo().performClick()
        assertTrue("retry" in called)
        inOrder()
    }

    /** Title, lines, controls and capsule stand below each other, whatever the text size. */
    private fun inOrder() {
        // Also what is scrolled out of sight.
        fun SemanticsNode.place() = Rect(positionInRoot, size.toSize())
        val title = rule.onNodeWithText(queue[0].title).fetchSemanticsNode().place()
        val play = rule.onNodeWithContentDescription("Putar lagu").fetchSemanticsNode().place()
        val capsule = rule.onNodeWithContentDescription("Antrean putar").fetchSemanticsNode().place()
        val lines = motion.mini!!
        assertTrue("$title $lines", title.bottom <= lines.top)
        assertTrue("$lines $play", lines.bottom <= play.top)
        assertTrue("$play $capsule", play.bottom <= capsule.top)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun aShortScreenShowsEverythingWithoutScrolling() {
        show()
        shot("p6-short")
        inOrder()
        rule.onNodeWithContentDescription("Antrean putar").assertIsDisplayed()
        val capsule = rule.onNodeWithContentDescription("Antrean putar").fetchSemanticsNode().boundsInRoot
        assertTrue("$capsule", capsule.bottom <= 1_280f)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun aShortScreenWithTheLargestTextScrollsToEverything() {
        show(fontScale = 2f)
        shot("p7-short-large")
        inOrder()
        rule.onNodeWithContentDescription("Antrean putar").performScrollTo().assertIsDisplayed()
        shot("p7-short-large-scrolled")
        rule.onNodeWithContentDescription("Putar lagu").performClick()
        assertTrue("togglePlay" in called)
    }

    @Test
    fun largeTextKeepsItsOrder() {
        show(fontScale = 1.3f)
        shot("pd-font13")
        inOrder()
    }

    @Test
    fun theLargestTextKeepsItsOrder() {
        show(fontScale = 2f)
        shot("pe-font20")
        inOrder()
    }

    /** Light just above the lowest point of the arc, right of the dot. */
    private fun glow(): Double {
        val b = rule.onRoot().captureToImage().asAndroidBitmap()
        val y = (0.5 * b.height).toInt()
        return (b.width * 45 / 100 until b.width * 55 / 100 step 4).flatMap { x -> (y - 130 until y step 4).map { dy -> Color.luminance(b.getPixel(x, dy)).toDouble() } }.average()
    }

    @Test
    fun theWaveRisesWithTheSoundAndRestsAfterAPause() {
        cover = drawn(Color.rgb(30, 10, 50), Color.rgb(30, 10, 50), Color.rgb(30, 10, 50), circle = false)
        rule.mainClock.autoAdvance = false
        var playing by mutableStateOf(true)
        var loud = 0f
        var asked = 0
        show(state = { it.copy(isPlaying = playing) }, wave = { out -> asked++; out.fill(loud) })
        fun frames(n: Int) = repeat(n) { rule.mainClock.advanceTimeByFrame() }
        repeat(10) { Thread.sleep(30); frames(6) }
        val silent = glow()
        loud = 0.9f
        frames(60)
        val high = glow()
        assertTrue("silent $silent loud $high", high > silent * 1.5)
        shot("pf-wave")
        rule.runOnIdle { playing = false }
        frames(45)
        assertEquals("sunk after 0.7 s", silent, glow(), silent * 0.05)
        val then = asked
        frames(60)
        assertEquals("nobody listens any more", then, asked)
    }

    @Test
    fun modeRinganHasNoWave() {
        var asked = 0
        rule.mainClock.autoAdvance = false
        show(state = { it.copy(isPlaying = true) }, wave = { asked++ }, lightMode = true)
        rule.mainClock.advanceTimeBy(1_000)
        assertEquals(0, asked)
    }

    @Test
    fun onAWhiteCoverTheWaveIsBlueAndNotAShadow() {
        cover = drawn(Color.WHITE, Color.WHITE, Color.WHITE, circle = false)
        val b = playing("pg-white-wave") { it.fill(0.9f) }
        // White, grey and black everywhere else: the wave is the only blue down the middle.
        val blue = (0 until b.height).maxOf { y -> b.getPixel(b.width / 2, y).let { Color.blue(it) - Color.red(it) } }
        assertTrue("$blue", blue > 100)
    }
}
