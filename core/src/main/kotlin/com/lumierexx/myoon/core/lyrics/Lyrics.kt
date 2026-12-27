// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.lyrics

import com.lumierexx.myoon.core.discover.Mixer
import com.lumierexx.myoon.core.model.Track
import java.util.regex.Pattern
import kotlin.math.abs

/** One timed line of synced lyrics. */
data class LyricLine(val timeMs: Long, val text: String)

/** Lyrics of one song as Myōon shows them. */
sealed interface Lyrics {
    data class Synced(val lines: List<LyricLine>) : Lyrics
    data class Plain(val text: String) : Lyrics

    /** No lyrics, an instrumental, or a match too doubtful to show. */
    data object None : Lyrics
}

/** Lyrics as one song shows them: [shiftMs] later than written, set by ear. [fromFile]: the song's own .lrc file. */
data class SongLyrics(val lyrics: Lyrics, val shiftMs: Long = 0, val fromFile: Boolean = false) {
    /** When in the song each line begins. */
    val lineStarts: List<Long>
        get() = (lyrics as? Lyrics.Synced)?.lines.orEmpty().filter { it.text.isNotBlank() }.map { it.timeMs + shiftMs }
}

/** Lyrics the listener can choose for a song. [record]: under which names they were added; null for what the phone already has. */
data class LyricsOption(val lyrics: Lyrics, val record: LyricsCandidate? = null, val fromFile: Boolean = false) {
    /** The first words, which is how one knows a song. */
    val opening: String = when (lyrics) {
        is Lyrics.Synced -> lyrics.lines.asSequence().map { it.text }
        is Lyrics.Plain -> lyrics.text.lineSequence()
        Lyrics.None -> emptySequence()
    }.map { it.trim() }.filter { line -> line.any(Char::isLetter) }.take(2).joinToString(" / ").take(MAX_OPENING)

    private companion object {
        const val MAX_OPENING = 160
    }
}

/** A lyrics record from a source such as LRCLIB. */
data class LyricsCandidate(
    val title: String,
    val artist: String,
    val durationSec: Double?,
    val instrumental: Boolean,
    val plain: String?,
    val synced: String?,
)

object LrcParser {
    /** Text of an .lrc file: by its byte-order mark, else UTF-8, else Windows-1252. Null when there is no text. */
    fun decode(bytes: ByteArray): String? {
        fun starts(vararg mark: Int) = bytes.size >= mark.size && mark.indices.all { bytes[it] == mark[it].toByte() }
        val text = when {
            starts(0xEF, 0xBB, 0xBF) -> String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
            starts(0xFF, 0xFE) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            starts(0xFE, 0xFF) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            else -> runCatching { Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString() }
                .getOrElse { String(bytes, java.nio.charset.Charset.forName("windows-1252")) }
        }
        return text.takeIf { it.isNotBlank() }
    }

    /** One right after the other from the start of the line (\G), so that one matcher finds them all: on Android each new one copies the line. */
    private val STAMP = Pattern.compile("""\G\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val OFFSET = Regex("""^\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)

    /** The most a song may hold, every line counted with its stamp. Real ones stay under 20,000. */
    private const val MAX_TOTAL = 200_000

    /** An offset is a correction by ear. */
    private const val MAX_OFFSET_MS = 600_000L

    /**
     * Parses LRC text: several stamps per line allowed, metadata tags skipped, sorted by time. The text of a line
     * comes once per stamp, so a small file can hold an endless one: beyond [MAX_TOTAL] it counts as empty.
     */
    fun parse(lrc: String): List<LyricLine> {
        var offset = 0L
        var total = 0L
        val out = ArrayList<LyricLine>()
        for (raw in lrc.lineSequence()) {
            val line = raw.trim()
            val shift = OFFSET.find(line)
            if (shift != null) {
                offset = shift.groupValues[1].toLongOrNull()?.takeIf { abs(it) <= MAX_OFFSET_MS } ?: 0
                continue
            }
            val stamp = STAMP.matcher(line)
            val times = ArrayList<Long>()
            var end = 0
            while (stamp.find()) {
                val frac = stamp.group(3).orEmpty()
                val fracMs = if (frac.isEmpty()) 0 else frac.padEnd(3, '0').toLong()
                // A positive LRC offset shows lyrics earlier.
                times += (stamp.group(1)!!.toLong() * 60_000 + stamp.group(2)!!.toLong() * 1_000 + fracMs - offset).coerceAtLeast(0)
                end = stamp.end()
            }
            val text = line.substring(end).trim()
            total += times.size * (text.length + 10L)
            if (total > MAX_TOTAL) return emptyList()
            times.mapTo(out) { LyricLine(it, text) }
        }
        return out.sortedBy { it.timeMs }
    }

    /** Index of the line being sung at [positionMs], or -1 before the first line. */
    fun activeIndex(lines: List<LyricLine>, positionMs: Long): Int {
        var lo = 0
        var hi = lines.lastIndex
        var found = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (lines[mid].timeMs <= positionMs) {
                found = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return found
    }
}

/**
 * Decides whether a lyrics record belongs to the playing song. Doubtful means
 * "show nothing": wrong lyrics are worse than none.
 */
object LyricsMatch {
    /** Allowed length difference when both lengths are known. */
    const val MAX_DURATION_DIFF_SEC = 3.0

    fun accepts(track: Track, c: LyricsCandidate): Boolean {
        val trackSec = track.durationMs?.div(1000.0)
        if (trackSec != null && c.durationSec != null && abs(trackSec - c.durationSec) > MAX_DURATION_DIFF_SEC) return false
        // Without both lengths the names must agree exactly.
        val strict = trackSec == null || c.durationSec == null
        // A remix, live take or cover has other timing (or words): doubtful.
        if (markers(track.title) != markers(c.title)) return false
        val wantTitle = Mixer.songKey(track)
        val gotTitle = Mixer.songKey(Track(track.id, c.title, c.artist))
        val titleOk = if (strict) wantTitle == gotTitle else wantTitle == gotTitle || closeEnough(wantTitle, gotTitle)
        if (!titleOk) return false
        val wantArtist = normalize(Mixer.artistOf(track))
        val whole = wholeName(c.artist)
        val gotArtists = c.artist.split(Regex("""\s*(?:,|&|\bfeat\.?|\bft\.|\bx\b|\band\b)\s*""", RegexOption.IGNORE_CASE)).map(::normalize)
        val uploader = normalize(track.artist)
        // The whole name first: "Belle and Sebastian" is one artist, not two.
        if (whole.isNotEmpty() && (whole == wholeName(Mixer.titleArtist(track.title) ?: track.artist) || whole == wholeName(track.artist))) return true
        return gotArtists.any { it.isNotEmpty() && (it == wantArtist || it == uploader) }
    }

    /** The cleaned query for a source: title without uploads' decorations, and the artist. */
    fun query(track: Track): Pair<String, String> {
        val title = Mixer.songTitle(track.title).ifEmpty { track.title }
        val artist = Mixer.primaryArtist(Mixer.titleArtist(track.title) ?: track.artist)
        return title to artist
    }

    /** Pick among the accepted ones: timed lyrics before plain text, then the closest length. */
    fun best(track: Track, candidates: List<LyricsCandidate>): LyricsCandidate? {
        val ok = candidates.filter { accepts(track, it) && (it.instrumental || !it.synced.isNullOrBlank() || !it.plain.isNullOrBlank()) }
        val sec = track.durationMs?.div(1000.0)
        return ok.minWithOrNull(
            compareBy<LyricsCandidate> { c ->
                when {
                    c.instrumental -> 2
                    c.synced.isNullOrBlank() -> 1
                    else -> 0
                }
            }.thenBy { c -> if (sec == null) 0.0 else c.durationSec?.let { abs(it - sec) } ?: Double.MAX_VALUE },
        )
    }

    /**
     * What the listener can choose from when the lyrics shown are not the right ones. Their names are shown with
     * them, so here a doubtful match is allowed: first those that pass as this song, then timed ones, then the
     * closest in length. Those that are [alike] are one choice.
     */
    fun options(track: Track, candidates: List<LyricsCandidate>): List<LyricsOption> {
        val sec = track.durationMs?.div(1000.0)
        fun off(c: LyricsCandidate) = if (sec == null || c.durationSec == null) Double.MAX_VALUE else abs(c.durationSec - sec)
        val sorted = candidates.map { it to accepts(track, it) }
            .sortedWith(compareBy({ (_, same) -> !same }, { (c, _) -> c.synced.isNullOrBlank() }, { (c, _) -> off(c) }))
        val kept = mutableListOf<Pair<Sung, LyricsOption>>()
        for ((c, _) in sorted) {
            if (kept.size == MAX_OPTIONS) break
            val lyrics = toLyrics(c).takeIf { it != Lyrics.None } ?: continue
            val sung = Sung(lyrics)
            if (kept.none { it.first.like(sung) }) kept += sung to LyricsOption(lyrics, c)
        }
        return kept.map { it.second }
    }

    /** As many as LRCLIB sends for one question. */
    private const val MAX_OPTIONS = 20

    /** The same words, with every line beginning at nearly the same moment: nothing to choose between. */
    fun alike(a: Lyrics, b: Lyrics): Boolean = Sung(a).like(Sung(b))

    private const val SAME_MOMENT_MS = 500L

    /** Lyrics without what is not sung: signs, capitals and empty lines. */
    private class Sung(lyrics: Lyrics) {
        private val timed = lyrics is Lyrics.Synced
        private val lines = when (lyrics) {
            is Lyrics.Synced -> lyrics.lines.map { it.timeMs to words(it.text) }.filter { it.second.isNotEmpty() }
            is Lyrics.Plain -> listOf(0L to words(lyrics.text))
            Lyrics.None -> emptyList()
        }

        private fun words(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

        fun like(o: Sung) = timed == o.timed && lines.size == o.lines.size &&
            lines.indices.all { lines[it].second == o.lines[it].second && abs(lines[it].first - o.lines[it].first) <= SAME_MOMENT_MS }
    }

    /** What to show for an accepted record. */
    fun toLyrics(c: LyricsCandidate): Lyrics {
        if (c.instrumental) return Lyrics.None
        c.synced?.takeIf { it.isNotBlank() }?.let { s ->
            val lines = LrcParser.parse(s)
            if (lines.any { it.text.isNotBlank() }) return Lyrics.Synced(lines)
        }
        c.plain?.takeIf { it.isNotBlank() }?.let { return Lyrics.Plain(it.trim()) }
        return Lyrics.None
    }

    /** "Belle & Sebastian" and "Belle and Sebastian" alike. */
    private fun wholeName(s: String) = normalize(s.replace("&", " and "))

    private fun normalize(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    private val VERSION_MARKERS = Regex(
        """\b(remix|live|slowed|sped up|speed up|acoustic|akustik|instrumental|karaoke|cover|reverb|mashup|nightcore)\b""",
        RegexOption.IGNORE_CASE,
    )

    private fun markers(title: String): Set<String> =
        VERSION_MARKERS.findAll(title).map { it.value.lowercase().replace("akustik", "acoustic").replace("speed up", "sped up") }.toSet()

    /** One title contains the other ("Terikat" vs "Terikat Live Session" is not enough: needs most of it). */
    private fun closeEnough(a: String, b: String): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        val (short, long) = if (a.length <= b.length) a to b else b to a
        return long.contains(short) && short.length * 10 >= long.length * 7
    }
}
