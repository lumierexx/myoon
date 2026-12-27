// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.discover.CoverAccent
import com.lumierexx.myoon.core.discover.FavoriteArtist
import com.lumierexx.myoon.core.discover.Mood
import com.lumierexx.myoon.core.discover.Unwanted
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.AccountState
import com.lumierexx.myoon.data.ImportOutcome
import com.lumierexx.myoon.data.Playlist
import com.lumierexx.myoon.ui.about.AboutScreen
import com.lumierexx.myoon.ui.about.PrivacyScreen
import com.lumierexx.myoon.ui.account.AccountUi
import com.lumierexx.myoon.ui.autodj.AutoDjPlayback
import com.lumierexx.myoon.ui.autodj.AutoDjScreen
import com.lumierexx.myoon.ui.autodj.AutoDjUiState
import com.lumierexx.myoon.ui.components.DockTab
import com.lumierexx.myoon.ui.components.EqualizerBars
import com.lumierexx.myoon.ui.components.GlassEnvironment
import com.lumierexx.myoon.ui.components.LocalGlass
import com.lumierexx.myoon.ui.components.LocalPageVisible
import com.lumierexx.myoon.ui.components.LocalPlaying
import com.lumierexx.myoon.ui.components.LocalProfileNews
import com.lumierexx.myoon.ui.components.MenuTint
import com.lumierexx.myoon.ui.components.TopTint
import com.lumierexx.myoon.ui.components.animateAppLight
import com.lumierexx.myoon.ui.home.ContinueItem
import com.lumierexx.myoon.ui.home.HomeFeed
import com.lumierexx.myoon.ui.home.HomeScreen
import com.lumierexx.myoon.ui.library.AdvancedScreen
import com.lumierexx.myoon.ui.library.CollectionActions
import com.lumierexx.myoon.ui.library.CollectionFilter
import com.lumierexx.myoon.ui.library.CollectionScreen
import com.lumierexx.myoon.ui.library.LibraryEnvironment
import com.lumierexx.myoon.ui.library.LibraryUiState
import com.lumierexx.myoon.ui.library.LocalLibrary
import com.lumierexx.myoon.ui.library.ProfileScreen
import com.lumierexx.myoon.ui.library.TrackActions
import com.lumierexx.myoon.ui.search.SearchContent
import com.lumierexx.myoon.core.search.SearchScope
import com.lumierexx.myoon.ui.search.SearchScreen
import com.lumierexx.myoon.ui.search.SearchUiState
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonTheme
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The menus with songs in them: the playing song, the cover's light, and large text. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w436dp-h966dp-xhdpi")
class PagesLookTest {
    @get:Rule val rule = createComposeRule()

    private fun cover(argb: Int): String = File.createTempFile("cover", ".png").let { f ->
        f.outputStream().use { Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(argb) }.compress(Bitmap.CompressFormat.PNG, 100, it) }
        "file://${f.path}"
    }

    private val covers = listOf(
        cover(AndroidColor.rgb(200, 70, 60)), cover(AndroidColor.WHITE), cover(AndroidColor.rgb(12, 14, 20)),
        cover(AndroidColor.rgb(40, 120, 190)), cover(AndroidColor.rgb(128, 128, 128)), null,
    )
    private val titles = listOf(
        "Pelajaran", "Pintu ke Pintu", "Judul Lagu yang Sangat Panjang Sekali Sampai Tidak Muat di Satu Baris (Live at Istora Senayan)",
        "Seadanya", "Lusa Mungkin Kita Tiba", "Merawat",
    )
    private val songs = titles.mapIndexed { i, t -> Track(TrackId("s$i"), t, if (i == 2) "Nama Artis yang Juga Panjang Sekali feat. Banyak Orang" else "Hindia", durationMs = 200_000L + i * 9_000, artworkUrl = covers[i]) }
    private val playlists = listOf(Playlist(1, "Malam Panjang", 12, 2_900_000, covers.filterNotNull().take(4), 0, 0), Playlist(2, "Jalan Pagi", 3, 700_000, listOf(covers[3]!!), 0, null))
    private val library = LibraryUiState(true, songs.take(3), setOf("s0"), playlists, songs, 214, System.currentTimeMillis())
    private val feed = HomeFeed(FavoriteArtist("Hindia", 9, songs[0]), songs[3], songs, listOf(FavoriteArtist("Hindia", 9, songs[0]), FavoriteArtist("Tulus", 5, songs[3])), ContinueItem(songs, 2, 60_000), songs.reversed())

    private val songActions = object : TrackActions {
        override fun playNext(track: Track) {}
        override fun enqueue(track: Track) {}
        override fun toggleLiked(track: Track) {}
        override fun addToPlaylist(track: Track) {}
    }
    private val collection = object : CollectionActions {
        override fun play(tracks: List<Track>, index: Int, fromPlaylist: Long?, collection: Boolean) {}
        override fun createPlaylist(name: String) {}
        override fun renamePlaylist(id: Long, name: String) {}
        override fun deletePlaylist(id: Long) {}
        override fun removeFromPlaylist(playlistId: Long, track: Track) {}
        override fun movePlaylistTrack(playlistId: Long, from: Int, to: Int) {}
        override fun playlistTracks(id: Long) = flowOf(songs)
        override fun openProfile() {}
        override fun importPlaylist(link: String, onDone: (ImportOutcome, String) -> Unit) {}
        override fun openSearch() {}
    }

    private var playing by mutableStateOf(false)
    private var visible by mutableStateOf(true)
    private var lightMode by mutableStateOf(false)
    private var page by mutableStateOf<@Composable () -> Unit>({})

    private fun setPage(fontScale: Float = 1.15f, light: Color = MyoonColors.Silver) = rule.setContent {
        CompositionLocalProvider(
            LocalDensity provides Density(LocalDensity.current.density, fontScale),
            LocalLibrary provides LibraryEnvironment(library.likedIds, songActions),
            LocalPlaying provides { playing },
            LocalPageVisible provides visible,
            LocalProfileNews provides true,
            LocalGlass provides GlassEnvironment(null, lightMode),
        ) {
            MyoonTheme {
                Box(Modifier.fillMaxSize().background(MyoonColors.Surface)) {
                    TopTint({ light })
                    page()
                }
            }
        }
    }

    private val home: @Composable () -> Unit = {
        HomeScreen(library, feed, emptyList(), "s2", { 60_000 }, { _, _ -> }, {}, {}, {}, {}, {}, {}, {}, 150.dp)
    }
    private val search: @Composable () -> Unit = {
        SearchScreen(
            state = SearchUiState("hindia", SearchContent.Results(songs), SearchScope.All), currentTrackId = "s1", onQueryChange = {}, onSubmit = {}, onRetry = {},
            onRemoveHistory = {}, onClearHistory = {}, onOpen = {}, onScope = {}, onPlay = { _, _ -> }, onAccount = {}, bottomPadding = 150.dp,
        )
    }
    private val autoDj: @Composable () -> Unit = {
        AutoDjScreen(
            AutoDjUiState(true, songs, songs[0], Mood.Chill), AutoDjPlayback(songs, 0, true), {}, {}, {}, {}, {}, {}, {}, {}, {}, 150.dp,
        )
    }

    private fun koleksi(filter: CollectionFilter, open: Long? = null): @Composable () -> Unit =
        { CollectionScreen(library, filter, {}, open, {}, "s1", collection, 150.dp) }

    private val profile: @Composable () -> Unit = {
        ProfileScreen(library, false, {}, {}, {}, {}, 150.dp, account = AccountUi(AccountState.SignedIn("Nama Akun")), newVersion = "1.2.0-beta")
    }

    private val advanced: @Composable () -> Unit = {
        AdvancedScreen(library, true, false, {}, true, {}, listOf(Unwanted.Artist("Tulus")), {}, {}, {}, {}, {}, 150.dp, { MyoonColors.Silver })
    }

    private val about: @Composable () -> Unit = { AboutScreen({}) }

    private val privacy: @Composable () -> Unit = { PrivacyScreen({}) }

    private fun shot(name: String) {
        val dir = System.getenv("MYOON_SHOTS")?.ifEmpty { null } ?: return
        repeat(6) { Thread.sleep(60); rule.waitForIdle() }
        File(dir).mkdirs()
        File(dir, "$name.png").outputStream().use { rule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Every menu renders, and exactly the playing song says so to TalkBack. */
    @Test
    fun onlyThePlayingSongIsMarked() {
        setPage()
        val pages = listOf<Pair<String, @Composable () -> Unit>>(
            "home" to home, "search" to search, "autodj" to autoDj, "koleksi" to koleksi(CollectionFilter.All),
            "disukai" to koleksi(CollectionFilter.Liked), "playlist" to koleksi(CollectionFilter.All, 1), "profil" to profile, "lanjutan" to advanced, "tentang" to about, "privasi" to privacy,
        )
        for ((name, content) in pages) {
            rule.runOnIdle { page = content }
            rule.waitForIdle()
            shot("p-$name")
            if (name in setOf("search", "disukai", "playlist")) rule.onAllNodes(hasStateDescription("Sedang diputar")).assertCountEquals(1)
        }
    }

    @Test
    fun titlesStayWholeWithTheLargestText() {
        setPage(fontScale = 2f)
        for ((title, content) in listOf<Pair<String, @Composable () -> Unit>>("Myōon" to home, "Cari" to search, "Auto-DJ" to autoDj, "Koleksi" to koleksi(CollectionFilter.All), "Profil" to profile, "Lanjutan" to advanced, "Tentang Myōon" to about, "Privasi" to privacy)) {
            rule.runOnIdle { page = content }
            rule.waitForIdle()
            shot("besar-$title")
            val heading = rule.onAllNodes(SemanticsMatcher("$title heading") { n ->
                n.config.contains(SemanticsProperties.Heading) && n.config.getOrElseNullable(SemanticsProperties.Text) { null }?.any { it.text == title } == true
            }).onFirst()
            val layouts = mutableListOf<TextLayoutResult>()
            heading.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val laid = layouts.single()
            assertTrue("$title breaks", laid.lineCount <= title.split(" ").size)
            assertFalse("$title is shortened", laid.isLineEllipsized(0))
            assertTrue("$title ends at ${laid.getLineRight(0)} of ${laid.size.width}", laid.getLineRight(0) <= laid.size.width + 1)
        }
    }

    /** The brightest light a cover can give still leaves the dimmer text readable, even at the very top. */
    @Test
    fun textOnTheLightKeepsItsContrast() {
        val lights = (0 until 360 step 15).map { Color(CoverAccent.fromPixels(IntArray(64) { _ -> AndroidColor.HSVToColor(floatArrayOf(it.toFloat(), 1f, 1f)) })!!) } + MyoonColors.Silver
        fun contrast(a: Color, b: Color) = (maxOf(a.luminance(), b.luminance()) + 0.05f) / (minOf(a.luminance(), b.luminance()) + 0.05f)
        var light by mutableStateOf(lights[0])
        rule.setContent { Box(Modifier.size(20.dp, 440.dp).background(MyoonColors.Surface).testTag("light")) { TopTint({ light }) } }
        for (l in lights) {
            rule.runOnIdle { light = l }
            rule.waitForIdle()
            val b = rule.onNodeWithTag("light").captureToImage().asAndroidBitmap()
            // Under the status bar (24 dp and more) sits the first text.
            val behind = Color(b.getPixel(10, 24 * 2))
            assertTrue("light $l gives ${contrast(MyoonColors.TextSecondary, behind)}", contrast(MyoonColors.TextSecondary, behind) >= 4.5f)
            // Chips and the search field start below the title.
            val lit = Color(b.getPixel(10, 90 * 2))
            for (step in listOf(MyoonColors.Card to MyoonColors.TextSecondary, MyoonColors.Active to MyoonColors.TextPrimary)) {
                assertTrue("on $l", contrast(step.second, step.first.compositeOver(lit)) >= 4.5f)
            }
        }
        // The two see-through steps are the solid ones on the plain page.
        fun near(a: Color, b: Color) = maxOf(abs(a.red - b.red), abs(a.green - b.green), abs(a.blue - b.blue)) < 0.012f
        assertTrue(near(MyoonColors.Card.compositeOver(MyoonColors.Surface), MyoonColors.SurfaceSecondary))
        assertTrue(near(MyoonColors.Active.compositeOver(MyoonColors.Surface), MyoonColors.SurfaceElevated))
    }

    @Test
    fun theSongLightsTheAppAndTheMenusColourReturnsWithoutOne() {
        var url by mutableStateOf<String?>(null)
        var song by mutableStateOf(false)
        lateinit var light: State<Color>
        var compositions = 0
        rule.setContent {
            compositions++
            light = animateAppLight(DockTab.Search, false, song, url)
        }
        assertEquals(MenuTint.Search, light.value)
        rule.runOnIdle { song = true; url = covers[0] }
        rule.waitUntil(5_000) { rule.waitForIdle(); light.value.let { it.red > it.blue + 0.2f } }
        assertTrue("recomposed $compositions times for one song", compositions <= 5)
        rule.runOnIdle { url = covers[4] }
        rule.waitUntil(5_000) { rule.waitForIdle(); light.value == MyoonColors.Silver }
        rule.runOnIdle { song = false; url = null }
        rule.waitUntil(5_000) { rule.waitForIdle(); light.value == MenuTint.Search }
    }

    @Test
    fun theBarsMoveOnlyWhileMusicSoundsAndThePageIsSeen() {
        rule.mainClock.autoAdvance = false
        setPage()
        rule.runOnIdle { page = { Box(Modifier.size(20.dp).testTag("bars")) { EqualizerBars() } } }
        fun look(): Int {
            rule.waitForIdle()
            rule.mainClock.advanceTimeBy(400)
            val b = rule.onNodeWithTag("bars").captureToImage().asAndroidBitmap()
            val px = IntArray(b.width * b.height)
            b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
            return px.contentHashCode()
        }
        rule.mainClock.advanceTimeBy(500)
        assertEquals("still while paused", look(), look())
        rule.runOnIdle { playing = true }
        look()
        assertNotEquals("moving", look(), look())
        rule.runOnIdle { visible = false }
        look()
        assertEquals("still under another screen", look(), look())
        rule.runOnIdle { visible = true; lightMode = true }
        look()
        assertEquals("still in Mode ringan", look(), look())
    }
}
