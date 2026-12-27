// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.lyrics.LrcParser
import com.lumierexx.myoon.core.lyrics.LyricLine
import com.lumierexx.myoon.core.lyrics.Lyrics
import com.lumierexx.myoon.core.lyrics.LyricsCandidate
import com.lumierexx.myoon.core.lyrics.SongLyrics
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.data.db.LyricsChoiceEntity
import com.lumierexx.myoon.data.db.LyricsEntity
import com.lumierexx.myoon.data.db.MyoonDatabase
import com.lumierexx.myoon.data.lyrics.LrclibSource
import com.lumierexx.myoon.data.lyrics.LyricsRepository
import com.lumierexx.myoon.data.lyrics.LyricsSource
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

@RunWith(AndroidJUnit4::class)
class LyricsRepositoryTest {
    private lateinit var db: MyoonDatabase
    private val clock = FakeClock()
    private val song = Track(TrackId("s"), "Terikat", "Nadin Amizah", durationMs = 316_000)

    private class FakeSource : LyricsSource {
        var exact: LyricsCandidate? = null
        var results: List<LyricsCandidate> = emptyList()
        var fail = false
        var calls = 0

        /** The artist of every search; blank when only the title was sent. */
        val searched = mutableListOf<String>()
        override suspend fun get(title: String, artist: String, durationSec: Long?): LyricsCandidate? {
            calls++
            if (fail) throw IOException("offline")
            return exact
        }
        override suspend fun search(title: String, artist: String): List<LyricsCandidate> {
            calls++
            searched += artist
            if (fail) throw IOException("offline")
            return results
        }
    }

    private suspend fun LyricsRepository.found(track: Track) = lyrics(track).lyrics

    private fun timed(vararg lines: Pair<Long, String>) = Lyrics.Synced(lines.map { (at, text) -> LyricLine(at, text) })

    private fun cand(sec: Double = 316.0, artist: String = "Nadin Amizah", synced: String? = "[00:01.50]Satu\n[00:04.00]Dua", plain: String? = "Satu\nDua") =
        LyricsCandidate("Terikat", artist, sec, false, plain, synced)

    @Before
    fun open() {
        db = testDatabase()
    }

    @After
    fun close() = db.close()

    @Test
    fun deviceSongUsesItsLrcFileWithoutTheService() = runTest {
        val source = FakeSource().apply { exact = cand() }
        val local = Track(TrackId("local:7"), "Terikat", "Nadin Amizah", durationMs = 316_000)
        val repo = LyricsRepository(db, source, sidecar = { if (it.id == local.id) "[00:02.00]Dari file" else null }) { clock.now }
        val lyrics = repo.found(local) as Lyrics.Synced
        assertEquals("Dari file", lyrics.lines.single().text)
        assertEquals(0, source.calls)
        // No file next to it: the tags go to the lyrics service as for any song.
        val other = Track(TrackId("local:8"), "Terikat", "Nadin Amizah", durationMs = 316_000)
        repo.found(other) as Lyrics.Synced
        assertEquals(1, source.calls)
    }

    @Test
    fun syncedLyricsAreCachedWithTheirTimes() = runTest {
        val source = FakeSource().apply { exact = cand() }
        val repo = LyricsRepository(db, source) { clock.now }
        val first = repo.found(song) as Lyrics.Synced
        assertEquals(listOf(1_500L, 4_000L), first.lines.map { it.timeMs })
        val again = repo.found(song) as Lyrics.Synced
        assertEquals(first, again)
        assertEquals(1, source.calls)
    }

    @Test
    fun doubtfulExactMatchFallsBackToSearchThenNone() = runTest {
        val source = FakeSource().apply {
            exact = cand(sec = 340.0)
            results = listOf(cand(artist = "Orang Lain"), cand(sec = 290.0))
        }
        val repo = LyricsRepository(db, source) { clock.now }
        assertEquals(Lyrics.None, repo.found(song))
        // "None" is cached for a week, then asked again.
        repo.found(song)
        assertEquals(2, source.calls)
        clock.tick(LyricsRepository.NONE_TTL_MS + 1)
        source.results = listOf(cand(synced = null))
        assertEquals(Lyrics.Plain("Satu\nDua"), repo.found(song))
    }

    @Test
    fun failureIsNotCachedSoRetryWorks() = runTest {
        val source = FakeSource().apply { fail = true }
        val repo = LyricsRepository(db, source) { clock.now }
        try {
            repo.found(song)
            fail("expected IOException")
        } catch (_: IOException) {
        }
        source.fail = false
        source.exact = cand()
        assertTrue(repo.found(song) is Lyrics.Synced)
    }

    @Test
    fun parsesLrclibJson() {
        val list = LrclibSource.parseList(
            """[{"id":1,"trackName":"Terikat","artistName":"Nadin Amizah","albumName":"Selamat Ulang Tahun","duration":316.0,
               "instrumental":false,"plainLyrics":"Satu","syncedLyrics":null,"hasWordSync":true,"lyricsfile":"lines:"},
              {"id":2,"trackName":"Intro","artistName":"X","duration":60,"instrumental":true,"plainLyrics":null,"syncedLyrics":null,"hasWordSync":false,"lyricsfile":"lines:"}]""",
        )
        assertEquals(2, list.size)
        assertEquals(LyricsCandidate("Terikat", "Nadin Amizah", 316.0, false, "Satu", null, "lines:"), list[0])
        assertTrue(list[1].instrumental)
        assertNull(list[1].plain)
        assertNull(list[1].words)
    }

    @Test
    fun timedLyricsFromSearchBeatAnExactPlainText() = runTest {
        val source = FakeSource().apply {
            exact = cand(synced = null)
            results = listOf(cand(sec = 317.0))
        }
        assertTrue(LyricsRepository(db, source) { clock.now }.found(song) is Lyrics.Synced)
    }

    @Test
    fun fileWithoutArtistAsksNothingAndUnknownLengthGivesNoTiming() = runTest {
        val source = FakeSource().apply { exact = cand() }
        val repo = LyricsRepository(db, source) { clock.now }
        assertEquals(Lyrics.None, repo.found(Track(TrackId("local:3"), "Rekaman 3", "", durationMs = 60_000)))
        assertEquals(0, source.calls)
        assertEquals(Lyrics.Plain("Satu\nDua"), repo.found(song.copy(durationMs = null)))
        // Not stored: with the length known the timed lyrics come.
        assertTrue(repo.found(song) is Lyrics.Synced)
    }

    @Test
    fun noneFromOlderRulesIsAskedAgain() = runTest {
        val source = FakeSource()
        assertEquals(Lyrics.None, LyricsRepository(db, source) { clock.now }.found(song))
        source.exact = cand()
        val later = LyricsRepository(db, source, now = { clock.now }, rulesSince = clock.now + 1)
        assertTrue(later.found(song) is Lyrics.Synced)
    }

    /** Moved or chosen by the listener: neither another record, a fuller cache nor a missing network changes that. */
    @Test
    fun whatTheListenerSetStays() = runTest {
        val source = FakeSource().apply { exact = cand() }
        val repo = LyricsRepository(db, source) { clock.now }
        val found = repo.lyrics(song)
        assertEquals(SongLyrics(timed(1_500L to "Satu", 4_000L to "Dua")), found)
        repo.set(song, found.copy(shiftMs = 300))
        assertEquals(listOf(1_800L, 4_300L), repo.lyrics(song).starts)

        source.exact = cand(synced = "[00:09.00]Lain")
        db.lyrics().trim(0)
        assertEquals("another record", found.copy(shiftMs = 300), LyricsRepository(db, source) { clock.now }.lyrics(song))
        source.fail = true
        clock.tick(LyricsRepository.NONE_TTL_MS * 10)
        assertEquals("no network, much later", found.copy(shiftMs = 300), LyricsRepository(db, source, rulesSince = clock.now) { clock.now }.lyrics(song))
        assertEquals("asked once, at the start", 1, source.calls)

        for (other in listOf(SongLyrics(timed(0L to "Bukan", 2_000L to "itu")), SongLyrics(Lyrics.Plain("[Verse 1]\nHanya kata")), SongLyrics(Lyrics.None))) {
            repo.set(song, other)
            assertEquals(other, repo.lyrics(song))
        }
        assertEquals(1, source.calls)
        assertEquals("only this song", true, runCatching { repo.lyrics(song.copy(id = TrackId("t"))) }.isFailure)
    }

    @Test
    fun theLastWordCounts() = runTest {
        val repo = LyricsRepository(db, FakeSource()) { clock.now }
        // The longer the lyrics, the longer they take to be written down: here the last are the quickest.
        (1..20).map { n ->
            val words = Lyrics.Synced(List(4_000 / n) { LyricLine(it * 10L, "Satu") })
            launch(Dispatchers.Default, CoroutineStart.UNDISPATCHED) { repo.set(song, SongLyrics(words, n * 100L)) }
        }.joinAll()
        assertEquals(2_000L, repo.lyrics(song).shiftMs)
    }

    /** The song's own .lrc file is moved without a copy: when the file is put right, so is the song. */
    @Test
    fun aMovedFileStillFollowsTheFile() = runTest {
        var file: String? = "[00:02.00]Dari file"
        val source = FakeSource().apply { exact = cand() }
        val local = Track(TrackId("local:7"), "Terikat", "Nadin Amizah", durationMs = 316_000)
        val repo = LyricsRepository(db, source, sidecar = { file }) { clock.now }
        val own = repo.lyrics(local)
        assertEquals(SongLyrics(timed(2_000L to "Dari file"), fromFile = true), own)
        repo.set(local, own.copy(shiftMs = -200))
        assertEquals(-200L, repo.lyrics(local).shiftMs)
        file = "[00:01.80]Dari file"
        assertEquals("with its own times", SongLyrics(timed(1_800L to "Dari file"), fromFile = true), repo.lyrics(local))
        file = null
        assertEquals("not for other lyrics", SongLyrics(timed(1_500L to "Satu", 4_000L to "Dua")), repo.lyrics(local))
        // Other lyrics chosen instead of the file.
        file = "[00:02.00]Dari file"
        repo.set(local, SongLyrics(Lyrics.Plain("Dipilih")))
        assertEquals(SongLyrics(Lyrics.Plain("Dipilih")), repo.lyrics(local))
    }

    @Test
    fun whatIsHereCanBeChosenToo() = runTest {
        val source = FakeSource().apply { exact = cand() }
        val repo = LyricsRepository(db, source) { clock.now }
        val found = repo.lyrics(song)
        val live = cand(sec = 290.0, synced = "[00:07.00]Versi lain")
        val chosen = SongLyrics(Lyrics.Plain("Pilihan lama"))
        // The one found is among the answers: with its names, once.
        source.results = listOf(live, cand())
        assertEquals(listOf(cand(), live), repo.options(song, found).map { it.record })
        assertEquals("not by the title alone when there are others", listOf("Nadin Amizah"), source.searched)
        // It is not anymore: still to be had, like the one chosen before.
        source.results = listOf(live, cand(sec = 200.0, synced = null, plain = "Lain lagi"))
        val options = repo.options(song, chosen)
        assertEquals(listOf(chosen.lyrics, found.lyrics), options.filter { it.record == null }.map { it.lyrics })
        assertEquals(listOf("Pilihan lama", "Satu / Dua", "Versi lain", "Lain lagi"), options.map { it.opening })
        // No lyrics are nothing to choose.
        assertEquals(3, repo.options(song, SongLyrics(Lyrics.None)).size)
    }

    /** Two answers a little beside the lyrics shown: these stay, once, so they can be marked as the ones in use. */
    @Test
    fun whatIsShownStandsForItsLike() = runTest {
        val source = FakeSource().apply { exact = cand(synced = "[00:01.50]Satu\n[00:04.00]Dua") }
        val repo = LyricsRepository(db, source) { clock.now }
        val shown = repo.lyrics(song)
        val early = cand(synced = "[00:01.20]satu\n[00:03.60]dua")
        val late = cand(sec = 315.0, synced = "[00:01.80]Satu,\n[00:04.40]Dua")
        source.results = listOf(early, late, cand(sec = 290.0, synced = "[00:07.00]Versi lain"))
        val options = repo.options(song, shown)
        assertEquals(listOf("Satu / Dua", "Versi lain"), options.map { it.opening })
        assertEquals(shown.lyrics, options[0].lyrics)
        assertEquals("with a name", early, options[0].record)
    }

    @Test
    fun theFileOfASongCanBeChosenAgain() = runTest {
        val local = Track(TrackId("local:7"), "Terikat", "Nadin Amizah", durationMs = 316_000)
        val source = FakeSource().apply { results = listOf(cand(), cand(synced = "[00:02.00]Dari file")) }
        val repo = LyricsRepository(db, source, sidecar = { "[00:02.00]Dari file" }) { clock.now }
        val options = repo.options(local, SongLyrics(Lyrics.Plain("Dipilih")))
        assertEquals(listOf("Dipilih" to false, "Dari file" to true, "Satu / Dua" to false), options.map { it.opening to it.fromFile })
    }

    /** Few answers under this artist: the title alone, once. */
    @Test
    fun anotherSpellingOfTheArtistIsFound() = runTest {
        val source = FakeSource()
        val repo = LyricsRepository(db, source) { clock.now }
        assertEquals(0, repo.options(song, SongLyrics(Lyrics.None)).size)
        assertEquals(listOf("Nadin Amizah", ""), source.searched)
        source.searched.clear()
        assertEquals("a file without an artist", 0, repo.options(Track(TrackId("local:3"), "Rekaman 3", ""), SongLyrics(Lyrics.None)).size)
        assertEquals(listOf(""), source.searched)
        source.fail = true
        assertTrue(runCatching { repo.options(song, SongLyrics(Lyrics.None)) }.exceptionOrNull() is IOException)
    }

    /** The time of every word of [synced], half a second apart, as LRCLIB sends them. */
    private fun wordsOf(synced: String, shiftMs: Long = 0) = "lines:\n" + LrcParser.parse(synced).joinToString("\n") { l ->
        val parts = l.text.split(' ')
        "- text: ${l.text}\n  start_ms: ${l.timeMs + shiftMs}\n  words:\n" +
            parts.withIndex().joinToString("\n") { (i, w) -> "  - text: '$w${if (i < parts.lastIndex) " " else ""}'\n    start_ms: ${l.timeMs + shiftMs + i * 500}" }
    }

    private val timedWords = "[00:01.50]Satu kata lagi\n[00:04.00]Dua kata lagi"

    private suspend fun wordTimes(l: SongLyrics?) = (l?.lyrics as? Lyrics.Synced)?.lines?.map { line -> line.words.map { it.timeMs } }

    @Test
    fun wordTimesInTheFirstAnswerNeedNoOtherQuestion() = runTest {
        val source = FakeSource().apply { exact = cand(synced = timedWords).copy(words = wordsOf(timedWords)) }
        val repo = LyricsRepository(db, source) { clock.now }
        val all = listOf(listOf(1_500L, 2_000L, 2_500L), listOf(4_000L, 4_500L, 5_000L))
        assertEquals(all, wordTimes(repo.lyrics(song)))
        assertEquals("from the phone", all, wordTimes(repo.lyrics(song)))
        assertNull(repo.words(song))
        assertEquals(1, source.calls)
        // Moved by ear, they keep them.
        repo.set(song, repo.lyrics(song).copy(shiftMs = 300))
        assertEquals(all, wordTimes(repo.lyrics(song)))
        assertEquals(listOf(1_800L, 2_300L, 2_800L, 4_300L, 4_800L, 5_300L), repo.lyrics(song).starts)
    }

    /** Lines are shown at once; for the words one search is made, and only when it is wanted. */
    @Test
    fun wordTimesAreLookedForOnce() = runTest {
        val source = FakeSource().apply { exact = cand(synced = timedWords).copy(words = wordsOf(timedWords, shiftMs = 2_000)) }
        val repo = LyricsRepository(db, source) { clock.now }
        assertNull("nothing shown yet", repo.words(song))
        assertEquals("its own do not fit", listOf(emptyList<Long>(), emptyList()), wordTimes(repo.lyrics(song)))
        assertEquals(1, source.calls)

        source.fail = true
        assertTrue(runCatching { repo.words(song) }.exceptionOrNull() is IOException)
        source.fail = false
        assertNull("none there", repo.words(song))
        assertEquals("the lines stay", listOf(1_500L, 4_000L), repo.lyrics(song).starts)
        val asked = source.calls
        assertNull(repo.words(song))
        assertEquals("not asked again", asked, source.calls)

        clock.now += LyricsRepository.WORDS_TTL_MS
        source.results = listOf(cand(sec = 290.0, synced = timedWords).copy(words = wordsOf(timedWords)), cand(synced = "[00:01.60]Satu kata lagi\n[00:04.10]Dua kata lagi").copy(words = wordsOf(timedWords, shiftMs = 100)))
        val found = repo.words(song)
        assertEquals("a month later, of the right version", listOf(1_600L, 2_100L, 2_600L), wordTimes(found)?.first())
        assertEquals(found, repo.lyrics(song))
        assertEquals(asked + 1, source.calls)
    }

    @Test
    fun whatTheListenerChoseGetsNoOtherWords() = runTest {
        val source = FakeSource().apply {
            exact = cand()
            results = listOf(cand(synced = timedWords).copy(words = wordsOf(timedWords)))
        }
        val repo = LyricsRepository(db, source) { clock.now }
        repo.lyrics(song)
        repo.set(song, SongLyrics(timed(9_000L to "Pilihan")))
        assertNull(repo.words(song))
        val local = Track(TrackId("local:7"), "Terikat", "Nadin Amizah", durationMs = 316_000)
        val own = LyricsRepository(db, source, sidecar = { "[00:02.00]<00:02.00>Dari <00:02.40>file" }) { clock.now }
        assertEquals("its own file has them", listOf(listOf(2_000L, 2_400L)), wordTimes(own.lyrics(local)))
        assertNull(own.words(local))
        assertNull("which version is unknown", repo.words(song.copy(id = TrackId("u"), durationMs = null)))
        assertEquals(1, source.calls)
    }

    @Test
    fun aStoredTextThatCannotBeReadIsAskedForAgain() = runTest {
        val source = FakeSource().apply { exact = cand() }
        val repo = LyricsRepository(db, source) { clock.now }
        db.lyrics().put(LyricsEntity("s", LyricsRepository.KIND_SYNCED, "rusak".repeat(50_000), clock.now))
        db.lyrics().putChoice(LyricsChoiceEntity("s", LyricsRepository.KIND_SYNCED, "rusak".repeat(50_000), 500, clock.now))
        assertEquals(SongLyrics(timed(1_500L to "Satu", 4_000L to "Dua")), repo.lyrics(song))
    }

    @Test
    fun aBlankArtistIsNotSent() = runTest {
        val asked = mutableListOf<HttpUrl>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            asked += chain.request().url
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK").body("[]".toResponseBody()).build()
        }.build()
        LrclibSource(client, "test").search("Rekaman 3", "")
        LrclibSource(client, "test").search("Terikat", "Nadin Amizah")
        assertEquals(listOf(setOf("track_name"), setOf("track_name", "artist_name")), asked.map { it.queryParameterNames })
    }
}
