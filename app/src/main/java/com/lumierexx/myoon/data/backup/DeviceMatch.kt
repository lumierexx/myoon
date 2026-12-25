// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data.backup

import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import kotlin.math.abs

/** Gives a backup's device songs the numbers they have on this phone, and drops the ones it does not have. */
internal object DeviceMatch {
    fun match(data: BackupData, device: List<Track>): BackupData {
        val locals = data.tracks.filter { TrackId(it.id).isLocal }
        if (locals.isEmpty()) return data
        val byId = device.associateBy { it.id.value }
        val byTitle = device.groupBy { it.title.trim().lowercase() }
        val found = HashMap<String, Track>()
        locals.forEach { t ->
            val song = byId[t.id]?.takeIf { same(t, it) }
                ?: byTitle[t.title.trim().lowercase()].orEmpty().filter { same(t, it) }.singleOrNull()
            if (song != null) found[t.id] = song
        }
        /** This phone's number of [id]; null: not here. Catalog songs keep theirs. */
        fun here(id: String): String? = if (TrackId(id).isLocal) found[id]?.id?.value else id
        return data.copy(
            tracks = data.tracks.mapNotNull { t ->
                if (!TrackId(t.id).isLocal) t else found[t.id]?.let { t.copy(id = it.id.value, artworkUrl = it.artworkUrl) }
            },
            liked = data.liked.mapNotNull { l -> here(l.trackId)?.let { l.copy(trackId = it) } },
            playlists = data.playlists.map { p -> p.copy(trackIds = p.trackIds.mapNotNull(::here).distinct()) },
            history = data.history.mapNotNull { h -> here(h.trackId)?.let { h.copy(trackId = it) } },
        )
    }

    private fun same(a: BackupTrack, b: Track): Boolean {
        val length = a.durationMs
        val other = b.durationMs
        return a.title.trim().equals(b.title.trim(), ignoreCase = true) &&
            a.artist.trim().equals(b.artist.trim(), ignoreCase = true) &&
            (length == null || other == null || abs(length - other) <= 2_000)
    }
}
