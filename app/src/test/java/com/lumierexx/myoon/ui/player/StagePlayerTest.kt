// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.player

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.media3.common.Player
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.lyrics.LyricLine
import com.lumierexx.myoon.core.lyrics.Lyrics
import com.lumierexx.myoon.core.lyrics.SongLyrics
import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import com.lumierexx.myoon.core.playback.SoundWave
import com.lumierexx.myoon.data.PlayerLook
import com.lumierexx.myoon.core.playback.Bands
import com.lumierexx.myoon.ui.components.ArcTrack
import com.lumierexx.myoon.ui.components.Beams
import com.lumierexx.myoon.ui.components.between
import com.lumierexx.myoon.ui.lyrics.LyricsUiState
import com.lumierexx.myoon.ui.player.StageScene.Companion.ready
import com.lumierexx.myoon.ui.player.StageScene.Companion.timed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File
import kotlin.math.hypot
import kotlin.math.sqrt

/** "Panggung": the same functions as "Busur", arranged round the sung line. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h852dp-xhdpi")
class StagePlayerTest {
    @get:Rule val rule = createComposeRule()

    /** Robolectric aborts when the first buffer it meets is on a background thread (a cover being decoded). */
    @Before
    fun meetABufferOnThisThread() = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).copyPixelsToBuffer(java.nio.ByteBuffer.allocate(4))

    private val scene by lazy { StageScene(rule) }
    private val lines = ready(timed("Hujan@50000 turun@51000 membawa@52000 cerita@53000-54000"), LyricLine(56_000, "Tentang kota yang tak pernah tidur"))
    private val noLyrics = LyricsUiState.Ready("song1", SongLyrics(Lyrics.None))
    private val d get() = rule.density.density

    private fun bounds(description: String): Rect = rule.onNodeWithContentDescription(description).fetchSemanticsNode().boundsInRoot

    /** Where the seek bar is at [f]: worked out here again, from the numbers in design.md. */
    private fun track(): ArcTrack {
        val bar = bounds("Posisi pemutaran")
        val width = bar.width / d
        val r = width * 1.2f + 17
        val at = ArcTrack.under(Offset(width * 0.92f, bar.bottom / d - 24 - r), r, 24f, width - 24)
        return at.copy(center = at.center * d, radius = at.radius * d)
    }

    private fun reachable(description: String): Boolean {
        val node = rule.onNodeWithContentDescription(description).fetchSemanticsNode()
        return rule.runOnIdle { (node.root as ViewRootForTest).view.accessibilityNodeProvider.createAccessibilityNodeInfo(node.id)?.className != null }
    }

    @Test
    fun theRaysSeekByTapAndDragAndLeaveOtherGesturesAlone() {
        scene.lyrics = lines
        scene.show()
        val track = track()
        rule.onRoot().performTouchInput { down(track.pointAt(0.8f)); up() }
        rule.waitForIdle()
        assertEquals(0.8f, scene.sought.single(), 0.01f)

        // Along the edge: seeks once, on release, and the time stands where the words were.
        rule.onRoot().performTouchInput { down(track.pointAt(0.26f)); for (i in 3..6) moveTo(track.pointAt(i / 10f)) }
        rule.waitForIdle()
        scene.shot("drag")
        assertEquals("nothing sought yet", 1, scene.sought.size)
        val time = rule.onNodeWithText("02:00", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("$time on ${scene.card}", scene.card!!.contains(time.center))
        // The words are gone meanwhile, not only faint.
        val below = (time.bottom + 4 * d).toInt()..(scene.card!!.bottom - 4 * d).toInt()
        val b = scene.picture()
        assertTrue(light(b, 60..700, below) <= light(b, 2..30, below) + 8)
        rule.onRoot().performTouchInput { up() }
        rule.waitForIdle()
        assertEquals(0.6f, scene.sought.last(), 0.02f)
        rule.onNodeWithText("02:00", useUnmergedTree = true).assertDoesNotExist()

        // Straight down from the rays: Pemutar follows, the song does not move.
        rule.onRoot().performTouchInput { down(track.pointAt(0.9f)); moveBy(Offset(0f, 60f)); moveBy(Offset(0f, 60f)) }
        rule.waitForIdle()
        assertTrue("pulled down: ${scene.player.progress}", scene.player.progress < 1f)
        rule.onRoot().performTouchInput { up() }
        rule.waitForIdle()
        assertEquals(2, scene.sought.size)

        // Sideways on the cover, away from the rays: another song.
        scene.called.clear()
        rule.onRoot().performTouchInput { swipe(Offset(600f, 300f), Offset(100f, 320f), 250) }
        rule.waitForIdle()
        assertEquals(listOf("skipTo"), scene.called)
    }

    @Test
    fun theLinesOpenLirikByTapAndByPull() {
        scene.lyrics = lines
        scene.show()
        rule.onRoot().performTouchInput { down(scene.card!!.center); up() }
        rule.waitForIdle()
        assertEquals(listOf("openLyrics"), scene.called)
        rule.onRoot().performTouchInput { down(scene.card!!.center); moveBy(Offset(0f, -60f)); moveBy(Offset(0f, -400f)) }
        rule.waitForIdle()
        assertTrue("follows the finger: ${scene.lirik.progress}", scene.lirik.progress in 0.2f..0.7f)
        rule.onRoot().performTouchInput { up() }
        rule.waitForIdle()
        assertEquals("open", 1f, scene.lirik.progress, 0f)
        assertEquals(emptyList<Float>(), scene.sought)
    }

    @Test
    fun theSeekBarReadsAndMovesForTalkBack() {
        scene.show()
        val bar = rule.onNodeWithContentDescription("Posisi pemutaran")
        bar.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "00:52 dari 03:20"))
        bar.assert(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo(0.26f, 0f..1f)))
        bar.performSemanticsAction(SemanticsActions.SetProgress) { check(it(0.5f)) }
        rule.waitForIdle()
        assertEquals(0.5f, scene.sought.single(), 0f)
        for (name in listOf("Posisi pemutaran", "Tutup pemutar", "Opsi lainnya", "Sukai Lampu Kota", "Putar lagu", "Lagu sebelumnya", "Lagu berikutnya")) assertTrue(name, reachable(name))
    }

    /** Whatever Busur can do, Panggung can: on the page or under ⋮. */
    @Test
    fun nothingThatBusurCanDoIsMissing() {
        fun found(): Set<String> = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().flatMap { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }.toSet()
        scene.look = PlayerLook.Arc
        scene.lyrics = lines
        scene.song()
        scene.ui = scene.ui.copy(shuffle = true, repeatMode = Player.REPEAT_MODE_ONE)
        scene.show()
        val busur = found()
        assertTrue("$busur", "Antrean putar" in busur && "Putar acak: aktif" in busur && "Ulangi: satu lagu" in busur && "Timer tidur" in busur && "Perangkat pemutaran" in busur)
        rule.runOnIdle { scene.look = PlayerLook.Stage }
        rule.waitForIdle()
        val panggung = found()
        rule.onNodeWithContentDescription("Opsi lainnya").performClick()
        rule.waitForIdle()
        assertEquals(emptySet<String>(), busur - panggung - found())

        rule.onNodeWithContentDescription("Putar acak: aktif").performClick()
        rule.waitForIdle()
        assertEquals("toggleShuffle", scene.called.last())
        // A switch stays to be looked at, the timer has its own page in the same panel.
        rule.onNodeWithText("Equalizer").assertIsDisplayed()
        rule.onNodeWithContentDescription("Timer tidur").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("30 menit").performClick()
        rule.waitForIdle()
        assertEquals("setSleepTimer", scene.called.last())
        rule.onNodeWithContentDescription("Opsi lainnya").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Antrean putar").performClick()
        rule.waitForIdle()
        assertEquals("openQueue", scene.called.last())
        rule.onNodeWithText("Equalizer").assertDoesNotExist()
    }

    /** The panel is a window of its own, so it is drawn from there. */
    private fun panelShot(name: String) {
        val dir = System.getenv("MYOON_SHOTS")?.ifEmpty { null } ?: return
        repeat(5) { Thread.sleep(60); rule.waitForIdle() }
        rule.runOnIdle {
            val view = ShadowDialog.getLatestDialog().window!!.decorView
            val b = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(b))
            File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun openPanel() {
        rule.onNodeWithContentDescription("Opsi lainnya").performClick()
        rule.waitForIdle()
    }

    @Test
    fun theLookIsChosenByItsPicture() {
        scene.look = PlayerLook.Arc
        scene.lyrics = lines
        scene.show()
        openPanel()
        panelShot("look-arc")
        rule.onNodeWithText("Busur").assertIsSelected()
        rule.onNodeWithText("Panggung").assertIsNotSelected().performClick()
        rule.waitForIdle()
        assertEquals(PlayerLook.Stage, scene.look)
        // The panel has made way for what was chosen.
        rule.onNodeWithText("Panggung").assertDoesNotExist()
        rule.onNodeWithContentDescription("Antrean putar").assertDoesNotExist()
        openPanel()
        panelShot("look-stage")
        rule.onNodeWithText("Panggung").assertIsSelected()
        // The one it already is: nothing to change.
        val before = scene.called.size
        rule.onNodeWithText("Panggung").performClick()
        rule.waitForIdle()
        assertEquals(before, scene.called.size)
        openPanel()
        rule.onNodeWithText("Busur").performClick()
        rule.waitForIdle()
        assertEquals(PlayerLook.Arc, scene.look)
        rule.onNodeWithContentDescription("Antrean putar").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun thePanelCanBeScrolledWithVeryLargeText() {
        // The panel is its own window and takes the size from the system.
        RuntimeEnvironment.setFontScale(2f)
        scene.lyrics = lines
        scene.show(fontScale = 2f)
        openPanel()
        panelShot("look-font2")
        rule.onNodeWithText("Jangan sarankan lagi").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals("notSuggest", scene.called.last())
    }

    private fun checkRoom(name: String) {
        rule.waitForIdle()
        scene.shot(name)
        val small = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes()
            .filter { it.size.width < 48 * d - 1 || it.size.height < 48 * d - 1 }
            .map { it.config.getOrNull(SemanticsProperties.ContentDescription) ?: it.config.getOrNull(SemanticsProperties.Text) to it.size }
        assertEquals("$name: too small to touch", emptyList<Any>(), small)
        val play = bounds("Putar lagu")
        val words = scene.card!!
        assertTrue("$name: words $words over the button $play", words.bottom <= play.top + 1)
        val time = rule.onNodeWithText("Lampu Kota").fetchSemanticsNode().boundsInRoot
        assertTrue("$name: title $time in the words $words", time.top >= words.bottom - 1)
    }

    @Test
    fun everythingHasRoom() {
        scene.lyrics = lines
        scene.show()
        checkRoom("room")
    }

    @Test
    fun everythingHasRoomWithVeryLargeText() {
        scene.lyrics = lines
        scene.show(fontScale = 2f)
        checkRoom("room-font2")
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun everythingHasRoomOnAShortScreenWithVeryLargeText() {
        scene.lyrics = lines
        scene.show(fontScale = 2f)
        checkRoom("room-short-font2")
    }

    @Test
    @Config(qualifiers = "w852dp-h393dp-land-xhdpi")
    fun lyingDownTheWordsStandBesideTheCover() {
        scene.lyrics = lines
        scene.show()
        rule.waitForIdle()
        scene.shot("room-land")
        assertTrue("beside: ${scene.card}", scene.card!!.left >= 852 * d * 0.45f)
        val play = bounds("Putar lagu")
        val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue("on the screen: $play in $root", play.bottom <= root.bottom && play.right <= root.right)
        assertTrue(scene.card!!.height > 150 * d)
    }

    @Test
    fun withoutLyricsTheTitleStandsThere() {
        scene.lyrics = noLyrics
        scene.show()
        val title = rule.onNodeWithText("Lampu Kota").fetchSemanticsNode().boundsInRoot
        assertTrue("$title in ${scene.card}", scene.card!!.contains(title.center) && title.height > 45 * d)
        assertEquals("only once", 1, rule.onAllNodesWithText("Lampu Kota").fetchSemanticsNodes().size)
        rule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Lirik belum tersedia")).assertExists()
        // The title is not in the way of what the place does, and the artist opens the artist.
        rule.onRoot().performTouchInput { down(title.center); up() }
        rule.onNodeWithText("Arah Pulang").performClick()
        rule.waitForIdle()
        assertEquals(listOf("openLyrics", "openArtist"), scene.called)
        // Loading is not "none": the title waits below until that is known.
        rule.runOnIdle { scene.lyrics = LyricsUiState.Loading("song1") }
        rule.waitForIdle()
        assertTrue(rule.onNodeWithText("Lampu Kota").fetchSemanticsNode().boundsInRoot.top > scene.card!!.bottom - 1)
    }

    @Test
    fun aProblemIsSaidWhereTheWordsWere() {
        scene.lyrics = lines
        scene.song()
        scene.ui = scene.ui.copy(failure = PlaybackFailure(Reason.NETWORK))
        scene.show()
        scene.shot("problem")
        rule.onNodeWithText("Coba lagi").performClick()
        assertEquals("retry", scene.called.single())
        rule.onNodeWithText("Lampu Kota").assertIsDisplayed()
    }

    /** How much of the text's white there is in a part of the words, 0 to 255. */
    private fun light(b: Bitmap, x: IntRange, y: IntRange): Int = x.step(2).maxOf { px -> y.step(2).maxOf { py -> Color.red(b.getPixel(px, py)) } }

    @Test
    fun wordsLightUpWhenTheyAreSungAndAWholeLineWhenItBegins() {
        scene.cover = null
        scene.lyrics = ready(timed("Satu@50000 dua@52000"), LyricLine(56_000, "Tiga empat"))
        scene.position.longValue = 50_500
        scene.show(lightMode = true)
        val card = scene.card!!
        val y = card.top.toInt()..(card.top + card.height * 0.55f).toInt()
        val first = (24 * d).toInt()..(70 * d).toInt()
        val second = (150 * d).toInt()..(190 * d).toInt()
        fun now() = scene.picture().let { light(it, first, y) to light(it, second, y) }
        now().let { (one, two) -> assertTrue("$one $two", one > 235 && two in 100..190) }
        rule.runOnIdle { scene.position.longValue = 52_100 }
        rule.waitForIdle()
        now().let { (one, two) -> assertTrue("$one $two", one > 235 && two > 235) }
        rule.runOnIdle { scene.position.longValue = 49_000 }
        rule.waitForIdle()
        now().let { (one, two) -> assertTrue("before it begins: $one $two", one in 100..190 && two in 100..190) }
        rule.runOnIdle { scene.position.longValue = 56_100 }
        rule.waitForIdle()
        now().let { (one, two) -> assertTrue("$one $two", one > 235 && two > 235) }
        rule.onNode(SemanticsMatcher("reads the line") { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Tiga empat" } == true }).assertExists()
    }

    private val loud = { out: FloatArray -> out.fill(0.8f) }

    /** The rays and everything around them, a second apart. */
    private fun moved(lightMode: Boolean): Int {
        rule.mainClock.autoAdvance = false
        scene.lyrics = lines
        scene.song(playing = true)
        scene.show(lightMode = lightMode, beat = { 0.6f }, wave = loud)
        repeat(10) { Thread.sleep(30); rule.mainClock.advanceTimeBy(100) }
        val a = scene.picture()
        rule.mainClock.advanceTimeBy(1_000)
        val b = scene.picture()
        var n = 0
        for (y in 0 until a.height step 3) for (x in 0 until a.width step 3) if (a.getPixel(x, y) != b.getPixel(x, y)) n++
        return n
    }

    @Test
    fun theRaysMoveWithTheMusic() = moved(lightMode = false).let { assertTrue("$it places changed", it > 500) }

    @Test
    fun inLightModeNothingMoves() = assertEquals(0, moved(lightMode = true))

    @Test
    fun theLoudestRaysStayClearOfTheTimes() {
        scene.lyrics = lines
        scene.show()
        val track = track()
        val sound = SoundWave()
        repeat(200) { sound.advance(FloatArray(Bands.BANDS) { 1f }, 0.05f, on = true) }
        val beams = Beams(track, d)
        val bar = bounds("Posisi pemutaran")
        val low = bar.bottom - (24 + 17) * d
        val wide = 12 * 2.9f * d
        val end = 24 * d + wide
        val r = track.radius - 17 * d
        val edge = track.center.y + sqrt(r * r - (end - track.center.x) * (end - track.center.x))
        val left = Rect(24 * d, edge + (STAGE_TIMES + STAGE_SLOPE).value * d, end, edge + (STAGE_TIMES + STAGE_SLOPE).value * d + 16 * d)
        val right = Rect(393 * d - end, low + STAGE_TIMES.value * d, 393 * d - 24 * d, low + (STAGE_TIMES.value + 16) * d)
        for (phase in 0..60) for (played in listOf(0f, 1f)) {
            beams.reach({ x -> between(sound.heights, x) }, phase / 60f * 6.28f, played, 0f)
            for (i in 0..beams.gaps) {
                val tip = beams.centre + Offset(beams.cosines[i], beams.sines[i]) * (beams.radius + beams.lengths[i])
                for (box in listOf(left, right)) {
                    val dx = maxOf(box.left - tip.x, 0f, tip.x - box.right)
                    val dy = maxOf(box.top - tip.y, 0f, tip.y - box.bottom)
                    assertTrue("ray $i ends at $tip, time at $box", hypot(dx, dy) > 1 * d)
                }
            }
        }
    }
}
