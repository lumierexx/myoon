// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** "Kabar versi baru": one question a day at most, none when it is off, and nothing else than telling. */
@RunWith(AndroidJUnit4::class)
class VersionNewsTest {
    private val db = testDatabase()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = LocalPrefs(db, scope)
    private val clock = FakeClock()

    /** What GitHub answers, or null when it cannot be reached. */
    private var tags: List<String>? = listOf("v1.1.1-beta", "v1.1.0-beta")
    private var online = true

    /** When GitHub was asked. */
    private val asked = CopyOnWriteArrayList<Long>()

    private fun news(installed: String = "1.1.1-beta") = VersionNews(
        prefs, db.prefs(), scope, installed,
        tags = { asked += clock.now; tags ?: throw IOException("no answer") },
        online = { online },
        now = { clock.now },
    )

    @After
    fun close() {
        runBlocking { scope.coroutineContext[Job]!!.cancelAndJoin() }
        db.close()
    }

    private fun <T> StateFlow<T>.await(expected: T) = runBlocking { withTimeout(5_000) { first { it == expected } } }

    private fun VersionNews.checkNow() = runBlocking { check() }

    private fun later(ms: Long) {
        clock.now += ms
    }

    private val hour = 60 * 60 * 1000L

    @Test
    fun onceADayAtMostHoweverOftenMyoonIsOpened() {
        val news = news()
        news.checkNow()
        assertEquals("the first start asks nothing", 0, asked.size)
        repeat(20) { later(hour); news.checkNow() }
        assertEquals("nor does the first day", 0, asked.size)
        later(4 * hour)
        runBlocking { List(10) { async(Dispatchers.IO) { news.check() } }.awaitAll() }
        assertEquals("one question, also when opened ten times at once", 1, asked.size)
        repeat(23) { later(hour); news().checkNow() }
        assertEquals("also after Myōon was closed", 1, asked.size)
        later(hour)
        news.checkNow()
        assertEquals(2, asked.size)
        assertNull("nothing newer", news.newer.value)
    }

    @Test
    fun aFailureCountsToo() {
        val news = news()
        news.checkNow()
        tags = null
        repeat(3) { day ->
            later(24 * hour)
            repeat(3) { news.checkNow(); later(1) }
            assertEquals(day + 1, asked.size)
        }
        tags = listOf("v1.2.0")
        later(24 * hour)
        news.checkNow()
        news.newer.await(com.lumierexx.myoon.core.update.AppVersion(1, 2, 0))
    }

    @Test
    fun offlineAsksNothingAndLosesNoDay() {
        val news = news()
        news.checkNow()
        later(30 * hour)
        online = false
        repeat(3) { news.checkNow() }
        assertEquals(0, asked.size)
        online = true
        news.checkNow()
        assertEquals(1, asked.size)
    }

    @Test
    fun offMeansNoQuestionAndNoNews() {
        val news = news()
        news.checkNow()
        tags = listOf("v1.2.0-beta")
        later(24 * hour)
        news.checkNow()
        runBlocking { withTimeout(5_000) { news.newer.first { it != null } } }
        prefs.setVersionNews(false)
        news.newer.await(null)
        repeat(3) { later(24 * hour); news.checkNow() }
        assertEquals("only the one from before", 1, asked.size)

        // A new start knows it before anything is asked.
        val again = VersionNews(LocalPrefs(db, scope), db.prefs(), scope, "1.1.1-beta", { asked += clock.now; emptyList() }, { true }, { clock.now })
        again.checkNow()
        assertEquals(1, asked.size)
        prefs.setVersionNews(true)
        prefs.versionNews.await(true)
        again.checkNow()
        assertEquals("on again", 2, asked.size)
    }

    @Test
    fun aClockThatWasSetBackDoesNotSilenceIt() {
        val news = news()
        later(10_000 * 24 * hour)
        news.checkNow()
        later(-5_000 * 24 * hour)
        news.checkNow()
        news.checkNow()
        assertEquals(1, asked.size)
    }

    /** The dot goes once Profil was opened; the row stays until Myōon is updated. */
    @Test
    fun theNewsIsSeenOnceAndEndsWithTheUpdate() {
        val news = news()
        news.checkNow()
        tags = listOf("v1.2.0-beta", "v1.1.1-beta")
        later(24 * hour)
        news.checkNow()
        news.unseen.await(true)
        assertEquals("1.2.0-beta", news.newer.value.toString())
        runBlocking { news.markSeen() }
        news.unseen.await(false)
        assertEquals("1.2.0-beta", news.newer.value.toString())

        val restarted = news()
        runBlocking { withTimeout(5_000) { restarted.newer.first { it != null } } }
        assertFalse(restarted.unseen.value)

        val updated = news(installed = "1.2.0-beta")
        later(24 * hour)
        updated.checkNow()
        updated.newer.await(null)

        tags = listOf("v1.2.0")
        later(24 * hour)
        updated.checkNow()
        updated.unseen.await(true)
    }

    @Test
    fun aVersionNobodyKnowsAsksNothing() {
        val news = news(installed = "dev")
        repeat(3) { news.checkNow(); later(24 * hour) }
        assertEquals(0, asked.size)
    }

    // What GitHub is asked, and what its answer may be.

    private val sent = mutableListOf<Request>()

    private fun github(code: Int = 200, body: String) = GitHubReleases(
        OkHttpClient.Builder().addInterceptor { chain ->
            sent += chain.request()
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("x").body(body.toResponseBody()).build()
        }.build(),
        "lumierexx/myoon",
    )

    @Test
    fun aPlainQuestionForAPublicList() = runBlocking {
        val answer = """[{"tag_name":"v1.2.0","draft":true,"body":"x"},{"tag_name":"v1.1.1-beta","draft":false,"prerelease":true},{"tag_name":"v1.1.0-beta"},7,{}]"""
        assertEquals("drafts are not out yet", listOf("v1.1.1-beta", "v1.1.0-beta", ""), github(body = answer).tags())
        val request = sent.single()
        assertEquals("https://api.github.com/repos/lumierexx/myoon/releases?per_page=5", request.url.toString())
        assertEquals("GET", request.method)
        assertEquals("nothing about the phone or the installed version", mapOf("User-Agent" to "Myoon", "Accept" to "application/vnd.github+json"), request.headers.toMap())
        assertEquals("the repository is gone", emptyList<String>(), github(404, "{}").tags())
    }

    @Test
    fun anotherAnswerIsNoNews() {
        val strange = listOf(
            403 to "rate limit", 500 to "", 200 to "", 200 to "<html>", 200 to """{"message":"x"}""", 200 to "[".repeat(200_000), 200 to "[" + " ".repeat(600_000) + "]",
        )
        for ((code, body) in strange) {
            assertThrows("$code ${body.take(12)}", IOException::class.java) { runBlocking { github(code, body).tags() } }
        }
        assertTrue(sent.size == strange.size)
    }
}
