// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.data.Playlist
import com.lumierexx.myoon.ui.components.AccountButton
import com.lumierexx.myoon.ui.components.Artwork
import com.lumierexx.myoon.ui.components.BackgroundWaves
import com.lumierexx.myoon.ui.components.OneLine
import com.lumierexx.myoon.ui.components.PageHeader
import com.lumierexx.myoon.ui.components.RowDivider
import com.lumierexx.myoon.ui.components.SectionHeading
import com.lumierexx.myoon.ui.components.StatePanel
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.components.TrackRow
import com.lumierexx.myoon.ui.components.WaveSets
import com.lumierexx.myoon.ui.library.LibraryUiState
import com.lumierexx.myoon.ui.library.PlaylistCover
import com.lumierexx.myoon.ui.library.trackMenu
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Radius
import com.lumierexx.myoon.ui.theme.Space
import java.time.LocalTime

/** Greeting by local time of day ("Selamat malam"). No account name: Myōon works without login. */
@Composable
fun greeting(now: LocalTime = LocalTime.now()): String = stringResource(
    when (now.hour) {
        in 4..10 -> R.string.greeting_morning
        in 11..14 -> R.string.greeting_afternoon
        in 15..17 -> R.string.greeting_evening
        else -> R.string.greeting_night
    },
)

/** Beranda chips: everything, songs only, or playlists only. */
private enum class HomeFilter(val label: Int) { All(R.string.filter_all), Songs(R.string.home_filter_songs), Playlists(R.string.filter_playlists) }

/** One tile of the quick-access grid. */
private sealed interface QuickTile {
    data object Liked : QuickTile
    data class OfPlaylist(val playlist: Playlist) : QuickTile
    data class OfTrack(val track: Track, val index: Int) : QuickTile
}

/**
 * Beranda from on-device data: quick access, "Baru Diputar" and "Lagu
 * Disukai". Recommendations arrive with stage 5; until then nothing is
 * shown in their place. Debug builds add the test tones at the end.
 */
@Composable
fun HomeScreen(
    library: LibraryUiState,
    testTracks: List<Track>,
    currentTrackId: String?,
    onPlay: (List<Track>, Int) -> Unit,
    onOpenLiked: () -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onAccount: () -> Unit,
    onSearch: () -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
) {
    var filter by rememberSaveable { mutableStateOf(HomeFilter.All) }
    val hasLibrary = !library.isEmpty
    Box(modifier.fillMaxSize()) {
        BackgroundWaves(WaveSets.Three240, areaHeight = 380.dp, svgHeight = 240.dp, opacity = 0.18f, modifier = Modifier.statusBarsPadding())
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(bottom = bottomPadding),
        ) {
            item(key = "header") {
                // "Myōon" as Figtree text (page heading), greeting underneath.
                PageHeader(stringResource(R.string.app_name), subtitle = greeting()) { AccountButton(onAccount) }
            }
            if (library.loaded && !hasLibrary) {
                item(key = "empty") {
                    StatePanel(
                        icon = Symbols.MusicNote,
                        title = stringResource(R.string.home_empty_title),
                        body = stringResource(R.string.home_empty_body),
                        action = stringResource(R.string.home_empty_action) to onSearch,
                        modifier = Modifier.padding(horizontal = Space.page),
                    )
                }
            }
            if (hasLibrary) {
                item(key = "chips") {
                    Row(Modifier.padding(horizontal = Space.page), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        HomeFilter.entries.forEach { f -> Chip(stringResource(f.label), f == filter) { filter = f } }
                    }
                }
                val tiles = quickTiles(library, filter)
                if (tiles.isNotEmpty()) {
                    item(key = "quick") {
                        QuickGrid(tiles, Modifier.padding(top = Space.xl)) { tile ->
                            when (tile) {
                                QuickTile.Liked -> onOpenLiked()
                                is QuickTile.OfPlaylist -> onOpenPlaylist(tile.playlist.id)
                                is QuickTile.OfTrack -> onPlay(library.recent, tile.index)
                            }
                        }
                    }
                }
                if (filter != HomeFilter.Playlists && library.recent.isNotEmpty()) {
                    item(key = "recent") {
                        RecentShelf(library.recent.take(SHELF_SIZE), Modifier.padding(top = Space.xl)) { i -> onPlay(library.recent, i) }
                    }
                }
                if (filter != HomeFilter.Playlists && library.liked.isNotEmpty()) {
                    item(key = "liked") {
                        LikedSection(library.liked.take(LIKED_PREVIEW), currentTrackId, onOpenLiked, Modifier.padding(top = Space.xl)) { i ->
                            onPlay(library.liked, i)
                        }
                    }
                }
            }
            if (testTracks.isNotEmpty()) {
                item(key = "test") {
                    Column(Modifier.padding(horizontal = Space.page).padding(top = if (hasLibrary) Space.xl else Space.md)) {
                        SectionHeading(stringResource(R.string.section_test_audio))
                        Text(stringResource(R.string.test_audio_hint), style = MyoonType.ArtistName, color = MyoonColors.TextSecondary)
                        testTracks.forEachIndexed { i, t ->
                            if (i > 0) RowDivider()
                            TrackRow(track = t, onClick = { onPlay(testTracks, i) }, isCurrent = t.id.value == currentTrackId, menu = trackMenu(t))
                        }
                    }
                }
            }
        }
    }
}

private fun quickTiles(library: LibraryUiState, filter: HomeFilter): List<QuickTile> = buildList {
    if (filter != HomeFilter.Songs && library.liked.isNotEmpty()) add(QuickTile.Liked)
    when (filter) {
        HomeFilter.All -> {
            library.playlists.take(2).forEach { add(QuickTile.OfPlaylist(it)) }
            library.recent.forEachIndexed { i, t -> if (size < QUICK_SIZE) add(QuickTile.OfTrack(t, i)) }
        }
        HomeFilter.Songs -> library.recent.take(QUICK_SIZE).forEachIndexed { i, t -> add(QuickTile.OfTrack(t, i)) }
        HomeFilter.Playlists -> library.playlists.forEach { if (size < QUICK_SIZE) add(QuickTile.OfPlaylist(it)) }
    }
}.take(QUICK_SIZE)

@Composable
private fun Chip(text: String, active: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .background(if (active) MyoonColors.Primary else MyoonColors.SurfaceSecondary, CircleShape)
            .then(if (active) Modifier else Modifier.border(1.dp, MyoonColors.Outline, CircleShape))
            .selectable(selected = active, role = Role.Tab, onClick = onClick)
            .padding(horizontal = Space.lg),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MyoonType.LabelMd, color = if (active) MyoonColors.OnPrimary else MyoonColors.TextSecondary)
    }
}

/** `grid-cols-2 gap-sm`: 52 dp art flush left, label-md title, `rounded-lg` graphite tile. */
@Composable
private fun QuickGrid(tiles: List<QuickTile>, modifier: Modifier, onClick: (QuickTile) -> Unit) {
    val label = stringResource(R.string.home_quick_access)
    Column(
        modifier.padding(horizontal = Space.page).semantics { contentDescription = label },
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                row.forEach { tile -> QuickTileView(tile, Modifier.weight(1f)) { onClick(tile) } }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun QuickTileView(tile: QuickTile, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(Radius.lg)
    Row(
        modifier
            .heightIn(min = 52.dp)
            .clip(shape)
            .background(MyoonColors.SurfaceSecondary)
            .border(1.dp, MyoonColors.Outline, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(end = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        val art = Modifier.size(52.dp)
        val flat = RoundedCornerShape(0.dp)
        val title = when (tile) {
            QuickTile.Liked -> {
                Box(art.background(MyoonColors.SurfaceElevated), contentAlignment = Alignment.Center) {
                    Icon(Symbols.FavoriteFilled, null, tint = MyoonColors.Primary, modifier = Modifier.size(22.dp))
                }
                stringResource(R.string.liked_songs)
            }
            is QuickTile.OfPlaylist -> {
                PlaylistCover(tile.playlist.artworks, art, flat)
                tile.playlist.name
            }
            is QuickTile.OfTrack -> {
                Artwork(tile.track.artworkUrl, art, flat)
                tile.track.title
            }
        }
        OneLine(title, MyoonType.LabelMd, MyoonColors.TextPrimary, Modifier.weight(1f))
    }
}

/** "Baru Diputar": horizontal shelf of 132 dp covers (`rounded-xl`), title and artist. */
@Composable
private fun RecentShelf(tracks: List<Track>, modifier: Modifier, onPlay: (Int) -> Unit) {
    Column(modifier) {
        SectionHeading(stringResource(R.string.home_recent), Modifier.padding(horizontal = Space.page).padding(bottom = Space.md))
        LazyRow(
            contentPadding = PaddingValues(horizontal = Space.page),
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            itemsIndexed(tracks, key = { _, t -> t.id.value }) { i, t ->
                Column(
                    Modifier
                        .width(132.dp)
                        .clip(RoundedCornerShape(Radius.sm))
                        .clickable(role = Role.Button) { onPlay(i) },
                    verticalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    Artwork(t.artworkUrl, Modifier.size(132.dp), RoundedCornerShape(Radius.xl))
                    Column {
                        OneLine(t.title, MyoonType.SongTitle, MyoonColors.TextPrimary)
                        OneLine(t.artist, MyoonType.ArtistName, MyoonColors.TextSecondary)
                    }
                }
            }
        }
    }
}

/** "Lagu Disukai": heading with "Lihat semua", then `list-two-line` rows. */
@Composable
private fun LikedSection(
    tracks: List<Track>,
    currentTrackId: String?,
    onSeeAll: () -> Unit,
    modifier: Modifier,
    onPlay: (Int) -> Unit,
) {
    Column(modifier.padding(horizontal = Space.page)) {
        Row(Modifier.fillMaxWidth().padding(bottom = Space.sm), verticalAlignment = Alignment.CenterVertically) {
            SectionHeading(stringResource(R.string.home_liked), Modifier.weight(1f))
            Box(
                Modifier
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onSeeAll)
                    .padding(horizontal = Space.xs),
                contentAlignment = Alignment.Center,
            ) { Text(stringResource(R.string.home_see_all), style = MyoonType.LabelMd, color = MyoonColors.TextSecondary) }
        }
        tracks.forEachIndexed { i, t ->
            if (i > 0) RowDivider()
            TrackRow(track = t, onClick = { onPlay(i) }, isCurrent = t.id.value == currentTrackId, menu = trackMenu(t))
        }
    }
}

private const val QUICK_SIZE = 6
private const val SHELF_SIZE = 10
private const val LIKED_PREVIEW = 5
