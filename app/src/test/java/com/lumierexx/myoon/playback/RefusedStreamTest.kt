// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.core.model.ResolvedStream
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.CatalogProvider
import com.lumierexx.myoon.core.provider.StreamResolveException
import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import com.lumierexx.myoon.core.provider.StreamResolver
import com.lumierexx.myoon.provider.RoutingProvider
import com.lumierexx.myoon.replace
import com.lumierexx.myoon.ui.player.PlaybackFailure
import java.time.Duration
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/** YouTube refuses a song (HTTP 403): the real player and screen, with a server on this computer in YouTube's place. */
@RunWith(AndroidJUnit4::class)
class RefusedStreamTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    // A cover of its own: without one, YouTube's would be asked for.
    private val song = Track(TrackId("song"), "Judul", "Artis", durationMs = 60_000, artworkUrl = "file:///android_asset/none.png")
    private val server = SongServer(app).apply { status = 403 }
    private val opened get() = server.opened

    /** Null: the song's address is found. */
    private var unresolved: Reason? = null
    private val resolved = AtomicInteger()

    private val catalog = object : CatalogProvider, StreamResolver {
        override suspend fun search(query: String) = emptyList<Track>()
        override suspend fun track(id: TrackId): Track? = null
        override suspend fun resolve(id: TrackId): ResolvedStream {
            val n = resolved.incrementAndGet()
            unresolved?.let { throw StreamResolveException(it, "refused") }
            return ResolvedStream(id, server.address(n), null)
        }
    }

    private val real = RealPlayer(app)
    private val failure: PlaybackFailure? get() = real.screen.state.value.failure

    @Before
    fun open() {
        app.appGraph.replace("router", RoutingProvider(null, catalog, catalog))
        real.open()
    }

    @After
    fun close() {
        real.close()
        server.close()
    }

    private fun play() {
        real.screen.playTracks(listOf(song), 0)
        real.waitFor("the error is shown") { failure != null }
    }

    /** The phone lies there for half an hour. */
    private fun halfAnHour() = repeat(30) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(1))
        Thread.sleep(10)
    }

    @Test
    fun aRefusedStreamGetsOneNewAddressAndIsThenSaidToBeRefused() {
        play()
        assertEquals(PlaybackFailure(Reason.REFUSED, autoResume = false), failure)
        assertEquals("the song's address, and once a new one", 2, resolved.get())
        assertEquals(2, opened.get())
        halfAnHour()
        assertEquals("nothing is tried by itself", 2 to 2, resolved.get() to opened.get())
        assertEquals(PlaybackFailure(Reason.REFUSED, autoResume = false), failure)

        // "Coba lagi", when YouTube is willing again: with an address that was never refused.
        server.status = 200
        real.screen.retry()
        real.waitFor("the song is loaded") { real.songIsLoaded }
        assertNull(failure)
        assertEquals(3, resolved.get())
    }

    @Test
    fun tooManyRequestsIsARefusalToo() {
        server.status = 429
        play()
        halfAnHour()
        assertEquals(PlaybackFailure(Reason.REFUSED, autoResume = false), failure)
        assertEquals(1, opened.get())
    }

    @Test
    fun aRefusedPageIsNotAskedForAgain() {
        for (reason in listOf(Reason.REFUSED, Reason.BOT_CHECK, Reason.LOGIN_REQUIRED)) {
            unresolved = reason
            resolved.set(0)
            play()
            halfAnHour()
            assertEquals(PlaybackFailure(reason, autoResume = false), failure)
            assertEquals("$reason", 1, resolved.get())
            assertEquals(0, opened.get())
        }
    }
}
