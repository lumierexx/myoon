// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.provider.youtube

import org.junit.Assert.assertTrue
import org.junit.Test

/** Hits the real service. Runs only with MYOON_NETWORK_TESTS=1. */
class YouTubeMusicLiveTest {
    @Test
    fun searchAndResolveFirstSong() = Live.ask { provider ->
        val results = provider.search("Hindia Evaluasi")
        results.take(5).forEach { println("result ${it.id} | ${it.title} | ${it.artist} | ${it.durationMs} | ${it.artworkUrl}") }
        assertTrue(results.isNotEmpty())
        val stream = provider.resolve(results.first().id)
        println("stream mime=${stream.mimeType} expires=${stream.expiresAtMs} headers=${stream.headers.keys} host=${java.net.URI(stream.url).host}")
    }
}
