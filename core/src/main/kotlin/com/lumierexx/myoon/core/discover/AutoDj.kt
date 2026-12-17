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
 * Picks songs for an Auto-DJ station: never a song the session already had, and no
 * artist twice within the last [ARTIST_WINDOW] songs (relaxed to two only when
 * there is not enough else).
 */
object AutoDj {
    const val BATCH = 8
    const val REFILL_WHEN_LEFT = 3
    const val ARTIST_WINDOW = 6

    fun pick(
        relatedLists: List<List<Track>>,
        mood: Mood?,
        seen: Set<TrackId>,
        recentArtists: List<String>,
        limit: Int = BATCH,
        seenSongs: Set<String> = emptySet(),
    ): List<Track> {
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

    /** Whether to add songs: fewer than [REFILL_WHEN_LEFT] after the current one. */
    fun needsRefill(itemCount: Int, currentIndex: Int): Boolean =
        itemCount > 0 && itemCount - currentIndex - 1 < REFILL_WHEN_LEFT

    /** Seeds for the next batch: the two latest songs of the station, then its base song. */
    fun refillSeeds(station: List<Track>, base: Track): List<Track> =
        (station.takeLast(2).reversed() + base).distinctBy { it.id }
}
