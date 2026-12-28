// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.provider.youtube

import com.lumierexx.myoon.core.model.TrackId
import okhttp3.Interceptor
import org.junit.Test

/** How long the first (cold) and next resolve take, request by request, without the pauses. Runs only with MYOON_NETWORK_TESTS=1. */
class ResolveTimingLiveTest {
    private val printing = Interceptor { chain ->
        val t = System.nanoTime()
        val r = chain.proceed(chain.request())
        val bytes = r.peekBody(Long.MAX_VALUE).bytes().size
        println("  ${(System.nanoTime() - t) / 1_000_000} ms  ${bytes / 1024} KB  ${r.code} ${r.request.url.host}${r.request.url.encodedPath}")
        r
    }

    @Test
    fun coldThenWarm() = Live.ask({ addInterceptor(printing) }) { provider ->
        if (System.getenv("MYOON_WARM") == "1") provider.warmUp()
        for (id in listOf("kJQP7kiw5Fk", "JGwWNGJdvx8")) {
            val t = System.nanoTime()
            val paused = Live.gate.pausedMs
            val s = provider.resolve(TrackId(id))
            val ms = (System.nanoTime() - t) / 1_000_000 - (Live.gate.pausedMs - paused)
            println("resolve $id: music=${provider.isMusic(TrackId(id))} loudness=${s.loudnessDb} title=${provider.track(TrackId(id))?.title} $ms ms, client=${Regex("[?&]c=([^&]+)").find(s.url)?.groupValues?.get(1)} n=${"&n=" in s.url} sig=${"sig=" in s.url}")
        }
    }
}
