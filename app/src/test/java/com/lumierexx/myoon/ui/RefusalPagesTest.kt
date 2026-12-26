// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.model.CatalogArtist
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.AccountProblem
import com.lumierexx.myoon.core.provider.AccountState
import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import com.lumierexx.myoon.core.search.SearchScope
import com.lumierexx.myoon.data.AutoDjProblem
import com.lumierexx.myoon.data.AutoDjSession
import com.lumierexx.myoon.data.AutoDjState
import com.lumierexx.myoon.ui.account.AccountUi
import com.lumierexx.myoon.ui.account.Load
import com.lumierexx.myoon.ui.autodj.AutoDjPlayback
import com.lumierexx.myoon.ui.autodj.AutoDjScreen
import com.lumierexx.myoon.ui.autodj.AutoDjUiState
import com.lumierexx.myoon.ui.browse.BrowseActions
import com.lumierexx.myoon.ui.browse.BrowsePage
import com.lumierexx.myoon.ui.browse.BrowseScreen
import com.lumierexx.myoon.ui.browse.PageSongs
import com.lumierexx.myoon.ui.components.PlaybackErrorCard
import com.lumierexx.myoon.ui.library.CollectionActions
import com.lumierexx.myoon.ui.library.CollectionFilter
import com.lumierexx.myoon.ui.library.CollectionScreen
import com.lumierexx.myoon.ui.library.LibraryUiState
import com.lumierexx.myoon.ui.search.SearchContent
import com.lumierexx.myoon.ui.search.SearchScreen
import com.lumierexx.myoon.ui.search.SearchUiState
import com.lumierexx.myoon.ui.theme.MyoonTheme
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** YouTube refuses (HTTP 403): every place that asks it for something says so, and has a button to ask again. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w393dp-h852dp-xhdpi")
class RefusalPagesTest {
    @get:Rule val rule = createComposeRule()

    private var again = 0
    private val song = Track(TrackId("a"), "Judul", "Artis", durationMs = 200_000, artworkUrl = "file:///android_asset/none.png")

    private val collection = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(CollectionActions::class.java)) { proxy, method, args ->
        when (method.name) {
            "equals" -> proxy === args[0]
            "hashCode" -> 1
            else -> null
        }
    } as CollectionActions

    private fun station(running: Boolean, problem: AutoDjProblem = AutoDjProblem.Refused): @Composable () -> Unit = {
        AutoDjScreen(
            AutoDjUiState(true, listOf(song), song, station = AutoDjState(if (running) AutoDjSession(song, null, listOf(song), 1) else null, problem = problem)),
            AutoDjPlayback(if (running) listOf(song) else emptyList(), 0, false),
            onSelectSeed = {}, onToggleMood = {}, onStart = { if (!running) again++ }, onTogglePlay = {}, onPlayQueueItem = {}, onDismissProblem = {},
            onAskAgain = { if (running) again++ }, onAccount = {}, onSearch = {}, bottomPadding = 150.dp,
        )
    }

    /** What is wrong and what helps, on each page. */
    private val pages: List<Triple<String, String, @Composable () -> Unit>> = listOf(
        Triple("a song", TITLE) { PlaybackErrorCard(Reason.REFUSED, { again++ }, {}) },
        Triple("Cari", TITLE) {
            SearchScreen(
                state = SearchUiState("hindia", SearchContent.Failed(Reason.REFUSED), SearchScope.All), currentTrackId = null, onQueryChange = {}, onSubmit = {},
                onRetry = { again++ }, onRemoveHistory = {}, onClearHistory = {}, onOpen = {}, onScope = {}, onPlay = { _, _ -> }, onAccount = {}, bottomPadding = 150.dp,
            )
        },
        Triple("an artist", TITLE) {
            BrowseScreen(BrowsePage(CatalogArtist("Hindia", null), PageSongs.Failed(Reason.REFUSED)), null, BrowseActions({ _, _, _ -> }, {}, { _, _ -> }, { again++ }, {}), 150.dp)
        },
        Triple("the account's playlists", TITLE) {
            CollectionScreen(
                LibraryUiState(loaded = true), CollectionFilter.Account, {}, null, {}, null, collection, 150.dp,
                account = AccountUi(AccountState.SignedIn("Nama"), playlists = Load.Failed(AccountProblem.Refused)), onAccountRefresh = { again++ },
            )
        },
        Triple("a new station", STATION, station(running = false)),
        Triple("a running station", STATION, station(running = true)),
    )

    private var page by mutableStateOf<@Composable () -> Unit>({})

    private fun show(fontScale: Float) = rule.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            MyoonTheme { Box(Modifier.fillMaxSize()) { page() } }
        }
    }

    private fun bring(text: String) {
        val list = rule.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().size
        // Pages scroll; the first list is the page itself.
        if (list > 0) rule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasText(text))
    }

    private fun check() {
        for ((where, title, content) in pages) {
            again = 0
            rule.runOnIdle { page = content }
            rule.waitForIdle()
            bring(title)
            for (text in listOf(title, HELP)) {
                val node = rule.onNode(hasText(text, substring = true))
                val laid = mutableListOf<TextLayoutResult>().also { l -> node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(l) } }.single()
                assertFalse("$where: “$text” is cut", laid.didOverflowHeight || (0 until laid.lineCount).any(laid::isLineEllipsized))
            }
            bring("Coba lagi")
            rule.onNodeWithText("Coba lagi").assertIsDisplayed().performClick()
            rule.waitForIdle()
            assertEquals(where, 1, again)
            rule.onNodeWithText("Tidak tersedia").assertDoesNotExist()
            rule.onNodeWithText("Terjadi kesalahan").assertDoesNotExist()
        }
    }

    @Test
    fun everyPageSaysSoAndOffersToAskAgain() {
        show(1f)
        check()
    }

    @Test
    fun alsoWithTheLargestText() {
        show(2f)
        check()
    }

    /** Where asking again cannot help, no button promises it. */
    @Test
    fun otherProblemsOfAutoDjKeepTheirMessage() {
        show(1f)
        for ((problem, text) in listOf(AutoDjProblem.Blocked to "YouTube meminta verifikasi", AutoDjProblem.NoRelated to "Lagu terkait tidak ditemukan")) {
            page = station(running = false, problem = problem)
            rule.waitForIdle()
            rule.onNode(hasText(text, substring = true)).assertExists()
            rule.onNodeWithText("Coba lagi").assertDoesNotExist()
        }
    }

    private companion object {
        const val TITLE = "YouTube menolak permintaan"
        const val STATION = "Auto-DJ belum bisa mencari lagu karena YouTube menolak permintaan. Tunggu beberapa menit, lalu coba lagi."
        const val HELP = "Tunggu beberapa menit, lalu coba lagi."
    }
}
