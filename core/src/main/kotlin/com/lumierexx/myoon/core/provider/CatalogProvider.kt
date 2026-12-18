// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.provider

import com.lumierexx.myoon.core.importing.RemotePlaylist
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId

/** Source of track metadata: search, lookup and related tracks. */
interface CatalogProvider {
    suspend fun search(query: String): List<Track>

    suspend fun track(id: TrackId): Track?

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
