// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.browse

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.model.CatalogArtist
import com.lumierexx.myoon.core.model.CatalogCollection
import com.lumierexx.myoon.core.model.CatalogItem
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import com.lumierexx.myoon.ui.theme.MyoonTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h852dp-xhdpi")
class BrowseScreenTest {
    @get:Rule val rule = createComposeRule()

    private val cover = File.createTempFile("cover", ".png").also { f ->
        f.outputStream().use { Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(200, 90, 40)) }.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }.let { "file://${it.path}" }
    private val songs = (1..9).map { Track(TrackId("s$it"), "Lagu Nomor $it", "Hindia", durationMs = 200_000L + it * 1_000, artworkUrl = cover) }
    private val album = CatalogCollection("OLAK1", "Berjalan Dengan Angin", "Hindia", cover, isAlbum = true)
    private val played = mutableListOf<Triple<Int, Int, Boolean>>()
    private val opened = mutableListOf<CatalogItem>()
    private val saved = mutableListOf<Pair<String, Int>>()
    private val actions = BrowseActions({ t, i, c -> played += Triple(t.size, i, c) }, { opened += it }, { n, t -> saved += n to t.size }, {}, {})

    private val page = mutableStateOf(BrowsePage(album, PageSongs.Ready(songs)))
    private fun show(fontScale: Float = 1f) = rule.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            MyoonTheme { BrowseScreen(page.value, "s2", actions, 120.dp) }
        }
    }

    private fun shot(name: String) {
        val dir = System.getenv("MYOON_SHOTS") ?: return
        repeat(5) { Thread.sleep(60); rule.waitForIdle() }
        File(dir).mkdirs()
        File(dir, "$name.png").outputStream().use { rule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun anAlbumPlaysInOrderSavesAndOpensItsArtist() {
        show()
        shot("b1-album")
        rule.onNodeWithText("Putar semua").performClick()
        rule.onNodeWithText("Lagu Nomor 3").performClick()
        assertEquals(listOf(Triple(9, 0, true), Triple(9, 2, true)), played)
        rule.onNodeWithContentDescription("Simpan sebagai playlist di HP ini").performScrollTo().performClick()
        assertEquals(listOf("Berjalan Dengan Angin" to 9), saved)
        rule.onNodeWithText("Album · Hindia").performClick()
        assertEquals(CatalogArtist("Hindia", null), opened.single())
    }

    @Test
    fun anArtistShowsFiveSongsThenAlbums() {
        page.value = BrowsePage(CatalogArtist("Hindia", cover), PageSongs.Ready(songs), listOf(album, album.copy(id = "2", name = "Lagipula Hidup Akan Berakhir")))
        show()
        shot("b2-artist")
        rule.onNodeWithText("Lagu Nomor 6").assertDoesNotExist()
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Tampilkan semua lagu"))
        rule.onNodeWithText("Tampilkan semua lagu").performClick()
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Lagu Nomor 9"))
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Album dan single"))
        rule.onNodeWithText("Berjalan Dengan Angin").performClick()
        assertEquals(album, opened.single())
    }

    @Test
    fun aFailedPageExplainsItself() {
        page.value = BrowsePage(album, PageSongs.Failed(Reason.NETWORK))
        show(fontScale = 1.6f)
        shot("b3-failed-large")
        rule.onNodeWithText("Coba lagi").assertExists()
    }

    @Test
    fun openPagesStackAndComeBackAfterTheProcessEnded() {
        val state = SavedStateHandle()
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = BrowseViewModel(app, state)
        val artist = CatalogArtist("Hindia", null)
        vm.open(artist)
        vm.open(album)
        vm.open(album)
        assertEquals(listOf<CatalogItem>(artist, album), BrowseViewModel(app, state).pages.value.map { it.item })
        // Opened again from the album: moves to the top, not a second copy.
        vm.open(artist)
        assertEquals(listOf<CatalogItem>(album, artist), vm.pages.value.map { it.item })
        vm.back()
        vm.back()
        assertEquals(0, vm.pages.value.size)
    }
}
