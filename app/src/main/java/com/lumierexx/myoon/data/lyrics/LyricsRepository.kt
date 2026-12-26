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
        dao.get(track.id.value)?.let { cached ->
            val fresh = cached.kind != KIND_NONE || now() - cached.fetchedAt < NONE_TTL_MS
            if (fresh) return cached.toLyrics()
        }
        val (title, artist) = LyricsMatch.query(track)
        val seconds = track.durationMs?.div(1000)
        val exact = source.get(title, artist, seconds)?.takeIf { LyricsMatch.accepts(track, it) }
        val chosen = exact ?: LyricsMatch.best(track, source.search(title, artist))
        val lyrics = chosen?.let(LyricsMatch::toLyrics) ?: Lyrics.None
        dao.put(lyrics.toEntity(track.id.value, now()))
        dao.trim(MAX_CACHED)
        return lyrics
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
