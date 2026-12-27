// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.library

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.AccountPlaylist
import com.lumierexx.myoon.data.Playlist
import com.lumierexx.myoon.core.provider.AccountState
import com.lumierexx.myoon.ui.account.AccountUi
import com.lumierexx.myoon.ui.account.Load
import com.lumierexx.myoon.ui.theme.MyoonTheme
import java.lang.reflect.Proxy
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A playlist opens over Koleksi and leaves it as it was. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w393dp-h852dp-xhdpi")
class PlaylistPageTest {
    @get:Rule val rule = createComposeRule()

    private val songs = List(300) { Track(TrackId("s$it"), "Lagu $it", "Artis", durationMs = 200_000) }
    private val playlists = List(30) { Playlist(it + 1L, "Daftar ${it + 1}", songs.size, 2_900_000, emptyList(), it.toLong(), null) }
    private val played = mutableListOf<Any?>()
    private var open by mutableStateOf<Long?>(null)
    private var account by mutableStateOf(AccountUi())

    private val actions = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(CollectionActions::class.java)) { proxy, method, args ->
        when (method.name) {
            "equals" -> proxy === args[0]
            "hashCode" -> 1
            "playlistTracks" -> flowOf(songs)
            "play" -> { played += args[1]; played += args[2]; null }
            else -> null
        }
    } as CollectionActions

    private fun show() = rule.setContent {
        MyoonTheme {
            CollectionScreen(
                LibraryUiState(loaded = true, playlists = playlists), CollectionFilter.All, {}, open, { open = it }, null, actions, 150.dp,
                modifier = androidx.compose.ui.Modifier.fillMaxSize(), account = account, onOpenAccountPlaylist = { p -> account = account.copy(open = p?.let { it to Load.Ready(songs) }) },
            )
        }
    }

    private fun lists() = rule.onAllNodes(hasScrollToNodeAction())

    @Test
    fun theCollectionIsWhereItWasAfterAPlaylist() {
        show()
        lists().onFirst().performScrollToNode(hasText("Daftar 20"))
        val before = rule.onNodeWithText("Daftar 20").fetchSemanticsNode().boundsInRoot
        rule.onNodeWithText("Daftar 20").performClick()
        rule.waitForIdle()
        assertEquals(20L, open)
        rule.onNodeWithText("Lagu 0").assertIsDisplayed()

        rule.onNodeWithContentDescription("Kembali").performClick()
        rule.waitForIdle()
        assertEquals(null, open)
        rule.onNodeWithText("Lagu 0").assertDoesNotExist()
        assertEquals(before, rule.onNodeWithText("Daftar 20").fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun aLongPlaylistIsBuiltOnlyAsFarAsItIsSeen() {
        open = 1
        show()
        rule.onNodeWithText("Lagu 0").assertIsDisplayed()
        rule.onNodeWithText("Lagu 100").assertDoesNotExist()
        lists().onLast().performScrollToNode(hasText("Lagu 299"))
        rule.onNodeWithText("Lagu 299").performClick()
        assertEquals(listOf<Any?>(299, 1L), played)
    }

    @Test
    fun aPlaylistOfTheAccountOpensTheSameWay() {
        val theirs = AccountPlaylist("PL1", "Dari Akun")
        account = AccountUi(AccountState.SignedIn("Nama"), playlists = Load.Ready(listOf(theirs)))
        show()
        lists().onFirst().performScrollToNode(hasText("Dari Akun"))
        rule.onNodeWithText("Dari Akun").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Lagu 1").assertIsDisplayed()
        rule.onNodeWithContentDescription("Kembali").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Lagu 1").assertDoesNotExist()
        rule.onNodeWithText("Dari Akun").assertIsDisplayed()
    }
}
