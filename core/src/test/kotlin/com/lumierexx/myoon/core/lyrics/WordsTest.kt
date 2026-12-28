// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.lyrics

import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The time of every word. The songs here are made up. */
class WordsTest {
    private val track = Track(TrackId("x"), "Lampu Kamar", "Kotak Kertas", durationMs = 60_000)

    /** As LRCLIB writes it, with every kind of quotes. */
    private val file = """
        version: '1.0'
        metadata:
          title: Lampu Kamar
          artist: Kotak Kertas
          duration_ms: 60000
          instrumental: false
        lines:
        - text: Lampu kamar menyala
          start_ms: 1000
          end_ms: 4000
          words:
          - text: 'Lampu '
            start_ms: 1000
          - text: 'kamar '
            start_ms: 1500
          - text: menyala
            start_ms: 2100
        - text: 'Kata ''nanti'', kata esok'
          start_ms: 4000
          end_ms: 8000
          words:
          - text: 'Kata '
            start_ms: 4000
            end_ms: 4300
          - text: '''nanti'', '
            start_ms: 4500
            end_ms: 5400
          - text: "kata "
            start_ms: 5500
            end_ms: 5700
          - text: "\u0065sok"
            start_ms: 5900
            end_ms: 7600
        plain: |-
          Lampu kamar menyala
          Kata 'nanti', kata esok
    """.trimIndent()

    private val timed = "[00:01.00]Lampu kamar menyala\n[00:04.10]Kata nanti, kata esok"

    private fun words(line: LyricLine) = line.words.map { Triple(line.text.substring(it.start, it.end), it.timeMs, it.endMs) }

    private fun cand(words: String? = file, synced: String? = timed, sec: Double = 60.0, title: String = track.title) =
        LyricsCandidate(title, track.artist, sec, false, null, synced, words)

    private fun at(shift: Long) = Regex("(start|end)_ms: (\\d+)").replace(file) { "${it.groupValues[1]}_ms: ${it.groupValues[2].toLong() + shift}" }

    @Test
    fun everyWordHasItsPlaceAndTime() {
        val (first, second) = WordFile.parse(file)
        assertEquals("Lampu kamar menyala", first.text)
        assertEquals(listOf(Triple("Lampu", 1_000L, null), Triple("kamar", 1_500L, null), Triple("menyala", 2_100L, null)), words(first))
        assertEquals("Kata 'nanti', kata esok", second.text)
        assertEquals(
            listOf(Triple("Kata", 4_000L, 4_300L), Triple("'nanti',", 4_500L, 5_400L), Triple("kata", 5_500L, 5_700L), Triple("esok", 5_900L, 7_600L)),
            words(second),
        )
    }

    /** Korean and Japanese words come in parts, without a space between them. */
    @Test
    fun partsOfAWordStayTogether() {
        val line = WordFile.parse(
            "lines:\n- text: 나무 아래\n  start_ms: 0\n  words:\n  - text: 나\n    start_ms: 0\n  - text: '무 '\n    start_ms: 300\n  - text: 아\n    start_ms: 700\n  - text: 래\n    start_ms: 900",
        ).single()
        assertEquals("나무 아래", line.text)
        assertEquals(listOf(0 to 1, 1 to 2, 3 to 4, 4 to 5), line.words.map { it.start to it.end })
        assertEquals(line, LrcParser.parse(LrcParser.write(listOf(line))).single())
    }

    @Test
    fun aLineWhoseWordsCannotBeRightIsSungAsAWhole() {
        fun lineWith(change: (String) -> String) = WordFile.parse(change(file)).first()
        val whole = LyricLine(1_000, "Lampu kamar menyala")
        assertEquals("a word without a time", whole, lineWith { it.replace("\n    start_ms: 1500", "") })
        assertEquals("backwards", whole, lineWith { it.replace("start_ms: 2100", "start_ms: 1400") })
        assertEquals("other words", whole, lineWith { it.replace("text: menyala", "text: padam") })
        assertEquals("all at once", whole, lineWith { it.replace("start_ms: 1500", "start_ms: 1010").replace("start_ms: 2100", "start_ms: 1020") })
        assertEquals("long before the line", 1_600L, lineWith { it.replaceFirst("start_ms: 1000", "start_ms: 1600") }.timeMs)
        assertTrue(lineWith { it.replaceFirst("start_ms: 1000", "start_ms: 1600") }.words.isEmpty())
        assertEquals("the line begins with its first word", 1_000L, lineWith { it.replaceFirst("start_ms: 1000", "start_ms: 1300") }.timeMs)
    }

    @Test
    fun whatIsNotUnderstoodGivesNothing() {
        val strange = listOf(
            "", "lines:", "lines: []", "{}", "bukan apa-apa",
            file.replace("start_ms: 1500", "start_ms: satu"),
            file.replace("start_ms: 1500", "start_ms: -5"),
            file.replace("start_ms: 1500", "start_ms: 99999999999999999999"),
            file.replace("- text: Lampu kamar menyala", "- text: |-\n    Lampu kamar menyala"),
            file.replace("- text: Lampu kamar menyala", "- text: Lampu kamar\n    menyala"),
            file.replace("'Lampu '", "'Lampu "),
            file.replace("\\u0065sok", "\\u00"),
            file.replace("\\u0065sok", "\\q"),
            file.replace("  words:\n  - text: 'Lampu '", "\twords:\n  - text: 'Lampu '"),
            "lines:\n  words:\n  - text: a\n    start_ms: 1",
            "lines:\n" + "- text: a\n  start_ms: 1\n".repeat(10_000),
        )
        for (s in strange) assertTrue(s.take(80), WordFile.parse(s).none { it.words.isNotEmpty() && it.text.startsWith("Lampu") } && LyricsMatch.toLyrics(cand(s)) == LyricsMatch.toLyrics(cand(null)))
        // A field added later is no reason to give up.
        assertTrue(WordFile.parse(file.replace("  end_ms: 4000", "  end_ms: 4000\n  singer: Satu")).first().words.isNotEmpty())
    }

    @Test
    fun wordsAreUsedOnlyWhenTheyFitTheTimedLines() {
        fun hasWords(c: LyricsCandidate) = (LyricsMatch.toLyrics(c) as Lyrics.Synced).hasWords
        assertTrue(hasWords(cand()))
        assertTrue(hasWords(cand(at(400))))
        assertFalse("half a second and more away", hasWords(cand(at(900))))
        assertFalse("another song with the same times", hasWords(cand(synced = "[00:01.00]Hujan turun di jalan\n[00:04.10]Pulang sebelum malam")))
        assertFalse("half of the lines", hasWords(cand(synced = "$timed\n[00:12.00]Baris tiga\n[00:16.00]Baris empat")))
        // The timed lines stay as they were.
        assertEquals(LrcParser.parse(timed), (LyricsMatch.toLyrics(cand(at(900))) as Lyrics.Synced).lines)
    }

    @Test
    fun theBestRecordWithWordsIsChosen() {
        fun first(vararg c: LyricsCandidate) = LyricsMatch.withWords(track, c.toList())?.lines?.first()?.timeMs
        val noEnds = file.replace(Regex("\n    end_ms: \\d+"), "")
        val allEnds = file.replace("start_ms: 1500", "start_ms: 1500\n    end_ms: 1900").replace("- text: menyala\n    start_ms: 2100", "- text: menyala\n    start_ms: 2100\n    end_ms: 3000")
        val later = "[00:01.20]Lampu kamar menyala\n[00:04.30]Kata nanti, kata esok"
        fun moved(f: String) = Regex("start_ms: 1000").replace(f, "start_ms: 1200")
        assertNull(first())
        assertNull("no words", first(cand(null)))
        assertNull("another song", first(cand(title = "Lampu Jalan")))
        assertNull("another length", first(cand(sec = 70.0)))
        assertNull("length unknown", LyricsMatch.withWords(track.copy(durationMs = null), listOf(cand())))
        assertEquals("knows where words end", 1_200L, first(cand(noEnds), cand(moved(allEnds), later)))
        assertEquals("of the same length", 1_000L, first(cand(moved(allEnds), later, sec = 62.5), cand(noEnds)))
    }

    /** "Enhanced" LRC, in files of one's own and in what the app stores. */
    @Test
    fun lrcWithWordTimesIsReadAndWritten() {
        val lines = LrcParser.parse("[offset:+100]\n[00:01.10] <00:01.10> Lampu <00:01.60> kamar <00:02.20> menyala <00:03.10>\n[00:05.10]Tanpa waktu <3\n[00:09.10][00:20.10]<00:09.10>Lagi <00:09.60>lagi")
        assertEquals(listOf("Lampu kamar menyala", "Tanpa waktu <3", "Lagi lagi", "Lagi lagi"), lines.map { it.text })
        assertEquals(listOf(Triple("Lampu", 1_000L, null), Triple("kamar", 1_500L, null), Triple("menyala", 2_100L, 3_000L)), words(lines[0]))
        assertTrue("a line that comes back has one set of times", lines.drop(1).all { it.words.isEmpty() })
        assertEquals(listOf(1_000L, 5_000L, 9_000L, 20_000L), lines.map { it.timeMs })
        val all = WordFile.parse(file) + lines
        assertEquals(all.sortedBy { it.timeMs }, LrcParser.parse(LrcParser.write(all)))
    }

    @Test
    fun theLightFollowsTheRealTimes() {
        val (first, second) = WordFile.parse(file)
        assertEquals(-1, WordTimes.at(first, 999))
        assertEquals(0, WordTimes.at(first, 1_000))
        assertEquals(2, WordTimes.at(first, 60_000))
        // Its end is not known: it lights up at once and waits for the next one.
        assertEquals(0f, WordTimes.lit(first, 0, 1_000), 0f)
        assertEquals(1f, WordTimes.lit(first, 0, 1_000 + WordTimes.SWEEP_MS), 0f)
        assertEquals(0f, WordTimes.lit(first, 1, 1_400), 0f)
        // Sung for 900 ms.
        assertEquals(0.5f, WordTimes.lit(second, 1, 4_950), 0.001f)
        assertEquals(1f, WordTimes.lit(second, 1, 5_400), 0f)
        // Two at the same moment, or one that ends as it begins.
        val quick = LyricLine(0, "a b", listOf(LyricWord(0, 0, 1), LyricWord(0, 2, 3, 0)))
        assertEquals(listOf(1f, 1f), listOf(WordTimes.lit(quick, 0, 0), WordTimes.lit(quick, 1, 0)))
    }
}
