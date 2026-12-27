// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data.lyrics

import com.lumierexx.myoon.core.lyrics.LrcParser
import com.lumierexx.myoon.core.lyrics.Lyrics
import com.lumierexx.myoon.core.lyrics.LyricsCandidate
import com.lumierexx.myoon.core.lyrics.LyricsMatch
import com.lumierexx.myoon.core.lyrics.LyricsOption
import com.lumierexx.myoon.core.lyrics.SongLyrics
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.data.db.LyricsChoiceEntity
import com.lumierexx.myoon.data.db.LyricsEntity
import com.lumierexx.myoon.data.db.MyoonDatabase
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A lyrics service. Both calls throw [IOException] when the service cannot be reached or understood. */
interface LyricsSource {
    /** The exact record for these names and length, or null. */
    suspend fun get(title: String, artist: String, durationSec: Long?): LyricsCandidate?

    /** Records for these names; for the title alone when [artist] is blank. */
    suspend fun search(title: String, artist: String): List<LyricsCandidate>
}

/**
 * Lyrics per song, cached in Room. A record is used only when [LyricsMatch] accepts it;
 * a doubtful match is stored and shown as "none". Failures to reach the service are not
 * cached, so "Coba lagi" really tries again. What the listener chose or moved ([set]) comes
 * before anything found.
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
    private val setting = Mutex()

    /** Throws [IOException] when the service cannot be reached and nothing is cached. */
    suspend fun lyrics(track: Track): SongLyrics {
        val set = dao.choice(track.id.value)
        if (set != null && set.kind != KIND_FILE) {
            set.lyrics()?.let { return SongLyrics(it, set.shiftMs) }
        }
        ownFile(track)?.let { lyrics ->
            // Another text in the file has another timing.
            val shift = set?.takeIf { it.kind == KIND_FILE && it.body == lyrics.body() }?.shiftMs ?: 0
            return SongLyrics(lyrics, shift, fromFile = true)
        }
        return SongLyrics(found(track))
    }

    /**
     * The lyrics of [track] with the time of every word, when those [lyrics] found have only their lines. This is
     * one more question, once per song, so only for a screen that shows words. Null when there is nothing better;
     * throws [IOException] when the service cannot be reached.
     */
    suspend fun words(track: Track): SongLyrics? {
        val id = track.id.value
        if (track.durationMs == null || dao.choice(id) != null || ownFile(track) != null) return null
        val stored = dao.get(id) ?: return null
        val lines = withContext(Dispatchers.Default) { stored.lyrics() } as? Lyrics.Synced ?: return null
        if (lines.hasWords || stored.kind == KIND_WORDS && now() - stored.fetchedAt < WORDS_TTL_MS) return null
        val (title, artist) = LyricsMatch.query(track)
        if (title.isBlank() || artist.isBlank()) return null
        val records = source.search(title, artist)
        val found = withContext(Dispatchers.Default) { LyricsMatch.withWords(track, records) }
        dao.put(LyricsEntity(id, KIND_WORDS, (found ?: lines).body(), now()))
        return found?.let { SongLyrics(it) }
    }

    /** Keeps [song] for [track] as the listener wants it, in the order they said so. */
    suspend fun set(track: Track, song: SongLyrics) = setting.withLock {
        withContext(Dispatchers.Default) {
            LyricsChoiceEntity(track.id.value, if (song.fromFile) KIND_FILE else song.lyrics.kind(), song.lyrics.body(), song.shiftMs, now())
        }.let { dao.putChoice(it) }
    }

    /**
     * What the listener can choose from: [shown] and what Myōon found by itself, then what the service has under
     * this name. Throws [IOException] when it cannot be reached.
     */
    suspend fun options(track: Track, shown: SongLyrics): List<LyricsOption> {
        val here = listOfNotNull(
            LyricsOption(shown.lyrics, fromFile = shown.fromFile),
            ownFile(track)?.let { LyricsOption(it, fromFile = true) },
            dao.get(track.id.value)?.lyrics()?.let { LyricsOption(it) },
        ).filter { it.lyrics != Lyrics.None }.distinctBy { it.lyrics }
        return withContext(Dispatchers.Default) {
            // An answer like one that is here is that one, now with its names.
            val found = search(track).mapNotNull { f ->
                val like = here.firstOrNull { LyricsMatch.alike(it.lyrics, f.lyrics) }
                if (like == null) f else f.copy(lyrics = like.lyrics).takeUnless { like.fromFile }
            }.distinctBy { it.lyrics }
            here.filter { h -> found.none { it.lyrics == h.lyrics } } + found
        }
    }

    private suspend fun search(track: Track): List<LyricsOption> {
        val (title, artist) = LyricsMatch.query(track)
        if (title.isBlank()) return emptyList()
        val records = source.search(title, artist)
        val found = LyricsMatch.options(track, records)
        if (found.size > 1 || artist.isBlank()) return found
        // Added under another spelling of the artist, perhaps. The listener sees the names.
        val more = try {
            source.search(title, "")
        } catch (e: IOException) {
            if (found.isEmpty()) throw e
            emptyList()
        }
        return LyricsMatch.options(track, records + more)
    }

    /** The lyrics file next to a device song. */
    private fun ownFile(track: Track): Lyrics? {
        val text = (if (track.id.isLocal) sidecar(track) else null) ?: return null
        val lines = LrcParser.parse(text)
        return if (lines.isNotEmpty()) Lyrics.Synced(lines) else Lyrics.Plain(text.trim())
    }

    private suspend fun found(track: Track): Lyrics {
        val stored = dao.get(track.id.value)
        if (stored != null) {
            val fresh = when (stored.kind) {
                KIND_SYNCED, KIND_WORDS -> true
                KIND_NONE -> stored.fetchedAt >= rulesSince && now() - stored.fetchedAt < NONE_TTL_MS
                else -> stored.fetchedAt >= rulesSince
            }
            if (fresh) stored.lyrics()?.let { return it }
        }
        val (lyrics, kind) = try {
            fetch(track)
        } catch (e: IOException) {
            // Older plain text is still better than an error.
            if (stored?.kind == KIND_PLAIN) return Lyrics.Plain(stored.body)
            throw e
        } ?: return Lyrics.None
        if (track.durationMs == null) {
            // Which version this is, is unknown: its timing would be a guess. Not stored either.
            return if (lyrics is Lyrics.Synced) Lyrics.Plain(lyrics.lines.joinToString("\n") { it.text }.trim()) else lyrics
        }
        dao.put(LyricsEntity(track.id.value, kind, lyrics.body(), now()))
        dao.trim(MAX_CACHED)
        return lyrics
    }

    /** The lyrics and how to store them. Null when there is nothing to ask for (a file without an artist). */
    private suspend fun fetch(track: Track): Pair<Lyrics, String>? {
        val (title, artist) = LyricsMatch.query(track)
        if (title.isBlank() || artist.isBlank()) return null
        val exact = source.get(title, artist, track.durationMs?.div(1000))?.takeIf { LyricsMatch.accepts(track, it) }
        if (exact != null && !exact.instrumental && !exact.synced.isNullOrBlank()) {
            return withContext(Dispatchers.Default) { LyricsMatch.toLyrics(exact) }.let { it to it.kind() }
        }
        // Only plain text or nothing: another record of the song may be timed.
        val found = try {
            source.search(title, artist)
        } catch (e: IOException) {
            if (exact == null) throw e
            emptyList()
        }
        return withContext(Dispatchers.Default) {
            val all = listOfNotNull(exact) + found
            val lyrics = LyricsMatch.withWords(track, all) ?: LyricsMatch.best(track, all)?.let(LyricsMatch::toLyrics) ?: Lyrics.None
            // All there is was looked at.
            lyrics to if (lyrics is Lyrics.Synced) KIND_WORDS else lyrics.kind()
        }
    }

    private fun LyricsEntity.lyrics() = read(kind, body)

    private fun LyricsChoiceEntity.lyrics() = read(kind, body)

    /** Null when timed lyrics have no line left that can be read. */
    private fun read(kind: String, body: String): Lyrics? = when (kind) {
        KIND_SYNCED, KIND_WORDS -> LrcParser.parse(body).takeIf { it.isNotEmpty() }?.let { Lyrics.Synced(it) }
        KIND_PLAIN -> Lyrics.Plain(body)
        else -> Lyrics.None
    }

    private fun Lyrics.kind() = when (this) {
        is Lyrics.Synced -> KIND_SYNCED
        is Lyrics.Plain -> KIND_PLAIN
        Lyrics.None -> KIND_NONE
    }

    private fun Lyrics.body() = when (this) {
        is Lyrics.Synced -> LrcParser.write(lines)
        is Lyrics.Plain -> text
        Lyrics.None -> ""
    }

    companion object {
        const val KIND_SYNCED = "synced"

        /** Timed lines too, after looking for the time of every word: with those, where there were any. */
        const val KIND_WORDS = "words"
        const val KIND_PLAIN = "plain"
        const val KIND_NONE = "none"

        /** Of a choice only: the song's own .lrc file, moved. */
        const val KIND_FILE = "file"

        /** "No lyrics" is asked again after a week; found lyrics are kept. */
        const val NONE_TTL_MS = 7L * 24 * 60 * 60 * 1000

        /** Songs keep getting word times there: where there were none, a month later there may be. */
        const val WORDS_TTL_MS = 30L * 24 * 60 * 60 * 1000

        /** Lyrics kept on the device; older ones are fetched again when needed. */
        const val MAX_CACHED = 300
    }
}
