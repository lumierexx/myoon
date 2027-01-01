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
import com.lumierexx.myoon.core.provider.StreamResolver
import com.lumierexx.myoon.provider.RoutingProvider
import com.lumierexx.myoon.replace
import com.lumierexx.myoon.ui.autodj.AutoDjViewModel
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/** A station or a link still being looked up gives way to what the person chose after it. */
@RunWith(AndroidJUnit4::class)
class ChosenMeanwhileTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val graph = app.appGraph
    private val server = SongServer(app)
    private val real = RealPlayer(app)
    private val screen get() = real.screen
    private val player get() = real.player
    private val scope = CoroutineScope(Dispatchers.Main + Job())

    /** Answers held back until they are let through, by song. */
    private val held = ConcurrentHashMap<String, CompletableDeferred<Unit>>()
    private val asked = CopyOnWriteArrayList<String>()

    private val catalog = object : CatalogProvider, StreamResolver {
        override suspend fun search(query: String) = emptyList<Track>()
        override suspend fun track(id: TrackId): Track {
            asked += id.value
            held[id.value]?.await()
            return song(id.value)
        }
        // Few, so that a station asks for more of them by their songs.
        override suspend fun related(id: TrackId): List<Track> {
            asked += id.value
            held[id.value]?.await()
            if (id.value.startsWith("nothing")) return emptyList()
            return (1..3).map { song("${id.value}-$it").copy(artist = "Artis ${id.value}$it") }
        }
        override suspend fun resolve(id: TrackId) = ResolvedStream(id, server.address(id.value), null)
    }

    // A cover of its own: without one, YouTube's would be asked for.
    private fun song(id: String) = Track(TrackId(id), "Judul $id", "Artis", durationMs = 60_000, artworkUrl = "file:///android_asset/none.png")

    private val songs = listOf(song("a"), song("b"), song("c"))
    private lateinit var stations: AutoDjViewModel

    @Before
    fun open() {
        graph.replace("router", RoutingProvider(null, catalog, catalog))
        real.open()
        stations = AutoDjViewModel(app)
        scope.launch { stations.state.collect {} }
    }

    @After
    fun close() {
        graph.autoDj.stop()
        scope.cancel()
        real.close()
        server.close()
    }

    private val current get() = player.currentMediaItem?.mediaId
    private val building get() = graph.autoDj.state.value.building

    private fun hold(id: String) = CompletableDeferred<Unit>().also { held[id] = it }

    private fun startStation(base: String) {
        stations.selectSeed(song(base))
        real.waitFor("the base is chosen") { stations.state.value.selectedSeed?.id?.value == base }
        stations.startStation(fresh = false, screen::playStation)
        real.waitFor("it is asked for") { building && base in asked }
    }

    private fun aWhile() {
        repeat(20) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)); Thread.sleep(10) }
    }

    private fun assertStays(id: String, how: String) {
        aWhile()
        assertEquals(how, id, current)
        assertNull("$how: no station", graph.autoDj.sessionId)
    }

    /** What the person can choose while the station is being built, and the song that plays then. */
    private val choices: Map<String, Pair<String, () -> Unit>> = mapOf(
        "a song" to ("b" to { screen.playTracks(songs, 1) }),
        "one of the queue" to ("c" to { screen.playQueueItem(2) }),
        "the card in Beranda" to ("x" to { screen.resume(listOf(song("x")), 0, 5_000) }),
        "the card of the song that is loaded" to ("a" to { screen.resume(songs, 0, 5_000) }),
        "\"Lanjutkan\" of what plays already" to ("a" to { scope.launch { screen.resumeLast() } }),
        "\"Lanjutkan\"" to ("a" to {
            screen.togglePlay()
            real.waitFor("paused") { !player.isPlaying && !screen.state.value.showsPause }
            scope.launch { screen.resumeLast() }
        }),
        "a link" to ("l" to { scope.launch { screen.playLinked(TrackId("l")) } }),
    )

    @Test
    fun aStationStillBeingBuiltGivesWay() {
        var base = 0
        for ((how, choice) in choices) {
            val (expected, choose) = choice
            screen.playTracks(songs, 0)
            real.waitFor("it plays") { current == "a" && player.isPlaying }
            val name = "base${base++}"
            val answer = hold(name)
            startStation(name)
            choose()
            real.waitFor("$how: $expected plays, not $current") { current == expected && player.isPlaying }
            assertFalse("$how: another station can be started at once", building)
            answer.complete(Unit)
            assertStays(expected, how)
            assertEquals("$how: nothing more is asked for it", emptyList<String>(), asked.filter { it.startsWith("$name-") })
            assertNull("$how: and nothing is said about it", graph.autoDj.state.value.problem)
        }
    }

    @Test
    fun withoutAnotherChoiceTheStationPlays() {
        screen.playTracks(songs, 0)
        real.waitFor("it plays") { current == "a" && player.isPlaying }
        val answer = hold("base")
        startStation("base")
        // Not a choice of another song.
        screen.togglePlay()
        screen.next()
        answer.complete(Unit)
        real.waitFor("the station plays") { current == "base" && player.isPlaying && graph.autoDj.isActive }
        assertFalse(building)
    }

    @Test
    fun theStationStartedLastIsTheOneThatPlays() {
        val first = hold("first")
        startStation("first")
        screen.playTracks(songs, 0)
        real.waitFor("it plays") { current == "a" && player.isPlaying }
        val second = hold("second")
        stations.selectSeed(song("second"))
        real.waitFor("the base is chosen") { stations.state.value.selectedSeed?.id?.value == "second" }
        stations.startStation(fresh = false, screen::playStation)
        first.complete(Unit)
        aWhile()
        assertEquals("a", current)
        assertTrue("the second is still being built", building)
        second.complete(Unit)
        real.waitFor("the station plays") { current == "second" && player.isPlaying }
        assertEquals("second", graph.autoDj.state.value.session?.base?.id?.value)
    }

    @Test
    fun aLinkStillBeingReadGivesWay() {
        for (how in choices.keys - "a link") {
            val (expected, choose) = choices.getValue(how)
            screen.playTracks(songs, 0)
            real.waitFor("it plays") { current == "a" && player.isPlaying }
            val link = "link ${how.length}"
            val answer = hold(link)
            val opening = scope.launch { screen.playLinked(TrackId(link)) }
            real.waitFor("it is asked for") { link in asked }
            choose()
            real.waitFor("$how: $expected plays, not $current") { current == expected && player.isPlaying }
            answer.complete(Unit)
            assertStays(expected, how)
            assertTrue("$how: nobody waits for it", opening.isCompleted)
        }
    }

    /** Whichever of the two is there first, and also if nothing comes of the station. */
    @Test
    fun aLinkStillBeingReadGivesWayToAStation() {
        for ((base, linkFirst) in listOf("late" to true, "early" to false, "nothing late" to true, "nothing early" to false)) {
            screen.playTracks(songs, 0)
            real.waitFor("it plays") { current == "a" && player.isPlaying }
            val page = hold("link of $base")
            val answer = hold(base)
            val opening = scope.launch { screen.playLinked(TrackId("link of $base")) }
            real.waitFor("it is asked for") { "link of $base" in asked }
            startStation(base)
            if (linkFirst) {
                page.complete(Unit)
                assertStays("a", base)
                assertTrue("$base: the station is still being built", building)
            }
            answer.complete(Unit)
            val expected = if (base.startsWith("nothing")) "a" else base
            real.waitFor("$base: $expected plays, not $current") { !building && current == expected && player.isPlaying }
            page.complete(Unit)
            aWhile()
            assertTrue("$base: nobody waits for the link", opening.isCompleted)
            assertEquals(base, expected, current)
            assertEquals(base, base.takeIf { it == expected }, graph.autoDj.state.value.session?.base?.id?.value)
        }
    }

    @Test
    fun theLinkOpenedLastIsTheOneThatPlays() {
        val slow = hold("slow")
        scope.launch { screen.playLinked(TrackId("slow")) }
        real.waitFor("it is asked for") { "slow" in asked }
        scope.launch { screen.playLinked(TrackId("fast")) }
        real.waitFor("the second plays") { current == "fast" && player.isPlaying }
        slow.complete(Unit)
        assertStays("fast", "the first came later")
    }
}
