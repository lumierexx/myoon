// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.security

import android.app.Application
import android.os.Looper
import android.util.Log
import androidx.media3.common.util.Log as MediaLog
import androidx.media3.session.MediaSession
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.CatalogException
import com.lumierexx.myoon.core.provider.CatalogProvider
import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import com.lumierexx.myoon.data.AutoDjController
import com.lumierexx.myoon.data.DiscoverRepository
import com.lumierexx.myoon.data.testDatabase
import com.lumierexx.myoon.playback.PlaybackService
import com.lumierexx.myoon.playback.toMediaItem
import java.io.FileNotFoundException
import java.io.IOException
import java.time.Duration
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowLog

/** What is listened to stays out of the phone's log: other apps' bug reports carry it along. */
@RunWith(AndroidJUnit4::class)
class QuietLogTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val song = Track(TrackId("uji-rahasia"), "Judul Rahasia", "Artis Rahasia")

    /** Every line, with what is printed below it. */
    private val written get() = ShadowLog.getLogs().map { it.msg.orEmpty() + "\n" + Log.getStackTraceString(it.throwable) }

    private fun assertNothingAboutTheSong() =
        assertEquals(emptyList<String>(), written.filter { it.contains("rahasia", ignoreCase = true) || "googlevideo.com" in it })

    @Test
    fun aSongThatCannotPlayIsNotNamed() {
        val running = Robolectric.buildService(PlaybackService::class.java).create()
        val player = running.get().onGetSession(MediaSession.ControllerInfo.createTestOnlyControllerInfo("own", 0, 0, 1, 1, true, android.os.Bundle.EMPTY, true))!!.player
        player.setMediaItem(song.toMediaItem())
        player.prepare()
        // On the player's own threads.
        repeat(250) { if (player.playerError == null) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20)); Thread.sleep(20) } }
        assertNotNull(player.playerError)
        running.destroy()
        assertNothingAboutTheSong()
    }

    @Test
    fun recommendationsAreNotNamed() = runBlocking {
        val db = testDatabase()
        val offline = object : CatalogProvider {
            override suspend fun search(query: String) = emptyList<Track>()
            override suspend fun track(id: TrackId): Track? = null
            override suspend fun related(id: TrackId): List<Track> = throw CatalogException(Reason.NETWORK, "offline")
        }
        val discover = DiscoverRepository(db, offline)
        discover.related(song.id)
        AutoDjController(discover).start(song, null, listOf(song))
        db.close()
        assertNothingAboutTheSong()
    }

    /** Messages of errors name files and addresses. The kind of error is enough to find a mistake. */
    @Test
    fun theMediaLibraryWritesOnlyTheKindOfAnError() {
        val error = IOException("https://rr1.googlevideo.com/videoplayback?id=rahasia", FileNotFoundException("/Music/Artis Rahasia - Judul.mp3"))
        MediaLog.e("ExoPlayerImplInternal", "Playback error", error)
        MediaLog.w("Loader", "Unexpected", error)
        assertNothingAboutTheSong()
        assertEquals(1, written.count { "Playback error" in it && "IOException" in it && "FileNotFoundException" in it })
    }
}
