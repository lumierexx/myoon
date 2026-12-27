// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.discover

/**
 * A song's name as shown on screen: "Selamanya" by "Rona Utara, Kala Embun" for the upload
 * "Rona Utara, Kala Embun - Selamanya (Official Lyric Video)" by "Rona Utara". Only for
 * showing: storage, history and lyric matching keep the catalog's own words.
 *
 * What changes the song stays (remix, live, acoustic, cover, sped up, slowed, instrumental,
 * feat.), and so does everything these rules are not sure about.
 */
data class SongName(val title: String, val artist: String) {
    companion object {
        fun of(title: String, uploader: String): SongName {
            val plain = withoutUploadWords(title)
            val prefix = Mixer.TITLE_ARTIST.find(plain) ?: return SongName(plain, uploader)
            val first = prefix.groupValues[1].trim()
            val rest = plain.substring(prefix.range.last + 1).trim()
            // "Hindia - Live": what is left would not be a name.
            if (key(first).isEmpty() || key(rest.replace(VERSION, "").replace(FILLER, "")).isEmpty()) return SongName(plain, uploader)
            return when {
                credits(first, uploader) -> SongName(rest, if (key(first) == key(uploader)) uploader else first)
                // The other way round, "Merawat - Hindia" uploaded by Hindia.
                key(rest) == channelKey(uploader) && !VERSION.containsMatchIn(first) -> SongName(first, uploader)
                // A label or channel: the title knows better who sings.
                !Artists.isArtistName(uploader) && uploader.isNotBlank() && Artists.isArtistName(first) && !VERSION.containsMatchIn(first) -> SongName(rest, first)
                else -> SongName(plain, uploader)
            }
        }

        /** "(Official Video)", "[MV]", "| Official Audio" and the like go; the rest stays as it is written. */
        private fun withoutUploadWords(title: String): String {
            var t = title.replace(BRACKETS) { if (isUploadNote(it.value)) " " else it.value }
            t = t.replace(TAIL) { if (isUploadNote(it.value)) "" else it.value }
            t = t.replace(BARE_TAIL, "")
            t = t.replace(SPACES, " ").trim().trimEnd('-', '–', '—', '|').trim()
            return if (key(t).isEmpty()) title.trim() else t
        }

        /** Nothing but words about the upload, and at least one that says what it is. */
        private fun isUploadNote(s: String): Boolean {
            val words = s.lowercase().split(NOT_WORD).filter { it.isNotEmpty() }
            return words.any { it in KINDS } && words.all { it in KINDS || it in AROUND }
        }

        /** [names] ("Rona Utara, Kala Embun") includes the uploader. */
        private fun credits(names: String, uploader: String): Boolean {
            val by = channelKey(uploader).ifEmpty { return false }
            return key(names) == by || names.split(Mixer.ARTIST_SEPARATORS).any { key(it) == by } ||
                // Uploader "Rona Utara, Kala Embun", title "Rona Utara - …".
                uploader.split(Mixer.ARTIST_SEPARATORS).any { key(it) == key(names) }
        }

        private fun key(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

        /** "RonaUtaraVEVO", "Hindia Official" and "Tulus - Topic" are the artists' own channels. */
        internal fun channelKey(uploader: String): String = key(uploader.replace(CHANNEL, "")).ifEmpty { key(uploader) }

        private val CHANNEL = Regex("""(vevo|\s+-\s+topic|\s+(official|music|musik|channel|tv))\s*$""", RegexOption.IGNORE_CASE)
        private val BRACKETS = Regex("""\s*(\([^()]*\)|\[[^\[\]]*]|【[^【】]*】)""")
        private val TAIL = Regex("""\s*([|｜]|\s[-–—]\s)[^|｜]*$""")
        private val BARE_TAIL = Regex("""\s+official\s+((music|lyrics?|audio)\s+)?(video|audio|visuali[sz]er|mv|clip)\s*$""", RegexOption.IGNORE_CASE)
        private val SPACES = Regex("""\s+""")
        private val NOT_WORD = Regex("""[^\p{L}\p{N}/]+""")
        private val KINDS = setOf("official", "video", "audio", "lyric", "lyrics", "lirik", "visualizer", "visualiser", "mv", "m/v", "clip", "klip", "videoclip", "hd", "hq", "4k")
        private val AROUND = setOf("music", "musik", "vidio", "resmi", "full", "with", "dan", "and", "in", "uhd", "1080p", "720p", "original", "version", "versi")

        /** Words that make it another recording. */
        private val VERSION = Regex(
            """\b(remix|rmx|live|slowed|sped up|speed up|acoustic|akustik|instrumental|karaoke|cover|reverb|mashup|nightcore|medley|demo|remaster(ed)?|ft\.?|feat\.?)(?=\W|$)""",
            RegexOption.IGNORE_CASE,
        )
        private val FILLER = Regex("""\b(version|versi|session|at|from|the|\d{4})\b""", RegexOption.IGNORE_CASE)
    }
}
