// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.playback

import com.lumierexx.myoon.core.model.ResolvedStream
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.StreamResolver
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Resolves track IDs to stream URLs at play time and reuses each URL until it
 * expires. Concurrent requests for the same ID share one resolution.
 *
 * Policy (see docs/architecture.md):
 * - a cached stream is valid while `now < expiresAtMs - safetyMarginMs`;
 * - when opening a URL fails with an "expired" error (HTTP 403), the entry is
 *   dropped and the ID is resolved again exactly once. A second URL that fails
 *   the same way is dropped too, so the next play starts with a new one.
 */
class StreamUrlCache(
    private val resolver: StreamResolver,
    private val clock: () -> Long = System::currentTimeMillis,
    private val safetyMarginMs: Long = DEFAULT_SAFETY_MARGIN_MS,
) {
    private val entries = ConcurrentHashMap<TrackId, ResolvedStream>()
    private val locks = ConcurrentHashMap<TrackId, Mutex>()

    /** Returns a valid cached stream or resolves a fresh one. */
    suspend fun get(id: TrackId): ResolvedStream {
        entries[id]?.takeIf(::isFresh)?.let { return it }
        val lock = locks.computeIfAbsent(id) { Mutex() }
        return lock.withLock {
            entries[id]?.takeIf(::isFresh) ?: resolver.resolve(id).also { entries[id] = it }
        }
    }

    /**
     * Drops the cached entry for [id]. When [stale] is given, the entry is only
     * dropped if it is still that stream, so a newer URL fetched by another
     * caller is kept.
     */
    fun invalidate(id: TrackId, stale: ResolvedStream? = null) {
        if (stale == null) entries.remove(id) else entries.remove(id, stale)
    }

    /**
     * Opens [id] with [open]. If [open] fails with an error for which
     * [isExpired] is true, the URL is resolved again and [open] is retried
     * once. Any second failure is propagated unchanged.
     */
    suspend fun <T> withStream(
        id: TrackId,
        isExpired: (Throwable) -> Boolean,
        open: (ResolvedStream) -> T,
    ): T {
        val first = get(id)
        return try {
            open(first)
        } catch (e: Throwable) {
            if (!isExpired(e)) throw e
            invalidate(id, first)
            val second = get(id)
            try {
                open(second)
            } catch (again: Throwable) {
                if (isExpired(again)) invalidate(id, second)
                throw again
            }
        }
    }

    private fun isFresh(stream: ResolvedStream): Boolean {
        val expiresAt = stream.expiresAtMs ?: return true
        return clock() < expiresAt - safetyMarginMs
    }

    companion object {
        const val DEFAULT_SAFETY_MARGIN_MS = 60_000L
    }
}
