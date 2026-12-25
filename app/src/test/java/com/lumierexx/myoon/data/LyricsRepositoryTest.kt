// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.lyrics.Lyrics
import com.lumierexx.myoon.core.lyrics.LyricsCandidate
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.data.db.MyoonDatabase
import com.lumierexx.myoon.data.lyrics.LrclibSource
import com.lumierexx.myoon.data.lyrics.LyricsRepository
import com.lumierexx.myoon.data.lyrics.LyricsSource
import kotlinx.coroutines.test.runTest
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
        override suspend fun get(title: String, artist: String, durationSec: Long?): LyricsCandidate? {
            calls++
            if (fail) throw IOException("offline")
            return exact
        }
        override suspend fun search(title: String, artist: String): List<LyricsCandidate> {
            calls++
            if (fail) throw IOException("offline")
            return results
        }
    }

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
        val lyrics = repo.lyrics(local) as Lyrics.Synced
        assertEquals("Dari file", lyrics.lines.single().text)
        assertEquals(0, source.calls)
        // No file next to it: the tags go to the lyrics service as for any song.
        val other = Track(TrackId("local:8"), "Terikat", "Nadin Amizah", durationMs = 316_000)
        repo.lyrics(other) as Lyrics.Synced
        assertEquals(1, source.calls)
    }

    @Test
    fun syncedLyricsAreCachedWithTheirTimes() = runTest {
        val source = FakeSource().apply { exact = cand() }
        val repo = LyricsRepository(db, source) { clock.now }
        val first = repo.lyrics(song) as Lyrics.Synced
        assertEquals(listOf(1_500L, 4_000L), first.lines.map { it.timeMs })
        val again = repo.lyrics(song) as Lyrics.Synced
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
        assertEquals(Lyrics.None, repo.lyrics(song))
        // "None" is cached for a week, then asked again.
        repo.lyrics(song)
        assertEquals(2, source.calls)
        clock.tick(LyricsRepository.NONE_TTL_MS + 1)
        source.results = listOf(cand(synced = null))
        assertEquals(Lyrics.Plain("Satu\nDua"), repo.lyrics(song))
    }

    @Test
    fun failureIsNotCachedSoRetryWorks() = runTest {
        val source = FakeSource().apply { fail = true }
        val repo = LyricsRepository(db, source) { clock.now }
        try {
            repo.lyrics(song)
            fail("expected IOException")
        } catch (_: IOException) {
        }
        source.fail = false
        source.exact = cand()
        assertTrue(repo.lyrics(song) is Lyrics.Synced)
    }

    @Test
    fun parsesLrclibJson() {
        val list = LrclibSource.parseList(
            """[{"id":1,"trackName":"Terikat","artistName":"Nadin Amizah","albumName":"Selamat Ulang Tahun","duration":316.0,
               "instrumental":false,"plainLyrics":"Satu","syncedLyrics":null},
              {"id":2,"trackName":"Intro","artistName":"X","duration":60,"instrumental":true,"plainLyrics":null,"syncedLyrics":null}]""",
        )
        assertEquals(2, list.size)
        assertEquals(LyricsCandidate("Terikat", "Nadin Amizah", 316.0, false, "Satu", null), list[0])
        assertTrue(list[1].instrumental)
        assertNull(list[1].plain)
    }

    @Test
    fun timedLyricsFromSearchBeatAnExactPlainText() = runTest {
        val source = FakeSource().apply {
            exact = cand(synced = null)
            results = listOf(cand(sec = 317.0))
        }
        assertTrue(LyricsRepository(db, source) { clock.now }.lyrics(song) is Lyrics.Synced)
    }

    @Test
    fun fileWithoutArtistAsksNothingAndUnknownLengthGivesNoTiming() = runTest {
        val source = FakeSource().apply { exact = cand() }
        val repo = LyricsRepository(db, source) { clock.now }
        assertEquals(Lyrics.None, repo.lyrics(Track(TrackId("local:3"), "Rekaman 3", "", durationMs = 60_000)))
        assertEquals(0, source.calls)
        assertEquals(Lyrics.Plain("Satu\nDua"), repo.lyrics(song.copy(durationMs = null)))
        // Not stored: with the length known the timed lyrics come.
        assertTrue(repo.lyrics(song) is Lyrics.Synced)
    }

    @Test
    fun noneFromOlderRulesIsAskedAgain() = runTest {
        val source = FakeSource()
        assertEquals(Lyrics.None, LyricsRepository(db, source) { clock.now }.lyrics(song))
        source.exact = cand()
        val later = LyricsRepository(db, source, now = { clock.now }, rulesSince = clock.now + 1)
        assertTrue(later.lyrics(song) is Lyrics.Synced)
    }
}
