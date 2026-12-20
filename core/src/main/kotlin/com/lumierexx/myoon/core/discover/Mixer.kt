// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.discover

import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId

/** A played song with how often and when it was last played. */
data class Played(val track: Track, val playCount: Int, val playedAt: Long)

/** An artist the listener returns to, with the song that represents them best. */
data class FavoriteArtist(val name: String, val score: Int, val topTrack: Track)

/**
 * Picks for Beranda (and Auto-DJ) from the listener's own history, likes and
 * related songs. Pure and deterministic, so it can be tested without a network.
 */
object Mixer {

    /** "Ren Takahashi, Hana Morita" and "Ren Takahashi feat. X" both count as Ren Takahashi. */
    fun primaryArtist(artist: String): String =
        artist.split(ARTIST_SEPARATORS).first().trim().ifEmpty { artist.trim() }

    fun artistKey(artist: String): String = primaryArtist(artist).lowercase()

    /**
     * Who a song is by: the uploader, unless the title starts with "Artist - " (label and
     * fan channels), as in "Hindia - Membasuh" uploaded by Sun Eater.
     */
    fun artistOf(track: Track): String {
        val prefix = TITLE_ARTIST.find(track.title)?.groupValues?.get(1)?.trim()
        return artistKey(prefix?.takeIf { it.isNotEmpty() } ?: track.artist)
    }

    /**
     * The same song under another upload gets the same key: no artist prefix, nothing in
     * brackets, no "feat." part, letters and digits only. "Hindia - Membasuh ft. Rara Sekar
     * (Official Music Video)" and "Membasuh (feat. Rara Sekar)" are both "membasuh".
     */
    fun songKey(track: Track): String {
        var t = track.title.replaceFirst(TITLE_ARTIST, "")
        t = t.replace(BRACKETS, " ").replace(FEAT_TAIL, " ")
        val key = t.lowercase().filter { it.isLetterOrDigit() }
        return key.ifEmpty { track.id.value }
    }

    /** Plays count once each; a like counts as [LIKE_WEIGHT] plays. Ties go to the more recent artist. */
    fun favoriteArtists(history: List<Played>, liked: List<Track>, limit: Int = 6): List<FavoriteArtist> {
        data class Acc(var name: String, var score: Int, var last: Long, var top: Track, var topPlays: Int)
        val byArtist = LinkedHashMap<String, Acc>()
        fun add(track: Track, weight: Int, at: Long) {
            val key = artistKey(track.artist)
            // Files on the device have no catalog artist page; their names are not looked up.
            if (key.isBlank() || track.id.isLocal || !Artists.isArtistName(primaryArtist(track.artist))) return
            val acc = byArtist.getOrPut(key) { Acc(primaryArtist(track.artist), 0, at, track, -1) }
            acc.score += weight
            acc.last = maxOf(acc.last, at)
            if (weight > acc.topPlays || (acc.top.artworkUrl == null && track.artworkUrl != null)) {
                acc.top = track
                acc.topPlays = weight
            }
        }
        history.forEach { add(it.track, it.playCount, it.playedAt) }
        liked.forEach { add(it, LIKE_WEIGHT, 0L) }
        return byArtist.values
            .sortedWith(compareByDescending<Acc> { it.score }.thenByDescending { it.last })
            .take(limit)
            .map { FavoriteArtist(it.name, it.score, it.top) }
    }

    /**
     * Seeds for related songs: the latest play, the most played song and the latest like,
     * without duplicates.
     */
    fun seeds(history: List<Played>, liked: List<Track>, limit: Int = 3): List<Track> =
        seedsOf(history.filterNot { it.track.id.isLocal }, liked.filterNot { it.id.isLocal }, limit)

    private fun seedsOf(history: List<Played>, liked: List<Track>, limit: Int): List<Track> = buildList {
        history.maxByOrNull { it.playedAt }?.let { add(it.track) }
        history.maxWithOrNull(compareBy<Played> { it.playCount }.thenBy { it.playedAt })?.let { add(it.track) }
        liked.firstOrNull()?.let { add(it) }
        history.sortedByDescending { it.playedAt }.forEach { add(it.track) }
    }.distinctBy { it.id }.take(limit)

    /**
     * Interleaves the related lists (one from each in turn), skipping [exclude], duplicates
     * and more than [maxPerArtist] songs by one artist.
     */
    fun diversify(
        lists: List<List<Track>>,
        exclude: Set<TrackId> = emptySet(),
        maxPerArtist: Int = 2,
        limit: Int = 6,
        artistCounts: Map<String, Int> = emptyMap(),
        excludeKeys: Set<String> = emptySet(),
    ): List<Track> {
        val out = ArrayList<Track>(limit)
        val seen = HashSet(exclude)
        val seenKeys = HashSet(excludeKeys)
        val perArtist = HashMap(artistCounts)
        val iterators = lists.map { it.iterator() }
        var progressed = true
        while (out.size < limit && progressed) {
            progressed = false
            for (it in iterators) {
                if (out.size >= limit) break
                while (it.hasNext()) {
                    val t = it.next()
                    val key = artistOf(t)
                    val song = songKey(t)
                    if (t.id in seen || song in seenKeys || (perArtist[key] ?: 0) >= maxPerArtist) continue
                    seen += t.id
                    seenKeys += song
                    perArtist[key] = (perArtist[key] ?: 0) + 1
                    out += t
                    progressed = true
                    break
                }
            }
        }
        return out
    }

    /** "Mirip <artist>": the first related song by someone else. */
    fun featured(artist: FavoriteArtist, related: List<Track>, exclude: Set<TrackId> = emptySet()): Track? {
        val key = artistKey(artist.name)
        return related.firstOrNull { it.id !in exclude && artistKey(it.artist) != key }
    }

    /**
     * "Dengarkan lagi": music the listener returned to (played at least twice) but not
     * among the last [skipRecent] plays (those are already in "Baru Diputar"); most played
     * first, then the longer ago the better. Shorts, live and plain videos never appear.
     * Empty when fewer than [minimum] qualify.
     */
    fun listenAgain(history: List<Played>, skipRecent: Int = 10, limit: Int = 10, minimum: Int = 4): List<Track> {
        val recent = history.sortedByDescending { it.playedAt }.take(skipRecent).map { it.track.id }.toSet()
        val picks = history
            .asSequence()
            .filter { it.playCount >= 2 && it.track.id !in recent && AutoPickFilter.musicKind(it.track) }
            .distinctBy { it.track.id }
            .sortedWith(compareByDescending<Played> { it.playCount }.thenBy { it.playedAt })
            .map { it.track }
            .take(limit)
            .toList()
        return if (picks.size >= minimum) picks else emptyList()
    }

    private const val LIKE_WEIGHT = 3
    private val TITLE_ARTIST = Regex("""^\s*([^\-–—(\[]{1,60}?)\s+[-–—]\s+""")
    private val BRACKETS = Regex("""[(\[【][^)\]】]*[)\]】]""")
    private val FEAT_TAIL = Regex("""\s(feat\.?|ft\.|featuring)\s.*$""", RegexOption.IGNORE_CASE)
    private val ARTIST_SEPARATORS = Regex("""\s*(?:,|&|\bfeat\.?|\bft\.|\bx\b)\s*""", RegexOption.IGNORE_CASE)
}
