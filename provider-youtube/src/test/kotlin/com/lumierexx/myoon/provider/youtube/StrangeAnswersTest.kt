// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.provider.youtube

import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.AccountException
import com.lumierexx.myoon.core.provider.AccountProblem
import com.lumierexx.myoon.core.provider.CatalogException
import com.lumierexx.myoon.core.search.SearchScope
import com.lumierexx.myoon.core.provider.StreamResolveException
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Answers no honest server gives: ones that do not end, and ones nested deeper than a parser can follow. */
class StrangeAnswersTest {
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

    private fun client(body: () -> ResponseBody) = OkHttpClient.Builder().addInterceptor { chain ->
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK").body(body()).build()
    }.build()

    private fun account(body: () -> ResponseBody) = YouTubeMusicAccount(client(body), clientVersion = { "1.0" })

    private val cookies = "SID=s; SAPISID=abc123; HSID=h"
    private val song = TrackId("jNQXAC9IVRw")

    @Test
    fun anAnswerWithoutEndIsGivenUp() {
        val page = Endless()
        assertThrows(IOException::class.java) { OkHttpDownloader(client { page }).get("https://www.youtube.com/") }
        val library = Endless()
        val e = assertThrows(AccountException::class.java) { runBlocking { account { library }.playlists(cookies) } }
        assertEquals(AccountProblem.Unknown, e.problem)
        for (answer in listOf(page, library)) assertTrue("${answer.read} bytes read", answer.read < 20_000_000)
    }

    @Test
    fun anAnswerNestedWithoutEndIsUnreadable() = runBlocking {
        val nested = """{"contents":""" + "[".repeat(200_000)
        val provider = YouTubeMusicProvider(client { nested.toResponseBody() })
        fun fails(call: suspend () -> Any?) = assertThrows(CatalogException::class.java) { runBlocking { call() } }
        for (scope in listOf(SearchScope.Songs, SearchScope.All)) fails { provider.search("x", scope) }
        fails { provider.browse("x", SearchScope.Albums) }
        fails { provider.related(song) }
        fails { provider.playlist("PLabc") }
        assertThrows(StreamResolveException::class.java) { runBlocking { provider.resolve(song) } }
        assertNull(provider.track(song))
        assertEquals(emptyList<String>(), provider.suggestions("x"))
        val e = assertThrows(AccountException::class.java) { runBlocking { account { nested.toResponseBody() }.playlists(cookies) } }
        assertEquals(AccountProblem.Unknown, e.problem)
    }

    private companion object {
        const val GIVE_UP = 64_000_000L
        val SPACES = ByteArray(8192) { ' '.code.toByte() }
    }
}
