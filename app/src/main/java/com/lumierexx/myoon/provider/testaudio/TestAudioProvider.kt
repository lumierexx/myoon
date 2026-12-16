// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.provider.testaudio

import com.lumierexx.myoon.core.model.ResolvedStream
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.CatalogProvider
import com.lumierexx.myoon.core.provider.StreamResolveException
import com.lumierexx.myoon.core.provider.StreamResolver

/**
 * Stage-2 stand-in provider: synthetic tones bundled as assets
 * (tools/generate-test-audio.sh). Not part of the product catalog.
 *
 * Its URLs "expire" after [ttlMs] so the play-time resolve path is exercised
 * exactly like a real streaming provider.
 */
class TestAudioProvider(
    private val clock: () -> Long = System::currentTimeMillis,
    private val ttlMs: Long = 5 * 60 * 1000L,
) : CatalogProvider, StreamResolver {

    val tracks: List<Track> = listOf(
        Track(TrackId("uji-1"), "Nada Uji Satu", "Myōon Lab", "Audio Uji", 60_000),
        Track(TrackId("uji-2"), "Nada Uji Dua", "Myōon Lab", "Audio Uji", 90_000),
        Track(TrackId("uji-3"), "Nada Uji Tiga (panjang)", "Myōon Lab", "Audio Uji", 180_000),
    )
    private val byId = tracks.associateBy { it.id }

    companion object {
        const val ID_PREFIX = "uji-"
    }

    override suspend fun search(query: String): List<Track> =
        tracks.filter { it.title.contains(query, ignoreCase = true) }

    override suspend fun track(id: TrackId): Track? = byId[id]

    override suspend fun resolve(id: TrackId): ResolvedStream {
        if (id !in byId) throw StreamResolveException(StreamResolveException.Reason.NOT_FOUND, "Unknown test track $id")
        return ResolvedStream(
            trackId = id,
            url = "asset:///test-audio/${id.value}.ogg",
            expiresAtMs = clock() + ttlMs,
            mimeType = "audio/ogg",
        )
    }
}
