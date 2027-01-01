// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui

import android.app.Application
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.core.model.ResolvedStream
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.CatalogProvider
import com.lumierexx.myoon.core.provider.StreamResolver
import com.lumierexx.myoon.playback.RealPlayer
import com.lumierexx.myoon.playback.SongServer
import com.lumierexx.myoon.provider.RoutingProvider
import com.lumierexx.myoon.replace
import com.lumierexx.myoon.ui.library.LibraryViewModel
import com.lumierexx.myoon.ui.nav.MyoonAppUi
import com.lumierexx.myoon.ui.search.SearchViewModel
import com.lumierexx.myoon.ui.theme.MyoonTheme

/** All of Myōon on the screen, with the real player and database. Songs come from this computer, not from YouTube. */
class RealApp(private val rule: ComposeContentTestRule) {
    val app: Application = ApplicationProvider.getApplicationContext()
    val graph = app.appGraph
    val real = RealPlayer(app)
    private val server = SongServer(app)
    private lateinit var backDispatcher: OnBackPressedDispatcher

    /** What YouTube Music answers. */
    var related: (TrackId) -> List<Track> = { emptyList() }
    var found: (String) -> List<Track> = { emptyList() }

    private val catalog = object : CatalogProvider, StreamResolver {
        override suspend fun search(query: String) = found(query)
        override suspend fun track(id: TrackId): Track? = null
        override suspend fun related(id: TrackId) = related.invoke(id)
        override suspend fun resolve(id: TrackId) = ResolvedStream(id, server.address(id.value), null)
    }

    fun open() {
        // Otherwise the screens' models keep the app, and the database, of the first test that opened one.
        ViewModelProvider.AndroidViewModelFactory::class.java.getDeclaredField("_instance").apply { isAccessible = true }.set(null, null)
        graph.replace("router", RoutingProvider(null, catalog, catalog))
        real.open()
        val search = SearchViewModel(app)
        val library = LibraryViewModel(app)
        rule.setContent {
            val dispatcher = checkNotNull(LocalOnBackPressedDispatcherOwner.current).onBackPressedDispatcher
            SideEffect { backDispatcher = dispatcher }
            MyoonTheme { MyoonAppUi(real.screen, search, library, graph.prefs) }
        }
        rule.waitForIdle()
    }

    fun close() {
        real.close()
        server.close()
    }

    /** The database answers on its own threads. */
    fun waitFor(what: String, done: () -> Boolean) = real.waitFor(what) { rule.waitForIdle(); done() }

    private fun named(name: String) = (hasText(name) or hasContentDescription(name)) and
        (SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick) or SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState))

    fun button(name: String): SemanticsNodeInteraction = rule.onAllNodes(named(name)).onFirst()

    fun shows(name: String): Boolean = rule.onAllNodes(hasText(name) or hasContentDescription(name)).fetchSemanticsNodes().isNotEmpty()

    fun back() {
        rule.runOnIdle { backDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    /** As TalkBack does it: also for what must be scrolled to first. */
    fun press(name: String) {
        waitFor("\"$name\" is there") { rule.onAllNodes(named(name)).fetchSemanticsNodes().isNotEmpty() }
        button(name).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }
}
