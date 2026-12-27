// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.data.db.MyoonDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LibraryRepositoryTest {
    private lateinit var db: MyoonDatabase
    private val clock = FakeClock()
    private lateinit var repo: LibraryRepository

    @Before
    fun open() {
        db = testDatabase()
        repo = LibraryRepository(db) { clock.now }
    }

    @After
    fun close() = db.close()

    @Test
    fun likeKeepsNewestFirstAndUnlikeRemoves() = runTest {
        repo.setLiked(track("a"), true)
        clock.tick()
        repo.setLiked(track("b"), true)
        repo.setLiked(track("a"), true) // liking twice keeps the first time
        assertEquals(listOf("b", "a"), repo.likedTracks.first().map { it.id.value })
        assertEquals(setOf("a", "b"), repo.likedIds.first())

        repo.setLiked(track("b"), false)
        assertEquals(listOf("a"), repo.likedTracks.first().map { it.id.value })
        assertFalse(repo.isLiked("b"))
        // Metadata is kept for display.
        assertEquals("Title a", repo.likedTracks.first().single().title)
    }

    @Test
    fun playlistCreateRenameAndRefuseBlankNames() = runTest {
        assertNull(repo.createPlaylist("   "))
        val id = repo.createPlaylist("  Malam  ")!!
        assertEquals("Malam", repo.playlists.first().single().name)
        assertFalse(repo.renamePlaylist(id, ""))
        assertTrue(repo.renamePlaylist(id, "Pagi"))
        assertEquals("Pagi", repo.playlists.first().single().name)
    }

    @Test
    fun addRemoveAndCountWithDuration() = runTest {
        val id = repo.createPlaylist("P")!!
        assertTrue(repo.addToPlaylist(id, track("a", durationMs = 60_000)))
        assertTrue(repo.addToPlaylist(id, track("b", durationMs = 120_000)))
        assertFalse("no duplicates", repo.addToPlaylist(id, track("a", durationMs = 60_000)))
        val p = repo.playlists.first().single()
        assertEquals(2, p.trackCount)
        assertEquals(180_000, p.totalMs)
        assertEquals(listOf("https://img/a", "https://img/b"), p.artworks)

        assertEquals(0, repo.removeFromPlaylist(id, "a"))
        assertEquals(listOf("b"), repo.playlistTracks(id).first().map { it.id.value })
        // Positions are renumbered: a new song goes to the end.
        repo.addToPlaylist(id, track("c"))
        assertEquals(listOf("b", "c"), repo.playlistTracks(id).first().map { it.id.value })
    }

    @Test
    fun queueSavedAsPlaylistKeepsOrderOnce() = runTest {
        assertNull(repo.createPlaylistWith("Kosong", emptyList()))
        val id = repo.createPlaylistWith("Antrean", listOf(track("b"), track("a"), track("b"), track("c")))!!
        assertEquals(listOf("b", "a", "c"), repo.playlistTracks(id).first().map { it.id.value })
        assertEquals("Antrean", repo.playlists.first().single().name)
    }

    @Test
    fun moveReordersAndIgnoresOutOfRange() = runTest {
        val id = repo.createPlaylist("P")!!
        listOf("a", "b", "c", "d").forEach { repo.addToPlaylist(id, track(it)) }
        repo.movePlaylistTrack(id, 3, 0)
        assertEquals(listOf("d", "a", "b", "c"), repo.playlistTracks(id).first().map { it.id.value })
        repo.movePlaylistTrack(id, 1, 2)
        assertEquals(listOf("d", "b", "a", "c"), repo.playlistTracks(id).first().map { it.id.value })
        repo.movePlaylistTrack(id, 0, 9)
        assertEquals(listOf("d", "b", "a", "c"), repo.playlistTracks(id).first().map { it.id.value })
        // Mosaic follows the order.
        assertEquals("https://img/d", repo.playlists.first().single().artworks.first())
    }

    /** "Urungkan": to the same place, and never twice or into a playlist that is gone. */
    @Test
    fun aRemovedSongReturnsToItsPlace() = runTest {
        val id = repo.createPlaylist("P")!!
        listOf("a", "b", "c").forEach { repo.addToPlaylist(id, track(it)) }
        suspend fun songs() = repo.playlistTracks(id).first().map { it.id.value }
        assertNull("not in it", repo.removeFromPlaylist(id, "x"))
        assertEquals(1, repo.removeFromPlaylist(id, "b"))
        assertTrue(repo.putBackInPlaylist(id, track("b"), 1))
        assertEquals(listOf("a", "b", "c"), songs())
        assertFalse("it is there again", repo.putBackInPlaylist(id, track("b"), 0))
        assertEquals(listOf("a", "b", "c"), songs())
        // The playlist became shorter meanwhile.
        assertEquals(2, repo.removeFromPlaylist(id, "c"))
        repo.removeFromPlaylist(id, "a")
        assertTrue(repo.putBackInPlaylist(id, track("c"), 2))
        assertEquals(listOf("b", "c"), songs())
        repo.deletePlaylist(id)
        assertFalse("the playlist is gone", repo.putBackInPlaylist(id, track("a"), 0))
        assertEquals(emptyList<Any>(), repo.playlists.first())
    }

    @Test
    fun deletePlaylistRemovesItsSongsOnly() = runTest {
        val keep = repo.createPlaylist("Keep")!!
        val gone = repo.createPlaylist("Gone")!!
        repo.addToPlaylist(keep, track("a"))
        repo.addToPlaylist(gone, track("a"))
        repo.setLiked(track("a"), true)
        repo.deletePlaylist(gone)
        assertEquals(listOf("Keep"), repo.playlists.first().map { it.name })
        assertEquals(1, repo.playlistTracks(keep).first().size)
        assertTrue(repo.playlistTracks(gone).first().isEmpty())
        assertTrue(repo.isLiked("a"))
    }

    @Test
    fun playlistsSortByLastPlayedThenCreated() = runTest {
        val a = repo.createPlaylist("A")!!
        clock.tick()
        repo.createPlaylist("B")
        assertEquals(listOf("B", "A"), repo.playlists.first().map { it.name })
        clock.tick()
        repo.markPlaylistPlayed(a)
        assertEquals(listOf("A", "B"), repo.playlists.first().map { it.name })
    }

    @Test
    fun historyIsOneRowPerSongNewestFirst() = runTest {
        repo.recordPlay(track("a"))
        clock.tick()
        repo.recordPlay(track("b"))
        clock.tick()
        repo.recordPlay(track("a"))
        assertEquals(listOf("a", "b"), repo.recentTracks().first().map { it.id.value })
        assertEquals(2, repo.historyCount.first())
        assertEquals(clock.now, repo.lastPlayedAt.first())

        repo.clearHistory()
        assertEquals(0, repo.historyCount.first())
        assertNull(repo.lastPlayedAt.first())
    }

    @Test
    fun historyIsCapped() = runTest {
        repeat(LibraryRepository.MAX_HISTORY + 5) {
            clock.tick()
            repo.recordPlay(track("t$it"))
        }
        assertEquals(LibraryRepository.MAX_HISTORY, repo.historyCount.first())
        assertEquals("t${LibraryRepository.MAX_HISTORY + 4}", repo.recentTracks(1).first().single().id.value)
    }
}
