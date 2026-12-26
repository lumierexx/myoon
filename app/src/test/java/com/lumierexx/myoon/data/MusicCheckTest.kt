// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.discover.Played
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.CatalogProvider
import com.lumierexx.myoon.data.db.MyoonDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Non-music history is hidden from recommendation inputs, checked once, never deleted. */
@RunWith(AndroidJUnit4::class)
class MusicCheckTest {
    private lateinit var db: MyoonDatabase

    private class Catalog(val verdicts: Map<String, Boolean?>) : CatalogProvider {
        val asked = mutableListOf<String>()
        override suspend fun search(query: String) = emptyList<Track>()
        override suspend fun track(id: TrackId): Track? = null
        override suspend fun isMusic(id: TrackId): Boolean? {
            asked += id.value
            return verdicts[id.value]
        }
    }

    private fun played(id: String) = Played(Track(TrackId(id), "Title $id", "Artist $id", durationMs = 200_000), 1, 0L)

    @Before
    fun open() {
        db = testDatabase()
    }

    @After
    fun close() = db.close()

    @Test
    fun vlogIsHiddenOnceCheckedAndFailedLookupsStayIn() = runTest {
        val catalog = Catalog(mapOf("song" to true, "vlog" to false, "offline" to null))
        val check = MusicCheck(db, catalog)
        val history = listOf(played("song"), played("vlog"), played("offline"))

        check.check(history.map { it.track })
        val notMusic = check.notMusic.first()
        assertEquals(listOf("song", "offline"), history.musicOnly(notMusic).map { it.track.id.value })

        // Checked songs are not asked again; the failed one is asked again later.
        check.check(history.map { it.track })
        assertEquals(listOf("song", "vlog", "offline", "offline"), catalog.asked)
        // History itself is untouched.
        assertEquals(3, history.size)
    }

    @Test
    fun blockedCatalogIsNotAsked() = runTest {
        val catalog = Catalog(mapOf("vlog" to false))
        MusicCheck(db, catalog, blocked = { true }).check(listOf(played("vlog").track))
        assertEquals(emptyList<String>(), catalog.asked)
    }

    @Test
    fun refusedAtOneSongTheOthersAreNotAskedFor() = runTest {
        val catalog = Catalog(mapOf("first" to true, "second" to null, "third" to true))
        MusicCheck(db, catalog, blocked = { "second" in catalog.asked }).check(listOf("first", "second", "third").map { played(it).track })
        assertEquals(listOf("first", "second"), catalog.asked)
        // What was answered before the refusal is kept.
        assertEquals(listOf("first"), db.musicCheck().checked(listOf("first", "second", "third")))
    }
}
