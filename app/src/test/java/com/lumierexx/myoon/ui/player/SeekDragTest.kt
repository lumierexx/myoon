// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.player

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.lyrics.LyricsCandidate
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.data.PlayerLook
import com.lumierexx.myoon.data.lyrics.LyricsRepository
import com.lumierexx.myoon.data.lyrics.LyricsSource
import com.lumierexx.myoon.replace
import com.lumierexx.myoon.ui.RealApp
import com.lumierexx.myoon.ui.components.ArcTrack
import java.nio.ByteBuffer
import kotlin.math.abs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A finger that drags the place in the song does only that until it lifts: no other song, no screen pulled away.
 * Android can go on telling of a finger that rests, always at the same place; that is `move()` here.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h852dp-xhdpi")
class SeekDragTest {
    @get:Rule val rule = createComposeRule()
    private val myoon by lazy { RealApp(rule) }
    private val player get() = myoon.real.player
    private val d get() = rule.density.density

    @Before
    fun meetABufferOnThisThread() = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).copyPixelsToBuffer(ByteBuffer.allocate(4))

    @After
    fun close() = myoon.close()

    /** Pemutar with the second of three songs, paused. Their covers are red, green and blue. */
    private fun open(look: PlayerLook) {
        myoon.graph.replace("lyrics", LyricsRepository(myoon.graph.database, object : LyricsSource {
            override suspend fun get(title: String, artist: String, durationSec: Long?): LyricsCandidate? = null
            override suspend fun search(title: String, artist: String) = emptyList<LyricsCandidate>()
        }))
        myoon.graph.prefs.setPlayerLook(look)
        myoon.open()
        val songs = listOf(Color.RED, Color.GREEN, Color.BLUE).mapIndexed { i, color ->
            Track(TrackId("song$i"), "Lagu $i", "Artis", durationMs = 60_000, artworkUrl = StageScene.drawn(color, color))
        }
        myoon.real.screen.playTracks(songs, 1)
        myoon.waitFor("the song is loaded") { myoon.real.songIsLoaded && player.isPlaying }
        myoon.real.screen.togglePlay()
        myoon.waitFor("paused") { !player.isPlaying }
        rule.onNode(SemanticsMatcher("the mini player") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Buka pemutar" }).performSemanticsAction(SemanticsActions.OnClick)
        myoon.waitFor("the cover") { edges() == "green, green" }
    }

    /** Which covers are seen at the left and the right edge. */
    private fun edges(): String {
        val b = rule.onRoot().captureToImage().asAndroidBitmap()
        return listOf(3, b.width - 4).joinToString { x ->
            val c = b.getPixel(x, 300)
            val (r, g, blue) = listOf(Color.red(c), Color.green(c), Color.blue(c))
            when (maxOf(r, g, blue)) { r -> "red"; g -> "green"; else -> "blue" }
        }
    }

    private fun bounds(description: String): Rect = rule.onAllNodesWithContentDescription(description).onLast().fetchSemanticsNode().boundsInRoot

    /** Where the seek bar of Pemutar is at a place in the song: worked out here again, from the numbers in design.md. */
    private fun track(look: PlayerLook): (Float) -> Offset {
        val bar = bounds("Posisi pemutaran")
        val w = bar.width / d
        val track = when (look) {
            PlayerLook.Arc -> ArcTrack.bowl(w / 2, bar.bottom / d - 24, w * 0.85f, w / 2 - 24)
            PlayerLook.Stage -> (w * 1.2f + 17).let { r -> ArcTrack.under(Offset(w * 0.92f, bar.bottom / d - 24 - r), r, 24f, w - 24) }
        }
        return { track.pointAt(it) * d }
    }

    private fun touch(block: TouchInjectionScope.() -> Unit) {
        rule.onRoot().performTouchInput(block)
        rule.waitForIdle()
    }

    /** The finger goes through [way], rests at its end, turns to [last] and lifts there. Only the song's place changes, to [place]. */
    private fun only(place: Float, way: List<Offset>, last: Offset, screen: String, covers: String) {
        val there = bounds(screen)
        touch {
            down(way.first())
            for ((a, b) in way.zipWithNext()) for (i in 1..12) moveTo(a + (b - a) * (i / 12f))
        }
        fun stays(moment: String) {
            assertEquals("$moment: the song", 1, player.currentMediaItemIndex)
            assertEquals("$moment: the screen", there, bounds(screen))
            if (covers.isNotEmpty()) assertEquals("$moment: the cover", covers, edges())
        }
        stays("dragged")
        touch { repeat(20) { move(delayMillis = 8) } }
        stays("at rest")
        touch { for (i in 1..12) moveTo(way.last() + (last - way.last()) * (i / 12f)) }
        stays("turned back")
        touch { up() }
        myoon.waitFor("the place where it lifted") { player.currentPosition > 0 && abs(player.currentPosition.toFloat() / player.duration - place) < 0.01f }
        stays("lifted")
    }

    private fun farAndBack(look: PlayerLook) {
        open(look)
        val at = track(look)
        only(0.5f, listOf(at(0.15f), at(0.5f), at(0.9f)), at(0.5f), "Tutup pemutar", "green, green")
        only(0.4f, listOf(at(0.9f), at(0.5f), at(0.1f)), at(0.4f), "Tutup pemutar", "green, green")
    }

    @Test fun farAlongTheLineAndBackInBusur() = farAndBack(PlayerLook.Arc)

    @Test fun farAlongTheLineAndBackInSorot() = farAndBack(PlayerLook.Stage)

    /** Begun along the line, and then far below it, where Pemutar would be pulled down. */
    private fun awayFromTheLine(look: PlayerLook) {
        open(look)
        val at = track(look)
        only(0.7f, listOf(at(0.5f), at(0.6f), at(0.5f) + Offset(0f, 250 * d)), at(0.7f), "Tutup pemutar", "green, green")
    }

    @Test fun farBelowTheLineInBusur() = awayFromTheLine(PlayerLook.Arc)

    @Test fun farBelowTheLineInSorot() = awayFromTheLine(PlayerLook.Stage)

    @Test
    fun alongTheLineAndAwayFromItInLirik() {
        open(PlayerLook.Arc)
        rule.onNode(SemanticsMatcher("the lines") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Buka lirik penuh" }).performSemanticsAction(SemanticsActions.OnClick)
        myoon.waitFor("Lirik") { myoon.shows("Kembali ke pemutar") }
        rule.waitForIdle()
        val bar = bounds("Posisi pemutaran")
        fun at(place: Float) = Offset(bar.left + bar.width * place, bar.center.y)
        only(0.5f, listOf(at(0.15f), at(0.9f)), at(0.5f), "Kembali ke pemutar", "")
        only(0.4f, listOf(at(0.9f), at(0.1f)), at(0.4f), "Kembali ke pemutar", "")
        only(0.7f, listOf(at(0.5f), at(0.6f), at(0.5f) - Offset(0f, 400 * d)), at(0.7f), "Kembali ke pemutar", "")
        only(0.3f, listOf(at(0.5f), at(0.6f), at(0.5f) + Offset(0f, 100 * d)), at(0.3f), "Kembali ke pemutar", "")
    }
}
