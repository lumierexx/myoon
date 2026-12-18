// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheKeyFactory
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

/**
 * Playback cache: up to 64 MB (roughly 15 songs) of recently played audio in the app's cache
 * folder (Android may clear it; it is never exported or shown as files).
 * Keyed by track ID, not by the expiring stream URL, so a cached song plays
 * again without resolving or network.
 */
@UnstableApi
object MediaCache {
    const val MAX_BYTES = 64L * 1024 * 1024

    fun create(context: Context, maxBytes: Long = MAX_BYTES): Cache = SimpleCache(
        File(context.cacheDir, "media"),
        LeastRecentlyUsedCacheEvictor(maxBytes),
        StandaloneDatabaseProvider(context),
    )

    /** `myoon://track/<id>` → `<id>`; any other URI keeps Media3's default key. */
    val keyFactory = CacheKeyFactory { spec: DataSpec ->
        TrackUris.trackIdOf(spec.uri)?.value ?: CacheKeyFactory.DEFAULT.buildCacheKey(spec)
    }

    /** Cache in front of [upstream]; reads that are fully cached never open [upstream]. */
    fun dataSourceFactory(cache: Cache, upstream: DataSource.Factory): DataSource.Factory =
        CacheDataSource.Factory()
            .setCache(cache)
            .setCacheKeyFactory(keyFactory)
            .setUpstreamDataSourceFactory(upstream)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
}
