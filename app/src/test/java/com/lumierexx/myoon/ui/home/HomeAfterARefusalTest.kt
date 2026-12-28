// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.home

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.FakeConnection
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.CatalogException
import com.lumierexx.myoon.core.provider.CatalogProvider
import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import com.lumierexx.myoon.replace
import com.lumierexx.myoon.provider.RoutingProvider
import com.lumierexx.myoon.provider.testaudio.TestAudioProvider
import java.time.Duration
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/** Beranda looks for songs by itself. Refused (HTTP 403), it stops, and goes on when it can. */
@RunWith(AndroidJUnit4::class)
class HomeAfterARefusalTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val phone = FakeConnection(app)
    private val asked = CopyOnWriteArrayList<String>()
    @Volatile private var refuses = true

    private val catalog = object : CatalogProvider {
        @Volatile override var refusing = false
        override fun forgetRefusal() {
            refusing = false
        }
        override suspend fun search(query: String) = emptyList<Track>()
        override suspend fun track(id: TrackId): Track? = null
        override suspend fun isMusic(id: TrackId) = true
        override suspend fun related(id: TrackId): List<Track> {
            asked += id.value
            refusing = refuses
            if (refuses) throw CatalogException(Reason.REFUSED, "HTTP 403")
            return (1..4).map { song("${id.value}-$it") }
        }
    }

    private fun song(id: String) = Track(TrackId(id), "Judul $id", "Artis $id", durationMs = 200_000, artworkUrl = "file:///android_asset/none.png")

    private fun settle() = repeat(25) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
        Thread.sleep(20)
    }

    @Test
    fun itGoesOnWhereItWasStopped() {
        app.appGraph.replace("router", RoutingProvider(null, catalog, TestAudioProvider()))
        fun played(id: String) = runBlocking { app.appGraph.library.recordPlay(song(id)) }
        listOf("a", "b", "c").forEach(::played)
        val home = HomeViewModel(app)
        phone.wifi()
        settle()
        assertEquals("one question: ${asked}", 1, asked.size)

        // Another song was played, one from the phone for example: YouTube still refuses.
        played("d")
        settle()
        assertEquals(1, asked.size)

        // YouTube answered something the person asked for: the same songs are reason enough at the next play.
        refuses = false
        catalog.refusing = false
        played("d")
        settle()
        val afterwards = asked.toList()
        assertEquals("for the last three songs", listOf("c", "d", "c", "b"), afterwards)
        assertTrue(home.feed.value.quickPicks.isNotEmpty())

        // Another connection: nothing that is there is asked for again.
        phone.mobileData()
        settle()
        assertEquals(afterwards, asked.toList())
    }

    @Test
    fun onAnotherConnectionItAsksOnceMore() {
        app.appGraph.replace("router", RoutingProvider(null, catalog, TestAudioProvider()))
        runBlocking { listOf("a", "b").forEach { app.appGraph.library.recordPlay(song(it)) } }
        val home = HomeViewModel(app)
        phone.wifi()
        settle()
        assertEquals(1, asked.size)
        phone.mobileData()
        settle()
        assertEquals("refused there too", 2, asked.size)
        refuses = false
        phone.off()
        phone.wifi()
        settle()
        assertTrue("$asked", asked.drop(2).containsAll(listOf("a", "b")))
        assertTrue(home.feed.value.quickPicks.isNotEmpty())
    }
}
