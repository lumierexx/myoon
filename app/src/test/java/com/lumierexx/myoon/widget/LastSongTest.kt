// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.widget

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Looper
import android.view.KeyEvent
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.R
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.data.track
import com.lumierexx.myoon.playback.PlayButtonReceiver
import com.lumierexx.myoon.playback.RealPlayer
import com.lumierexx.myoon.provider.testaudio.TestAudioProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/** The widget offers to look for music only if there never was a song; else it shows one, and its button plays it. */
@RunWith(AndroidJUnit4::class)
class LastSongTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val graph = app.appGraph
    private val now = graph.nowPlaying
    private fun shown() = runBlocking { now.shown() }

    @Test
    fun theStoredQueueIsShownBeforeAnythingPlays() = runBlocking {
        graph.library.recordPlay(track("older"))
        graph.queueStore.save(listOf(track("a"), track("b")), 1, 30_000)
        assertNull("nothing on record yet", now.last())
        assertEquals(NowPlayingState("Title b", "Artist b", "https://img/b", playing = false, id = "b"), now.shown())
        assertEquals("known from now on, so the button may start the service", "b", now.last()?.id)
    }

    @Test
    fun withoutAQueueTheSongPlayedLastIsShown() = runBlocking {
        graph.library.recordPlay(track("a"))
        Thread.sleep(5)
        graph.library.recordPlay(track("b"))
        assertEquals("b", now.shown()?.id)
        graph.library.clearHistory()
        now.historyCleared()
        assertNull("no trace of it is left", now.shown())
    }

    @Test
    fun aClearedHistoryLeavesTheQueue() = runBlocking {
        graph.library.recordPlay(track("a"))
        graph.queueStore.save(listOf(track("a")), 0, 0)
        assertEquals("a", now.shown()?.id)
        graph.library.clearHistory()
        now.historyCleared()
        assertEquals("a", now.shown()?.id)
    }

    @Test
    fun onlyWithoutAnySongThereIsNone() = assertNull(shown())

    /** Before 1.2.0-alpha16 the song was stored without its ID. */
    @Test
    fun aSongStoredByAnOlderVersionGetsItsIdFromTheQueue() = runBlocking {
        app.getSharedPreferences("now_playing", Context.MODE_PRIVATE).edit { putString("title", "Title b"); putString("artist", "Artist b"); putBoolean("playing", true) }
        graph.queueStore.save(listOf(track("a"), track("b")), 1, 30_000)
        assertNotNull("a headset can start it at once", now.last())
        assertEquals(NowPlayingState("Title b", "Artist b", "https://img/b", playing = true, id = "b"), now.shown())
    }

    /** Myōon is closed. The button on the widget itself, then what Android does with it, then the real player. */
    @Test
    fun theButtonContinuesTheStoredQueueWhileMyoonIsClosed() {
        val songs = TestAudioProvider().tracks
        runBlocking { graph.queueStore.save(songs, 1, 30_000) }
        val widget = WidgetOnScreen(app, 344, 168, shown())
        assertEquals(songs[1].title, widget.title!!.text.toString())
        widget.find(R.id.widget_play)!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()

        val real = RealPlayer(app)
        real.open(press = shadowOf(app).nextStartedService)
        try {
            real.waitFor("it plays") { real.player.playWhenReady && real.songIsLoaded }
            assertEquals(songs.map { it.id.value } to 1, List(real.player.mediaItemCount) { real.player.getMediaItemAt(it).mediaId } to real.player.currentMediaItemIndex)
            assertTrue("from ${real.player.currentPosition}", real.player.currentPosition in 30_000..35_000)
            assertEquals(songs[1].id.value to true, now.last()?.run { id to playing })
        } finally {
            real.close()
        }
    }

    /** The queue was emptied, with the real player: what the widget shows is still what its button plays. */
    @Test
    fun theButtonPlaysTheSongEvenWithoutAQueue() {
        val songs = TestAudioProvider().tracks
        runBlocking { graph.queueStore.save(songs, 1, 0) }
        val real = RealPlayer(app)
        real.open()
        try {
            real.waitFor("the last queue is back") { real.player.mediaItemCount == songs.size }
            assertEquals(songs[1].id.value, now.last()?.id)
            real.player.clearMediaItems()
            real.waitFor("the empty queue is stored") { runBlocking { graph.queueStore.load() } == null }
            assertEquals("still shown, paused", songs[1].id.value to false, now.last()?.run { id to playing })

            val press = Intent(Intent.ACTION_MEDIA_BUTTON).setClass(app, PlayButtonReceiver::class.java)
                .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY))
            // The screens have started it too.
            while (shadowOf(app).nextStartedService != null) Unit
            PlayButtonReceiver().onReceive(app, press)
            real.service.onStartCommand(shadowOf(app).nextStartedService, 0, 1)
            real.waitFor("it plays") { real.player.playWhenReady && real.songIsLoaded }
            assertEquals(listOf(songs[1].id.value), List(real.player.mediaItemCount) { real.player.getMediaItemAt(it).mediaId })
            assertTrue(now.last()!!.playing)
        } finally {
            real.close()
        }
    }
}
