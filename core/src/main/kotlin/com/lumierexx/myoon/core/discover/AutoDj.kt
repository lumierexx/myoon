// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.discover

import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId

/** Auto-DJ moods, in the design's chip order (Fokus, Santai, Energik, Malam). */
enum class Mood { Focus, Chill, Energetic, Night }

/**
 * The simplest mood effect that works with what the catalog gives without login
 * (title and duration): related songs are re-ranked by words in the title and by
 * length, keeping YouTube Music's order among equals.
 */
object MoodRanker {
    private class Rule(val like: Regex, val dislike: Regex, val durationMs: LongRange)

    private fun words(vararg w: String) = Regex("""\b(${w.joinToString("|")})\b""", RegexOption.IGNORE_CASE)

    private val rules = mapOf(
        Mood.Focus to Rule(
            words("instrumental", "piano", "lofi", "lo-fi", "ambient", "study", "focus", "classical", "orchestra"),
            words("remix", "live", "party", "dance", "sped up", "speed up"),
            240_000L..Long.MAX_VALUE,
        ),
        Mood.Chill to Rule(
            words("acoustic", "akustik", "unplugged", "chill", "lofi", "lo-fi", "santai", "session", "piano"),
            words("remix", "edm", "dance", "party", "sped up", "speed up", "hardstyle"),
            180_000L..300_000L,
        ),
        Mood.Energetic to Rule(
            words("remix", "dance", "edm", "upbeat", "rock", "party", "club", "sped up", "speed up", "dj", "koplo", "funk"),
            words("acoustic", "akustik", "slowed", "piano", "ambient", "lullaby", "sleep"),
            0L..210_000L,
        ),
        Mood.Night to Rule(
            words("slowed", "reverb", "acoustic", "akustik", "night", "malam", "midnight", "lofi", "lo-fi", "ambient", "sleep", "rain"),
            words("remix", "dance", "party", "edm", "sped up", "speed up", "koplo"),
            210_000L..Long.MAX_VALUE,
        ),
    )

    fun score(track: Track, mood: Mood): Int {
        val rule = rules.getValue(mood)
        var s = 0
        if (rule.like.containsMatchIn(track.title)) s += 2
        if (rule.dislike.containsMatchIn(track.title)) s -= 2
        val d = track.durationMs
        if (d != null && d in rule.durationMs) s += 1
        return s
    }

    /** Stable: equal scores keep their order. No mood keeps the list as it is. */
    fun rank(tracks: List<Track>, mood: Mood?): List<Track> =
        if (mood == null) tracks else tracks.sortedByDescending { score(it, mood) }
}

/**
 * Title styles that make a song what it is beyond its melody: a slowed, sped-up, DJ or
 * phonk version belongs with others of that kind, not with the plain pop original.
 */
object TitleStyle {
    private val styles = listOf(
        "slowed" to "slowed", "reverb" to "slowed", "sped up" to "sped up", "speed up" to "sped up",
        "nightcore" to "sped up", "dj" to "dj", "remix" to "remix", "rmx" to "remix", "bootleg" to "remix",
        "mashup" to "remix", "phonk" to "phonk", "koplo" to "koplo", "funkot" to "funk", "funk" to "funk",
        "breakbeat" to "breakbeat", "jedag jedug" to "jedag jedug", "full bass" to "bass", "bass boosted" to "bass",
        "lofi" to "lofi", "lo-fi" to "lofi", "acoustic" to "acoustic", "akustik" to "acoustic", "cover" to "cover",
        "8d" to "8d",
    ).map { (word, tag) -> Regex("""(?<![\p{L}\d])${Regex.escape(word)}(?![\p{L}\d])""", RegexOption.IGNORE_CASE) to tag }

    /** Canonical style tags in [title] (and the channel name, where DJ teams carry "RMX"). */
    fun of(title: String, artist: String = ""): Set<String> =
        styles.filter { (re, _) -> re.containsMatchIn(title) || re.containsMatchIn(artist) }.mapTo(LinkedHashSet()) { it.second }

    /** Words to search with for more songs of that style ("slowed remix"). */
    fun keywords(tags: Set<String>): String = tags.joinToString(" ")
}

/**
 * Picks songs for an Auto-DJ station: never a song the session already had, and no
 * artist twice within the last [ARTIST_WINDOW] songs (relaxed to two only when
 * there is not enough else).
 *
 * With a base song the order changes: the base's own artist or channel and songs in
 * the same title style come first, unrelated songs last, and no artist plays more
 * than [MAX_IN_A_ROW] times in a row.
 */
object AutoDj {
    const val BATCH = 8
    const val REFILL_WHEN_LEFT = 3
    const val ARTIST_WINDOW = 6

    const val MAX_IN_A_ROW = 2

    /** How closely [track] belongs with [base]: same artist 3, each shared style 2 (at most 2 styles); 0 = unrelated. */
    fun relevance(base: Track, track: Track): Int {
        val same = if (Mixer.artistOf(track) == Mixer.artistOf(base)) 3 else 0
        val baseStyles = TitleStyle.of(base.title, base.artist)
        val shared = (TitleStyle.of(track.title, track.artist) intersect baseStyles).size.coerceAtMost(2)
        return same + 2 * shared
    }

    fun pick(
        relatedLists: List<List<Track>>,
        mood: Mood?,
        seen: Set<TrackId>,
        recentArtists: List<String>,
        limit: Int = BATCH,
        seenSongs: Set<String> = emptySet(),
        base: Track? = null,
    ): List<Track> {
        if (base != null) return pickFor(base, relatedLists, mood, seen, recentArtists, limit, seenSongs)
        val ranked = relatedLists.map { MoodRanker.rank(it, mood) }
        val window = recentArtists.takeLast(ARTIST_WINDOW).map(Mixer::artistKey).groupingBy { it }.eachCount()
        // Strict: each artist once across the window and this batch.
        val strict = Mixer.diversify(ranked, seen, maxPerArtist = 1, limit = limit, artistCounts = window.mapValues { 1 }, excludeKeys = seenSongs)
        if (strict.size >= limit / 2) return strict
        val chosen = strict.map { it.id }.toSet()
        val counts = HashMap(window)
        strict.forEach { counts.merge(Mixer.artistOf(it), 1, Int::plus) }
        val relaxed = Mixer.diversify(
            ranked, seen + chosen, maxPerArtist = 2, limit = limit - strict.size, artistCounts = counts,
            excludeKeys = seenSongs + strict.map(Mixer::songKey),
        )
        return strict + relaxed
    }

    private fun pickFor(
        base: Track,
        lists: List<List<Track>>,
        mood: Mood?,
        seen: Set<TrackId>,
        recentArtists: List<String>,
        limit: Int,
        seenSongs: Set<String>,
    ): List<Track> {
        // Every list in turn (keeps YouTube's order), each song once.
        val merged = ArrayList<Track>()
        val ids = HashSet(seen)
        val keys = HashSet(seenSongs)
        val iterators = lists.map { it.iterator() }
        while (iterators.any { it.hasNext() }) {
            for (it in iterators) {
                if (!it.hasNext()) continue
                val t = it.next()
                if (t.id in ids || Mixer.songKey(t) in keys) continue
                ids += t.id
                keys += Mixer.songKey(t)
                merged += t
            }
        }
        val moodScore = { t: Track -> if (mood == null) 0 else MoodRanker.score(t, mood) }
        val ordered = merged.sortedWith(compareByDescending<Track> { relevance(base, it) }.thenByDescending(moodScore))
        // Fill in that order; a third song in a row by one artist waits for another artist.
        val out = ArrayList<Track>(limit)
        val pending = ordered.toMutableList()
        val tail = recentArtists.takeLast(MAX_IN_A_ROW).map(Mixer::artistKey).toMutableList()
        while (out.size < limit && pending.isNotEmpty()) {
            val blocked = tail.size >= MAX_IN_A_ROW && tail.takeLast(MAX_IN_A_ROW).distinct().size == 1
            val i = pending.indexOfFirst { !blocked || Mixer.artistOf(it) != tail.last() }
            if (i < 0) break
            val t = pending.removeAt(i)
            out += t
            tail += Mixer.artistOf(t)
        }
        return out
    }

    /** Whether to add songs: fewer than [REFILL_WHEN_LEFT] after the current one. */
    fun needsRefill(itemCount: Int, currentIndex: Int): Boolean =
        itemCount > 0 && itemCount - currentIndex - 1 < REFILL_WHEN_LEFT

    /** Seeds for the next batch: the two latest songs of the station, then its base song. */
    fun refillSeeds(station: List<Track>, base: Track): List<Track> =
        (station.takeLast(2).reversed() + base).distinctBy { it.id }
}
