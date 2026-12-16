// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.nav

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import com.lumierexx.myoon.data.LocalPrefs
import com.lumierexx.myoon.ui.about.AboutScreen
import com.lumierexx.myoon.ui.components.DockTab
import com.lumierexx.myoon.ui.components.FloatingDock
import com.lumierexx.myoon.ui.components.GlassEnvironment
import com.lumierexx.myoon.ui.components.LocalGlass
import com.lumierexx.myoon.ui.components.MiniPlayerState
import com.lumierexx.myoon.ui.components.PlaybackErrorCard
import com.lumierexx.myoon.ui.home.HomeScreen
import com.lumierexx.myoon.ui.player.PlayerActions
import com.lumierexx.myoon.ui.player.PlayerScreen
import com.lumierexx.myoon.ui.player.PlayerViewModel
import com.lumierexx.myoon.ui.player.SleepTimerOption
import com.lumierexx.myoon.ui.search.SearchScreen
import com.lumierexx.myoon.ui.search.SearchViewModel
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.Space
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

/** App shell: Beranda and Cari under the floating dock; Pemutar and Tentang on top. */
@UnstableApi
@Composable
fun MyoonAppUi(vm: PlayerViewModel, search: SearchViewModel, prefs: LocalPrefs) {
    val state by vm.state.collectAsStateWithLifecycle()
    val searchState by search.state.collectAsStateWithLifecycle()
    val lightMode by prefs.lightMode.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(DockTab.Home) }
    var playerOpen by rememberSaveable { mutableStateOf(false) }
    var aboutOpen by rememberSaveable { mutableStateOf(false) }
    val haze = rememberHazeState()
    val density = LocalDensity.current
    var dockPx by remember { mutableIntStateOf(0) }

    val current = state.current
    LaunchedEffect(current == null) { if (current == null) playerOpen = false }

    BackHandler(enabled = playerOpen) { playerOpen = false }
    BackHandler(enabled = aboutOpen && !playerOpen) { aboutOpen = false }
    BackHandler(enabled = !playerOpen && !aboutOpen && tab != DockTab.Home) { tab = DockTab.Home }

    // Lists scroll under the dock: pad by the dock height plus 12 dp margin and a gap.
    val bottomPadding = with(density) { dockPx.toDp() } + 36.dp

    val actions = remember(vm) {
        object : PlayerActions {
            override fun close() { playerOpen = false }
            override fun togglePlay() = vm.togglePlay()
            override fun next() = vm.next()
            override fun previous() = vm.previous()
            override fun seekToFraction(fraction: Float) = vm.seekToFraction(fraction)
            override fun toggleShuffle() = vm.toggleShuffle()
            override fun cycleRepeat() = vm.cycleRepeat()
            override fun playQueueItem(index: Int) = vm.playQueueItem(index)
            override fun removeQueueItem(index: Int) = vm.removeQueueItem(index)
            override fun setSleepTimer(option: SleepTimerOption) = vm.setSleepTimer(option)
            override fun retry() = vm.retry()
            override fun dismissError() = vm.dismissError()
        }
    }

    CompositionLocalProvider(LocalGlass provides GlassEnvironment(haze, lightMode)) {
        Box(Modifier.fillMaxSize().background(MyoonColors.Surface)) {
            Box(Modifier.fillMaxSize().hazeSource(haze)) {
                when (tab) {
                    DockTab.Home -> HomeScreen(
                        testTracks = state.library,
                        currentTrackId = current?.mediaId,
                        onPlay = vm::playTracks,
                        onEnqueue = vm::enqueue,
                        onAccount = { aboutOpen = true },
                        onSearch = { tab = DockTab.Search },
                        bottomPadding = bottomPadding,
                    )
                    DockTab.Search -> SearchScreen(
                        state = searchState,
                        currentTrackId = current?.mediaId,
                        onQueryChange = search::onQueryChange,
                        onSubmit = search::submit,
                        onRetry = search::retry,
                        onRemoveHistory = search::removeHistory,
                        onClearHistory = search::clearHistory,
                        onPlay = vm::playTracks,
                        onEnqueue = vm::enqueue,
                        onPlayNext = vm::playNext,
                        onAccount = { aboutOpen = true },
                        bottomPadding = bottomPadding,
                    )
                }
            }

            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp)
                    .widthIn(max = 369.dp)
                    .fillMaxWidth()
                    .onSizeChanged { dockPx = it.height },
                verticalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                state.failure?.let { PlaybackErrorCard(it.reason, vm::retry, vm::dismissError) }
                FloatingDock(
                    tabs = DockTab.entries,
                    selected = tab,
                    onSelect = { tab = it },
                    miniPlayer = current?.let {
                        MiniPlayerState(it.title, it.artist, it.artworkUrl, state.isPlaying, state.isBuffering)
                    },
                    onTogglePlay = vm::togglePlay,
                    onNext = vm::next,
                    onOpenPlayer = { playerOpen = true },
                )
            }

            AnimatedVisibility(
                visible = aboutOpen,
                enter = slideInHorizontally(tween(220)) { it } + fadeIn(tween(220)),
                exit = slideOutHorizontally(tween(200)) { it } + fadeOut(tween(200)),
            ) {
                AboutScreen(lightMode = lightMode, onLightModeChange = prefs::setLightMode, onBack = { aboutOpen = false })
            }

            AnimatedVisibility(
                visible = playerOpen && current != null,
                enter = slideInVertically(tween(250)) { it },
                exit = slideOutVertically(tween(220)) { it },
            ) {
                PlayerScreen(state = state, actions = actions)
            }
        }
    }
}
