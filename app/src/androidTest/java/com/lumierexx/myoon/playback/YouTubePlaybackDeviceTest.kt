// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import android.content.ComponentName
import android.util.Log
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lumierexx.myoon.appGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Real network: search YouTube Music and play the first song of several
 * queries through PlaybackService. Run explicitly with
 * `-Pandroid.testInstrumentationRunnerArguments.class=...YouTubePlaybackDeviceTest`.
 */
@UnstableApi
@RunWith(AndroidJUnit4::class)
class YouTubePlaybackDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val args = InstrumentationRegistry.getArguments()

    @Test
    fun searchAndPlayFiveSongs() = runBlocking {
        val enabled = args.getString("myoonNetwork") == "1"
        org.junit.Assume.assumeTrue("network test, pass myoonNetwork=1", enabled)
        val queries = listOf(
            "Hindia Evaluasi",
            "Tulus Hati-Hati di Jalan",
            "Bernadya Satu Bulan",
            "Coldplay Yellow",
            "NewJeans Ditto",
        )
        val catalog = context.appGraph.catalog
        val results = mutableListOf<String>()
        var ok = 0
        for (q in queries) {
            val line = try {
                val track = catalog.search(q).first()
                val played = playFor(track)
                if (played.first) ok++
                "${if (played.first) "OK  " else "FAIL"} '$q' -> ${track.id} ${track.title} / ${track.artist}: ${played.second}"
            } catch (e: Exception) {
                "FAIL '$q' -> ${e.javaClass.simpleName}: ${e.message}"
            }
            Log.i(TAG, line)
            results += line
        }
        results.forEach { Log.i(TAG, "summary $it") }
        assertTrue(results.joinToString("\n"), ok == queries.size)
    }

    /**
     * A song YouTube cannot serve (no such video) fails with a clear reason
     * that reaches the controller as a session extra, without retries.
     */
    @Test
    fun unavailableSongReportsReason() = runBlocking {
        org.junit.Assume.assumeTrue("network test, pass myoonNetwork=1", args.getString("myoonNetwork") == "1")
        val track = com.lumierexx.myoon.core.model.Track(
            id = com.lumierexx.myoon.core.model.TrackId("Zz0000000Zz"),
            title = "Lagu yang tidak ada",
            artist = "Uji",
        )
        withContext(Dispatchers.Main) {
            val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
            val c = MediaController.Builder(context, token).buildAsync().await()
            try {
                c.stop()
                c.clearMediaItems()
                c.setMediaItem(track.toMediaItem())
                c.prepare()
                c.play()
                val reason = withTimeoutOrNull(30_000) {
                    while (c.sessionExtras.getString(SessionContract.EXTRA_ERROR_REASON) == null || c.playerError == null) delay(100)
                    c.sessionExtras.getString(SessionContract.EXTRA_ERROR_REASON)
                }
                Log.i(TAG, "summary unavailable -> error=${c.playerError?.errorCodeName} reason=$reason")
                assertTrue("reason=$reason", reason == "UNAVAILABLE" || reason == "NOT_FOUND")
            } finally {
                c.stop()
                c.clearMediaItems()
                c.release()
            }
        }
    }

    /**
     * Plays [track] for at least [PLAY_MS] of audio, checking every 10 s that
     * the position keeps moving forward. Reports why not otherwise.
     */
    private suspend fun playFor(track: com.lumierexx.myoon.core.model.Track): Pair<Boolean, String> =
        withContext(Dispatchers.Main) {
            val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
            val c = MediaController.Builder(context, token).buildAsync().await()
            try {
                c.stop()
                c.clearMediaItems()
                c.repeatMode = Player.REPEAT_MODE_OFF
                c.setMediaItem(track.toMediaItem())
                c.prepare()
                c.play()
                val start = System.currentTimeMillis()
                val checkpoints = mutableListOf<Long>()
                var stalled = false
                val reached = withTimeoutOrNull(PLAY_MS + 45_000) {
                    var nextCheck = System.currentTimeMillis() + 10_000
                    var last = -1L
                    while (c.playerError == null && c.currentPosition < PLAY_MS) {
                        delay(100)
                        if (c.isPlaying && System.currentTimeMillis() >= nextCheck) {
                            val pos = c.currentPosition
                            checkpoints += pos / 1000
                            if (pos <= last) stalled = true
                            last = pos
                            nextCheck += 10_000
                        }
                    }
                    c.playerError == null && !stalled
                } ?: false
                val err = c.playerError
                val msg = when {
                    err != null -> "error ${err.errorCodeName}: ${err.message} / ${err.cause?.message}"
                    stalled -> "position stalled at checkpoints(s)=$checkpoints"
                    reached -> "pos=${c.currentPosition}ms after ${System.currentTimeMillis() - start}ms, " +
                        "checkpoints(s)=$checkpoints, duration=${c.duration}ms"
                    else -> "timeout state=${c.playbackState} pos=${c.currentPosition}"
                }
                reached to msg
            } finally {
                c.stop()
                c.clearMediaItems()
                c.release()
            }
        }

    private companion object {
        const val TAG = "MyoonYtTest"
        const val PLAY_MS = 60_000L
    }
}
