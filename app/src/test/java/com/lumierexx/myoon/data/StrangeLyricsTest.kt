// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.lyrics.Lyrics
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.data.lyrics.LrclibSource
import com.lumierexx.myoon.data.lyrics.LyricsRepository
import java.io.IOException
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.Source
import okio.Timeout
import okio.buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Anyone can add lyrics to the lyrics service, and what it answers may be broken. */
@RunWith(AndroidJUnit4::class)
class StrangeLyricsTest {
    private fun source(body: () -> ResponseBody) = LrclibSource(
        OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK").body(body()).build()
        }.build(),
        "test",
    )

    /** Goes on up to [GIVE_UP], so that a failing test ends too. */
    private class Endless : ResponseBody() {
        var read = 0L
        private val stream = object : Source {
            override fun read(sink: Buffer, byteCount: Long): Long {
                if (read >= GIVE_UP) return -1
                sink.write(SPACES)
                read += SPACES.size
                return SPACES.size.toLong()
            }
            override fun timeout() = Timeout.NONE
            override fun close() = Unit
        }.buffer()

        override fun contentType() = null
        override fun contentLength() = -1L
        override fun source(): BufferedSource = stream
    }

    @Test
    fun anAnswerWithoutEndIsGivenUp() {
        val answer = Endless()
        assertThrows(IOException::class.java) { runBlocking { source { answer }.search("Terikat", "Nadin Amizah") } }
        assertTrue("${answer.read} bytes read", answer.read < 10_000_000)
    }

    @Test
    fun aBrokenAnswerIsLikeNone() {
        for (broken in listOf("[".repeat(200_000), """{"a":""".repeat(200_000), "<html>", "", "[1]")) {
            val source = source { broken.toResponseBody() }
            assertThrows(IOException::class.java) { runBlocking { source.get("Terikat", "Nadin Amizah", 316) } }
            assertThrows(IOException::class.java) { runBlocking { source.search("Terikat", "Nadin Amizah") } }
        }
    }

    /** Longer than the phone's database can give back: the song would never show lyrics again. */
    @Test
    fun aBookIsNoLyrics() = "a".repeat(3_000_000).let { noLyrics(it, "[00:01.00]$it") }

    /** The text of a line comes once for each of its stamps, so a few letters can become a book too, or fill the memory. */
    @Test
    fun lyricsThatUnfoldAreNone() {
        noLyrics("", "[0:1]".repeat(60) + "a".repeat(40_000))
        noLyrics("", "[0:1]".repeat(10_000) + "a".repeat(49_000))
    }

    private fun noLyrics(plain: String, synced: String) = runBlocking {
        val db = testDatabase()
        val record = """{"trackName":"Terikat","artistName":"Nadin Amizah","duration":316,"plainLyrics":"$plain","syncedLyrics":"$synced"}"""
        val repo = LyricsRepository(db, object : com.lumierexx.myoon.data.lyrics.LyricsSource by source({ record.toResponseBody() }) {
            override suspend fun search(title: String, artist: String) = source { "[$record]".toResponseBody() }.search(title, artist)
        })
        val song = Track(TrackId("s"), "Terikat", "Nadin Amizah", durationMs = 316_000)
        repeat(2) { assertEquals(Lyrics.None, repo.lyrics(song).lyrics) }
        db.close()
    }

    private companion object {
        const val GIVE_UP = 64_000_000L
        val SPACES = ByteArray(8192) { ' '.code.toByte() }
    }
}
