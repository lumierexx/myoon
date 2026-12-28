// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.discover

import com.lumierexx.myoon.core.model.CatalogCollection
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackKind

/** Artist pages and which names count as artists. */
object Artists {
    /**
     * Uploader channels of compilations, lyric videos and remix packs ("Vibe Music",
     * "XYZ Records", "Lirik Lagu TV"): not artists, so no "Artis Favorit" card.
     */
    private val notArtist = Regex(
        "\\b(music|musik|musica|records?|recordings|entertainment|lyrics?|lirik|tv|channel|hits|playlists?|songs|vibes?|official|nation|media|collections?|compilations?|radio|label)\\b",
        RegexOption.IGNORE_CASE,
    )

    fun isArtistName(name: String): Boolean = name.isNotBlank() && !notArtist.containsMatchIn(name)

    private fun key(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    /**
     * Popular songs of [name] from a song search for that name: only results that credit
     * the artist (first or featured), songs before music videos, each title once.
     */
    fun songsOf(name: String, results: List<Track>, limit: Int = 30): List<Track> {
        val want = key(Mixer.primaryArtist(name)).ifEmpty { return emptyList() }
        return results
            .filter { t -> t.artist.split(ARTIST_SPLIT).any { key(it) == want } }
            .sortedBy { if (it.kind == TrackKind.MusicVideo) 1 else 0 }
            .distinctBy { Mixer.songKey(it) }
            .take(limit)
    }

    fun sameName(a: String, b: String): Boolean = key(a).isNotEmpty() && key(a) == key(b)

    /** Albums and singles credited to [name] (alone or with others), each title once. */
    fun albumsOf(name: String, results: List<CatalogCollection>): List<CatalogCollection> {
        val want = key(name).ifEmpty { return emptyList() }
        return results
            .filter { a -> key(a.owner) == want || a.owner.split(ARTIST_SPLIT).any { key(it) == want } }
            .distinctBy { key(it.name).ifEmpty { it.name } }
    }

    private val ARTIST_SPLIT = Regex("\\s*(,|&|\\bx\\b|\\bfeat\\.?|\\bft\\.?|\\bdan\\b|\\band\\b|•)\\s*", RegexOption.IGNORE_CASE)
}
