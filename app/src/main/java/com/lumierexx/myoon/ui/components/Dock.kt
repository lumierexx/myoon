// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Space

/**
 * Dock menus, in design order. Auto-DJ (stage 6) goes between Search and
 * Collection once it works; until then it is a preview only, never a dead
 * menu entry. Items share the width equally, so a fourth one keeps the grid.
 */
enum class DockTab(val label: Int, val icon: ImageVector, val activeIcon: ImageVector) {
    Home(R.string.tab_home, Symbols.Home, Symbols.HomeFilled),
    Search(R.string.tab_search, Symbols.Search, Symbols.SearchFilled),
    Collection(R.string.tab_collection, Symbols.LibraryMusic, Symbols.LibraryMusicFilled),
}

data class MiniPlayerState(
    val title: String,
    val artist: String,
    val artworkUrl: String?,
    val isPlaying: Boolean,
    val isBuffering: Boolean,
    /** Waiting to resume after a dropped connection: shows pause so the resume can be cancelled. */
    val isWaiting: Boolean = false,
)

/**
 * The floating dock: mini player and menu as two separate silver-glass
 * pills (`gap-sm`), 12 dp from the screen edges.
 */
@Composable
fun FloatingDock(
    tabs: List<DockTab>,
    selected: DockTab?,
    onSelect: (DockTab) -> Unit,
    miniPlayer: MiniPlayerState?,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onOpenPlayer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        if (miniPlayer != null) {
            MiniPlayer(miniPlayer, onTogglePlay, onNext, onOpenPlayer, accent = rememberCoverAccent(miniPlayer.artworkUrl))
        }
        NavPill(tabs, selected, onSelect)
    }
}

/** `silver-glass rounded-full px-md py-sm`: 40 dp round art, title · artist, status, pause, next. */
@Composable
fun MiniPlayer(
    state: MiniPlayerState,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = MyoonColors.Primary,
) {
    Row(
        modifier
            .fillMaxWidth()
            .silverGlass(CircleShape, sheen = miniPlayerSheen(accent), sheenDegrees = 120f)
            .padding(horizontal = Space.md, vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        val openLabel = stringResource(R.string.action_open_player)
        Row(
            Modifier
                .weight(1f)
                .clip(CircleShape)
                .clickable(onClickLabel = openLabel, role = Role.Button, onClick = onOpen),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Artwork(state.artworkUrl, Modifier.size(40.dp), CircleShape)
            Column(Modifier.weight(1f)) {
                OneLine(
                    if (state.artist.isBlank()) state.title else "${state.title} · ${state.artist}",
                    MyoonType.SongTitle,
                    MyoonColors.TextPrimary,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Icon(Symbols.GraphicEq, null, tint = accent, modifier = Modifier.size(14.dp))
                    OneLine(
                        stringResource(
                            when {
                                state.isBuffering -> R.string.loading_track
                                state.isWaiting -> R.string.waiting_network
                                state.isPlaying -> R.string.now_playing
                                else -> R.string.paused
                            },
                        ),
                        MyoonType.MetaSm,
                        MyoonColors.TextSecondary,
                    )
                }
            }
        }
        Row {
            IconButton48(
                icon = if (state.isPlaying || state.isWaiting) Symbols.PauseFilled else Symbols.PlayArrowFilled,
                contentDescription = stringResource(if (state.isPlaying || state.isWaiting) R.string.action_pause else R.string.action_play),
                onClick = onTogglePlay,
                iconSize = 24.dp,
                tint = MyoonColors.TextPrimary,
            )
            IconButton48(
                icon = Symbols.SkipNext,
                contentDescription = stringResource(R.string.action_next),
                onClick = onNext,
                iconSize = 24.dp,
                tint = MyoonColors.TextSecondary,
            )
        }
    }
}

/** `silver-glass rounded-full p-xs grid`: 52 dp items, active item white 10 % with a filled icon; none on Profil. */
@Composable
fun NavPill(tabs: List<DockTab>, selected: DockTab?, onSelect: (DockTab) -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.nav_main)
    Row(
        modifier
            .fillMaxWidth()
            .silverGlass(CircleShape)
            .padding(Space.xs)
            .semantics { contentDescription = label }
            .selectableGroup(),
    ) {
        tabs.forEach { tab ->
            val active = tab == selected
            val bg by animateColorAsState(if (active) Color.White.copy(alpha = 0.10f) else Color.Transparent, tween(180), label = "tabBg")
            val fg by animateColorAsState(if (active) MyoonColors.TextPrimary else MyoonColors.TextSecondary, tween(180), label = "tabFg")
            Column(
                Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp)
                    .clip(CircleShape)
                    .background(bg)
                    .selectable(selected = active, role = Role.Tab, onClick = { onSelect(tab) })
                    .padding(vertical = Space.xs),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Space.xs, Alignment.CenterVertically),
            ) {
                Icon(if (active) tab.activeIcon else tab.icon, null, tint = fg, modifier = Modifier.size(22.dp))
                OneLine(stringResource(tab.label), MyoonType.MetaSm, fg)
            }
        }
    }
}

/** Mini player sheen: 120° from the cover colour (silver until stage 5) through white to graphite. */
private fun miniPlayerSheen(accent: Color) = listOf(
    0f to accent.copy(alpha = 0.18f),
    0.45f to Color.White.copy(alpha = 0.10f),
    1f to Color(24, 24, 28).copy(alpha = 0.45f),
)
