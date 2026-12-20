// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.provider

import com.lumierexx.myoon.core.model.ResolvedStream
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.CatalogProvider
import com.lumierexx.myoon.core.provider.StreamResolveException
import com.lumierexx.myoon.core.provider.StreamResolver
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Device songs never reach the catalog. */
class RoutingProviderTest {
    private val asked = mutableListOf<String>()
    private val catalog = object : CatalogProvider, StreamResolver {
        override suspend fun search(query: String): List<Track> = emptyList<Track>().also { asked += "search:$query" }
        override suspend fun track(id: TrackId): Track? = null.also { asked += "track:$id" }
        override suspend fun related(id: TrackId): List<Track> = emptyList<Track>().also { asked += "related:$id" }
        override suspend fun isMusic(id: TrackId): Boolean? = null.also { asked += "isMusic:$id" }
        override suspend fun resolve(id: TrackId): ResolvedStream = ResolvedStream(id, "https://x", null).also { asked += "resolve:$id" }
    }
    private val router = RoutingProvider(null, catalog, catalog)

    @Test
    fun localIdsStayOnTheDevice() = runTest {
        val id = TrackId("local:42")
        assertNull(router.track(id))
        assertEquals(emptyList<Track>(), router.related(id))
        assertEquals(true, router.isMusic(id))
        assertTrue(runCatching { router.resolve(id) }.exceptionOrNull() is StreamResolveException)
        assertEquals(emptyList<String>(), asked)
        router.related(TrackId("abc"))
        assertEquals(listOf("related:abc"), asked)
    }
}
