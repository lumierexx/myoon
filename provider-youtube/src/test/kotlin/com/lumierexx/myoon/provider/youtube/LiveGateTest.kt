// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.provider.youtube

import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The network tests' own limits, without the network. */
class LiveGateTest {
    private val pauses = mutableListOf<Long>()
    private val gate = LiveGate { pauses += it }
    private val asked = AtomicInteger()
    private val inside = AtomicInteger()
    private var most = 0
    private var code = 200
    private var landsOn = ASKED

    private val client = OkHttpClient.Builder().addInterceptor(gate).addInterceptor { chain ->
        most = maxOf(most, inside.incrementAndGet())
        asked.incrementAndGet()
        Thread.sleep(5)
        inside.decrementAndGet()
        Response.Builder().request(chain.request().newBuilder().url(landsOn).build()).protocol(Protocol.HTTP_1_1)
            .code(code).message("").body("".toResponseBody()).build()
    }.build()

    private fun ask() = client.newCall(Request.Builder().url(ASKED).build()).execute().close()

    @Test
    fun requestsWaitForEachOther() = runBlocking {
        List(4) { async(Dispatchers.IO) { ask() } }.awaitAll()
        assertEquals(4, asked.get())
        assertEquals("at the same time", 1, most)
        assertEquals("one pause between each two", List(3) { LiveGate.PAUSE_MS }, pauses)
        assertEquals(3 * LiveGate.PAUSE_MS, gate.pausedMs)
        assertFalse(gate.refused)
    }

    @Test
    fun nothingIsAskedAfterARefusal() {
        for ((refusal, page) in listOf(403 to ASKED, 429 to ASKED, 200 to "https://www.google.com/sorry/index?q=1")) {
            gate.refused = false
            asked.set(0)
            code = 200
            landsOn = ASKED
            ask()
            code = refusal
            landsOn = page
            ask()
            assertTrue("$refusal $page", gate.refused)
            code = 200
            landsOn = ASKED
            assertThrows(IOException::class.java) { ask() }
            assertEquals(2, asked.get())
        }
    }

    private companion object {
        const val ASKED = "https://music.youtube.com/"
    }
}
