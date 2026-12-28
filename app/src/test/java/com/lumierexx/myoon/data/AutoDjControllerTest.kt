// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.discover.AutoDj
import com.lumierexx.myoon.core.discover.Mood
import com.lumierexx.myoon.core.discover.NotSuggested
import com.lumierexx.myoon.core.discover.Unwanted
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.model.TrackKind
import com.lumierexx.myoon.core.provider.CatalogException
import com.lumierexx.myoon.core.provider.CatalogProvider
import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import com.lumierexx.myoon.data.db.MyoonDatabase
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import kotlinx.coroutines.async
import org.junit.Test
import org.junit.runner.RunWith

/** The chosen mood reaches the station: its picks, its session and its refills. */
@RunWith(AndroidJUnit4::class)
class AutoDjControllerTest {
    private lateinit var db: MyoonDatabase
    private val base = Track(TrackId("base"), "Base Song", "Base Artist", durationMs = 200_000)

    private fun song(id: String, title: String) = Track(TrackId(id), title, "Artist $id", durationMs = 210_000)

    // Plain songs first, the night-flavoured ones last: only the mood can lift them.
    private val related = (1..8).map { song("p$it", "Plain Song $it") } +
        listOf(song("n1", "Midnight Rain (Slowed)"), song("n2", "Malam Akustik"), song("n3", "Night Drive Lofi"))

    private class Catalog(val answer: List<Track>) : CatalogProvider {
        override suspend fun search(query: String) = emptyList<Track>()
        override suspend fun track(id: TrackId): Track? = null
        override suspend fun related(id: TrackId): List<Track> = answer
    }

    @Before
    fun open() {
        db = testDatabase()
    }

    @After
    fun close() = db.close()

    @Test
    fun nightMoodLiftsNightSongsAndStaysWithTheStation() = runTest {
        val controller = AutoDjController(DiscoverRepository(db, Catalog(related)))
        val night = controller.build(base, Mood.Night)!!
        assertEquals(listOf("n1", "n2", "n3"), night.drop(1).take(3).map { it.id.value })

        val plain = controller.build(base, null)!!
        assertTrue("without a mood the night songs stay behind", plain.drop(1).take(3).none { it.id.value.startsWith("n") })

        controller.start(base, Mood.Night, night)
        assertEquals(Mood.Night, controller.state.value.session?.mood)
    }

    @Test
    fun mixedCandidatesNeverReachTheQueueAndFallbackSongsFillTheGap() = runTest {
        fun item(id: String, artist: String, title: String, ms: Long?, kind: TrackKind?) =
            Track(TrackId(id), title, artist, durationMs = ms, kind = kind)
        val mixed = listOf(
            item("song", "Penyanyi A", "Lagu Bagus", 215_000, TrackKind.Song),
            item("short", "Kreator B", "Potongan Lagu #shorts", 40_000, TrackKind.Short),
            item("vlog", "Vlogger C", "Sehari di Studio", 12 * 60_000L, TrackKind.Video),
            item("live", "Radio D", "Radio 24 Jam", null, TrackKind.Live),
            item("episode", "Studio E", "Episode 4", 24 * 60_000L, null),
        )
        val fromArtist = (1..9).map { item("a$it", "Rekan $it", "Lagu Disukai $it", 200_000, TrackKind.Song) } +
            item("aShort", "Base Artist", "Cuplikan #shorts", 30_000, TrackKind.Short)
        val controller = AutoDjController(DiscoverRepository(db, Catalog(mixed)), fallback = { listOf(fromArtist) })

        val queue = controller.build(base, null)!!
        val ids = queue.map { it.id.value }
        assertEquals("base", ids.first())
        assertTrue("$ids", "song" in ids)
        listOf("short", "vlog", "live", "episode", "aShort").forEach { assertFalse("$it slipped in: $ids", it in ids) }
        assertEquals("topped up from the fallback songs", 9, queue.size)

        controller.start(base, null, queue)
        val more = controller.refill(queue.map { it.artist }).map { it.id.value }
        listOf("short", "vlog", "live", "episode", "aShort").forEach { assertFalse("$it in refill: $more", it in more) }
    }

    /** YouTube refuses to answer: Auto-DJ says so, and asks again only when the person does. */
    @Test
    fun aRefusalIsSaidAndOnlyThePersonAsksAgain() = runTest {
        var refuses = true
        var asked = 0
        val catalog = object : CatalogProvider {
            override var refusing = false
            override fun forgetRefusal() {
                refusing = false
            }
            override suspend fun search(query: String) = emptyList<Track>()
            override suspend fun track(id: TrackId): Track? = null
            override suspend fun related(id: TrackId): List<Track> {
                asked++
                refusing = refuses
                if (refuses) throw CatalogException(Reason.REFUSED, "HTTP 403")
                return related
            }
        }
        val controller = AutoDjController(DiscoverRepository(db, catalog))
        fun problem() = controller.state.value.problem

        // "Mulai", then "Coba lagi": one question each.
        for (times in 1..2) {
            assertNull(controller.build(base, null, avoidTracks = related))
            assertEquals(AutoDjProblem.Refused, problem())
            assertEquals(times, asked)
        }

        // A running station looks for songs by itself whenever a song starts.
        controller.start(base, null, listOf(base))
        repeat(3) { assertEquals(emptyList<Track>(), controller.refill(emptyList())) }
        assertEquals(AutoDjProblem.Refused, problem())
        assertEquals(2, asked)

        // "Coba lagi" there: the player looks again.
        refuses = false
        val before = controller.asked.value
        controller.askAgain()
        assertNull(problem())
        assertTrue(controller.asked.value != before)
        assertTrue(controller.refill(emptyList()).isNotEmpty())
        assertEquals(3, asked)

        // Refused again, and then YouTube answered something else: the message goes with the next songs.
        refuses = true
        controller.start(song("other", "Other"), null, listOf(song("other", "Other")))
        controller.refill(emptyList())
        assertEquals(AutoDjProblem.Refused, problem())
        refuses = false
        catalog.refusing = false
        assertTrue(controller.refill(emptyList()).isNotEmpty())
        assertNull(problem())
    }

    @Test
    fun aRefillOfTheOldStationNeverReachesTheNewOne() = runTest {
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        var slow = false
        val catalog = object : CatalogProvider {
            override suspend fun search(query: String) = emptyList<Track>()
            override suspend fun track(id: TrackId): Track? = null
            override suspend fun related(id: TrackId): List<Track> {
                if (slow) gate.await()
                return related
            }
        }
        val controller = AutoDjController(DiscoverRepository(db, catalog))
        controller.start(base, null, listOf(base))
        slow = true
        val refill = async { controller.refill(listOf("Base Artist")) }
        testScheduler.runCurrent()
        val other = song("other", "Other")
        controller.start(other, null, listOf(other))
        gate.complete(Unit)
        assertEquals(emptyList<Track>(), refill.await())
        assertEquals(listOf("other"), controller.state.value.session?.queued?.map { it.id.value })
    }

    /** Related songs, the title style, the artist's other songs, liked songs: none of them brings back what is not wanted. */
    @Test
    fun whatIsNotWantedIsNeverPicked() = runTest {
        val unwanted = NotSuggested(listOf(Unwanted.Artist("Artist p1"), Unwanted.Song(song("p2", "Plain Song 2")), Unwanted.Artist("Base Artist")))
        val more = listOf(song("p1", "Another one").copy(id = TrackId("x1")), base.copy(id = TrackId("x2"), title = "Other Base Song (slowed)"), song("x3", "Fine"))
        val controller = AutoDjController(DiscoverRepository(db, Catalog(related)), { unwanted }, fallback = { listOf(more) }, styleSearch = { more })
        val queue = controller.build(base, null)!!
        assertEquals("the person chose it", base, queue.first())
        val picks = queue.drop(1)
        assertTrue("$picks", picks.size >= AutoDj.BATCH)
        assertTrue("$picks", picks.none { it in unwanted })

        controller.start(base, null, queue)
        val refill = controller.refill(queue.map { it.artist })
        assertTrue("$refill", refill.none { it in unwanted })
    }

    /** Said while YouTube was still answering: the songs that come in do not have it either, and it leads to no others. */
    @Test
    fun aRefillKeepsToWhatWasJustSaid() = runTest {
        val last = song("last", "Last Song")
        var unwanted = NotSuggested(listOf(Unwanted.Song(last)))
        val asked = mutableListOf<String>()
        val catalog = object : CatalogProvider {
            override suspend fun search(query: String) = emptyList<Track>()
            override suspend fun track(id: TrackId): Track? = null
            override suspend fun related(id: TrackId): List<Track> {
                asked += id.value
                return listOf(song("n1", "One"), song("n2", "Two"))
            }
        }
        val controller = AutoDjController(
            DiscoverRepository(db, catalog), { unwanted },
            fallback = {
                unwanted = NotSuggested(listOf(Unwanted.Song(last), Unwanted.Artist("Artist n1")))
                emptyList()
            },
        )
        controller.start(base, null, listOf(base, last))
        assertEquals(listOf("n2"), controller.refill(listOf("Base Artist")).map { it.id.value })
        assertEquals("not by the song that is no longer wanted", listOf("base"), asked)
    }
}
