// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.playback

import com.lumierexx.myoon.core.model.ResolvedStream
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.StreamResolveException
import com.lumierexx.myoon.core.provider.StreamResolver
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class StreamUrlCacheTest {
    private val id = TrackId("t1")
    private var now = 1_000_000L

    /** Hands out url-1, url-2, ... each valid for [ttlMs]. */
    private class CountingResolver(private val clock: () -> Long, private val ttlMs: Long?) : StreamResolver {
        val calls = AtomicInteger()
        var delayMs = 0L

        override suspend fun resolve(id: TrackId): ResolvedStream {
            val n = calls.incrementAndGet()
            if (delayMs > 0) delay(delayMs)
            return ResolvedStream(id, "url-$n", ttlMs?.let { clock() + it })
        }
    }

    private class Http403 : IOException("HTTP 403")

    private fun cache(resolver: StreamResolver) = StreamUrlCache(resolver, clock = { now }, safetyMarginMs = 60_000)

    @Test
    fun reusesUrlUntilExpiry() = runTest {
        val resolver = CountingResolver({ now }, ttlMs = 6 * 60 * 60 * 1000L)
        val cache = cache(resolver)
        assertEquals("url-1", cache.get(id).url)
        now += 60 * 60 * 1000L
        assertEquals("url-1", cache.get(id).url)
        assertEquals(1, resolver.calls.get())
    }

    @Test
    fun resolvesAgainInsideSafetyMarginBeforeExpiry() = runTest {
        val resolver = CountingResolver({ now }, ttlMs = 10 * 60 * 1000L)
        val cache = cache(resolver)
        cache.get(id)
        now += 9 * 60 * 1000L + 1 // 59.999 s left < 60 s margin
        assertEquals("url-2", cache.get(id).url)
        assertEquals(2, resolver.calls.get())
    }

    @Test
    fun nonExpiringUrlIsReusedForever() = runTest {
        val resolver = CountingResolver({ now }, ttlMs = null)
        val cache = cache(resolver)
        cache.get(id)
        now += 365L * 24 * 60 * 60 * 1000
        cache.get(id)
        assertEquals(1, resolver.calls.get())
    }

    @Test
    fun concurrentRequestsShareOneResolution() = runTest {
        val resolver = CountingResolver({ now }, ttlMs = 3_600_000L).apply { delayMs = 100 }
        val cache = cache(resolver)
        val urls = List(5) { async { cache.get(id).url } }.awaitAll()
        assertEquals(List(5) { "url-1" }, urls)
        assertEquals(1, resolver.calls.get())
    }

    @Test
    fun retriesOnceWithFreshUrlAfter403() = runTest {
        val resolver = CountingResolver({ now }, ttlMs = 3_600_000L)
        val cache = cache(resolver)
        val opened = mutableListOf<String>()
        val result = cache.withStream(id, isExpired = { it is Http403 }) { stream ->
            opened += stream.url
            if (stream.url == "url-1") throw Http403()
            "ok:${stream.url}"
        }
        assertEquals("ok:url-2", result)
        assertEquals(listOf("url-1", "url-2"), opened)
        // The fresh URL is cached for the next open.
        assertEquals("url-2", cache.get(id).url)
        assertEquals(2, resolver.calls.get())
    }

    @Test
    fun secondConsecutive403IsPropagatedWithoutThirdAttempt() = runTest {
        val resolver = CountingResolver({ now }, ttlMs = 3_600_000L)
        val cache = cache(resolver)
        var attempts = 0
        try {
            cache.withStream(id, isExpired = { it is Http403 }) { attempts++; throw Http403() }
            fail("expected 403")
        } catch (_: Http403) {
        }
        assertEquals(2, attempts)
        assertEquals(2, resolver.calls.get())

        // "Coba lagi": a URL that was refused is not opened once more first.
        val opened = mutableListOf<String>()
        cache.withStream(id, isExpired = { it is Http403 }) { opened += it.url }
        assertEquals(1, opened.size)
        assertEquals(3, resolver.calls.get())
    }

    @Test
    fun otherErrorsAreNotRetried() = runTest {
        val resolver = CountingResolver({ now }, ttlMs = 3_600_000L)
        val cache = cache(resolver)
        var attempts = 0
        try {
            cache.withStream(id, isExpired = { it is Http403 }) { attempts++; throw IOException("timeout") }
            fail("expected IOException")
        } catch (e: IOException) {
            assertEquals("timeout", e.message)
        }
        assertEquals(1, attempts)
        assertEquals(1, resolver.calls.get())
    }

    @Test
    fun resolverFailureIsPropagatedAndNotCached() = runTest {
        var fail = true
        val resolver = object : StreamResolver {
            override suspend fun resolve(id: TrackId): ResolvedStream {
                if (fail) throw StreamResolveException(StreamResolveException.Reason.BOT_CHECK, "bot check")
                return ResolvedStream(id, "url-ok", null)
            }
        }
        val cache = cache(resolver)
        try {
            cache.get(id)
            fail("expected StreamResolveException")
        } catch (e: StreamResolveException) {
            assertEquals(StreamResolveException.Reason.BOT_CHECK, e.reason)
        }
        fail = false
        assertEquals("url-ok", cache.get(id).url)
    }

    @Test
    fun invalidateWithStaleKeepsNewerEntry() = runTest {
        val resolver = CountingResolver({ now }, ttlMs = 3_600_000L)
        val cache = cache(resolver)
        val first = cache.get(id)
        cache.invalidate(id)
        val second = cache.get(id)
        cache.invalidate(id, stale = first) // must not drop `second`
        assertSame(second, cache.get(id))
        assertTrue(resolver.calls.get() == 2)
    }
}
