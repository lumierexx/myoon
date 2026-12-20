// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.home

import androidx.compose.foundation.LocalIndication
import com.lumierexx.myoon.ui.components.pressScale
import com.lumierexx.myoon.ui.components.rememberPressSource

import com.lumierexx.myoon.ui.components.pressClickable
import com.lumierexx.myoon.ui.components.PressScale

import com.lumierexx.myoon.ui.components.rememberFilterSwap
import com.lumierexx.myoon.ui.components.filterSwap
import com.lumierexx.myoon.ui.components.FilterChip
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
import androidx.compose.foundation.lazy.rememberLazyListState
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
import com.lumierexx.myoon.ui.components.glassControl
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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.lumierexx.myoon.core.discover.FavoriteArtist
import com.lumierexx.myoon.core.provider.AccountPlaylist
import com.lumierexx.myoon.core.provider.AccountShelf
import com.lumierexx.myoon.ui.components.IconButton48
import com.lumierexx.myoon.ui.components.MyoonMenu
import com.lumierexx.myoon.ui.components.formatDuration
import com.lumierexx.myoon.ui.components.silverGlass
import com.lumierexx.myoon.ui.library.LocalLibrary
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
 * Beranda in the design's order: quick access, "Mirip <artis>", "Baru Diputar",
 * "Pilihan Cepat", "Artis Favorit" and "Lanjutkan Mendengarkan". Everything comes
 * from on-device history and likes plus cached related songs; a section without
 * data is left out. "Rekomendasi Untukmu" (albums and playlists) has no source
 * without login and stays hidden. Debug builds add the test tones at the end.
 */
@Composable
fun HomeScreen(
    library: LibraryUiState,
    feed: HomeFeed,
    testTracks: List<Track>,
    currentTrackId: String?,
    currentPositionMs: () -> Long,
    onPlay: (List<Track>, Int) -> Unit,
    onResume: (ContinueItem) -> Unit,
    onOpenLiked: () -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onArtist: (String) -> Unit,
    onAutoDj: () -> Unit,
    onAccount: () -> Unit,
    onSearch: () -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
    accountShelves: List<AccountShelf> = emptyList(),
    /** Signed in and the account has a Recap playlist: a card that opens it. */
    recap: AccountPlaylist? = null,
    onOpenRecap: () -> Unit = {},
) {
    var filter by rememberSaveable { mutableStateOf(HomeFilter.All) }
    val hasLibrary = !library.isEmpty
    val listState = rememberLazyListState()
    val swap = rememberFilterSwap(filter, { it.ordinal }, listState)
    val shownFilter = swap.shown
    Box(modifier.fillMaxSize()) {
        BackgroundWaves(WaveSets.Three240, areaHeight = 380.dp, svgHeight = 240.dp, opacity = 0.18f, modifier = Modifier.statusBarsPadding(), animate = !listState.isScrollInProgress)
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().statusBarsPadding().filterSwap(swap, listState, "chips"),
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
                        HomeFilter.entries.forEach { f -> FilterChip(stringResource(f.label), f == filter) { filter = f } }
                    }
                }
                val tiles = quickTiles(library, shownFilter)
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
                val songs = shownFilter != HomeFilter.Playlists
                val featured = feed.featured
                val featuredArtist = feed.featuredArtist
                if (songs && featured != null && featuredArtist != null) {
                    item(key = "featured") {
                        FeaturedCard(
                            artist = featuredArtist,
                            track = featured,
                            liked = featured.id.value in library.likedIds,
                            modifier = Modifier.padding(top = Space.xl),
                            onPlay = { onPlay(listOf(featured) + feed.quickPicks, 0) },
                        )
                    }
                }
                if (songs && library.recent.isNotEmpty()) {
                    item(key = "recent") {
                        RecentShelf(stringResource(R.string.home_recent), library.recent.take(SHELF_SIZE), Modifier.padding(top = Space.xl)) { i -> onPlay(library.recent, i) }
                    }
                }
                if (songs && feed.listenAgain.isNotEmpty()) {
                    item(key = "listenAgain") {
                        RecentShelf(stringResource(R.string.home_listen_again), feed.listenAgain, Modifier.padding(top = Space.xl)) { i ->
                            onPlay(feed.listenAgain, i)
                        }
                    }
                }
                if (songs && feed.quickPicks.isNotEmpty()) {
                    item(key = "quickPicks") {
                        TrackListSection(
                            stringResource(R.string.home_quick_picks),
                            Modifier.padding(top = Space.xl),
                            link = stringResource(R.string.home_play_autodj) to onAutoDj,
                        ) {
                            feed.quickPicks.forEachIndexed { i, t ->
                                if (i > 0) RowDivider()
                                TrackRow(
                                    track = t,
                                    onClick = { onPlay(feed.quickPicks, i) },
                                    isCurrent = t.id.value == currentTrackId,
                                    menu = trackMenu(t),
                                    showDuration = true,
                                )
                            }
                        }
                    }
                }
                if (shownFilter == HomeFilter.All && feed.artists.isNotEmpty()) {
                    item(key = "artists") {
                        ArtistShelf(feed.artists, Modifier.padding(top = Space.xl), onArtist)
                    }
                }
                val cont = feed.continueItem
                if (songs && cont != null) {
                    item(key = "continue") {
                        val position = if (cont.track.id.value == currentTrackId) currentPositionMs() else cont.positionMs
                        TrackListSection(stringResource(R.string.home_continue), Modifier.padding(top = Space.xl)) {
                            ContinueRow(cont, position, onClick = { onResume(cont) })
                        }
                    }
                }
            }
            if (recap != null) {
                item(key = "recap") { RecapCard(recap, onOpenRecap, Modifier.padding(top = Space.xl)) }
            }
            // Signed in: the account's own recommendation rows (songs only), shown as they come.
            if (shownFilter != HomeFilter.Playlists) {
                accountShelves.forEachIndexed { n, shelf ->
                    item(key = "account-shelf-$n:${shelf.title}") {
                        val tracks = shelf.tracks.take(ACCOUNT_SHELF_SIZE)
                        TrackListSection(shelf.title, Modifier.padding(top = Space.xl)) {
                            tracks.forEachIndexed { i, t ->
                                if (i > 0) RowDivider()
                                TrackRow(
                                    track = t,
                                    onClick = { onPlay(shelf.tracks, i) },
                                    isCurrent = t.id.value == currentTrackId,
                                    menu = trackMenu(t),
                                    showDuration = t.durationMs != null,
                                )
                            }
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
    val press = rememberPressSource()
    Row(
        modifier
            .pressScale(press)
            .heightIn(min = 52.dp)
            .glassControl(shape)
            .clip(shape)
            .clickable(press, LocalIndication.current, role = Role.Button, onClick = onClick)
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

/** "Baru Diputar" and "Dengarkan Lagi": horizontal shelf of 132 dp covers (`rounded-xl`), title and artist. */
@Composable
private fun RecentShelf(title: String, tracks: List<Track>, modifier: Modifier, onPlay: (Int) -> Unit) {
    Column(modifier) {
        SectionHeading(title, Modifier.padding(horizontal = Space.page).padding(bottom = Space.md))
        LazyRow(
            contentPadding = PaddingValues(horizontal = Space.page),
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            itemsIndexed(tracks, key = { _, t -> t.id.value }) { i, t ->
                Column(
                    Modifier
                        .width(132.dp)
                        .clip(RoundedCornerShape(Radius.sm))
                        .pressClickable(role = Role.Button) { onPlay(i) },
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

/** "Mirip <artis>": avatar and heading, then a silver-glass card (cover | details). */
@Composable
private fun FeaturedCard(artist: FavoriteArtist, track: Track, liked: Boolean, modifier: Modifier, onPlay: () -> Unit) {
    val env = LocalLibrary.current
    Column(modifier.padding(horizontal = Space.page), verticalArrangement = Arrangement.spacedBy(Space.md)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            Artwork(artist.topTrack.artworkUrl, Modifier.size(40.dp), CircleShape)
            Column {
                Text(stringResource(R.string.home_for_you), style = MyoonType.MetaSm, color = MyoonColors.TextSecondary)
                SectionHeading(stringResource(R.string.home_similar_to, artist.name), Modifier.semantics { heading() })
            }
        }
        val shape = RoundedCornerShape(Radius.x2l)
        val playLabel = stringResource(R.string.action_play_track, track.title)
        Row(Modifier.fillMaxWidth().silverGlass(shape).height(IntrinsicSize.Min)) {
            val press = rememberPressSource()
            Box(
                Modifier
                    .weight(1f)
                    .aspectRatio(1f)
                    .pressScale(press)
                    .background(MyoonColors.SurfaceElevated)
                    .clickable(press, LocalIndication.current, role = Role.Button, onClick = onPlay)
                    .semantics { contentDescription = playLabel },
            ) { Artwork(track.artworkUrl, Modifier.fillMaxSize(), RoundedCornerShape(0.dp)) }
            Column(
                Modifier.weight(1f).fillMaxHeight().padding(Space.md),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Text(stringResource(R.string.home_filter_songs), style = MyoonType.MetaSm, color = MyoonColors.TextSecondary)
                    Text(
                        track.title,
                        style = MyoonType.SongTitle,
                        color = MyoonColors.TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.pressClickable(onClick = onPlay),
                    )
                    OneLine(track.artist, MyoonType.ArtistName, MyoonColors.TextSecondary)
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = Space.sm),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (env != null) {
                        IconButton48(
                            if (liked) Symbols.FavoriteFilled else Symbols.Favorite,
                            stringResource(if (liked) R.string.action_unlike_a11y else R.string.action_like_a11y, track.title),
                            { env.actions.toggleLiked(track) },
                            iconSize = 20.dp,
                            tint = if (liked) MyoonColors.Primary else MyoonColors.TextSecondary,
                        )
                    } else {
                        Spacer(Modifier.size(48.dp))
                    }
                    val playLabel = stringResource(R.string.action_play_track, track.title)
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .pressClickable(role = Role.Button, onClick = onPlay)
                            .semantics { contentDescription = playLabel },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(40.dp).background(MyoonColors.Primary, CircleShape), contentAlignment = Alignment.Center) {
                            Icon(Symbols.PlayArrowFilled, null, tint = MyoonColors.OnPrimary, modifier = Modifier.size(22.dp))
                        }
                    }
                }
            }
        }
    }
}

/** A heading and `list-two-line` rows ("Pilihan Cepat", "Lanjutkan Mendengarkan"). */
@Composable
private fun TrackListSection(
    title: String,
    modifier: Modifier,
    link: Pair<String, () -> Unit>? = null,
    rows: @Composable () -> Unit,
) {
    Column(modifier.padding(horizontal = Space.page)) {
        // `mb-sm flex justify-between`; the link is 48 dp tall.
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(bottom = Space.sm), verticalAlignment = Alignment.CenterVertically) {
            SectionHeading(title, Modifier.weight(1f))
            if (link != null) {
                Box(
                    Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(Radius.sm))
                        .pressClickable(role = Role.Button, onClick = link.second)
                        .padding(horizontal = Space.xs),
                    contentAlignment = Alignment.Center,
                ) { Text(link.first, style = MyoonType.LabelMd, color = MyoonColors.TextSecondary) }
            }
        }
        rows()
    }
}

/** "Artis Favorit": 96 dp round images (the artist's most played cover) and names; opens Cari. */
@Composable
private fun ArtistShelf(artists: List<FavoriteArtist>, modifier: Modifier, onArtist: (String) -> Unit) {
    Column(modifier) {
        SectionHeading(stringResource(R.string.home_favorite_artists), Modifier.padding(horizontal = Space.page).padding(bottom = Space.md))
        LazyRow(
            contentPadding = PaddingValues(horizontal = Space.page),
            horizontalArrangement = Arrangement.spacedBy(Space.lg),
        ) {
            items(artists, key = { it.name }) { a ->
                Column(
                    Modifier
                        .width(96.dp)
                        .clip(RoundedCornerShape(Radius.sm))
                        .pressClickable(role = Role.Button) { onArtist(a.name) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    Artwork(a.topTrack.artworkUrl, Modifier.size(96.dp), CircleShape)
                    Text(
                        a.name,
                        style = MyoonType.ArtistName,
                        color = MyoonColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/** One `list-two-line` row: "Sisa 01:54 · Album/Artis". */
@Composable
private fun ContinueRow(item: ContinueItem, positionMs: Long, onClick: () -> Unit) {
    val t = item.track
    val remaining = ((t.durationMs ?: 0L) - positionMs).coerceAtLeast(0L)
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
            Artwork(t.artworkUrl, Modifier.size(48.dp), RoundedCornerShape(Radius.default))
            Column(Modifier.weight(1f)) {
                OneLine(t.title, MyoonType.SongTitle, MyoonColors.TextPrimary)
                val source = t.album?.takeIf { it.isNotBlank() } ?: t.artist
                OneLine(stringResource(R.string.home_remaining, formatDuration(remaining), source), MyoonType.ArtistName, MyoonColors.TextSecondary)
            }
        }
        val menu = trackMenu(t)
        if (menu.isNotEmpty()) {
            var open by remember { mutableStateOf(false) }
            Box {
                IconButton48(Symbols.MoreVert, stringResource(R.string.action_more, t.title), { open = true })
                MyoonMenu(open, { open = false }, menu)
            }
        }
    }
}

private const val QUICK_SIZE = 6
private const val SHELF_SIZE = 10

/** Songs shown per account recommendation row. */
private const val ACCOUNT_SHELF_SIZE = 5

/** "Recap YouTube Music": the account's yearly Recap playlist, opened in Koleksi (read only). */
@Composable
private fun RecapCard(playlist: AccountPlaylist, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(Radius.xl)
    Row(
        modifier
            .padding(horizontal = Space.page)
            .fillMaxWidth()
            .glassControl(shape)
            .clip(shape)
            .pressClickable(pressedScale = PressScale.Wide, role = Role.Button, onClick = onOpen)
            .padding(Space.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Artwork(playlist.artworkUrl, Modifier.size(56.dp), RoundedCornerShape(Radius.default))
        Column(Modifier.weight(1f)) {
            OneLine(stringResource(R.string.home_recap_title), MyoonType.SongTitle, MyoonColors.TextPrimary)
            OneLine(playlist.name, MyoonType.ArtistName, MyoonColors.TextSecondary)
        }
        Icon(Symbols.ChevronRight, null, tint = MyoonColors.TextSecondary, modifier = Modifier.size(20.dp))
    }
}
