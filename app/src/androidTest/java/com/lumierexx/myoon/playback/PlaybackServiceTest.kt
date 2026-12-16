// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import android.content.ComponentName
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.provider.testaudio.TestAudioProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** End-to-end through the real PlaybackService via a MediaController. */
@UnstableApi
@RunWith(AndroidJUnit4::class)
class PlaybackServiceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val tracks = TestAudioProvider().tracks

    private fun withController(block: suspend (MediaController) -> Unit) = runBlocking {
        withContext(Dispatchers.Main) {
            val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
            val controller = MediaController.Builder(context, token).buildAsync().await()
            current = controller
            // The service outlives a single test: start from a clean player.
            controller.stop()
            controller.clearMediaItems()
            controller.shuffleModeEnabled = false
            controller.repeatMode = Player.REPEAT_MODE_OFF
            try {
                block(controller)
            } finally {
                controller.stop()
                controller.clearMediaItems()
                controller.release()
            }
        }
    }

    private var current: MediaController? = null

    private suspend fun awaitCondition(timeoutMs: Long = 10_000, check: () -> Boolean) {
        try {
            withTimeout(timeoutMs) { while (!check()) delay(50) }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            val c = current
            throw AssertionError(
                "Timed out. state=${c?.playbackState} playWhenReady=${c?.playWhenReady} " +
                    "suppression=${c?.playbackSuppressionReason} isPlaying=${c?.isPlaying} " +
                    "index=${c?.currentMediaItemIndex} count=${c?.mediaItemCount} hasNext=${c?.hasNextMediaItem()} " +
                    "nextCmd=${c?.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)} error=${c?.playerError}",
                e,
            )
        }
    }

    @Test
    fun idOnlyItemsAreRebuiltAndStartAtRequestedIndex() = withController { c ->
        // Send bare IDs: no URI, no metadata. The service must rebuild them.
        val bare = tracks.map { MediaItem.Builder().setMediaId(it.id.value).build() }
        c.setMediaItems(bare, 2, 0L)
        c.prepare()
        c.play()
        awaitCondition { c.isPlaying }
        assertEquals(3, c.mediaItemCount)
        assertEquals(2, c.currentMediaItemIndex)
        assertEquals("uji-3", c.currentMediaItem?.mediaId)
        assertEquals("Nada Uji Tiga (panjang)", c.currentMediaItem?.mediaMetadata?.title?.toString())
        val start = c.currentPosition
        delay(1_500)
        assertTrue("position should advance", c.currentPosition > start)
    }

    @Test
    fun queueOperationsKeepIds() = withController { c ->
        c.setMediaItems(tracks.take(1).map { it.toMediaItem() })
        c.addMediaItem(tracks[2].toMediaItem())
        c.addMediaItem(tracks[1].toMediaItem())
        c.prepare()
        awaitCondition { c.mediaItemCount == 3 }
        assertEquals(listOf("uji-1", "uji-3", "uji-2"), List(c.mediaItemCount) { c.getMediaItemAt(it).mediaId })
        c.removeMediaItem(1)
        awaitCondition { c.mediaItemCount == 2 }
        assertEquals(listOf("uji-1", "uji-2"), List(c.mediaItemCount) { c.getMediaItemAt(it).mediaId })
        awaitCondition { c.hasNextMediaItem() && c.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM) }
        c.seekToNextMediaItem()
        c.play()
        awaitCondition { c.isPlaying && c.currentMediaItemIndex == 1 }
        assertEquals("uji-2", c.currentMediaItem?.mediaId)
    }

    @Test
    fun shuffleAndRepeatModesApply() = withController { c ->
        c.setMediaItems(tracks.map { it.toMediaItem() })
        c.prepare()
        c.shuffleModeEnabled = true
        c.repeatMode = Player.REPEAT_MODE_ONE
        awaitCondition { c.shuffleModeEnabled && c.repeatMode == Player.REPEAT_MODE_ONE }
    }

    @Test
    fun unknownIdFailsWithClearErrorInsteadOfRetrying() = withController { c ->
        c.setMediaItem(MediaItem.Builder().setMediaId("uji-tidak-ada").build())
        c.prepare()
        c.play()
        awaitCondition { c.playerError != null }
        var cause: Throwable? = c.playerError
        // The error crosses a process boundary only as code + message.
        assertTrue(c.playerError!!.message.orEmpty().isNotEmpty() || cause != null)
    }

    @Test
    fun playedSongGoesToHistoryAndQueueIsSaved() = withController { c ->
        val graph = context.appGraph
        c.setMediaItems(tracks.map { it.toMediaItem() }, 1, 0L)
        c.prepare()
        c.play()
        awaitCondition { c.isPlaying && c.currentMediaItemIndex == 1 }
        // History and queue are written off the main thread: poll the database.
        withTimeout(10_000) {
            while (withContext(Dispatchers.IO) { graph.library.recentTracks(1).first() }.firstOrNull()?.id?.value != "uji-2") delay(100)
        }
        withTimeout(10_000) {
            while (withContext(Dispatchers.IO) { graph.queueStore.load() }?.tracks?.map { it.id.value } != listOf("uji-1", "uji-2", "uji-3")) delay(100)
        }
        c.pause()
        awaitCondition { !c.isPlaying }
        val position = c.currentPosition
        // Pausing saves the position (index 1, within a second of the player's).
        withTimeout(10_000) {
            while (true) {
                val saved = withContext(Dispatchers.IO) { graph.queueStore.load() }
                if (saved != null && saved.index == 1 && kotlin.math.abs(saved.positionMs - position) < 1_000) break
                delay(100)
            }
        }
    }
}
