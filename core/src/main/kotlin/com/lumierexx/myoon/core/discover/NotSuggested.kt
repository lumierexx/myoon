// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.discover

import com.lumierexx.myoon.core.model.Track

/** What the listener said "Jangan sarankan lagi" to. */
sealed interface Unwanted {
    /** One song, also under another upload. */
    data class Song(val track: Track) : Unwanted

    /** Every song [name] has a part in. */
    data class Artist(val name: String) : Unwanted
}

/**
 * The songs nothing in Myōon may pick by itself. Whatever suggests songs asks here; what the
 * listener looks up, plays, likes or puts in a playlist never does.
 */
class NotSuggested(entries: List<Unwanted> = emptyList()) {
    private val artists = entries.mapNotNullTo(HashSet()) { (it as? Unwanted.Artist)?.let { a -> key(a.name) } }
    private val ids = entries.mapNotNullTo(HashSet()) { (it as? Unwanted.Song)?.track?.id }

    /** Who sings each of the songs, by its name. */
    private val songs: Map<String, Set<String>> = entries.filterIsInstance<Unwanted.Song>()
        .groupBy({ Mixer.songKey(it.track) }, { artistsOf(it.track) }).mapValues { (_, singers) -> singers.flatten().toSet() }

    operator fun contains(track: Track): Boolean {
        if (track.id in ids) return true
        if (artists.isEmpty() && songs.isEmpty()) return false
        val singers = artistsOf(track)
        return singers.any { it in artists } || songs[Mixer.songKey(track)]?.any { it in singers } == true
    }

    fun leaveOut(tracks: List<Track>): List<Track> = tracks.filterNot { it in this }

    companion object {
        /** "Tulus", "TulusVEVO" and "Tulus - Topic" are one artist. */
        fun key(artist: String): String = Mixer.primaryArtist(artist).let { name -> SongName.channelKey(name).ifEmpty { name.lowercase() } }

        /** Everyone a song is by: "Raisa, Tulus" is both, and "Hindia - Merawat" by a label is also Hindia. */
        private fun artistsOf(track: Track): Set<String> = listOfNotNull(track.artist, Mixer.titleArtist(track.title))
            .flatMap { it.split(Mixer.ARTIST_SEPARATORS) }.filter { it.isNotBlank() }.mapTo(HashSet(), ::key)
    }
}
