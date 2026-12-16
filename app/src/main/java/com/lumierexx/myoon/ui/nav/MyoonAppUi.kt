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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import com.lumierexx.myoon.R
import com.lumierexx.myoon.ui.about.AboutScreen
import com.lumierexx.myoon.ui.collection.CollectionScreen
import com.lumierexx.myoon.ui.components.Dock
import com.lumierexx.myoon.ui.components.DockNowPlaying
import com.lumierexx.myoon.ui.components.DockTab
import com.lumierexx.myoon.ui.home.HomeScreen
import com.lumierexx.myoon.ui.player.PlayerScreen
import com.lumierexx.myoon.ui.player.PlayerViewModel
import com.lumierexx.myoon.ui.player.formatTime
import com.lumierexx.myoon.ui.search.DockSearchField
import com.lumierexx.myoon.ui.search.SearchScreen
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

/** App shell: main screens under one dock, the player and Tentang on top. */
@UnstableApi
@Composable
fun MyoonAppUi(vm: PlayerViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(DockTab.Home) }
    var playerOpen by rememberSaveable { mutableStateOf(false) }
    var aboutOpen by rememberSaveable { mutableStateOf(false) }
    val haze = rememberHazeState()
    val density = LocalDensity.current
    var dockAreaPx by remember { mutableIntStateOf(0) }
    val searchFocus = remember { FocusRequester() }

    val current = state.current
    LaunchedEffect(current == null) { if (current == null) playerOpen = false }

    BackHandler(enabled = playerOpen) { playerOpen = false }
    BackHandler(enabled = aboutOpen && !playerOpen) { aboutOpen = false }
    BackHandler(enabled = !playerOpen && !aboutOpen && tab != DockTab.Home) { tab = DockTab.Home }

    val dockAreaDp = with(density) { dockAreaPx.toDp() }
    // Lists scroll under the dock: pad by its full height plus a safe gap.
    val contentPadding = PaddingValues(bottom = dockAreaDp + 16.dp)

    Box(
        Modifier
            .fillMaxSize()
            .background(MyoonColors.Background),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .hazeSource(haze),
        ) {
            when (tab) {
                DockTab.Home -> HomeScreen(
                    tracks = state.library,
                    currentId = current?.mediaId,
                    contentPadding = contentPadding,
                    onPlay = { vm.playTracks(state.library, it) },
                    onEnqueue = vm::enqueue,
                    onAccount = { aboutOpen = true },
                )
                DockTab.Search -> SearchScreen(
                    query = state.searchQuery,
                    results = state.searchResults,
                    currentId = current?.mediaId,
                    contentPadding = contentPadding,
                    onPlay = vm::playTracks,
                )
                DockTab.Collection -> CollectionScreen(contentPadding) { tab = DockTab.Search }
            }
        }

        // The one allowed fade: black behind the dock so lists don't show through.
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(dockAreaDp + navBottom + 24.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, MyoonColors.Background.copy(alpha = 0.94f), MyoonColors.Background))),
        )

        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .imePadding()
                .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                .onSizeChanged { dockAreaPx = it.height },
        ) {
            state.error?.let { message ->
                ErrorBar(message, onRetry = vm::retry)
            }
            Dock(
                hazeState = haze,
                selected = tab,
                onSelect = { tab = it },
                nowPlaying = current?.let {
                    DockNowPlaying(
                        title = it.title,
                        artist = it.artist,
                        isPlaying = state.isPlaying,
                        progress = state.progress,
                        progressText = stringResource(R.string.a11y_time_of, formatTime(state.positionMs), formatTime(state.durationMs)),
                    )
                },
                onTogglePlay = vm::togglePlay,
                onNext = vm::next,
                onOpenPlayer = { playerOpen = true },
                searchField = if (tab == DockTab.Search) {
                    { DockSearchField(state.searchQuery, vm::onSearchQueryChange, searchFocus) }
                } else {
                    null
                },
            )
        }

        AnimatedVisibility(
            visible = aboutOpen,
            enter = slideInHorizontally(tween(220)) { it } + fadeIn(tween(220)),
            exit = slideOutHorizontally(tween(200)) { it } + fadeOut(tween(200)),
        ) {
            AboutScreen(onBack = { aboutOpen = false })
        }

        AnimatedVisibility(
            visible = playerOpen && current != null,
            enter = slideInVertically(tween(250)) { it },
            exit = slideOutVertically(tween(220)) { it },
        ) {
            PlayerScreen(
                state = state,
                onClose = { playerOpen = false },
                onTogglePlay = vm::togglePlay,
                onNext = vm::next,
                onPrevious = vm::previous,
                onSeek = vm::seekToFraction,
                onToggleShuffle = vm::toggleShuffle,
                onCycleRepeat = vm::cycleRepeat,
                onPlayQueueItem = vm::playQueueItem,
                onRemoveQueueItem = vm::removeQueueItem,
            )
        }
    }
}

/** Short message above the dock with "Coba lagi" (DESIGN.md: Gagal). */
@Composable
private fun ErrorBar(message: String, onRetry: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MyoonColors.SurfaceHighest)
            .border(1.dp, MyoonColors.Outline, RoundedCornerShape(12.dp))
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(message, style = MyoonType.ListArtist, color = MyoonColors.OnBackground, modifier = Modifier.weight(1f))
        Box(
            Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.Button, onClick = onRetry)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(R.string.action_retry), style = MyoonType.Button, color = MyoonColors.OnBackground)
        }
    }
}
