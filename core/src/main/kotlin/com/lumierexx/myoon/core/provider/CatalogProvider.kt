// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.provider

import com.lumierexx.myoon.core.discover.Artists
import com.lumierexx.myoon.core.importing.RemotePlaylist
import com.lumierexx.myoon.core.model.CatalogCollection
import com.lumierexx.myoon.core.model.CatalogItem
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.search.SearchScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** Source of track metadata: search, lookup and related tracks. */
interface CatalogProvider {
    /**
     * True from a refusal (HTTP 403 or a captcha) until the catalog answers again, for ten minutes at most.
     * Meanwhile Myōon asks for nothing by itself; what the person asks for is always asked.
     */
    val refusing: Boolean get() = false

    /** The person asks again, or the phone is on another connection: the last refusal no longer counts. */
    fun forgetRefusal() = Unit

    /** YouTube Music songs for [query]. */
    suspend fun search(query: String): List<Track>

    /** Results for Cari's chips; catalogs without the other scopes only answer [SearchScope.Songs]. */
    suspend fun search(query: String, scope: SearchScope): List<Track> =
        if (scope == SearchScope.Songs) search(query) else emptyList()

    suspend fun track(id: TrackId): Track?

    /** Popular songs of an artist (no login): a song search for the name, kept to that artist. */
    suspend fun artistSongs(name: String): List<Track> = Artists.songsOf(name, search(name, SearchScope.Songs))

    /** Albums, artists or playlists for [query]; empty for the scopes that give songs. */
    suspend fun browse(query: String, scope: SearchScope): List<CatalogItem> = emptyList()

    /**
     * Albums and singles of an artist: album searches kept to that artist. One search gives
     * about 20 results, other artists included, and the word "album" brings up others.
     */
    suspend fun artistAlbums(name: String): List<CatalogCollection> = coroutineScope {
        val found = listOf("$name album", name).map { q -> async { runCatching { browse(q, SearchScope.Albums) } } }.awaitAll()
        if (found.all { it.isFailure }) throw found.first().exceptionOrNull()!!
        Artists.albumsOf(name, found.flatMap { it.getOrDefault(emptyList()) }.filterIsInstance<CatalogCollection>())
    }

    /** The artist's own picture, when the catalog knows exactly this name. */
    suspend fun artistPhoto(name: String): String? =
        browse(name, SearchScope.Artists).firstOrNull { Artists.sameName(it.name, name) }?.artworkUrl

    suspend fun related(id: TrackId): List<Track> = emptyList()

    /** Whether the catalog files [id] under music; null when it cannot tell (or failed). */
    suspend fun isMusic(id: TrackId): Boolean? = null

    /** Query completions while typing. Failures may simply return an empty list. */
    suspend fun suggestions(query: String): List<String> = emptyList()

    /**
     * A public or unlisted playlist by its list ID, without login.
     * @throws CatalogException NOT_FOUND for private, removed or unknown playlists.
     */
    suspend fun playlist(listId: String): RemotePlaylist =
        throw CatalogException(StreamResolveException.Reason.NOT_FOUND, "Playlists are not supported")
}
