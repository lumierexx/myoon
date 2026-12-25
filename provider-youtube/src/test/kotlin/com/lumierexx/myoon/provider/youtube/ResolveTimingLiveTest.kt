// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.provider.youtube

import com.lumierexx.myoon.core.model.TrackId
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test

/** How long the first (cold) and next resolve take, request by request. Runs only with MYOON_NETWORK_TESTS=1. */
class ResolveTimingLiveTest {
    @Test
    fun coldThenWarm() = runBlocking {
        assumeTrue(System.getenv("MYOON_NETWORK_TESTS") == "1")
        val client = YouTubeMusicProvider.defaultClient().newBuilder().addInterceptor { chain ->
            val t = System.nanoTime()
            val r = chain.proceed(chain.request())
            val bytes = r.peekBody(Long.MAX_VALUE).bytes().size
            println("  ${(System.nanoTime() - t) / 1_000_000} ms  ${bytes / 1024} KB  ${r.code} ${r.request.url.host}${r.request.url.encodedPath}")
            r
        }.build()
        val provider = YouTubeMusicProvider(client)
        if (System.getenv("MYOON_WARM") == "1") provider.warmUp()
        for (id in listOf("kJQP7kiw5Fk", "JGwWNGJdvx8")) {
            val t = System.nanoTime()
            val s = provider.resolve(TrackId(id))
            val ms = (System.nanoTime() - t) / 1_000_000
            println("resolve $id: music=${provider.isMusic(TrackId(id))} loudness=${s.loudnessDb} title=${provider.track(TrackId(id))?.title} $ms ms, client=${Regex("[?&]c=([^&]+)").find(s.url)?.groupValues?.get(1)} n=${"&n=" in s.url} sig=${"sig=" in s.url}")
        }
    }
}
