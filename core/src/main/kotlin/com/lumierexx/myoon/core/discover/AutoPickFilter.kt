// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.discover

import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackKind

/**
 * Gate for every song Auto-DJ adds on its own. Songs the user picks (search, playlist,
 * Koleksi, the station's base song) never pass through here.
 *
 * Rejects Shorts, live streams, items without a length, lengths under a minute or over
 * 15 minutes (unless the base song is itself that long), and items the catalog marks as
 * plain videos or whose title says they are not music. The rules never loosen when few
 * songs pass; the caller fills up from other music sources instead.
 */
object AutoPickFilter {
    const val MIN_MS = 60_000L
    const val MAX_MS = 15 * 60_000L

    private val notMusic = listOf("#shorts", "vlog", "full episode", "podcast", "official trailer", "reaction", "livestream", "live stream")

    /** Longest length allowed next to [base]: 15 minutes, or a bit over a long base song. */
    fun maxMs(base: Track?): Long {
        val b = base?.durationMs ?: 0L
        return if (b > MAX_MS) b + b / 2 else MAX_MS
    }

    /** False for items the catalog marks as plain videos, Shorts or live streams. */
    fun musicKind(track: Track): Boolean = when (track.kind) {
        TrackKind.Video, TrackKind.Short, TrackKind.Live -> false
        TrackKind.Song, TrackKind.MusicVideo, null -> true
    }

    fun accepts(track: Track, base: Track?): Boolean {
        // Auto-DJ picks come from the catalog; files on the device are not mixed in.
        if (track.id.isLocal || !musicKind(track)) return false
        val length = track.durationMs ?: return false
        if (length < MIN_MS || length > maxMs(base)) return false
        val title = track.title.lowercase()
        return notMusic.none { it in title }
    }

    fun keep(tracks: List<Track>, base: Track?): List<Track> = tracks.filter { accepts(it, base) }
}
