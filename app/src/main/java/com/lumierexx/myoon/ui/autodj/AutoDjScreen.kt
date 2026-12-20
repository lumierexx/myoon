// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.autodj

import androidx.compose.foundation.LocalIndication
import com.lumierexx.myoon.ui.components.pressScale
import com.lumierexx.myoon.ui.components.rememberPressSource

import com.lumierexx.myoon.ui.components.pressClickable
import com.lumierexx.myoon.ui.components.PressScale

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.core.discover.Mood
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.data.AutoDjProblem
import com.lumierexx.myoon.ui.components.AccountButton
import com.lumierexx.myoon.ui.components.Artwork
import com.lumierexx.myoon.ui.components.BackgroundWaves
import com.lumierexx.myoon.ui.components.IconButton48
import com.lumierexx.myoon.ui.components.MyoonMenu
import com.lumierexx.myoon.ui.components.OneLine
import com.lumierexx.myoon.ui.components.PageHeader
import com.lumierexx.myoon.ui.components.PillButton
import com.lumierexx.myoon.ui.components.PillStyle
import com.lumierexx.myoon.ui.components.RowDivider
import com.lumierexx.myoon.ui.components.SectionHeading
import com.lumierexx.myoon.ui.components.StatePanel
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.components.WaveSets
import com.lumierexx.myoon.ui.components.formatDuration
import com.lumierexx.myoon.ui.components.silverGlass
import com.lumierexx.myoon.ui.library.ConfirmDialog
import com.lumierexx.myoon.ui.library.trackMenu
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Radius
import com.lumierexx.myoon.ui.theme.Space

/** The player's view of the queue that Auto-DJ needs. */
data class AutoDjPlayback(
    val queue: List<Track>,
    val currentIndex: Int,
    val isPlaying: Boolean,
)

val Mood.label: Int
    get() = when (this) {
        Mood.Focus -> R.string.mood_focus
        Mood.Chill -> R.string.mood_chill
        Mood.Energetic -> R.string.mood_energetic
        Mood.Night -> R.string.mood_night
    }

private val Mood?.flavour: Int
    get() = when (this) {
        Mood.Focus -> R.string.station_flavour_focus
        Mood.Chill -> R.string.station_flavour_chill
        Mood.Energetic -> R.string.station_flavour_energetic
        Mood.Night -> R.string.station_flavour_night
        null -> R.string.station_flavour_mix
    }

/**
 * Auto-DJ: a station from one base song, filled with related songs from YouTube Music
 * and topped up before it runs out. Design `03_auto_dj`: station card (Mulai Stasiun /
 * Ganti), Suasana chips, Pilih Dasar Lagu and Antrean Stasiun.
 */
@Composable
fun AutoDjScreen(
    state: AutoDjUiState,
    playback: AutoDjPlayback,
    onSelectSeed: (Track) -> Unit,
    onToggleMood: (Mood) -> Unit,
    onStart: (fresh: Boolean) -> Unit,
    onTogglePlay: () -> Unit,
    onPlayQueueItem: (Int) -> Unit,
    onDismissProblem: () -> Unit,
    onAccount: () -> Unit,
    onSearch: () -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val session = state.station.session
    val active = session != null
    // Replacing a queue the listener built by hand needs a yes first.
    var confirmFresh by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val start = { fresh: Boolean ->
        if (!active && playback.queue.isNotEmpty()) confirmFresh = fresh else onStart(fresh)
    }
    val listState = rememberLazyListState()

    Box(modifier.fillMaxSize()) {
        BackgroundWaves(
            WaveSets.Three240, areaHeight = 360.dp, svgHeight = 240.dp, opacity = 0.18f,
            modifier = Modifier.statusBarsPadding(), animate = !listState.isScrollInProgress,
        )
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(bottom = bottomPadding),
        ) {
            item(key = "header") {
                PageHeader(stringResource(R.string.tab_autodj), subtitle = stringResource(R.string.autodj_subtitle)) { AccountButton(onAccount) }
            }
            val seed = state.selectedSeed
            if (state.loaded && seed == null) {
                item(key = "empty") {
                    StatePanel(
                        icon = Symbols.GraphicEq,
                        title = stringResource(R.string.autodj_empty_title),
                        body = stringResource(R.string.autodj_empty_body),
                        action = stringResource(R.string.home_empty_action) to onSearch,
                        modifier = Modifier.padding(horizontal = Space.page),
                    )
                }
                return@LazyColumn
            }
            if (seed == null) return@LazyColumn
            item(key = "station") {
                StationCard(
                    base = session?.base ?: seed,
                    mood = if (active) session.mood else state.mood,
                    active = active,
                    building = state.station.building,
                    isPlaying = playback.isPlaying,
                    onStart = { start(false) },
                    onReplace = { start(true) },
                    onTogglePlay = onTogglePlay,
                    modifier = Modifier.padding(horizontal = Space.page),
                )
            }
            state.station.problem?.let { problem ->
                item(key = "problem") {
                    ProblemRow(problem, onDismissProblem, Modifier.padding(horizontal = Space.page).padding(top = Space.md))
                }
            }
            item(key = "moods") {
                Column(Modifier.padding(top = Space.xl), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                    SectionHeading(stringResource(R.string.autodj_mood), Modifier.padding(horizontal = Space.page))
                    LazyRow(contentPadding = PaddingValues(horizontal = Space.page), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        items(Mood.entries.toList(), key = { it.name }) { m ->
                            MoodChip(stringResource(m.label), m == state.mood) { onToggleMood(m) }
                        }
                    }
                }
            }
            item(key = "seeds") {
                Column(Modifier.padding(top = Space.xl), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                    SectionHeading(stringResource(R.string.autodj_seed), Modifier.padding(horizontal = Space.page))
                    LazyRow(contentPadding = PaddingValues(horizontal = Space.page), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        items(state.seeds, key = { it.id.value }) { t ->
                            SeedChip(t, t.id == seed.id) { onSelectSeed(t) }
                        }
                    }
                }
            }
            if (active && playback.currentIndex >= 0) {
                val upcoming = playback.queue.drop(playback.currentIndex).take(QUEUE_PREVIEW)
                item(key = "queueHeading") {
                    SectionHeading(
                        stringResource(R.string.autodj_queue),
                        Modifier.padding(horizontal = Space.page).padding(top = Space.xl, bottom = Space.xs),
                    )
                }
                itemsIndexed(upcoming, key = { i, t -> "${playback.currentIndex + i}:${t.id.value}" }) { i, t ->
                    Column(Modifier.padding(horizontal = Space.page)) {
                        if (i > 0) RowDivider()
                        QueueRow(t, isCurrent = i == 0, onClick = { onPlayQueueItem(playback.currentIndex + i) })
                    }
                }
            }
        }
    }

    confirmFresh?.let { fresh ->
        ConfirmDialog(
            title = stringResource(R.string.autodj_replace_title),
            body = stringResource(R.string.autodj_replace_body),
            confirm = stringResource(R.string.autodj_replace_confirm),
            onConfirm = {
                confirmFresh = null
                onStart(fresh)
            },
            onDismiss = { confirmFresh = null },
        )
    }
}

/** `silver-glass p-lg rounded-2xl`: 88 dp cover, station name and base, then the two buttons. */
@Composable
private fun StationCard(
    base: Track,
    mood: Mood?,
    active: Boolean,
    building: Boolean,
    isPlaying: Boolean,
    onStart: () -> Unit,
    onReplace: () -> Unit,
    onTogglePlay: () -> Unit,
    modifier: Modifier,
) {
    Column(
        modifier.fillMaxWidth().silverGlass(RoundedCornerShape(Radius.x2l)).padding(Space.lg),
        verticalArrangement = Arrangement.spacedBy(Space.lg),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
            Artwork(base.artworkUrl, Modifier.size(88.dp), RoundedCornerShape(Radius.xl))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text(
                    stringResource(if (active) R.string.autodj_station_active else R.string.autodj_station_new),
                    style = MyoonType.LabelMd,
                    color = MyoonColors.TextSecondary,
                )
                val name = mood?.let { stringResource(R.string.station_name, stringResource(it.label), stringResource(mood.flavour)) }
                    ?: stringResource(R.string.station_name_plain, stringResource(mood.flavour))
                OneLine(name, MyoonType.SectionHeading, MyoonColors.TextPrimary, Modifier.semantics { heading() })
                OneLine(stringResource(R.string.station_base, base.artist, base.title), MyoonType.ArtistName, MyoonColors.TextSecondary)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            when {
                building -> PillButton(stringResource(R.string.autodj_building), {}, Modifier.weight(1f), style = PillStyle.Primary, horizontalPadding = Space.lg)
                active -> PillButton(
                    stringResource(if (isPlaying) R.string.action_pause_short else R.string.action_play_short),
                    onTogglePlay,
                    Modifier.weight(1f),
                    style = PillStyle.Primary,
                    icon = if (isPlaying) Symbols.PauseFilled else Symbols.PlayArrowFilled,
                    horizontalPadding = Space.lg,
                )
                else -> PillButton(
                    stringResource(R.string.autodj_start),
                    onStart,
                    Modifier.weight(1f),
                    style = PillStyle.Primary,
                    icon = Symbols.PlayArrowFilled,
                    horizontalPadding = Space.lg,
                )
            }
            if (active) {
                PillButton(stringResource(R.string.autodj_replace), onReplace, style = PillStyle.Elevated, icon = Symbols.Refresh, horizontalPadding = Space.lg)
            }
        }
    }
}

@Composable
private fun ProblemRow(problem: AutoDjProblem, onDismiss: () -> Unit, modifier: Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(if (problem == AutoDjProblem.Blocked) R.string.autodj_blocked else R.string.autodj_no_related),
            style = MyoonType.BodyMd,
            color = MyoonColors.Error,
            modifier = Modifier.weight(1f),
        )
        IconButton48(Symbols.Close, stringResource(R.string.action_close), onDismiss)
    }
}

/** `mood-chip`: 48 dp pill; pressed = silver. */
@Composable
private fun MoodChip(text: String, active: Boolean, onToggle: () -> Unit) {
    val press = rememberPressSource()
    Box(
        Modifier
            .pressScale(press)
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .background(if (active) MyoonColors.Primary else MyoonColors.SurfaceSecondary, CircleShape)
            .then(if (active) Modifier else Modifier.border(1.dp, MyoonColors.Outline, CircleShape))
            .toggleable(value = active, interactionSource = press, indication = LocalIndication.current, role = Role.Switch, onValueChange = { onToggle() })
            .padding(horizontal = Space.lg),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MyoonType.LabelMd, color = if (active) MyoonColors.OnPrimary else MyoonColors.TextSecondary)
    }
}

/** Base-song chip: 32 dp round cover and title; the chosen one is elevated. */
@Composable
private fun SeedChip(track: Track, chosen: Boolean, onClick: () -> Unit) {
    val press = rememberPressSource()
    Row(
        Modifier
            .pressScale(press)
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .background(if (chosen) MyoonColors.SurfaceElevated else MyoonColors.SurfaceSecondary, CircleShape)
            .border(1.dp, MyoonColors.Outline, CircleShape)
            .selectable(selected = chosen, interactionSource = press, indication = LocalIndication.current, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = Space.md, vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Artwork(track.artworkUrl, Modifier.size(32.dp), CircleShape)
        Text(track.title, style = MyoonType.LabelMd, color = if (chosen) MyoonColors.TextPrimary else MyoonColors.TextSecondary, maxLines = 1)
    }
}

/** `list-two-line`; the current song has an equalizer over its cover and "Sedang diputar · artis". */
@Composable
private fun QueueRow(track: Track, isCurrent: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(Radius.sm)).pressClickable(pressedScale = PressScale.Wide, onClick = onClick),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Box(Modifier.size(48.dp)) {
                Artwork(track.artworkUrl, Modifier.fillMaxSize(), RoundedCornerShape(if (isCurrent) Radius.sm else Radius.default))
                if (isCurrent) {
                    Box(
                        Modifier.fillMaxSize().background(MyoonColors.Surface.copy(alpha = 0.6f), RoundedCornerShape(Radius.sm)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Symbols.Equalizer, null, tint = MyoonColors.Primary, modifier = Modifier.size(20.dp)) }
                }
            }
            Column(Modifier.weight(1f)) {
                OneLine(track.title, MyoonType.SongTitle, if (isCurrent) MyoonColors.Primary else MyoonColors.TextPrimary)
                val sub = if (isCurrent) {
                    stringResource(R.string.autodj_now_playing, track.artist)
                } else {
                    track.durationMs?.let { stringResource(R.string.track_subtitle, track.artist, formatDuration(it)) } ?: track.artist
                }
                OneLine(sub, MyoonType.ArtistName, MyoonColors.TextSecondary)
            }
        }
        val menu = trackMenu(track)
        if (menu.isNotEmpty()) {
            var open by remember { mutableStateOf(false) }
            Box {
                IconButton48(Symbols.MoreVert, stringResource(R.string.action_more, track.title), { open = true })
                MyoonMenu(open, { open = false }, menu)
            }
        }
    }
}

private const val QUEUE_PREVIEW = 10
