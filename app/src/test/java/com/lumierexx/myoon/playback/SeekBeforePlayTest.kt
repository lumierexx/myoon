// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.os.Process
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.provider.testaudio.TestAudioProvider
import com.lumierexx.myoon.ui.player.PlayerViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController

/**
 * After Myōon is opened again, the last queue is there, paused and not loaded. Where the person moves to in the
 * song then is where it starts. The real player service, with the view model of the real screens.
 */
@RunWith(AndroidJUnit4::class)
class SeekBeforePlayTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val songs = TestAudioProvider().tracks
    private val length = songs[1].durationMs!!
    private lateinit var running: ServiceController<PlaybackService>
    private lateinit var player: Player
    private lateinit var screen: PlayerViewModel

    @Before
    fun reopen() {
        runBlocking { app.appGraph.queueStore.save(songs, 1, length / 10) }
        open()
    }

    @After
    fun close() {
        running.destroy()
    }

    private fun settle() = shadowOf(Looper.getMainLooper()).idle()

    /** The database and the player work on their own threads. */
    private fun waitFor(what: String, done: () -> Boolean) {
        repeat(250) { settle(); if (done()) return; Thread.sleep(20) }
        throw AssertionError(what)
    }

    private fun open() {
        running = Robolectric.buildService(PlaybackService::class.java).create()
        val service = running.get()
        val own = MediaSession.ControllerInfo.createTestOnlyControllerInfo(app.packageName, 0, Process.myUid(), 1, 1, true, Bundle.EMPTY, true)
        player = service.onGetSession(own)!!.player
        for (action in listOf(MediaLibraryService.SERVICE_INTERFACE, MediaSessionService.SERVICE_INTERFACE)) {
            val bound = Intent(action).setClassName(app.packageName, PlaybackService::class.java.name)
            shadowOf(app).setComponentNameAndServiceForBindServiceForIntent(bound, ComponentName(app, PlaybackService::class.java), service.onBind(bound))
        }
        screen = PlayerViewModel(app)
        waitFor("the last queue is back") { screen.state.value.run { connected && queue.size == songs.size } }
        assertEquals(Player.STATE_IDLE, player.playbackState)
    }

    private fun assertAt(ms: Long) {
        settle()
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
        waitFor("the song is loaded") { !player.currentTimeline.getWindow(1, Timeline.Window()).isPlaceholder }
        assertTrue(player.playWhenReady)
        assertTrue("${player.currentPosition} from ${length / 2}", player.currentPosition in length / 2..length / 2 + 2_000)
    }

    @Test
    fun aSongOfUnknownLengthStaysWhereItWas() {
        player.replaceMediaItem(1, songs[1].copy(durationMs = null).toMediaItem())
        waitFor("the length is unknown") { screen.state.value.durationMs == 0L }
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
        waitFor("stored") { runBlocking { app.appGraph.queueStore.load() }!!.positionMs == length / 2 }
        running.destroy()
        open()
        assertAt(length / 2)
    }
}
