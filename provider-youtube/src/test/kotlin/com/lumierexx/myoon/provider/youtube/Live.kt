// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.provider.youtube

import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import java.io.IOException
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import org.junit.Assume.assumeTrue

/** Every test that asks the real service does it through here. */
internal object Live {
    val gate = LiveGate()

    /** Runs [test] with MYOON_NETWORK_TESTS=1 only, and not after YouTube refused an earlier one. */
    fun ask(client: OkHttpClient.Builder.() -> Unit = {}, test: suspend (YouTubeMusicProvider) -> Unit) {
        assumeTrue("MYOON_NETWORK_TESTS is not 1", System.getenv("MYOON_NETWORK_TESTS") == "1")
        assumeTrue(LiveGate.REFUSED, !gate.refused)
        val http = YouTubeMusicProvider.defaultClient().newBuilder().addInterceptor(gate).apply(client).build()
        try {
            runBlocking { test(YouTubeMusicProvider(http)) }
        } catch (e: Throwable) {
            if (failureReason(e) in setOf(Reason.BOT_CHECK, Reason.REFUSED)) gate.refused = true
            throw e
        }
    }
}

/**
 * Sends one request at a time, with a pause before each next one, and none after a refusal.
 * YouTube holds back a whole internet connection that asks too much, and with it every phone there.
 */
internal class LiveGate(private val sleep: (Long) -> Unit = Thread::sleep) : Interceptor {
    @Volatile var refused = false
    /** The pauses so far, for tests that measure time. */
    @Volatile var pausedMs = 0L
        private set
    private var started = false

    @Synchronized
    override fun intercept(chain: Interceptor.Chain): Response {
        if (refused) throw IOException(REFUSED)
        if (started) {
            sleep(PAUSE_MS)
            pausedMs += PAUSE_MS
        }
        started = true
        val response = chain.proceed(chain.request())
        refused = response.code == 403 || response.code == 429 || response.request.url.encodedPath.startsWith("/sorry")
        return response
    }

    companion object {
        const val PAUSE_MS = 3_000L
        const val REFUSED = "YouTube refused an earlier request of this run"
    }
}
