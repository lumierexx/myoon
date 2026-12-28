// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.util.lerp
import com.lumierexx.myoon.ui.theme.IconSize
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.ui.theme.Motion
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Radius
import com.lumierexx.myoon.ui.theme.Space

/** Dock menus, in design order. Items share the width equally. */
enum class DockTab(val label: Int, val icon: ImageVector, val activeIcon: ImageVector) {
    Home(R.string.tab_home, Symbols.Home, Symbols.HomeFilled),
    Search(R.string.tab_search, Symbols.Search, Symbols.SearchFilled),
    AutoDj(R.string.tab_autodj, Symbols.GraphicEq, Symbols.GraphicEqFilled),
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
 * The floating dock: mini player and menu as two separate glass pills (`gap-sm`),
 * 12 dp from the screen edges.
 *
 * With [compact] (scrolling down a list, decided by the shell) the menu folds into a
 * circle on the left holding the active icon, and the mini player moves down beside it,
 * one row with an 8 dp gap. One spring drives the change and reverses mid-way; it is
 * read in layout and draw only. The dock always takes the full height, so the list
 * padding below never changes and the list does not jump. Without a mini player the
 * dock stays full. Tapping the circle only unfolds the dock.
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
    compact: Boolean = false,
    onExpand: () -> Unit = {},
    /** Placed on the mini player and on its cover: the shell's drag and measuring. */
    miniModifier: Modifier = Modifier,
    miniCoverModifier: Modifier = Modifier,
    /** Place in the song, 0..1; read while drawing only. */
    miniProgress: () -> Float = { 0f },
) {
    val folded = compact && miniPlayer != null
    val progress = remember { Animatable(0f) }
    LaunchedEffect(folded) {
        progress.animateTo(if (folded) 1f else 0f, Motion.follow())
    }
    val p = { progress.value }
    val gap = with(LocalDensity.current) { Space.sm.roundToPx() }
    val circleIcon = (selected ?: tabs.first()).activeIcon
    val expandLabel = stringResource(R.string.dock_expand)

    Layout(
        modifier = modifier.fillMaxWidth(),
        content = {
            // Menu glass: one shape that morphs from the full pill to the circle.
            Box(Modifier.layoutId(NAV_GLASS).silverGlass(CircleShape, sheen = MenuSheen, look = DockLook))
            // Full menu, faded and clipped to the shrinking glass while folding.
            NavPill(
                tabs,
                selected,
                onSelect,
                glass = false,
                modifier = Modifier
                    .layoutId(NAV_FULL)
                    .graphicsLayer { alpha = (1f - p() / 0.45f).coerceIn(0f, 1f) }
                    .drawWithContent {
                        val w = lerp(size.width, size.height, p())
                        clipRect(right = w) { this@drawWithContent.drawContent() }
                    },
            )
            Icon(
                circleIcon,
                null,
                tint = MyoonColors.TextPrimary,
                modifier = Modifier
                    .layoutId(NAV_ICON)
                    .size(24.dp)
                    .graphicsLayer { alpha = ((p() - 0.45f) / 0.55f).coerceIn(0f, 1f) },
            )
            if (miniPlayer != null) {
                MiniPlayer(
                    miniPlayer,
                    onTogglePlay,
                    onNext,
                    onOpenPlayer,
                    accent = rememberCoverAccent(miniPlayer.artworkUrl),
                    progress = miniProgress,
                    modifier = Modifier.layoutId(MINI).then(miniModifier),
                    coverModifier = miniCoverModifier,
                )
            }
            if (folded) {
                Box(
                    Modifier
                        .layoutId(NAV_TAP)
                        .clip(CircleShape)
                        .pressClickable(role = Role.Button, onClickLabel = expandLabel, onClick = onExpand)
                        .semantics { contentDescription = expandLabel },
                )
            }
        },
    ) { measurables, constraints ->
        val f = progress.value
        val width = constraints.maxWidth
        val free = constraints.copy(minWidth = 0, minHeight = 0)
        val navFull = measurables.first { it.layoutId == NAV_FULL }.measure(Constraints.fixedWidth(width))
        val miniM = measurables.firstOrNull { it.layoutId == MINI }
        // Mini player height doubles as the circle's diameter.
        val miniH = miniM?.minIntrinsicHeight(width) ?: 0
        val circle = if (miniM != null) miniH else navFull.height
        val miniW = lerp(width.toFloat(), (width - circle - gap).toFloat(), f).roundToInt()
        val mini = miniM?.measure(Constraints.fixed(miniW, miniH))
        val total = if (mini != null) miniH + gap + navFull.height else navFull.height

        val navW = lerp(width.toFloat(), circle.toFloat(), f).roundToInt()
        val navH = lerp(navFull.height.toFloat(), circle.toFloat(), f).roundToInt()
        val navY = total - navH
        val glass = measurables.first { it.layoutId == NAV_GLASS }.measure(Constraints.fixed(navW, navH))
        val icon = measurables.first { it.layoutId == NAV_ICON }.measure(free)
        val tap = measurables.firstOrNull { it.layoutId == NAV_TAP }?.measure(Constraints.fixed(circle, circle))

        layout(width, total) {
            glass.place(0, navY)
            // Not placed once faded: hidden tabs must not take touches or TalkBack focus.
            if (f < 0.45f) navFull.place(0, navY + (navH - navFull.height) / 2)
            if (f > 0.45f) icon.place((navW - icon.width) / 2, navY + (navH - icon.height) / 2)
            mini?.place(lerp(0f, (circle + gap).toFloat(), f).roundToInt(), lerp(0f, (total - miniH).toFloat(), f).roundToInt())
            tap?.place(0, total - circle)
        }
    }
}

private const val NAV_GLASS = "navGlass"
private const val NAV_FULL = "navFull"
private const val NAV_ICON = "navIcon"
private const val NAV_TAP = "navTap"
private const val MINI = "mini"

/**
 * Mini player: cover, title and artist, play/pause and next, and a thin line along the lower
 * edge for the place in the song. While a song loads or waits for the network, that stands
 * where the artist is.
 */
@Composable
fun MiniPlayer(
    state: MiniPlayerState,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = MyoonColors.Silver,
    /** Place in the song, 0..1; read while drawing only. */
    progress: () -> Float = { 0f },
    coverModifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .silverGlass(CircleShape, sheen = miniPlayerSheen(accent), sheenDegrees = 120f, look = DockLook)
            .drawWithContent {
                drawContent()
                val inset = size.height / 2
                val y = size.height - 2.5.dp.toPx()
                val way = size.width - 2 * inset
                fun line(share: Float, alpha: Float) =
                    drawLine(MyoonColors.TextPrimary.copy(alpha = alpha), Offset(inset, y), Offset(inset + way * share, y), 2.dp.toPx(), StrokeCap.Round)
                line(1f, 0.16f)
                val done = progress().coerceIn(0f, 1f)
                if (done > 0f) line(done, 0.9f)
            }
            .padding(horizontal = Space.md, vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        val openLabel = stringResource(R.string.action_open_player)
        val status = stringResource(
            when {
                state.isBuffering -> R.string.loading_track
                state.isWaiting -> R.string.waiting_network
                state.isPlaying -> R.string.now_playing
                else -> R.string.paused
            },
        )
        Row(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(Radius.cover))
                .pressClickable(pressedScale = PressScale.Wide, onClickLabel = openLabel, role = Role.Button, onClick = onOpen)
                .semantics { stateDescription = status },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            ChangingArtwork(state.artworkUrl, Modifier.size(44.dp).then(coverModifier), RoundedCornerShape(Radius.cover))
            val name = rememberSwap(state.title to state.artist)
            Column(Modifier.weight(1f).then(name.modifier)) {
                val (title, artist) = name.shown
                OneLine(title, MyoonType.SongTitle, MyoonColors.TextPrimary)
                val waits = state.isBuffering || state.isWaiting
                if (waits || artist.isNotBlank()) OneLine(if (waits) status else artist, MyoonType.ArtistName, MyoonColors.TextSecondary)
            }
        }
        Row {
            IconButton48(
                icon = if (state.isPlaying || state.isWaiting) Symbols.PauseFilled else Symbols.PlayArrowFilled,
                contentDescription = stringResource(if (state.isPlaying || state.isWaiting) R.string.action_pause else R.string.action_play),
                onClick = onTogglePlay,
                iconSize = IconSize.button,
                tint = MyoonColors.TextPrimary,
                animateIcon = true,
            )
            IconButton48(
                icon = Symbols.SkipNext,
                contentDescription = stringResource(R.string.action_next),
                onClick = onNext,
                haptic = true,
                iconSize = IconSize.button,
                tint = MyoonColors.TextSecondary,
            )
        }
    }
}

/**
 * Mini player sheen: a little of the cover's colour, darkened, across the glass
 * (120°); the menu beside it stays silver.
 */
private fun miniPlayerSheen(accent: Color): List<Pair<Float, Color>> {
    val dark = androidx.compose.ui.graphics.lerp(accent, Color.Black, 0.45f)
    return listOf(
        0f to dark.copy(alpha = 0.42f),
        0.55f to dark.copy(alpha = 0.22f),
        1f to Color(10, 10, 12).copy(alpha = 0.30f),
    )
}
