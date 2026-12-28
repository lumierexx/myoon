// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import android.app.Application
import androidx.media3.common.Player
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.provider.testaudio.TestAudioProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * After Myōon is opened again, the last queue is there, paused and not loaded. Where the person moves to in the
 * song then is where it starts. The real player service, with the view model of the real screens.
 */
@RunWith(AndroidJUnit4::class)
class SeekBeforePlayTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val songs = TestAudioProvider().tracks
    private val length = songs[1].durationMs!!
    private val real = RealPlayer(app)
    private val player get() = real.player
    private val screen get() = real.screen

    @Before
    fun reopen() {
        runBlocking { app.appGraph.queueStore.save(songs, 1, length / 10) }
        open()
    }

    @After
    fun close() = real.close()

    private fun open() {
        real.open()
        real.waitFor("the last queue is back") { screen.state.value.queue.size == songs.size }
        assertEquals(Player.STATE_IDLE, player.playbackState)
    }

    private fun assertAt(ms: Long) {
        real.settle()
        assertEquals("the player", ms, player.currentPosition)
        assertEquals("the screen", ms, screen.position.value)
        assertEquals("the song", 1, player.currentMediaItemIndex)
    }

    @Test
    fun theSongStartsWhereItWasMovedTo() {
        assertAt(length / 10)
        screen.seekToFraction(0.5f)
        assertAt(length / 2)
        assertFalse("still paused", player.playWhenReady)
        assertEquals("nothing is loaded yet", Player.STATE_IDLE, player.playbackState)

        screen.togglePlay()
        real.waitFor("the song is loaded") { real.songIsLoaded }
        assertTrue(player.playWhenReady)
        assertTrue("${player.currentPosition} from ${length / 2}", player.currentPosition in length / 2..length / 2 + 2_000)
    }

    @Test
    fun aSongOfUnknownLengthStaysWhereItWas() {
        player.replaceMediaItem(1, songs[1].copy(durationMs = null).toMediaItem())
        real.waitFor("the length is unknown") { screen.state.value.durationMs == 0L }
        screen.seekToFraction(0.5f)
        assertAt(length / 10)
    }

    @Test
    fun aTappedLyricLineCountsToo() {
        screen.seekTo(length / 4)
        assertAt(length / 4)
    }

    /** Closed again without playing: the process may simply end, so it has to be stored at once. */
    @Test
    fun theMovedPositionIsStillThereTheNextTime() {
        screen.seekToFraction(0.5f)
        real.waitFor("stored") { runBlocking { app.appGraph.queueStore.load() }!!.positionMs == length / 2 }
        real.close()
        open()
        assertAt(length / 2)
    }
}
