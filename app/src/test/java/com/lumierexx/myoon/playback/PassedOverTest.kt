// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import android.app.Application
import android.os.Looper
import androidx.media3.common.Player
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.core.model.ResolvedStream
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.CatalogException
import com.lumierexx.myoon.core.provider.CatalogProvider
import com.lumierexx.myoon.core.provider.StreamResolveException
import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import com.lumierexx.myoon.core.provider.StreamResolver
import com.lumierexx.myoon.data.device.DeviceMusic
import com.lumierexx.myoon.provider.RoutingProvider
import com.lumierexx.myoon.provider.youtube.YouTubeMusicProvider
import com.lumierexx.myoon.replace
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowToast

/** A song that is not there any more is passed over. YouTube saying no, asking for a login, or no internet never is. */
@RunWith(AndroidJUnit4::class)
class PassedOverTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val server = SongServer(app)
    private val real = RealPlayer(app)
    private val screen get() = real.screen
    private val player get() = real.player
    private val failure get() = screen.state.value.failure?.reason

    /** Why a song cannot be played, by song. */
    private val broken = ConcurrentHashMap<String, Reason>()
    private val asked = CopyOnWriteArrayList<String>()

    /** What YouTube answers about a song, by song. Goes through the real provider and its extractor. */
    private val youTube = ConcurrentHashMap<String, String>()

    private fun provider(id: String, answer: String) = YouTubeMusicProvider(OkHttpClient.Builder().addInterceptor { chain ->
        val path = chain.request().url.encodedPath
        val body = when {
            path.endsWith("/player") -> """{$answer,"videoDetails":{"videoId":"$id","title":"Judul","lengthSeconds":"60","author":"Artis"}}"""
            // The extractor reads the site's version from here.
            path == "/results" -> """var ytInitialData = {"responseContext":{"serviceTrackingParams":[{"service":"CSI","params":[{"key":"cver","value":"2.20260101.00.00"}]}]}};</script>"""
            else -> """{"responseContext":{"visitorData":"a visitor"},"contents":{},"filler":"the extractor wants 50 characters"}"""
        }
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("")
            .header("Content-Type", "application/json").body(body.toResponseBody()).build()
    }.build())

    /** What Auto-DJ finds, and nothing while there is no internet. */
    @Volatile private var offline = false

    private val catalog = object : CatalogProvider, StreamResolver {
        override suspend fun search(query: String) = emptyList<Track>()
        override suspend fun track(id: TrackId): Track? = null
        override suspend fun related(id: TrackId): List<Track> {
            if (offline) throw CatalogException(Reason.NETWORK, "offline")
            return (1..8).map { song("more$it").copy(artist = "Artis $it") }
        }
        override suspend fun resolve(id: TrackId): ResolvedStream {
            asked += id.value
            youTube[id.value]?.let { return provider(id.value, it).resolve(id) }
            broken[id.value]?.let { throw StreamResolveException(it, "no") }
            return ResolvedStream(id, server.address(id.value), null)
        }
    }

    // A cover of its own: without one, YouTube's would be asked for.
    private fun song(id: String) = Track(TrackId(id), "Judul $id", "Artis", durationMs = 60_000, artworkUrl = "file:///android_asset/none.png")

    private val songs = ('a'..'f').map { song("$it") }

    @Before
    fun open() {
        app.appGraph.replace("router", RoutingProvider(null, catalog, catalog))
        real.open()
        ShadowToast.reset()
    }

    @After
    fun close() {
        real.close()
        server.close()
    }

    private val current get() = player.currentMediaItem?.mediaId

    private fun without(reason: Reason, vararg ids: String) {
        broken.clear()
        asked.clear()
        ShadowToast.reset()
        ids.forEach { broken[it] = reason }
    }

    private fun waitForPlaying(id: String, how: String = "") =
        real.waitFor("$how: $id plays, not $current ($failure)") { current == id && player.isPlaying && failure == null }

    private fun aWhile() = repeat(20) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)); Thread.sleep(10) }

    private fun assertStopsAt(id: String, reason: Reason, how: String = "") {
        real.waitFor("$how: stops at $id, not $current ($failure)") { current == id && failure == reason }
        aWhile()
        assertEquals("$how: and stays there", id to reason, current to failure)
    }

    private fun said(id: String) = "Judul $id tidak tersedia, dilewati"

    @Test
    fun aSongThatIsNotThereIsPassedOver() {
        for (reason in listOf(Reason.UNAVAILABLE, Reason.NOT_FOUND)) {
            without(reason, "b")
            screen.playTracks(songs, 0)
            waitForPlaying("a")
            screen.next()
            waitForPlaying("c", "$reason")
            assertEquals(said("b"), ShadowToast.getTextOfLatestToast())
            assertEquals("asked for once", 1, asked.count { it == "b" })
            // The one chosen is not there. One never asked for: the address of a song is kept for a while.
            without(reason, "$reason")
            screen.playTracks(listOf(song("$reason"), song("f")), 0)
            waitForPlaying("f", "$reason, chosen")
            assertEquals(said("$reason"), ShadowToast.getTextOfLatestToast())
        }
    }

    /** By itself, at the end of the song before it, and that one is heard to its end. */
    @Test
    fun theSongBeforeItIsHeardToItsEnd() {
        for (fades in listOf(false, true)) {
            without(Reason.UNAVAILABLE, "b")
            screen.playTracks(songs, 0, collection = !fades)
            waitForPlaying("a")
            screen.seekTo(40_000)
            var heard = 0L
            real.waitFor("the next song plays, not $current") {
                if (current == "a") heard = maxOf(heard, player.currentPosition)
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
                current == "c" && player.isPlaying
            }
            assertTrue("fades: $fades, up to $heard", heard >= if (fades) 50_000 else 58_000)
        }
    }

    /** The hard limit: these stop, each with its own message, and no other song is asked for. */
    @Test
    fun aRefusalALoginABotCheckAndNoInternetAreNeverPassedOver() {
        for (reason in listOf(Reason.BOT_CHECK, Reason.LOGIN_REQUIRED, Reason.REFUSED, Reason.NETWORK, Reason.UNKNOWN)) {
            without(reason, "b")
            screen.playTracks(songs, 0)
            waitForPlaying("a")
            asked.clear()
            screen.next()
            assertStopsAt("b", reason, "$reason")
            assertEquals("$reason", emptyList<String>(), asked.filter { it != "b" })
            assertNull("$reason", ShadowToast.getLatestToast())
        }
    }

    /**
     * "Not available" is also what YouTube tells an app it does not want, and it can keep a song's address to itself.
     * Only when it names what became of the song, that one is passed over. The rest stops, and nothing asks again.
     */
    @Test
    fun onlyASongThatYouTubeSaysIsGoneIsPassedOver() {
        fun said(status: String, words: String) = """"playabilityStatus":{"status":"$status","reason":"$words"}"""
        val stops = listOf(
            said("ERROR", "Video tidak tersedia"), said("UNPLAYABLE", "Kalimat baru dari YouTube"), said("SOMETHING_NEW", "Video ini telah dihapus oleh pengupload"),
            said("ERROR", "Konten berikut tidak tersedia di aplikasi ini. Tonton di YouTube versi terbaru."),
            """"playabilityStatus":{"status":"OK"},"streamingData":{"expiresInSeconds":"21540","formats":[],"adaptiveFormats":[]}""",
        )
        stops.forEachIndexed { i, answer ->
            val id = "stopstops-$i"
            youTube[id] = answer
            asked.clear()
            ShadowToast.reset()
            screen.playTracks(listOf(song(id), song("f")), 0)
            assertStopsAt(id, Reason.UNKNOWN, answer)
            // The phone lies there for half an hour.
            repeat(30) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(1)); Thread.sleep(10) }
            assertEquals(answer, id to Reason.UNKNOWN, current to failure)
            assertEquals("$answer: asked for once", listOf(id), asked.toList())
            assertNull(answer, ShadowToast.getLatestToast())
        }
        youTube["gonegone-00"] = said("ERROR", "Video ini telah dihapus oleh pengupload")
        screen.playTracks(listOf(song("gonegone-00"), song("f")), 0)
        waitForPlaying("f")
        assertEquals(said("gonegone-00"), ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun aStreamThatIsRefusedIsNeverPassedOver() {
        for (status in listOf(403, 429)) {
            without(Reason.UNKNOWN)
            server.status = status
            screen.playTracks(songs, 1)
            assertStopsAt("b", Reason.REFUSED, "$status")
            assertEquals("$status", emptyList<String>(), asked.filter { it != "b" })
            assertNull("$status", ShadowToast.getLatestToast())
        }
    }

    /** One that is not there, and then YouTube says no: it stops right there. */
    @Test
    fun aRefusalAfterASongThatIsNotThereStops() {
        for (reason in listOf(Reason.BOT_CHECK, Reason.LOGIN_REQUIRED, Reason.REFUSED, Reason.NETWORK)) {
            without(Reason.UNAVAILABLE, "a")
            broken["b"] = reason
            screen.playTracks(songs, 0)
            assertStopsAt("b", reason, "$reason")
            assertFalse("$reason", "c" in asked)
        }
    }

    @Test
    fun atMostThreeInARow() {
        without(Reason.UNAVAILABLE, "a", "b", "c", "d")
        screen.playTracks(songs, 0)
        assertStopsAt("d", Reason.UNAVAILABLE)
        assertEquals(listOf("a", "b", "c", "d"), asked.toList())
        assertEquals("one message at a time", said("c"), ShadowToast.getTextOfLatestToast())
        // "Coba lagi" asks for that song, and goes no further.
        screen.retry()
        real.waitFor("asked for again") { asked.count { it == "d" } == 2 }
        assertStopsAt("d", Reason.UNAVAILABLE)
        // The person goes on, and three more may be passed over.
        broken["e"] = Reason.UNAVAILABLE
        screen.next()
        waitForPlaying("f")
    }

    /** It plays to its end by itself. Going on by hand, and the fade too, start the count again anyway. */
    @Test
    fun aSongThatPlayedStartsTheCountAgain() {
        without(Reason.UNAVAILABLE, "a", "b", "d", "e")
        screen.playTracks(songs, 0, collection = true)
        waitForPlaying("c")
        real.waitFor("f plays after c, not $current ($failure)") {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
            current == "f" && player.isPlaying
        }
        assertEquals(listOf("a", "b", "c", "d", "e", "f"), asked.toList())
    }

    /** Repeated, there is always a next song. It stops all the same. */
    @Test
    fun ofAQueueThatIsGoneAltogetherOnlyFourAreAskedFor() {
        player.repeatMode = Player.REPEAT_MODE_ALL
        for ((queue, last) in listOf(songs to "d", songs.take(2) to "b")) {
            without(Reason.UNAVAILABLE, *songs.map { it.id.value }.toTypedArray())
            screen.playTracks(queue, 0)
            assertStopsAt(last, Reason.UNAVAILABLE, "${queue.size} songs")
            assertEquals((0..3).map { queue[it % queue.size].id.value }, asked.toList())
        }
    }

    @Test
    fun theLastSongStillShowsItsMessage() {
        without(Reason.UNAVAILABLE, "f")
        screen.playTracks(songs, 4)
        waitForPlaying("e")
        screen.next()
        assertStopsAt("f", Reason.UNAVAILABLE)
        assertNull(ShadowToast.getLatestToast())
        // The only one, and repeated.
        without(Reason.UNAVAILABLE, "a")
        player.repeatMode = Player.REPEAT_MODE_ALL
        screen.playTracks(songs.take(1), 0)
        assertStopsAt("a", Reason.UNAVAILABLE)
        assertEquals(1, asked.size)
    }

    /** A station whose last song cannot be played, before more of them came. */
    private fun stationStopsAt(reason: Reason, vararg ids: String = arrayOf("b")) {
        with(app.appGraph.database.openHelper.writableDatabase) {
            execSQL("DELETE FROM related_fetches")
            execSQL("DELETE FROM related_tracks")
        }
        offline = true
        without(reason, *ids)
        val queue = songs.takeWhile { it.id.value <= ids.last() }
        screen.playTracks(queue, 0)
        if ("a" !in ids) {
            waitForPlaying("a")
            screen.next()
        }
        assertStopsAt(ids.last(), reason, "$reason")
        app.appGraph.autoDj.start(songs[0], null, queue)
        offline = false
    }

    private fun moreSongsCome() {
        val before = player.mediaItemCount
        app.appGraph.autoDj.askAgain()
        real.waitFor("more songs") { player.mediaItemCount >= before + 3 }
    }

    /** The music goes on then, as it does after a song that played to its end: not if that was long ago. */
    @Test
    fun theLastSongOfAStationIsPassedOverOnceMoreSongsCome() {
        stationStopsAt(Reason.UNAVAILABLE)
        moreSongsCome()
        waitForPlaying(player.getMediaItemAt(2).mediaId, "soon")
        assertEquals(said("b"), ShadowToast.getTextOfLatestToast())
        assertEquals("asked for once", 1, asked.count { it == "b" })
        app.appGraph.autoDj.stop()

        stationStopsAt(Reason.UNAVAILABLE)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(10))
        moreSongsCome()
        assertStopsAt("b", Reason.UNAVAILABLE, "late")
        assertEquals("nothing is asked for", listOf("b"), asked.dropWhile { it != "b" })
        screen.togglePlay()
        waitForPlaying(player.getMediaItemAt(2).mediaId, "one press")
    }

    /** The hard limit holds here too. */
    @Test
    fun moreSongsChangeNothingAboutARefusal() {
        for (reason in listOf(Reason.BOT_CHECK, Reason.LOGIN_REQUIRED, Reason.REFUSED, Reason.UNKNOWN)) {
            stationStopsAt(reason)
            moreSongsCome()
            assertStopsAt("b", reason, "$reason, and more songs")
            assertEquals("$reason", listOf("b"), asked.dropWhile { it != "b" })
            app.appGraph.autoDj.stop()
        }
    }

    @Test
    fun moreSongsChangeNothingAboutThreeInARow() {
        stationStopsAt(Reason.UNAVAILABLE, "a", "b", "c", "d")
        moreSongsCome()
        assertStopsAt("d", Reason.UNAVAILABLE, "three in a row")
        assertEquals(listOf("a", "b", "c", "d"), asked.toList())
    }

    /** What is added waits for a press, and does not ask again for the song that stopped the music. */
    @Test
    fun aSongAddedAfterTheLastOneStoppedWaits() {
        val ways: Map<String, () -> Unit> = mapOf("at the end" to { screen.enqueue(song("x")) }, "next" to { screen.playNext(song("x")) })
        for ((where, add) in ways) for (reason in listOf(Reason.UNAVAILABLE, Reason.BOT_CHECK, Reason.LOGIN_REQUIRED, Reason.REFUSED, Reason.UNKNOWN)) {
            for (station in listOf(false, true)) {
                val how = "$where, $reason, station: $station"
                stationStopsAt(reason)
                if (!station) app.appGraph.autoDj.stop()
                ShadowToast.reset()
                add()
                real.waitFor("$how: added") { player.mediaItemCount >= if (station) 6 else 3 }
                assertStopsAt("b", reason, how)
                assertEquals("$how: nothing is asked for", listOf("b"), asked.dropWhile { it != "b" })
                if (reason == Reason.UNAVAILABLE) {
                    screen.togglePlay()
                    waitForPlaying("x", how)
                }
                app.appGraph.autoDj.stop()
            }
        }
    }

    /** Nobody is listening: it says so when its turn comes, and stays. */
    @Test
    fun whilePausedNothingIsPassedOver() {
        without(Reason.UNAVAILABLE, "b")
        screen.playTracks(songs, 0)
        waitForPlaying("a")
        screen.togglePlay()
        real.waitFor("paused") { !player.playWhenReady }
        screen.next()
        assertStopsAt("b", Reason.UNAVAILABLE)
    }

    /** Deleted from the phone. Without access to music it may well be there, and the player offers to allow it. */
    @Test
    fun aMissingFileOfThePhoneIsPassedOverOnlyWithAccess() {
        val queue = listOf(song("local:7"), song("b"))
        screen.playTracks(queue, 0)
        assertStopsAt("local:7", Reason.UNAVAILABLE, "without access")
        shadowOf(app).grantPermissions(DeviceMusic.PERMISSION)
        screen.playTracks(queue, 0)
        waitForPlaying("b", "with access")
        assertEquals(said("local:7"), ShadowToast.getTextOfLatestToast())
    }
}
