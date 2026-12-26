// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data.lyrics

import com.lumierexx.myoon.core.lyrics.LrcParser
import com.lumierexx.myoon.core.lyrics.Lyrics
import com.lumierexx.myoon.core.lyrics.LyricsCandidate
import com.lumierexx.myoon.core.lyrics.LyricsMatch
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.data.db.LyricsEntity
import com.lumierexx.myoon.data.db.MyoonDatabase
import java.io.IOException

/** A lyrics service. Both calls throw [IOException] when the service cannot be reached or understood. */
interface LyricsSource {
    /** The exact record for these names and length, or null. */
    suspend fun get(title: String, artist: String, durationSec: Long?): LyricsCandidate?

    suspend fun search(title: String, artist: String): List<LyricsCandidate>
}

/**
 * Lyrics per song, cached in Room. A record is used only when [LyricsMatch] accepts it;
 * a doubtful match is stored and shown as "none". Failures to reach the service are not
 * cached, so "Coba lagi" really tries again.
 */
class LyricsRepository(
    db: MyoonDatabase,
    private val source: LyricsSource,
    /** A device song's own ".lrc" file next to it, when there is one. */
    private val sidecar: (Track) -> String? = { null },
    /** "None" and plain text stored before this moment came from older matching rules: asked again. */
    private val rulesSince: Long = 0L,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val dao = db.lyrics()

    /** Throws [IOException] when the service cannot be reached and nothing is cached. */
    suspend fun lyrics(track: Track): Lyrics {
        if (track.id.isLocal) {
            sidecar(track)?.let { text ->
                val lines = LrcParser.parse(text)
                return if (lines.isNotEmpty()) Lyrics.Synced(lines) else Lyrics.Plain(text.trim())
            }
        }
        val stored = dao.get(track.id.value)
        if (stored != null) {
            val fresh = when (stored.kind) {
                KIND_SYNCED -> true
                KIND_NONE -> stored.fetchedAt >= rulesSince && now() - stored.fetchedAt < NONE_TTL_MS
                else -> stored.fetchedAt >= rulesSince
            }
            if (fresh) return stored.toLyrics()
        }
        val lyrics = try {
            fetch(track)
        } catch (e: IOException) {
            // Older plain text is still better than an error.
            if (stored?.kind == KIND_PLAIN) return stored.toLyrics()
            throw e
        } ?: return Lyrics.None
        if (track.durationMs == null) {
            // Which version this is, is unknown: its timing would be a guess. Not stored either.
            return if (lyrics is Lyrics.Synced) Lyrics.Plain(lyrics.lines.joinToString("\n") { it.text }.trim()) else lyrics
        }
        dao.put(lyrics.toEntity(track.id.value, now()))
        dao.trim(MAX_CACHED)
        return lyrics
    }

    /** Null when there is nothing to ask for (a file without an artist). */
    private suspend fun fetch(track: Track): Lyrics? {
        val (title, artist) = LyricsMatch.query(track)
        if (title.isBlank() || artist.isBlank()) return null
        val exact = source.get(title, artist, track.durationMs?.div(1000))?.takeIf { LyricsMatch.accepts(track, it) }
        if (exact != null && !exact.instrumental && !exact.synced.isNullOrBlank()) return LyricsMatch.toLyrics(exact)
        // Only plain text or nothing: another record of the song may be timed.
        val found = try {
            source.search(title, artist)
        } catch (e: IOException) {
            if (exact == null) throw e
            emptyList()
        }
        return LyricsMatch.best(track, listOfNotNull(exact) + found)?.let(LyricsMatch::toLyrics) ?: Lyrics.None
    }

    private fun LyricsEntity.toLyrics(): Lyrics = when (kind) {
        KIND_SYNCED -> Lyrics.Synced(LrcParser.parse(body))
        KIND_PLAIN -> Lyrics.Plain(body)
        else -> Lyrics.None
    }

    private fun Lyrics.toEntity(id: String, at: Long) = when (this) {
        is Lyrics.Synced -> LyricsEntity(id, KIND_SYNCED, lines.joinToString("\n") { "[${stamp(it.timeMs)}]${it.text}" }, at)
        is Lyrics.Plain -> LyricsEntity(id, KIND_PLAIN, text, at)
        Lyrics.None -> LyricsEntity(id, KIND_NONE, "", at)
    }

    private fun stamp(ms: Long) = "%02d:%02d.%03d".format(ms / 60_000, ms / 1_000 % 60, ms % 1_000)

    companion object {
        const val KIND_SYNCED = "synced"
        const val KIND_PLAIN = "plain"
        const val KIND_NONE = "none"

        /** "No lyrics" is asked again after a week; found lyrics are kept. */
        const val NONE_TTL_MS = 7L * 24 * 60 * 60 * 1000

        /** Lyrics kept on the device; older ones are fetched again when needed. */
        const val MAX_CACHED = 300
    }
}
