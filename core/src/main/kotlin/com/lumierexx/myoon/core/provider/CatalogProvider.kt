// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.provider

import com.lumierexx.myoon.core.discover.Artists
import com.lumierexx.myoon.core.importing.RemotePlaylist
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.search.SearchScope

/** Source of track metadata: search, lookup and related tracks. */
interface CatalogProvider {
    /** YouTube Music songs for [query]. */
    suspend fun search(query: String): List<Track>

    /** Results for Cari's chips; catalogs without the other scopes only answer [SearchScope.Songs]. */
    suspend fun search(query: String, scope: SearchScope): List<Track> =
        if (scope == SearchScope.Songs) search(query) else emptyList()

    suspend fun track(id: TrackId): Track?

    /** Popular songs of an artist (no login): a song search for the name, kept to that artist. */
    suspend fun artistSongs(name: String): List<Track> = Artists.songsOf(name, search(name, SearchScope.Songs))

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
