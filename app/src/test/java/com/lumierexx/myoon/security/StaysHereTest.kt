// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.security

import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.URI
import org.junit.Assert.assertEquals
import org.junit.Test

/** The root build file keeps tests on this computer. Only looks up which way a request would take; nothing is sent. */
class StaysHereTest {
    private fun way(address: String): Proxy = ProxySelector.getDefault().select(URI(address)).single()

    @Test
    fun noTestReachesARealService() {
        for (address in listOf("https://music.youtube.com/", "https://i.ytimg.com/a.jpg", "https://lrclib.net/api/get", "https://api.github.com/", "http://example.com/")) {
            val door = way(address).address() as? InetSocketAddress
            assertEquals(address, "127.0.0.1" to 9, door?.hostString to door?.port)
        }
        assertEquals("the servers tests start themselves", Proxy.NO_PROXY, way("http://127.0.0.1:8080/song"))
        assertEquals(Proxy.NO_PROXY, way("http://localhost:8080/song"))
    }
}
