// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.importing.RemotePlaylist
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.CatalogException
import com.lumierexx.myoon.core.provider.CatalogProvider
import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import com.lumierexx.myoon.data.db.MyoonDatabase
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlaylistImporterTest {
    private lateinit var db: MyoonDatabase
    private val link = "https://music.youtube.com/playlist?list=PLx0sYbCqOb8TBPRdmBHs5Iftvv9TPboYG"

    private class Catalog(var answer: () -> RemotePlaylist) : CatalogProvider {
        var asked: String? = null
        override suspend fun search(query: String) = emptyList<Track>()
        override suspend fun track(id: TrackId): Track? = null
        override suspend fun playlist(listId: String): RemotePlaylist {
            asked = listId
            return answer()
        }
    }

    @Before
    fun open() {
        db = testDatabase()
    }

    @After
    fun close() = db.close()

    @Test
    fun savesAsLocalPlaylistWithCountsAndFreeName() = runTest {
        val catalog = Catalog { RemotePlaylist("Senja", listOf(track("a"), track("b"), track("c")), skipped = 2) }
        val importer = PlaylistImporter(db, catalog)
        val first = importer.import(link) as ImportOutcome.Done
        assertEquals("PLx0sYbCqOb8TBPRdmBHs5Iftvv9TPboYG", catalog.asked)
        assertEquals("Senja", first.name)
        assertEquals(3, first.added)
        assertEquals(2, first.skipped)
        assertEquals(listOf("a", "b", "c"), db.library().playlistTrackIds(first.playlistId))
        assertEquals("Title b", db.library().track("b")!!.title)

        val second = importer.import(link) as ImportOutcome.Done
        assertEquals("Senja (2)", second.name)
    }

    @Test
    fun problemsAreReportedAndNothingIsWritten() = runTest {
        val catalog = Catalog { throw CatalogException(Reason.NOT_FOUND, "private") }
        val importer = PlaylistImporter(db, catalog)
        assertEquals(ImportOutcome.Failed(ImportProblem.NotAPlaylist), importer.import("https://open.spotify.com/playlist/x"))
        assertEquals(ImportOutcome.Failed(ImportProblem.NeedsLogin), importer.import("https://music.youtube.com/playlist?list=LM"))
        assertEquals(ImportOutcome.Failed(ImportProblem.NotFound), importer.import(link))
        catalog.answer = { throw CatalogException(Reason.BOT_CHECK, "bot") }
        assertEquals(ImportOutcome.Failed(ImportProblem.BotCheck), importer.import(link))
        catalog.answer = { throw CatalogException(Reason.REFUSED, "HTTP 403") }
        assertEquals(ImportOutcome.Failed(ImportProblem.Refused), importer.import(link))
        catalog.answer = { throw CatalogException(Reason.NETWORK, "offline") }
        assertEquals(ImportOutcome.Failed(ImportProblem.Network), importer.import(link))
        catalog.answer = { RemotePlaylist("Kosong", emptyList(), skipped = 4) }
        assertEquals(ImportOutcome.Failed(ImportProblem.Empty), importer.import(link))
        assertTrue(db.backup().allPlaylists().isEmpty())
    }
}
