// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lumierexx.myoon.core.model.ResolvedStream
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.playback.StreamUrlCache
import com.lumierexx.myoon.core.provider.StreamResolveException
import com.lumierexx.myoon.core.provider.StreamResolver
import com.lumierexx.myoon.provider.testaudio.TestAudioProvider
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

/** Runs on the device: real asset decoding path, injected HTTP 403s. */
@UnstableApi
@RunWith(AndroidJUnit4::class)
class TrackDataSourceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val id = TrackId("uji-1")

    /** Counts resolutions and delegates to the bundled test audio. */
    private class CountingResolver(private val delegate: StreamResolver) : StreamResolver {
        val calls = AtomicInteger()
        override suspend fun resolve(id: TrackId): ResolvedStream = delegate.resolve(id).also { calls.incrementAndGet() }
    }

    /** Upstream whose first [forbiddenOpens] opens fail with HTTP 403. */
    private inner class Flaky403Factory(private var forbiddenOpens: Int) : DataSource.Factory {
        val opens = AtomicInteger()
        private val real = DefaultDataSource.Factory(context)

        override fun createDataSource(): DataSource {
            val delegate = real.createDataSource()
            return object : DataSource by delegate {
                override fun addTransferListener(transferListener: TransferListener) = delegate.addTransferListener(transferListener)

                override fun open(dataSpec: DataSpec): Long {
                    opens.incrementAndGet()
                    if (forbiddenOpens > 0) {
                        forbiddenOpens--
                        throw HttpDataSource.InvalidResponseCodeException(
                            403, "Forbidden", null, emptyMap(), dataSpec, ByteArray(0),
                        )
                    }
                    return delegate.open(dataSpec)
                }
            }
        }
    }

    private fun readAll(source: DataSource, uri: Uri): Long {
        source.open(DataSpec(uri))
        var total = 0L
        val buf = ByteArray(16 * 1024)
        try {
            while (true) {
                val n = source.read(buf, 0, buf.size)
                if (n == C.RESULT_END_OF_INPUT) break
                total += n
            }
        } finally {
            source.close()
        }
        return total
    }

    @Test
    fun resolvesTrackIdToStreamAtOpenTime() {
        val resolver = CountingResolver(TestAudioProvider())
        val source = TrackDataSource(Flaky403Factory(0), StreamUrlCache(resolver))
        val bytes = readAll(source, TrackUris.of(id))
        assertTrue("expected audio bytes, got $bytes", bytes > 100_000)
        assertEquals(1, resolver.calls.get())
    }

    @Test
    fun cachedUrlIsReusedAcrossOpens() {
        val resolver = CountingResolver(TestAudioProvider())
        val cache = StreamUrlCache(resolver)
        readAll(TrackDataSource(Flaky403Factory(0), cache), TrackUris.of(id))
        readAll(TrackDataSource(Flaky403Factory(0), cache), TrackUris.of(id))
        assertEquals(1, resolver.calls.get())
    }

    @Test
    fun single403TriggersOneReResolveAndSucceeds() {
        val resolver = CountingResolver(TestAudioProvider())
        val upstream = Flaky403Factory(1)
        val bytes = readAll(TrackDataSource(upstream, StreamUrlCache(resolver)), TrackUris.of(id))
        assertTrue(bytes > 100_000)
        assertEquals(2, resolver.calls.get())
        assertEquals(2, upstream.opens.get())
    }

    @Test
    fun repeated403FailsAfterExactlyOneRetry() {
        val resolver = CountingResolver(TestAudioProvider())
        val upstream = Flaky403Factory(5)
        try {
            readAll(TrackDataSource(upstream, StreamUrlCache(resolver)), TrackUris.of(id))
            fail("expected 403")
        } catch (e: HttpDataSource.InvalidResponseCodeException) {
            assertEquals(403, e.responseCode)
        }
        assertEquals(2, resolver.calls.get())
        assertEquals(2, upstream.opens.get())
    }

    @Test
    fun providerRefusalSurfacesAsTrackUnavailable() {
        val refusing = object : StreamResolver {
            override suspend fun resolve(id: TrackId): ResolvedStream =
                throw StreamResolveException(StreamResolveException.Reason.BOT_CHECK, "Sign in to confirm you're not a bot")
        }
        try {
            readAll(TrackDataSource(Flaky403Factory(0), StreamUrlCache(refusing)), TrackUris.of(id))
            fail("expected TrackUnavailableException")
        } catch (e: TrackUnavailableException) {
            assertEquals(StreamResolveException.Reason.BOT_CHECK, e.resolveError.reason)
        }
    }

    @Test
    fun nonTrackUriPassesThrough() {
        val resolver = CountingResolver(TestAudioProvider())
        val bytes = readAll(TrackDataSource(Flaky403Factory(0), StreamUrlCache(resolver)), Uri.parse("asset:///test-audio/uji-2.ogg"))
        assertTrue(bytes > 100_000)
        assertEquals(0, resolver.calls.get())
    }

    @Test
    fun fullyCachedTrackReplaysWithoutResolving() {
        val dir = java.io.File(context.cacheDir, "media-test-${System.nanoTime()}")
        val cache = androidx.media3.datasource.cache.SimpleCache(
            dir,
            androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor(MediaCache.MAX_BYTES),
            androidx.media3.database.StandaloneDatabaseProvider(context),
        )
        try {
            val resolver = CountingResolver(TestAudioProvider())
            val upstream = Flaky403Factory(forbiddenOpens = 0)
            val factory = MediaCache.dataSourceFactory(cache, TrackDataSource.Factory(upstream, StreamUrlCache(resolver)))
            val uri = TrackUris.of(id)

            val first = readAll(factory.createDataSource(), uri)
            assertTrue(first > 0)
            assertEquals(1, resolver.calls.get())
            assertEquals("cached under the track ID, not the stream URL", first, cache.getCachedBytes(id.value, 0, C.LENGTH_UNSET.toLong()))

            // Second play: served from the cache, no resolve and no upstream open.
            val opensBefore = upstream.opens.get()
            assertEquals(first, readAll(factory.createDataSource(), uri))
            assertEquals(1, resolver.calls.get())
            assertEquals(opensBefore, upstream.opens.get())
        } finally {
            cache.release()
            dir.deleteRecursively()
        }
    }
}
