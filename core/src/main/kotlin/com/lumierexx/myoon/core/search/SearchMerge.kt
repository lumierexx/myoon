// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.search

import com.lumierexx.myoon.core.discover.AutoPickFilter
import com.lumierexx.myoon.core.model.Track

/**
 * Which results Cari shows: everything, YouTube Music songs or videos, or (not [playable])
 * albums, artists and playlists, which open a page.
 */
enum class SearchScope(val playable: Boolean = true) { All, Songs, Videos, Albums(false), Artists(false), Playlists(false) }

/**
 * "Semua" in Cari: YouTube Music songs together with regular YouTube results, so remixes,
 * slowed versions, DJ edits and covers that only exist as uploads are found too.
 *
 * Official songs that match the query (at least half its words in title and artist; the
 * first [TOP_SONGS] of them) stay on top, then the uploads in their own order, then the
 * remaining songs. YouTube Music's song filter answers every query with songs, related
 * or not, so a song that does not match must not push the uploads out of view. Uploads go through [AutoPickFilter] (Shorts, live streams,
 * lengths under a minute or over 15 minutes, titles like "vlog" or "podcast"), which keeps
 * remixes and covers. An upload of a song already listed (same video, or the same title
 * and artist once tags like "(Official Video)" are dropped) is left out.
 */
object SearchMerge {
    const val TOP_SONGS = 5

    fun merge(songs: List<Track>, uploads: List<Track>, query: String): List<Track> {
        val seenIds = HashSet<String>()
        val seenKeys = HashSet<String>()
        fun add(t: Track, into: MutableList<Track>) {
            val key = key(t)
            if (!seenIds.add(t.id.value) || !seenKeys.add(key)) return
            into += t
        }
        val out = ArrayList<Track>(songs.size + uploads.size)
        val words = words(query)
        val top = songs.filter { matches(it, words) }.take(TOP_SONGS)
        top.forEach { add(it, out) }
        // Keys of every song, so an upload of a song further down is dropped as well.
        val songKeys = songs.map(::key).toSet()
        uploads
            .filter { AutoPickFilter.accepts(it, base = null) }
            .filter { key(it) !in songKeys && !coversSong(it, songs) }
            .forEach { add(it, out) }
        songs.filter { it !in top }.forEach { add(it, out) }
        return out
    }

    private fun words(s: String) = normalize(s).split(' ').filter { it.isNotEmpty() }.toSet()

    /** At least half the query's words appear in the song's title or artist. */
    internal fun matches(t: Track, query: Set<String>): Boolean {
        if (query.isEmpty()) return true
        val have = words("${t.title} ${t.artist}")
        return query.count { it in have } * 2 >= query.size
    }

    /** "title|artist", lower case, without official/lyric/audio tags and punctuation. */
    fun key(t: Track): String = "${normalize(t.title)}|${normalize(t.artist)}"

    /** An upload titled "<artist> - <song>" (plus tags) by a channel that is not the artist. */
    private fun coversSong(upload: Track, songs: List<Track>): Boolean {
        val title = normalize(upload.title)
        return songs.any { s ->
            val artist = normalize(s.artist)
            artist.isNotEmpty() && title == normalize("${s.artist} ${s.title}")
        }
    }

    private val tags = Regex(
        "[(\\[][^)\\]]*\\b(official|video|lyrics?|lirik|audio|mv|m/v|visuali[sz]er|hd|4k|hq)\\b[^)\\]]*[)\\]]",
        RegexOption.IGNORE_CASE,
    )
    private val punctuation = Regex("[^\\p{L}\\p{N}]+")

    internal fun normalize(s: String): String =
        s.replace(tags, " ").lowercase().replace(punctuation, " ").trim()
}
