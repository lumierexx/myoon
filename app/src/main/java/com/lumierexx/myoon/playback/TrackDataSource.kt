// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import com.lumierexx.myoon.core.playback.StreamUrlCache
import com.lumierexx.myoon.core.provider.StreamResolveException
import java.io.IOException
import kotlinx.coroutines.runBlocking

/**
 * Opens `myoon://track/<id>` URIs by resolving the ID to a stream URL right
 * before playback (via [StreamUrlCache]) and delegating to an upstream
 * source. A 403 from upstream triggers exactly one re-resolve and retry.
 * Any other URI is passed straight to upstream. [savesData]: whether the
 * lighter version of a song is wanted, if there is one.
 */
@UnstableApi
class TrackDataSource(
    private val upstreamFactory: DataSource.Factory,
    private val urlCache: StreamUrlCache,
    savesData: () -> Boolean = { false },
) : DataSource {
    /**
     * Decided once. Media3 loads a whole song through one source, and after a seek or a dropped connection it goes
     * on from a byte of the same file, also when the phone is on another connection by then.
     */
    private val light by lazy(savesData)

    private val transferListeners = mutableListOf<TransferListener>()
    private var upstream: DataSource? = null
    private var resolvedUri: Uri? = null

    override fun addTransferListener(transferListener: TransferListener) {
        transferListeners += transferListener
        upstream?.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val trackId = TrackUris.trackIdOf(dataSpec.uri) ?: return openUpstream(dataSpec)
        return try {
            // Called on Media3's loader thread, so blocking here is expected.
            runBlocking {
                urlCache.withStream(trackId, isExpired = ::isExpiredUrlError) { stream ->
                    LoudnessTable.note(trackId.value, stream.loudnessDb)
                    val file = stream.light?.takeIf { light } ?: stream
                    openUpstream(
                        dataSpec.buildUpon()
                            .setUri(Uri.parse(file.url))
                            .setHttpRequestHeaders(dataSpec.httpRequestHeaders + file.headers)
                            .build(),
                    )
                }
            }
        } catch (e: StreamResolveException) {
            throw TrackUnavailableException(e)
        }
    }

    private fun openUpstream(spec: DataSpec): Long {
        closeQuietly()
        val source = upstreamFactory.createDataSource().also { s -> transferListeners.forEach(s::addTransferListener) }
        upstream = source
        resolvedUri = spec.uri
        return source.open(spec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        checkNotNull(upstream) { "read() before open()" }.read(buffer, offset, length)

    override fun getUri(): Uri? = upstream?.uri ?: resolvedUri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream?.responseHeaders ?: emptyMap()

    override fun close() {
        try {
            upstream?.close()
        } finally {
            upstream = null
            resolvedUri = null
        }
    }

    private fun closeQuietly() {
        try {
            upstream?.close()
        } catch (_: IOException) {
        }
        upstream = null
    }

    class Factory(
        private val upstreamFactory: DataSource.Factory,
        private val urlCache: StreamUrlCache,
        private val savesData: () -> Boolean,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = TrackDataSource(upstreamFactory, urlCache, savesData)
    }

    companion object {
        fun isExpiredUrlError(e: Throwable): Boolean =
            e is HttpDataSource.InvalidResponseCodeException && e.responseCode == 403

        /** The server does not hand the stream out: a 403 again with a new URL, or too many requests. */
        fun isRefusal(e: Throwable): Boolean =
            isExpiredUrlError(e) || e is HttpDataSource.InvalidResponseCodeException && e.responseCode == 429
    }
}

/** Surfaces a provider refusal (login, bot check, ...) through Media3's IOException path. */
class TrackUnavailableException(val resolveError: StreamResolveException) :
    IOException(resolveError.message, resolveError)
