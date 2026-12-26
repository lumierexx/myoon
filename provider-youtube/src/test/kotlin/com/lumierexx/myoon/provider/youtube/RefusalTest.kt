// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.provider.youtube

import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.AccountException
import com.lumierexx.myoon.core.provider.AccountProblem
import com.lumierexx.myoon.core.provider.CatalogException
import com.lumierexx.myoon.core.provider.StreamResolveException
import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import com.lumierexx.myoon.core.search.SearchScope
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException

/** YouTube says no (HTTP 403), as it does to a connection that asked for too much: told as it is, and not asked on. */
class RefusalTest {
    private var code = 403
    private var landsOn: String? = null
    private val asked = AtomicInteger()
    private var now = 1_000_000L

    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        asked.incrementAndGet()
        if (code == 0) throw IOException("offline")
        val request = landsOn?.let { chain.request().newBuilder().url(it).build() } ?: chain.request()
        val body = if (code == 200) "{}" else "<html><head><title>Sorry...</title></head><body>We're sorry...</body></html>"
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("").body(body.toResponseBody()).build()
    }.build()

    private val provider = YouTubeMusicProvider(client, clock = { now })
    private val song = TrackId("jNQXAC9IVRw")

    /** What the person can ask for, and the most requests it may send at once. */
    private val calls: List<Triple<String, Int, suspend () -> Any?>> = listOf(
        Triple("songs", 1) { provider.search("x", SearchScope.Songs) },
        Triple("videos", 1) { provider.search("x", SearchScope.Videos) },
        // Songs and videos side by side.
        Triple("everything", 2) { provider.search("x", SearchScope.All) },
        Triple("albums", 1) { provider.browse("x", SearchScope.Albums) },
        Triple("related songs", 1) { provider.related(song) },
        Triple("a playlist", 1) { provider.playlist("PLrAXtmErZgOeiKm4sgNOknGvNjby9efdf") },
        Triple("a song to play", 1) { provider.resolve(song) },
        Triple("an artist's songs", 1) { provider.artistSongs("x") },
        // Two searches side by side.
        Triple("an artist's albums", 2) { provider.artistAlbums("x") },
    )

    private fun reasonOf(call: suspend () -> Any?): Reason? = when (val e = runBlocking { runCatching { call() }.exceptionOrNull() }) {
        is CatalogException -> e.reason
        is StreamResolveException -> e.reason
        null -> null
        else -> throw e
    }

    /** Each time the person asks, however soon after the last refusal: asked once, and not on. */
    @Test
    fun aRefusalIsToldAsOneAndNothingMoreIsAsked() {
        for ((what, most, call) in calls) {
            for (time in listOf("at first", "asked again at once")) {
                asked.set(0)
                assertEquals("$what, $time", Reason.REFUSED, reasonOf(call))
                assertTrue("$what, $time: ${asked.get()} requests", asked.get() in 1..most)
                assertTrue(what, provider.refusing)
            }
        }
    }

    /** One refusal does not hold the next question back, whatever it is. */
    @Test
    fun anotherSongIsAskedForAtOnce() {
        assertEquals(Reason.REFUSED, reasonOf { provider.resolve(song) })
        asked.set(0)
        code = 200
        // An answer with nothing useful in it.
        assertEquals(Reason.UNKNOWN, reasonOf { provider.resolve(TrackId("9bZkp7q19f0")) })
        assertTrue(asked.get() > 0)
        assertFalse(provider.refusing)
    }

    /** "Semua" asks YouTube Music for songs and YouTube for videos: refused by one, it still shows the other. */
    @Test
    fun aRefusalOfYouTubeMusicLeavesTheVideos() = runBlocking {
        val videos = """{"contents":{"twoColumnSearchResultsRenderer":{"primaryContents":{"sectionListRenderer":{"contents":[{"itemSectionRenderer":{"contents":[
            {"videoRenderer":{"videoId":"jNQXAC9IVRw","title":{"runs":[{"text":"Video"}]},"lengthText":{"simpleText":"3:20"},"ownerText":{"runs":[{"text":"Artis"}]}}}]}}]}}}}}"""
        val split = OkHttpClient.Builder().addInterceptor { chain ->
            val url = chain.request().url
            val music = url.host == "music.youtube.com"
            val body = when (url.encodedPath) {
                "/youtubei/v1/search" -> videos
                // The extractor reads the site's version from here.
                "/results" -> """var ytInitialData = {"responseContext":{"serviceTrackingParams":[{"service":"CSI","params":[{"key":"cver","value":"2.20260101.00.00"}]}]}};</script>"""
                else -> ""
            }
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(if (music) 403 else 200).message("")
                .header("Content-Type", "application/json").body(body.toResponseBody()).build()
        }.build()
        // One thread: the songs are refused before the videos are asked for.
        val both = YouTubeMusicProvider(split, Dispatchers.IO.limitedParallelism(1), clock = { now })
        assertEquals(listOf("jNQXAC9IVRw"), both.search("x", SearchScope.All).map { it.id.value })
        assertFalse("YouTube still answers", both.refusing)
        assertEquals(Reason.REFUSED, reasonOf { both.search("x", SearchScope.Songs) })
    }

    @Test
    fun aCaptchaStaysABotCheck() {
        for ((status, page) in listOf(429 to null, 403 to "https://www.google.com/sorry/index?q=1", 200 to "https://www.google.com/sorry/index?q=1")) {
            code = status
            landsOn = page
            assertEquals("$status $page", Reason.BOT_CHECK, reasonOf { provider.search("x", SearchScope.Songs) })
            assertTrue(provider.refusing)
        }
    }

    /** While YouTube refuses, Myōon asks for nothing by itself, like suggestions while typing. */
    @Test
    fun aRefusalCountsUntilTheNextAnswer() = runBlocking {
        assertFalse(provider.refusing)
        reasonOf { provider.search("x", SearchScope.Songs) }
        assertTrue(provider.refusing)
        asked.set(0)
        assertEquals(emptyList<String>(), provider.suggestions("x"))
        assertEquals(0, asked.get())

        // No connection is no answer.
        code = 0
        assertEquals(Reason.NETWORK, reasonOf { provider.search("x", SearchScope.Songs) })
        assertTrue(provider.refusing)
        // One without anything useful in it is.
        code = 200
        assertEquals(Reason.UNKNOWN, reasonOf { provider.search("x", SearchScope.Songs) })
        assertFalse(provider.refusing)
        asked.set(0)
        provider.suggestions("x")
        assertEquals(1, asked.get())
    }

    /** Nobody may ask for anything for a long time: the refusal ends by itself too. */
    @Test
    fun aRefusalIsNotRememberedForLong() = runBlocking {
        reasonOf { provider.resolve(song) }
        now += OkHttpDownloader.REFUSED_MS - 1
        assertTrue(provider.refusing)
        now += 1
        assertFalse(provider.refusing)
        // Asked then, and refused: it counts anew.
        asked.set(0)
        repeat(3) { provider.suggestions("x") }
        assertEquals(1, asked.get())
        assertTrue(provider.refusing)
    }

    /** The phone's clock may be set back meanwhile. */
    @Test
    fun anotherTimeOnTheClockDoesNotMakeItLonger() {
        reasonOf { provider.resolve(song) }
        now -= 3_600_000
        assertFalse(provider.refusing)
    }

    @Test
    fun aSongAskedForByMyoonItselfEndsQuietly() = runBlocking {
        assertNull(provider.track(song))
        provider.forgetRefusal()
        assertNull(provider.isMusic(song))
        assertTrue(provider.refusing)
    }

    /** The whole connection may be refused: that says nothing about the session, which "Expired" would delete. */
    @Test
    fun aRefusalDoesNotEndTheSession() = runBlocking {
        val account = YouTubeMusicAccount(client, clientVersion = { "1.0" })
        for (status in listOf(403, 429)) {
            code = status
            val e = runCatching { account.playlists("SID=s; SAPISID=abc123; HSID=h") }.exceptionOrNull() as AccountException
            assertEquals("$status", AccountProblem.Refused, e.problem)
        }
    }

    /** Before its first question, the account needs the version of YouTube Music's page. */
    @Test
    fun aRefusedVersionIsARefusalOfTheAccountToo() = runBlocking {
        suspend fun problem(e: Exception) =
            (runCatching { YouTubeMusicAccount(client, clientVersion = { throw e }).playlists("SID=s; SAPISID=abc123; HSID=h") }.exceptionOrNull() as AccountException).problem
        assertEquals(AccountProblem.Refused, problem(RefusedException()))
        assertEquals(AccountProblem.Refused, problem(ReCaptchaException("captcha", "https://music.youtube.com/")))
        assertEquals(AccountProblem.Network, problem(IOException("offline")))
        assertEquals(0, asked.get())
    }
}
