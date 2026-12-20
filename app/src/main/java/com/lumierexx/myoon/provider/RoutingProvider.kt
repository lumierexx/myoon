// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.provider

import com.lumierexx.myoon.core.model.ResolvedStream
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.CatalogProvider
import com.lumierexx.myoon.core.provider.StreamResolver
import com.lumierexx.myoon.core.search.SearchScope
import com.lumierexx.myoon.provider.testaudio.TestAudioProvider

/**
 * Sends test-audio IDs (`uji-*`) to the bundled test provider and everything
 * else to the YouTube Music catalog.
 */
class RoutingProvider(
    private val testAudio: TestAudioProvider?,
    private val catalog: CatalogProvider,
    private val resolver: StreamResolver,
) : CatalogProvider, StreamResolver {

    private fun isTest(id: TrackId) = testAudio != null && id.value.startsWith(TestAudioProvider.ID_PREFIX)

    override suspend fun search(query: String): List<Track> = catalog.search(query)

    override suspend fun search(query: String, scope: SearchScope): List<Track> = catalog.search(query, scope)

    override suspend fun suggestions(query: String): List<String> = catalog.suggestions(query)

    override suspend fun track(id: TrackId): Track? =
        if (isTest(id)) testAudio!!.track(id) else catalog.track(id)

    override suspend fun playlist(listId: String) = catalog.playlist(listId)

    override suspend fun related(id: TrackId): List<Track> =
        if (isTest(id)) emptyList() else catalog.related(id)

    override suspend fun isMusic(id: TrackId): Boolean? =
        if (isTest(id)) true else catalog.isMusic(id)

    override suspend fun resolve(id: TrackId): ResolvedStream =
        if (isTest(id)) testAudio!!.resolve(id) else resolver.resolve(id)
}
