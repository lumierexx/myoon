// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.lyrics

import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsTest {
    private val terikat = Track(TrackId("x"), "Terikat", "Nadin Amizah", durationMs = 316_000)

    private fun cand(title: String = "Terikat", artist: String = "Nadin Amizah", sec: Double? = 316.0, synced: String? = "[00:01.00]a", plain: String? = "a", instrumental: Boolean = false) =
        LyricsCandidate(title, artist, sec, instrumental, plain, synced)

    @Test
    fun parsesStampsFractionsMultiStampsAndOffset() {
        val lines = LrcParser.parse(
            """
            [ar:Someone]
            [offset:+500]
            [00:12.34]Satu
            [00:05.1][01:00.123]Dua
            [00:20]
            """.trimIndent(),
        )
        assertEquals(listOf(4_600L, 11_840L, 19_500L, 59_623L), lines.map { it.timeMs })
        assertEquals(listOf("Dua", "Satu", "", "Dua"), lines.map { it.text })
    }

    /** The text of a line comes once for each of its stamps. */
    @Test
    fun aSmallFileCannotUnfoldWithoutEnd() {
        assertEquals(emptyList<LyricLine>(), LrcParser.parse("[0:1]".repeat(10_000) + "a".repeat(49_000)))
        assertEquals(emptyList<LyricLine>(), LrcParser.parse("[0:1]".repeat(200_000)))
        // A long song still fits: a line that comes 30 times, and 400 others.
        val song = "[0:01]".repeat(30) + "a".repeat(80) + (1..400).joinToString("") { "\n[${it / 60}:${it % 60}]" + "b".repeat(80) }
        assertEquals(430, LrcParser.parse(song).size)
    }

    @Test
    fun anImpossibleOffsetIsNone() = assertEquals(listOf(LyricLine(1_000, "a")), LrcParser.parse("[offset:99999999999999999999]\n[0:01]a"))

    @Test
    fun activeIndexFollowsPosition() {
        val lines = listOf(LyricLine(1_000, "a"), LyricLine(5_000, "b"), LyricLine(9_000, "c"))
        assertEquals(-1, LrcParser.activeIndex(lines, 500))
        assertEquals(0, LrcParser.activeIndex(lines, 1_000))
        assertEquals(1, LrcParser.activeIndex(lines, 8_999))
        assertEquals(2, LrcParser.activeIndex(lines, 60_000))
        assertEquals(-1, LrcParser.activeIndex(emptyList(), 10))
    }

    @Test
    fun acceptsTheSameSongWithinThreeSeconds() {
        assertTrue(LyricsMatch.accepts(terikat, cand(sec = 318.5)))
        assertTrue(LyricsMatch.accepts(terikat, cand(title = "Terikat", artist = "Nadin Amizah, Someone")))
        val upload = Track(TrackId("y"), "Hindia - Merawat ft. Rara Sekar (Official Music Video)", "Sun Eater", durationMs = 397_000)
        assertTrue(LyricsMatch.accepts(upload, cand("Merawat", "Hindia", 396.0)))
    }

    @Test
    fun doubtfulMatchesAreRejected() {
        assertFalse("length", LyricsMatch.accepts(terikat, cand(sec = 330.0)))
        assertFalse("artist", LyricsMatch.accepts(terikat, cand(artist = "Somebody Else")))
        assertFalse("title", LyricsMatch.accepts(terikat, cand(title = "Terikat (Remix by DJ Panjang Sekali)")))
        // Without a length on either side only an exact title counts.
        assertFalse(LyricsMatch.accepts(terikat, cand(title = "Terikat Live", sec = null)))
        assertTrue(LyricsMatch.accepts(terikat, cand(sec = null)))
    }

    @Test
    fun bestPicksClosestLengthAmongAccepted() {
        val far = cand(sec = 318.9)
        val near = cand(sec = 316.2)
        val wrong = cand(artist = "X", sec = 316.0)
        assertEquals(near, LyricsMatch.best(terikat, listOf(far, wrong, near)))
        assertNull(LyricsMatch.best(terikat, listOf(wrong)))
    }

    @Test
    fun preferSyncedThenPlainInstrumentalIsNone() {
        assertTrue(LyricsMatch.toLyrics(cand()) is Lyrics.Synced)
        assertEquals(Lyrics.Plain("baris"), LyricsMatch.toLyrics(cand(synced = null, plain = " baris ")))
        assertEquals(Lyrics.None, LyricsMatch.toLyrics(cand(instrumental = true)))
        assertEquals(Lyrics.None, LyricsMatch.toLyrics(cand(synced = "", plain = "")))
    }

    @Test
    fun queryCleansUploadTitles() {
        val upload = Track(TrackId("y"), "Hindia - Merawat ft. Rara Sekar (Official Music Video)", "Sun Eater")
        assertEquals("Merawat" to "Hindia", LyricsMatch.query(upload))
        assertEquals("Terikat" to "Nadin Amizah", LyricsMatch.query(terikat))
    }

    @Test
    fun uploadDecorationsAreNotPartOfTheTitle() {
        fun q(title: String, artist: String = "Channel") = LyricsMatch.query(Track(TrackId("z"), title, artist))
        assertEquals("Shape of You" to "Ed Sheeran", q("Ed Sheeran - Shape of You | Official Lyric Video"))
        assertEquals("Hello" to "Adele", q("Adele - Hello Official Music Video"))
        assertEquals("99 Problems" to "Jay-Z", q("Jay-Z - 99 Problems"))
        assertEquals("Bohemian Rhapsody" to "Queen", q("Bohemian Rhapsody - Remastered 2011", "Queen"))
        assertEquals("Merawat" to "Hindia", q("Hindia - Merawat ft Rara Sekar"))
        // Ordinary titles stay whole.
        assertEquals("Video Lama" to "Laras Senja", q("Video Lama", "Laras Senja"))
        assertEquals("6 ft Under" to "Anak", q("6 ft Under", "Anak"))
        assertEquals("Official" to "Anak", q("Official", "Anak"))
    }

    @Test
    fun anArtistNamedWithAndIsOneArtist() {
        val t = Track(TrackId("b"), "Piazza", "Belle and Sebastian", durationMs = 200_000)
        assertTrue(LyricsMatch.accepts(t, cand(title = "Piazza", artist = "Belle and Sebastian", sec = 200.0)))
        assertTrue(LyricsMatch.accepts(t, cand(title = "Piazza", artist = "Belle & Sebastian", sec = 200.0)))
        assertFalse(LyricsMatch.accepts(t, cand(title = "Piazza", artist = "Orang Lain", sec = 200.0)))
    }

    @Test
    fun timedLyricsComeBeforeACloserPlainText() {
        val plain = cand(sec = 316.0, synced = null)
        val timed = cand(sec = 317.5)
        assertEquals(timed, LyricsMatch.best(terikat, listOf(plain, timed)))
    }

    @Test
    fun lrcFilesAreDecodedByTheirMark() {
        val text = "[00:01.00]Café"
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        assertEquals(text, LrcParser.decode(text.toByteArray()))
        assertEquals(text, LrcParser.decode(bom + text.toByteArray()))
        assertEquals(text, LrcParser.decode(byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + text.toByteArray(Charsets.UTF_16LE)))
        assertEquals(text, LrcParser.decode(text.toByteArray(Charsets.ISO_8859_1)))
        assertNull(LrcParser.decode(bom))
    }

    /** To choose from: the likeliest first, doubtful ones too, and what is alike only once. */
    @Test
    fun optionsBeginWithTheLikeliest() {
        val song = Track(TrackId("s"), "Terikat", "Nadin Amizah", durationMs = 316_000)
        val plain = cand(synced = null, plain = "kata saja")
        val near = cand(artist = "Orang Lain", sec = 320.0, synced = "[00:02.00]dekat")
        val far = cand(sec = 200.0, synced = "[00:02.00]jauh")
        val unknown = cand(artist = "Orang Lain", sec = null, synced = "[00:02.00]tanpa panjang")
        val given = listOf(unknown, far, cand(instrumental = true), plain, cand(synced = null, plain = " "), near, cand(sec = 315.0), cand(sec = 314.0, synced = "[0:01]a"))
        assertEquals(listOf(cand(sec = 315.0), plain, near, far, unknown), LyricsMatch.options(song, given).map { it.record })
        assertEquals("never without end", 20, LyricsMatch.options(song, List(500) { cand(synced = "[00:01.00]$it") }).size)
        assertEquals("a song of unknown length", 2, LyricsMatch.options(song.copy(durationMs = null), listOf(near, far)).size)
    }

    /** The same song is in LRCLIB many times over, often with the same words a few hundredths apart. */
    @Test
    fun nearlyTheSameIsOneChoice() {
        fun song(second: Long, text: String = "Dua kata") = Lyrics.Synced(listOf(LyricLine(1_000, "Satu"), LyricLine(second, text)))
        val here = song(3_000)
        assertTrue(LyricsMatch.alike(here, song(3_500, "dua, KATA!")))
        assertTrue("an empty line is not sung", LyricsMatch.alike(here, Lyrics.Synced(here.lines + LyricLine(9_000, "♪"))))
        assertFalse("later", LyricsMatch.alike(here, song(3_501)))
        assertFalse("other words", LyricsMatch.alike(here, song(3_000, "Dua kali")))
        assertFalse("one line more", LyricsMatch.alike(here, Lyrics.Synced(here.lines + LyricLine(9_000, "Tiga"))))
        assertFalse("without times", LyricsMatch.alike(here, Lyrics.Plain("Satu\nDua kata")))
        assertTrue(LyricsMatch.alike(Lyrics.Plain("Satu\nDua kata"), Lyrics.Plain("satu dua kata")))

        val track = Track(TrackId("s"), "Terikat", "Nadin Amizah", durationMs = 316_000)
        val given = listOf(0, 40, 480, 520, 900).map { cand(sec = 316.0, synced = "[00:01.00]Satu\n[00:03.%03d]Dua".format(it)) }
        assertEquals(listOf(given[0], given[3]), LyricsMatch.options(track, given).map { it.record })
    }

    @Test
    fun aChoiceIsKnownByItsFirstWords() {
        fun opening(l: Lyrics) = LyricsOption(l).opening
        assertEquals("Satu / Dua", opening(Lyrics.Synced(listOf("", "♪", "Satu", "  ", "Dua", "Tiga").mapIndexed { i, t -> LyricLine(i * 1_000L, t) })))
        assertEquals("밤편지", opening(Lyrics.Plain("\n---\n 밤편지 \n")))
        assertEquals("", opening(Lyrics.Plain("♪ ♪")))
        assertEquals("a line without end", 160, opening(Lyrics.Plain("a".repeat(100_000))).length)
    }

    @Test
    fun linesBeginWhereTheListenerPutThem() {
        val lines = Lyrics.Synced(listOf(LyricLine(1_000, "Satu"), LyricLine(2_000, ""), LyricLine(3_000, "Dua")))
        assertEquals(listOf(1_000L, 3_000L), SongLyrics(lines).lineStarts)
        assertEquals(listOf(700L, 2_700L), SongLyrics(lines, shiftMs = -300).lineStarts)
        assertEquals(emptyList<Long>(), SongLyrics(Lyrics.Plain("Satu"), shiftMs = 5).lineStarts)
    }
}
