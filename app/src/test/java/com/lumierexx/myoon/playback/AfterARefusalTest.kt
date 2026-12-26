// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.net.Uri
import android.os.Looper
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.FakeConnection
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.core.model.ResolvedStream
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.CatalogException
import com.lumierexx.myoon.core.provider.CatalogProvider
import com.lumierexx.myoon.core.provider.StreamResolveException
import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import com.lumierexx.myoon.core.provider.StreamResolver
import com.lumierexx.myoon.data.AutoDjProblem
import com.lumierexx.myoon.provider.RoutingProvider
import com.lumierexx.myoon.replace
import com.lumierexx.myoon.ui.player.PlaybackFailure
import java.io.File
import java.time.Duration
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

/**
 * YouTube refused a song (HTTP 403), and nothing is stuck: "Coba lagi", another song and another internet
 * connection each ask once more, at once. Files on the phone play meanwhile. The real player and screen, with a
 * server on this computer in YouTube's place.
 */
@RunWith(AndroidJUnit4::class)
class AfterARefusalTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val server = SongServer(app)
    private val phone = FakeConnection(app)

    /** The songs YouTube does not give out, each time it was asked for one, and how it says so. */
    private val refused = CopyOnWriteArrayList<String>()
    private val asked = CopyOnWriteArrayList<String>()
    @Volatile private var reason = Reason.REFUSED
    @Volatile private var refusesRelated = false

    private val catalog = object : CatalogProvider, StreamResolver {
        @Volatile override var refusing = false
        override fun forgetRefusal() {
            refusing = false
        }
        override suspend fun search(query: String) = emptyList<Track>()
        override suspend fun track(id: TrackId): Track? = null
        override suspend fun resolve(id: TrackId): ResolvedStream {
            asked += id.value
            refusing = id.value in refused
            if (refusing) throw StreamResolveException(reason, "refused")
            return ResolvedStream(id, server.address(asked.size), null)
        }
        override suspend fun related(id: TrackId): List<Track> {
            asked += "related to ${id.value}"
            refusing = refusesRelated
            if (refusing) throw CatalogException(Reason.REFUSED, "refused")
            return (1..8).map { song("more$it", "Artis $it") }
        }
    }

    // A cover of its own: without one, YouTube's would be asked for.
    private fun song(id: String, artist: String = "Artis") =
        Track(TrackId(id), "Judul $id", artist, durationMs = 200_000, artworkUrl = "file:///android_asset/none.png")

    private val a = song("a")
    private val b = song("b")
    private val file = song("local:1")

    private val real = RealPlayer(app)
    private val screen get() = real.screen
    private val failure: PlaybackFailure? get() = screen.state.value.failure
    private val refusal = PlaybackFailure(Reason.REFUSED, autoResume = false)

    /** Android's list of the music on the phone: one file. */
    class Files : ContentProvider() {
        private val tone by lazy {
            File(context!!.cacheDir, "tone.ogg").apply { context!!.assets.open("test-audio/uji-1.ogg").use { writeBytes(it.readBytes()) } }
        }
        override fun onCreate() = true
        override fun getType(uri: Uri) = "audio/ogg"
        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor = ParcelFileDescriptor.open(tone, ParcelFileDescriptor.MODE_READ_ONLY)
        override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?) = null
        override fun insert(uri: Uri, values: ContentValues?) = null
        override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
    }

    @Before
    fun open() {
        Robolectric.buildContentProvider(Files::class.java).create("media")
        app.appGraph.replace("router", RoutingProvider(null, catalog, catalog))
        real.open()
        phone.wifi()
        refused += "a"
    }

    @After
    fun close() {
        real.close()
        server.close()
    }

    private fun play(vararg songs: Track, from: Int = 0) = screen.playTracks(songs.toList(), from)

    /** [a] is asked for and refused. */
    private fun playRefused(vararg songs: Track = arrayOf(a)) {
        asked.clear()
        play(*songs)
        real.waitFor("the refusal is shown") { failure != null }
        assertEquals(refusal, failure)
        assertEquals(listOf("a"), asked)
    }

    private fun waitUntilItPlays(song: Track) {
        real.waitFor("${song.id.value} plays") { screen.state.value.current?.mediaId == song.id.value && real.songIsLoaded }
        assertNull(failure)
        assertTrue(real.player.playWhenReady)
    }

    /** The phone lies there. */
    private fun wait(minutes: Int) = repeat(minutes) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(1))
        Thread.sleep(10)
    }

    @Test
    fun cobaLagiAsksOnceEachTimeAndAtOnce() {
        playRefused()
        for (times in 2..4) {
            screen.retry()
            real.waitFor("asked again") { asked.size == times && failure != null }
            assertEquals(refusal, failure)
        }
        refused.clear()
        screen.retry()
        waitUntilItPlays(a)
        assertEquals(List(5) { "a" }, asked)
    }

    @Test
    fun anotherSongIsAskedForAtOnceHoweverItIsChosen() {
        val ways: Map<String, (Track) -> Unit> = mapOf(
            "from a list" to { play(it) },
            "from the queue" to { screen.playQueueItem(1) },
            "with the next button" to { screen.next() },
            "by swiping the cover" to { screen.skipTo(1) },
        )
        for ((how, choose) in ways) {
            // Never asked for before: the address of a song that played is kept.
            val other = song(how)
            playRefused(a, other)
            choose(other)
            waitUntilItPlays(other)
            assertEquals(listOf("a", how), asked)
        }
    }

    @Test
    fun mobileDataInPlaceOfWifiAsksOnceByItself() {
        playRefused()
        wait(minutes = 2)
        phone.wifi()
        real.settle()
        assertEquals("nothing by itself on the same connection", listOf("a"), asked)

        phone.mobileData()
        real.waitFor("asked again") { asked.size == 2 && failure != null }
        repeat(3) { phone.mobileData() }
        wait(minutes = 2)
        assertEquals("refused there too: once", listOf("a", "a"), asked)
        assertEquals(refusal, failure)

        refused.clear()
        phone.off()
        phone.wifi()
        waitUntilItPlays(a)
        assertEquals(3, asked.size)
    }

    @Test
    fun butNotWhenItWasPausedOrIsLongAgo() {
        playRefused()
        real.player.pause()
        phone.mobileData()
        wait(minutes = 1)
        assertEquals("paused", listOf("a"), asked)

        playRefused()
        wait(minutes = 11)
        phone.wifi()
        wait(minutes = 1)
        assertEquals("long ago", listOf("a"), asked)
        // The person still can.
        refused.clear()
        screen.retry()
        waitUntilItPlays(a)
    }

    /** A login or a bot check is not asked around. */
    @Test
    fun aBotCheckWaitsForThePerson() {
        for (r in listOf(Reason.BOT_CHECK, Reason.LOGIN_REQUIRED)) {
            reason = r
            asked.clear()
            play(a)
            real.waitFor("$r is shown") { failure != null }
            phone.mobileData()
            phone.wifi()
            wait(minutes = 1)
            assertEquals("$r", listOf("a"), asked)
            screen.retry()
            real.waitFor("$r: asked again") { asked.size == 2 && failure != null }
        }
    }

    /** The next song is loaded before its turn. By then the phone may be on another connection. */
    @Test
    fun aSongRefusedAheadOfItsTurnGetsItsAttemptOnTheNewConnection() {
        asked.clear()
        play(b, a)
        real.waitFor("loaded ahead") { "a" in asked }
        assertNull("the first song goes on", failure)
        phone.mobileData()
        refused.clear()
        // The first song has a minute.
        repeat(70) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
            Thread.sleep(10)
        }
        waitUntilItPlays(a)
        assertEquals(listOf("b", "a", "a"), asked)
    }

    @Test
    fun filesOnThePhonePlayWhileYouTubeRefuses() {
        playRefused(a, file)
        assertTrue(catalog.refusing)
        screen.next()
        waitUntilItPlays(file)

        playRefused()
        play(file)
        waitUntilItPlays(file)
        assertEquals("YouTube is not asked about them", listOf("a"), asked)
        assertEquals(0, server.opened.get())
    }

    /** With the screen off: the station goes on once YouTube gives songs again. */
    @Test
    fun aStationAsksForSongsAgainOnAnotherConnection() {
        val autoDj = app.appGraph.autoDj
        refusesRelated = true
        play(b)
        waitUntilItPlays(b)
        autoDj.start(b, null, listOf(b))
        autoDj.askAgain()
        real.waitFor("the station says so") { autoDj.state.value.problem == AutoDjProblem.Refused }
        val before = asked.size
        wait(minutes = 1)
        assertEquals(before, asked.size)

        refusesRelated = false
        phone.mobileData()
        real.waitFor("more songs") { screen.state.value.queue.size > 1 }
        assertNull(autoDj.state.value.problem)
    }
}
