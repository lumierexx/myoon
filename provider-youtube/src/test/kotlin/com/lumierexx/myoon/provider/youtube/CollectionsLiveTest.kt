// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.provider.youtube

import com.lumierexx.myoon.core.model.CatalogCollection
import com.lumierexx.myoon.core.search.SearchScope
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Albums, artists and playlists from the live catalog, without sign-in (`MYOON_NETWORK_TESTS=1`). */
class CollectionsLiveTest {
    @Test
    fun albumsArtistsAndPlaylistsOpen() = runBlocking {
        assumeTrue(System.getenv("MYOON_NETWORK_TESTS") == "1")
        val provider = YouTubeMusicProvider()
        val albums = provider.artistAlbums("Hindia")
        println("albums: " + albums.map { it.name })
        assertTrue(albums.size > 3 && albums.all { "Hindia" in it.owner && it.artworkUrl != null })
        val photo = provider.artistPhoto("Hindia")
        assertNotNull(photo)
        val playlist = provider.browse("lofi indonesia", SearchScope.Playlists).first() as CatalogCollection
        for (c in listOf(albums.first(), playlist)) {
            val songs = provider.playlist(c.id)
            println("${c.name} (${c.owner}): ${songs.tracks.size} songs, ${songs.skipped} skipped; " + songs.tracks.take(3).map { "${it.title} | ${it.artist} | ${it.durationMs}" })
            assertTrue(songs.tracks.isNotEmpty())
            // Opened from a link, the page has only what the playlist itself says.
            println("page: ${songs.name} | ${songs.owner} | ${songs.artworkUrl}")
            assertTrue(songs.name.isNotBlank() && !songs.name.startsWith("Album ") && songs.artworkUrl != null)
        }
        val linked = albums.first()
        val byName = provider.browse("${linked.name} Hindia", SearchScope.Albums).filterIsInstance<CatalogCollection>()
        println("square cover found by id: ${byName.any { it.id == linked.id }}")
        assertEquals(emptyList<Any>(), provider.browse("x", SearchScope.Songs))
    }
}
