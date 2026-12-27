// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import android.app.Application
import android.net.NetworkCapabilities.TRANSPORT_CELLULAR
import android.net.NetworkCapabilities.TRANSPORT_VPN
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.FakeConnection
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.core.model.ResolvedStream
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.CatalogProvider
import com.lumierexx.myoon.core.provider.StreamResolver
import com.lumierexx.myoon.provider.RoutingProvider
import com.lumierexx.myoon.replace
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** "Hemat data": the lighter version of a song, on mobile data only, and one file from its start to its end. */
@RunWith(AndroidJUnit4::class)
class DataSaverTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val server = SongServer(app)
    private val phone = FakeConnection(app)
    private val real = RealPlayer(app)
    private val prefs = app.appGraph.prefs

    /** The songs YouTube was asked for. */
    private val asked = CopyOnWriteArrayList<String>()
    @Volatile private var hasLight = true

    private val catalog = object : CatalogProvider, StreamResolver {
        override suspend fun search(query: String) = emptyList<Track>()
        override suspend fun track(id: TrackId): Track? = null
        override suspend fun related(id: TrackId) = emptyList<Track>()
        override suspend fun resolve(id: TrackId): ResolvedStream {
            asked += id.value
            server.status = 200
            val time = asked.count { it == id.value }
            val light = ResolvedStream(id, server.address("${id.value}-light-$time"), null)
            return ResolvedStream(id, server.address("${id.value}-full-$time"), null, light = light.takeIf { hasLight })
        }
    }

    private fun song(id: String) = Track(TrackId(id), "Judul $id", "Artis", durationMs = 200_000, artworkUrl = "file:///android_asset/none.png")

    @Before
    fun open() {
        app.appGraph.replace("router", RoutingProvider(null, catalog, catalog))
        real.open()
    }

    @After
    fun close() {
        real.close()
        server.close()
    }

    private fun saveData(on: Boolean) {
        prefs.setDataSaver(on)
        real.waitFor("the setting is stored") { prefs.dataSaver.value == on }
    }

    /** Which files were fetched. The player opens each of these test songs several times, to find its length. */
    private val files get() = server.names.distinct()

    /** The file that was fetched for [id]. */
    private fun played(id: String): String {
        real.screen.playTracks(listOf(song(id)), 0)
        real.waitFor("$id plays") { real.screen.state.value.current?.mediaId == id && real.songIsLoaded }
        assertNull(real.screen.state.value.failure)
        return server.names.last()
    }

    @Test
    fun onlyWhenItIsOnAndOnlyOnMobileData() {
        phone.mobileData()
        assertEquals("off until it is turned on", "a-full-1", played("a"))
        saveData(true)
        assertEquals("b-light-1", played("b"))
        phone.on(7, TRANSPORT_VPN, TRANSPORT_CELLULAR)
        assertEquals("mobile data under a VPN", "c-light-1", played("c"))
        phone.wifi()
        assertEquals("d-full-1", played("d"))
        phone.mobileData()
        assertEquals("e-light-1", played("e"))
        saveData(false)
        assertEquals("f-full-1", played("f"))
        assertEquals("no question more than before", listOf("a", "b", "c", "d", "e", "f"), asked)
        assertEquals("one file for each song", asked.size, files.size)
    }

    /** The answer holds both versions, so a song played again on another connection costs no question. */
    @Test
    fun anotherConnectionNeedsNoNewQuestion() {
        saveData(true)
        phone.wifi()
        assertEquals("a-full-1", played("a"))
        played("b")
        phone.mobileData()
        assertEquals("a-light-1", played("a"))
        assertEquals(listOf("a", "b"), asked)
    }

    @Test
    fun aSongWithOneVersionPlaysAsItIs() {
        hasLight = false
        saveData(true)
        phone.mobileData()
        assertEquals("a-full-1", played("a"))
    }

    /** Bytes of the lighter file would be noise in the other one. */
    @Test
    fun aSongGoesOnWithTheFileItStartedWith() {
        saveData(true)
        phone.wifi()
        var before = 0
        server.breaksOff = {
            before = server.names.size
            phone.mobileData()
        }
        real.screen.playTracks(listOf(song("a"), song("b")), 0)
        real.waitFor("the next song is fetched too") { server.names.any { it.startsWith("b") } }
        assertTrue("opened again on mobile data", before > 0 && server.names[before] == "a-full-1")
        assertEquals("the next one is lighter", listOf("a-full-1", "b-light-1"), files)
        assertEquals("a", real.screen.state.value.current?.mediaId)
        assertNull(real.screen.state.value.failure)
    }

    @Test
    fun alsoWhenItsAddressEndsMeanwhile() {
        saveData(true)
        phone.mobileData()
        server.breaksOff = {
            server.status = 403
            phone.wifi()
        }
        real.screen.playTracks(listOf(song("a")), 0)
        real.waitFor("fetched at its new address") { "a-light-2" in server.names && real.songIsLoaded }
        assertEquals(listOf("a-light-1", "a-light-2"), files)
        assertEquals("asked once more", listOf("a", "a"), asked)
    }
}
