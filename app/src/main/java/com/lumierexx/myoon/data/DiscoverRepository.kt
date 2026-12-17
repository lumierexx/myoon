// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import android.util.Log
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.CatalogException
import com.lumierexx.myoon.core.provider.CatalogProvider
import com.lumierexx.myoon.core.provider.StreamResolveException
import com.lumierexx.myoon.data.db.DiscoverDao
import com.lumierexx.myoon.data.db.MyoonDatabase
import com.lumierexx.myoon.data.db.toEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Related songs from YouTube Music (no login), cached in Room so Beranda and
 * Auto-DJ open instantly and work offline with what was seen before.
 *
 * Network use is kept small: a seed is fetched at most once per [maxAgeMs], one
 * request at a time, and after a bot check or login wall no more requests are made
 * until the app restarts (no workaround is tried).
 */
class DiscoverRepository(
    db: MyoonDatabase,
    private val catalog: CatalogProvider,
    private val now: () -> Long = System::currentTimeMillis,
    private val maxAgeMs: Long = 12 * HOUR,
) {
    private val dao: DiscoverDao = db.discover()
    private val network = Mutex()

    @Volatile
    var blocked: Boolean = false
        private set

    /** Changes whenever a related list is stored. */
    val changes: Flow<Int> = dao.fetchCount()

    suspend fun cached(seed: TrackId): List<Track> = dao.related(seed.value).map { it.toTrack() }

    /**
     * Related songs of [seed]: the cache when fresh, otherwise one fetch. Failures keep the
     * cache. With [force] a fresh cache is fetched again (Auto-DJ needs more songs).
     */
    suspend fun related(seed: TrackId, force: Boolean = false): List<Track> {
        val fetchedAt = dao.fetchedAt(seed.value)
        if (!force && fetchedAt != null && now() - fetchedAt < maxAgeMs) return cached(seed)
        if (blocked) return cached(seed)
        return network.withLock {
            // Another caller may have fetched it meanwhile.
            val again = dao.fetchedAt(seed.value)
            if (!force && again != null && now() - again < maxAgeMs) return@withLock cached(seed)
            try {
                val tracks = catalog.related(seed)
                if (tracks.isNotEmpty()) dao.replaceRelated(seed.value, tracks.map { it.toEntity() }, now())
                tracks.ifEmpty { cached(seed) }
            } catch (e: CatalogException) {
                if (e.reason == StreamResolveException.Reason.BOT_CHECK || e.reason == StreamResolveException.Reason.LOGIN_REQUIRED) {
                    blocked = true
                }
                Log.w(TAG, "related ${seed.value} failed: ${e.reason}")
                cached(seed)
            }
        }
    }

    /** Forgets lists older than 30 days. */
    suspend fun trim() {
        val before = now() - 30 * 24 * HOUR
        dao.trimRelated(before)
        dao.trimFetches(before)
    }

    private companion object {
        const val TAG = "MyoonDiscover"
        const val HOUR = 60 * 60 * 1000L
    }
}
