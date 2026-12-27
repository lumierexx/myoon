// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.core.lyrics.Lyrics
import com.lumierexx.myoon.core.lyrics.SongLyrics
import com.lumierexx.myoon.ui.components.ArcTrack
import com.lumierexx.myoon.ui.components.NEON_TOUCH
import com.lumierexx.myoon.ui.components.OneLine
import com.lumierexx.myoon.ui.components.PressScale
import com.lumierexx.myoon.ui.components.RAY_BASE
import com.lumierexx.myoon.ui.components.RAY_GAP
import com.lumierexx.myoon.ui.components.SkeletonBlock
import com.lumierexx.myoon.ui.components.androidxHeading
import com.lumierexx.myoon.ui.components.pressClickable
import com.lumierexx.myoon.ui.components.rememberSwap
import com.lumierexx.myoon.ui.components.shown
import com.lumierexx.myoon.ui.lyrics.LyricsUiState
import com.lumierexx.myoon.ui.lyrics.StageLines
import com.lumierexx.myoon.ui.lyrics.sung
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Radius
import com.lumierexx.myoon.ui.theme.Space

/**
 * The look "Panggung": the cover hangs aslant like a curtain, rays of light come out from under
 * it as the seek bar, and the sung line stands large on the free page below. Title and controls
 * share one row at the bottom; shuffle, repeat, timer, output and queue are under ⋮. On a screen
 * wider than high the cover is on the left and the rest beside it. Scrolls only when the screen
 * is too short or the text too large to show it all.
 */
@Composable
internal fun StagePlayer(ui: PlayerUi, screen: DpSize, modifier: Modifier = Modifier) {
    val beside = screen.width > screen.height
    val pane = if (beside) screen.width * 0.46f else screen.width
    val timeSize = with(LocalDensity.current) { MyoonType.PlayerTime.fontSize.toDp() }
    // Below the lowest point of the cover: the ends of the rays, then the length of the song.
    val under = STAGE_TIMES + timeSize * 1.4f + Space.sm
    val low = when {
        beside -> screen.height - under - Space.sm
        screen.height >= ROOMY -> screen.height * 0.49f
        else -> screen.height * 0.42f
    }
    // Aslant as far as the buttons at the top left leave it.
    val rise = (minOf(pane * RISE, low - 112.dp).coerceAtLeast(24.dp) / pane)
    val edge = CoverEdge(MIDDLE, (rise * rise + MIDDLE * MIDDLE) / (2 * rise))
    val cover: @Composable () -> Unit = { CoverPart(ui, edge, pane, low, low + under, timeSize) }
    val rest: @Composable (Dp, Modifier) -> Unit = { height, m -> WordsOverFoot(ui, height, tall = screen.height >= ROOMY, m) }
    Box(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        if (beside) {
            Row {
                cover()
                rest(screen.height, Modifier.weight(1f).statusBarsPadding())
            }
        } else {
            Column {
                cover()
                rest(screen.height - low - under, Modifier.fillMaxWidth())
            }
        }
    }
}

/** The cover down to [low], its buttons, the rays under it and the two times. All of it can be swiped. */
@Composable
private fun CoverPart(ui: PlayerUi, edge: CoverEdge, width: Dp, low: Dp, height: Dp, timeSize: Dp) {
    // The track that is touched is a circle around the cover's.
    val outside = RAY_GAP + RAY_BASE
    val around = CoverEdge(edge.middle, edge.radius + outside / width)
    val band = width * around.rise(ENDS / width) + NEON_TOUCH
    Box(Modifier.size(width, height).swipeCover(ui.state, ui.covers, ui.actions::skipTo)) {
        // Kept as one finished picture, as in Busur.
        Box(
            Modifier.fillMaxWidth().height(low).graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
                alpha = ui.here()
            },
        ) {
            PlayerCover(ui, edge, Modifier.fillMaxSize())
            CoverShade(ui, edge, dims = false)
        }
        PlayerTopButtons(ui, heart = true)
        // Beside the slope, clear of the longest rays however wide the time is.
        val timeWidth = timeSize * if (ui.state.durationMs >= 3_600_000) 4f else 2.9f
        ElapsedTime(ui, Modifier.offset(x = ENDS, y = low - width * edge.rise((ENDS + timeWidth) / width) + STAGE_TIMES + STAGE_SLOPE))
        TotalTime(ui, Modifier.align(Alignment.TopEnd).offset(x = -ENDS, y = low + STAGE_TIMES))
        PlayerNeon(
            ui,
            { size ->
                val r = size.width * around.radius
                val middle = size.height - (NEON_TOUCH / 2).toPx() - r
                ArcTrack.under(Offset(size.width * around.middle, middle), r, ENDS.toPx(), size.width - ENDS.toPx())
            },
            Modifier.offset(y = low + outside + NEON_TOUCH / 2 - band).fillMaxWidth().height(band),
            rays = true,
        )
    }
}

/** What is sung, and under it title and controls at the bottom of [height]; higher if they need more. */
@Composable
private fun WordsOverFoot(ui: PlayerUi, height: Dp, tall: Boolean, modifier: Modifier) {
    val fontScale = LocalDensity.current.fontScale
    val sizes = StageSizes.of(tall, fontScale)
    val lyrics = ui.lyrics
    val song = (lyrics as? LyricsUiState.Ready)?.song?.takeIf { it.sung.isNotEmpty() }
    val waiting = lyrics is LyricsUiState.Loading || lyrics == LyricsUiState.Idle
    val failed = ui.state.failure != null
    // Without a line to show, the title takes its place.
    val titleAbove = !failed && song == null && !waiting
    Layout(
        contents = listOf(
            {
                Box(Modifier.padding(horizontal = ENDS - INSET)) {
                    if (failed) {
                        PlayerError(ui, Modifier.align(Alignment.Center).padding(horizontal = INSET, vertical = Space.sm))
                    } else {
                        Words(ui, song, waiting, sizes)
                        ScrubTime(ui, Modifier.align(Alignment.CenterStart).padding(start = INSET))
                    }
                }
            },
            { Foot(ui, showTitle = !titleAbove, stacked = fontScale >= 1.5f) },
        ),
        modifier = modifier,
    ) { (words, foot), constraints ->
        val across = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        val bottom = foot.first().measure(across)
        val room = maxOf(height.roundToPx() - bottom.height, sizes.least.roundToPx())
        // Lines fill the room exactly; a title or an error may need more than that.
        val filled = !failed && !titleAbove
        val top = words.first().measure(across.copy(minHeight = room, maxHeight = if (filled) room else Constraints.Infinity))
        layout(constraints.maxWidth, top.height + bottom.height) {
            top.place(0, 0)
            bottom.place(0, top.height)
        }
    }
}

@Composable
private fun BoxScope.Words(ui: PlayerUi, song: SongLyrics?, waiting: Boolean, sizes: StageSizes) {
    val state = when {
        waiting || song != null -> null
        ui.lyrics is LyricsUiState.Failed -> stringResource(R.string.lyrics_failed_title)
        (ui.lyrics as? LyricsUiState.Ready)?.song?.lyrics is Lyrics.Plain -> null
        else -> stringResource(R.string.lyrics_empty_title)
    }
    Box(
        Modifier
            .matchParentSize()
            // The large time takes their place while the seek bar is dragged.
            .graphicsLayer { alpha = 1f - ui.scrub.dim }
            .then(ui.controls)
            .then(ui.lyricsCard)
            .pressClickable(pressedScale = PressScale.Wide, role = Role.Button, onClickLabel = stringResource(R.string.card_open), onClick = ui.onLyrics)
            .semantics { if (state != null) stateDescription = state }
            .padding(horizontal = INSET),
        contentAlignment = Alignment.CenterStart,
    ) {
        when {
            song != null -> StageLines(song, ui.position, ui.now, running = ui.moving, sizes.line, sizes.next)
            waiting -> SkeletonBlock(Modifier.fillMaxWidth(0.7f).height(32.dp), RoundedCornerShape(Radius.sm))
        }
    }
    if (song != null || waiting) return
    val current = ui.state.current ?: return
    // The title takes no touches: like the place around it, it opens Lirik.
    Column(
        Modifier
            .align(Alignment.CenterStart)
            .graphicsLayer { alpha = 1f - ui.scrub.dim }
            .then(ui.controls)
            .padding(horizontal = INSET, vertical = Space.lg),
    ) {
        Text(current.shown.title, style = sizes.line, color = MyoonColors.TextPrimary, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.androidxHeading())
        Box(Modifier.defaultMinSize(48.dp, 48.dp).opensArtist(ui)) {
            OneLine(current.shown.artist, sizes.artist, MyoonColors.TextPrimary.copy(alpha = 0.72f), Modifier.padding(top = Space.sm))
        }
    }
}

/** Title and artist beside the controls, or above them with very large text. */
@Composable
private fun Foot(ui: PlayerUi, showTitle: Boolean, stacked: Boolean) {
    Column(Modifier.padding(start = ENDS - INSET, end = Space.lg)) {
        if (stacked) {
            if (showTitle) SmallTitles(ui, Modifier.fillMaxWidth())
            PlayerControls(ui, Modifier.fillMaxWidth().padding(top = Space.md), ControlSize.Small)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                if (showTitle) SmallTitles(ui, Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
                PlayerControls(ui, size = ControlSize.Small)
            }
        }
        Spacer(Modifier.navigationBarsPadding().height(Space.lg))
    }
}

/** Title over artist, one line each and one place to tap: the artist's page. */
@Composable
private fun SmallTitles(ui: PlayerUi, modifier: Modifier = Modifier) {
    val swap = rememberSwap(ui.state.current) { it?.mediaId }
    val song = swap.shown ?: return Spacer(modifier)
    Column(
        modifier
            .then(ui.controls)
            .then(swap.modifier)
            .opensArtist(ui)
            .heightIn(min = 48.dp)
            .padding(horizontal = INSET, vertical = Space.xs),
        verticalArrangement = Arrangement.spacedBy(Space.xs, Alignment.CenterVertically),
    ) {
        OneLine(song.shown.title, MyoonType.StageTitle, MyoonColors.TextPrimary, Modifier.androidxHeading())
        OneLine(song.shown.artist, MyoonType.ArtistName, MyoonColors.TextPrimary.copy(alpha = 0.72f))
    }
}

/** Text of Panggung. It is large already, so it grows less than the phone's text size. [least]: room a line needs. */
private class StageSizes(val line: TextStyle, val next: TextStyle, val artist: TextStyle, val least: Dp) {
    companion object {
        @Composable
        fun of(tall: Boolean, fontScale: Float): StageSizes {
            val density = LocalDensity.current
            fun TextStyle.at(size: Dp): TextStyle = copy(fontSize = with(density) { size.toSp() })
            val line = (if (tall) 42.dp else 34.dp) * minOf(fontScale, 1.15f)
            val next = (if (tall) 20.dp else 17.dp) * minOf(fontScale, 1.4f)
            return StageSizes(
                MyoonType.StageLine.at(line),
                MyoonType.StageNext.at(next),
                MyoonType.StageArtist.at(18.dp * minOf(fontScale, 1.4f)).copy(lineHeight = TextUnit.Unspecified),
                // Two rows at their smallest, and one of the next line.
                least = line * (0.72f * 1.25f * 2) + next * 1.25f + 24.dp,
            )
        }
    }
}

/** From here on a screen is tall enough for the large sizes. */
private val ROOMY = 700.dp

/** The cover's circle has its lowest point this far across, and its left side is this much higher; shares of the width. */
private const val MIDDLE = 0.92f
private const val RISE = 0.43f

/** The rays stop, and text begins, this far from the sides. */
private val ENDS = 24.dp

/** The press highlight reaches this much further than the text. */
private val INSET = Space.sm

/** The times are this far below the cover, and further where its edge is steep. */
internal val STAGE_TIMES = 36.dp
internal val STAGE_SLOPE = 20.dp
