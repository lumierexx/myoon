// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.library

import com.lumierexx.myoon.ui.components.pressClickable
import com.lumierexx.myoon.ui.components.PressScale

import com.lumierexx.myoon.ui.components.rememberFilterSwap
import com.lumierexx.myoon.ui.components.filterSwap
import com.lumierexx.myoon.ui.components.FilterChip
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.ui.components.glassControl
import com.lumierexx.myoon.core.provider.AccountCatalog
import com.lumierexx.myoon.core.provider.AccountPlaylist
import com.lumierexx.myoon.data.device.DeviceSong
import com.lumierexx.myoon.ui.account.AccountUi
import com.lumierexx.myoon.ui.account.Load
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.data.Playlist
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
import com.lumierexx.myoon.ui.components.TrackRow
import com.lumierexx.myoon.ui.components.WaveSets
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Radius
import com.lumierexx.myoon.ui.theme.Space
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Koleksi chips. Album and Artis arrive with the catalog pages (stage 5), not before. */
enum class CollectionFilter(val label: Int) {
    All(R.string.filter_all),
    Liked(R.string.filter_liked),
    Playlists(R.string.filter_playlists),
    History(R.string.filter_history),
    /** Music files already on the phone (MediaStore). */
    Device(R.string.filter_device),
    /** The signed-in YouTube Music account (shown only while signed in). */
    Account(R.string.account_filter),
}

private enum class SortOrder(val label: Int) { Recent(R.string.sort_recent), Name(R.string.sort_name) }

/** What Koleksi needs from the app shell. */
interface CollectionActions {
    /** [collection]: a playlist or the liked songs (crossfade off there unless allowed). */
    fun play(tracks: List<Track>, index: Int, fromPlaylist: Long? = null, collection: Boolean = fromPlaylist != null)
    fun createPlaylist(name: String)
    fun renamePlaylist(id: Long, name: String)
    fun deletePlaylist(id: Long)
    fun removeFromPlaylist(playlistId: Long, track: Track)
    fun movePlaylistTrack(playlistId: Long, from: Int, to: Int)
    fun playlistTracks(id: Long): Flow<List<Track>>
    fun openProfile()
    fun openSearch()
    /** "Impor dari link"; [onDone] gets the outcome and its message. */
    fun importPlaylist(link: String, onDone: (com.lumierexx.myoon.data.ImportOutcome, String) -> Unit)
}

/**
 * Koleksi: liked songs, local playlists and play history, with search,
 * chips, sort and a grid/list toggle. A playlist opens in place.
 */
@Composable
fun CollectionScreen(
    state: LibraryUiState,
    filter: CollectionFilter,
    onFilter: (CollectionFilter) -> Unit,
    openPlaylistId: Long?,
    onOpenPlaylist: (Long?) -> Unit,
    currentTrackId: String?,
    actions: CollectionActions,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
    importing: Boolean = false,
    account: AccountUi = AccountUi(),
    onAccountRefresh: () -> Unit = {},
    onOpenAccountPlaylist: (AccountPlaylist?) -> Unit = {},
    deviceSongs: List<DeviceSong>? = null,
    deviceAsked: Boolean = false,
    onDeviceAsked: () -> Unit = {},
) {
    val filter = if (filter == CollectionFilter.Account && !account.signedIn) CollectionFilter.All else filter
    var importOpen by rememberSaveable { mutableStateOf(false) }
    var importError by rememberSaveable { mutableStateOf<String?>(null) }
    val queryField = rememberTextFieldState()
    val query = queryField.text.toString()
    var sort by rememberSaveable { mutableStateOf(SortOrder.Recent) }
    var grid by rememberSaveable { mutableStateOf(true) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var deviceGroup by rememberSaveable { mutableStateOf(DeviceGroup.Songs) }
    val deviceAccess = rememberDeviceAccess(deviceAsked, onDeviceAsked)
    // Asked only when "Di perangkat" is first opened, never before.
    LaunchedEffect(filter, deviceAccess.granted) {
        if (filter == CollectionFilter.Device && !deviceAccess.granted && !deviceAsked) deviceAccess.request()
    }

    val likedLabel = stringResource(R.string.liked_songs)
    val historyLabel = stringResource(R.string.play_history)
    val openPlaylist = openPlaylistId?.let { id -> state.playlists.firstOrNull { it.id == id } }
    LaunchedEffect(query) { if (query.isNotBlank()) onOpenPlaylist(null) }

    val listState = rememberLazyListState()
    val swap = rememberFilterSwap(filter, { it.ordinal }, listState)
    val shownFilter = swap.shown
    Box(modifier.fillMaxSize()) {
        BackgroundWaves(WaveSets.Two220, areaHeight = 360.dp, svgHeight = 220.dp, opacity = 0.16f, modifier = Modifier.statusBarsPadding(), animate = !listState.isScrollInProgress)
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().statusBarsPadding().filterSwap(swap, listState, "sortbar"),
            contentPadding = PaddingValues(bottom = bottomPadding),
        ) {
            item(key = "header") {
                PageHeader(stringResource(R.string.collection_title)) {
                    IconButton48(
                        Symbols.Link,
                        stringResource(R.string.import_a11y),
                        {
                            importError = null
                            importOpen = true
                        },
                        iconSize = 22.dp,
                        tint = MyoonColors.TextPrimary,
                        background = Modifier.glassControl(CircleShape),
                    )
                    IconButton48(
                        Symbols.Add,
                        stringResource(R.string.playlist_create_title),
                        { creating = true },
                        iconSize = 22.dp,
                        tint = MyoonColors.TextPrimary,
                        background = Modifier.glassControl(CircleShape),
                    )
                    AccountButton(actions::openProfile)
                }
            }
            item(key = "search") {
                CollectionSearchField(queryField, Modifier.padding(horizontal = Space.page))
            }
            item(key = "chips") {
                Row(
                    Modifier
                        .padding(top = Space.lg)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = Space.page),
                    horizontalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    CollectionFilter.entries.filter { it != CollectionFilter.Account || account.signedIn }.forEach { f ->
                        FilterChip(stringResource(f.label), f == filter) {
                            onOpenPlaylist(null)
                            onOpenAccountPlaylist(null)
                            onFilter(f)
                        }
                    }
                }
            }
            item(key = "sortbar") {
                Row(Modifier.padding(horizontal = Space.page).padding(top = Space.lg), verticalAlignment = Alignment.CenterVertically) {
                    val sortLabel = stringResource(sort.label)
                    val sortA11y = stringResource(R.string.sort_a11y, sortLabel)
                    Row(
                        Modifier
                            .heightIn(min = 48.dp)
                            .clip(CircleShape)
                            .pressClickable(role = Role.Button) {
                                onOpenPlaylist(null)
                                sort = if (sort == SortOrder.Recent) SortOrder.Name else SortOrder.Recent
                            }
                            .semantics(mergeDescendants = true) { contentDescription = sortA11y },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    ) {
                        Icon(Symbols.SwapVert, null, tint = MyoonColors.TextSecondary, modifier = Modifier.size(18.dp))
                        Text(sortLabel, style = MyoonType.LabelMd, color = MyoonColors.TextSecondary)
                    }
                    Spacer(Modifier.weight(1f))
                    if (openPlaylist != null || filter == CollectionFilter.All || filter == CollectionFilter.Playlists) {
                        IconButton48(if (grid) Symbols.ViewList else Symbols.GridView, stringResource(R.string.view_toggle_a11y), {
                            // As in the design, the toggle also leaves an open playlist.
                            if (openPlaylist != null) onOpenPlaylist(null) else grid = !grid
                        })
                    }
                }
            }

            // The design keeps search, chips and sort above an open playlist; using them leaves it.
            if (openPlaylist != null) {
                playlistDetail(openPlaylist, currentTrackId, actions, onBack = { onOpenPlaylist(null) })
                return@LazyColumn
            }

            val q = query.trim()
            fun Track.matches() = q.isEmpty() || title.contains(q, true) || artist.contains(q, true)
            fun sortTracks(list: List<Track>) = if (sort == SortOrder.Name) list.sortedBy { it.title.lowercase(Locale.ROOT) } else list

            when (shownFilter) {
                CollectionFilter.Device -> deviceSection(
                    access = deviceAccess,
                    songs = deviceSongs,
                    group = deviceGroup,
                    onGroup = { deviceGroup = it },
                    query = q,
                    byName = sort == SortOrder.Name,
                    currentTrackId = currentTrackId,
                    actions = actions,
                )
                CollectionFilter.Account -> accountSection(account, currentTrackId, actions, onAccountRefresh, onOpenAccountPlaylist)
                CollectionFilter.Liked -> songList(
                    key = "liked",
                    tracks = sortTracks(state.liked.filter { it.matches() }),
                    empty = if (state.liked.isEmpty()) EmptyText(R.string.liked_empty_title, R.string.liked_empty_body) else null,
                    query = q,
                    currentTrackId = currentTrackId,
                    actions = actions,
                )
                CollectionFilter.History -> songList(
                    key = "history",
                    tracks = sortTracks(state.recent.filter { it.matches() }),
                    empty = if (state.recent.isEmpty()) EmptyText(R.string.history_empty_title, R.string.history_empty_body) else null,
                    query = q,
                    currentTrackId = currentTrackId,
                    actions = actions,
                )
                CollectionFilter.All, CollectionFilter.Playlists -> {
                    val playlists = state.playlists
                        .filter { q.isEmpty() || it.name.contains(q, true) }
                        .let { if (sort == SortOrder.Name) it.sortedBy { p -> p.name.lowercase(Locale.ROOT) } else it }
                    val cards = buildList {
                        if (shownFilter == CollectionFilter.All) {
                            if (q.isEmpty() || likedLabel.contains(q, true)) add(Card.Liked(state.liked.size))
                            if (state.historyCount > 0 && (q.isEmpty() || historyLabel.contains(q, true))) {
                                add(Card.History(state.recent.firstOrNull()?.artworkUrl, state.lastPlayedAt))
                            }
                        }
                        playlists.forEach { add(Card.OfPlaylist(it)) }
                        // Signed in: the account's playlists too (liked songs stay under their own chip).
                        if (account.signedIn) {
                            (account.playlists as? Load.Ready)?.value.orEmpty()
                                .filter { it.id != AccountCatalog.LIKED && (q.isEmpty() || it.name.contains(q, true)) }
                                .let { if (sort == SortOrder.Name) it.sortedBy { p -> p.name.lowercase(Locale.ROOT) } else it }
                                .forEach { add(Card.OfAccount(it)) }
                        }
                    }
                    val onCard: (Card) -> Unit = { card ->
                        when (card) {
                            is Card.Liked -> onFilter(CollectionFilter.Liked)
                            is Card.History -> onFilter(CollectionFilter.History)
                            is Card.OfPlaylist -> onOpenPlaylist(card.playlist.id)
                            is Card.OfAccount -> {
                                onFilter(CollectionFilter.Account)
                                onOpenAccountPlaylist(card.playlist)
                            }
                        }
                    }
                    when {
                        shownFilter == CollectionFilter.All && state.isEmpty && q.isEmpty() -> item(key = "empty") {
                            StatePanel(
                                Symbols.LibraryMusic,
                                stringResource(R.string.collection_empty_title),
                                stringResource(R.string.collection_empty_body),
                                Modifier.padding(horizontal = Space.page),
                                action = stringResource(R.string.playlist_new) to { creating = true },
                            )
                        }
                        shownFilter == CollectionFilter.Playlists && cards.isEmpty() && q.isEmpty() -> item(key = "empty") {
                            StatePanel(
                                Symbols.PlaylistAdd,
                                stringResource(R.string.playlists_empty_title),
                                stringResource(R.string.playlists_empty_body),
                                Modifier.padding(horizontal = Space.page),
                                action = stringResource(R.string.playlist_new) to { creating = true },
                            )
                        }
                        cards.isEmpty() -> item(key = "nomatch") { NoMatch(q) }
                        grid -> cards.chunked(2).forEachIndexed { r, pair ->
                            item(key = "grid$r:${pair.joinToString { it.key }}") {
                                Row(
                                    Modifier.padding(horizontal = Space.page).padding(top = Space.lg),
                                    horizontalArrangement = Arrangement.spacedBy(Space.lg),
                                ) {
                                    pair.forEach { GridCard(it, Modifier.weight(1f)) { onCard(it) } }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                        else -> itemsIndexed(cards, key = { _, c -> "list:${c.key}" }) { i, card ->
                            Column(Modifier.padding(horizontal = Space.page).padding(top = if (i == 0) Space.lg else 0.dp)) {
                                if (i > 0) RowDivider()
                                ListCard(card) { onCard(card) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (importOpen) {
        ImportLinkDialog(
            working = importing,
            error = importError,
            onDismiss = { importOpen = false },
            onImport = { link ->
                importError = null
                actions.importPlaylist(link) { outcome, message ->
                    if (outcome is com.lumierexx.myoon.data.ImportOutcome.Done) {
                        importOpen = false
                        onFilter(CollectionFilter.All)
                        onOpenPlaylist(outcome.playlistId)
                    } else {
                        importError = message
                    }
                }
            },
        )
    }

    if (creating) {
        PlaylistNameDialog(
            title = stringResource(R.string.playlist_create_title),
            initial = "",
            onDismiss = { creating = false },
            onSave = actions::createPlaylist,
        )
    }
}

private class EmptyText(val title: Int, val body: Int)

private sealed interface Card {
    val key: String

    data class Liked(val count: Int) : Card {
        override val key get() = "liked"
    }

    data class History(val artworkUrl: String?, val lastPlayedAt: Long?) : Card {
        override val key get() = "history"
    }

    data class OfPlaylist(val playlist: Playlist) : Card {
        override val key get() = "p${playlist.id}"
    }

    /** A playlist of the signed-in YouTube Music account (read only), listed after Myōon's own. */
    data class OfAccount(val playlist: AccountPlaylist) : Card {
        override val key get() = "a${playlist.id}"
    }
}

@Composable
private fun CollectionSearchField(field: TextFieldState, modifier: Modifier = Modifier) {
    val a11y = stringResource(R.string.collection_search_a11y)
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .glassControl(CircleShape)
            .padding(horizontal = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        Icon(Symbols.Search, null, tint = MyoonColors.TextSecondary, modifier = Modifier.padding(start = Space.sm).size(20.dp))
        val focus = LocalFocusManager.current
        BasicTextField(
            state = field,
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = MyoonType.BodyMd.copy(color = MyoonColors.TextPrimary),
            cursorBrush = SolidColor(MyoonColors.Primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            onKeyboardAction = { focus.clearFocus() },
            modifier = Modifier
                .weight(1f)
                .padding(vertical = Space.md)
                .semantics { contentDescription = a11y },
            decorator = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (field.text.isEmpty()) Text(stringResource(R.string.collection_search), style = MyoonType.BodyMd, color = MyoonColors.TextSecondary)
                    inner()
                }
            },
        )
        if (field.text.isNotEmpty()) {
            IconButton48(Symbols.Close, stringResource(R.string.collection_search_clear), { field.clearText() }, iconSize = 18.dp)
        }
    }
}

@Composable
private fun NoMatch(q: String) {
    StatePanel(
        Symbols.SearchOff,
        stringResource(R.string.search_empty_title),
        stringResource(R.string.collection_no_match, q),
        Modifier.padding(horizontal = Space.page),
    )
}

private fun LazyListScope.songList(
    key: String,
    tracks: List<Track>,
    empty: EmptyText?,
    query: String,
    currentTrackId: String?,
    actions: CollectionActions,
) {
    when {
        empty != null -> item(key = "$key-empty") {
            StatePanel(
                if (key == "liked") Symbols.Favorite else Symbols.History,
                stringResource(empty.title),
                stringResource(empty.body),
                Modifier.padding(horizontal = Space.page),
                action = stringResource(R.string.home_empty_action) to actions::openSearch,
            )
        }
        tracks.isEmpty() -> item(key = "$key-nomatch") { NoMatch(query) }
        else -> itemsIndexed(tracks, key = { _, t -> "$key:${t.id.value}" }) { i, t ->
            Column(Modifier.padding(horizontal = Space.page).padding(top = if (i == 0) Space.sm else 0.dp)) {
                if (i > 0) RowDivider()
                TrackRow(
                    track = t,
                    onClick = { actions.play(tracks, i, collection = key == "liked") },
                    isCurrent = t.id.value == currentTrackId,
                    menu = trackMenu(t),
                )
            }
        }
    }
}

/** `grid-cols-2 gap-lg` card: square art (`rounded-xl`), title, subtitle. */
@Composable
private fun GridCard(card: Card, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(Radius.xl)
    Column(
        modifier
            .clip(RoundedCornerShape(Radius.sm))
            .pressClickable(pressedScale = PressScale.Wide, role = Role.Button, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        val art = Modifier.fillMaxWidth().aspectRatio(1f)
        when (card) {
            is Card.Liked -> Box(
                art.background(MyoonColors.SurfaceElevated, shape).border(1.dp, MyoonColors.Outline, shape),
                contentAlignment = Alignment.Center,
            ) { Icon(Symbols.FavoriteFilled, null, tint = MyoonColors.Primary, modifier = Modifier.size(40.dp)) }
            is Card.History -> Artwork(card.artworkUrl, art, shape)
            is Card.OfPlaylist -> PlaylistCover(card.playlist.artworks, art, shape)
            is Card.OfAccount -> Artwork(card.playlist.artworkUrl, art, shape)
        }
        OneLine(cardTitle(card), MyoonType.SongTitle, MyoonColors.TextPrimary)
        OneLine(cardSubtitle(card, grid = true), MyoonType.ArtistName, MyoonColors.TextSecondary)
    }
}

/** List row: 52 dp art, title, subtitle, chevron (`min-h-[68px] py-sm`). */
@Composable
private fun ListCard(card: Card, onClick: () -> Unit) {
    val shape = RoundedCornerShape(Radius.default)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .pressClickable(pressedScale = PressScale.Wide, role = Role.Button, onClick = onClick)
            .padding(vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        val art = Modifier.size(52.dp)
        when (card) {
            is Card.Liked -> Box(art.background(MyoonColors.SurfaceElevated, shape), contentAlignment = Alignment.Center) {
                Icon(Symbols.FavoriteFilled, null, tint = MyoonColors.Primary, modifier = Modifier.size(22.dp))
            }
            is Card.History -> Artwork(card.artworkUrl, art, shape)
            is Card.OfPlaylist -> PlaylistCover(card.playlist.artworks, art, shape)
            is Card.OfAccount -> Artwork(card.playlist.artworkUrl, art, shape)
        }
        Column(Modifier.weight(1f)) {
            OneLine(cardTitle(card), MyoonType.SongTitle, MyoonColors.TextPrimary)
            OneLine(cardSubtitle(card, grid = false), MyoonType.ArtistName, MyoonColors.TextSecondary)
        }
        Icon(Symbols.ChevronRight, null, tint = MyoonColors.TextSecondary, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun cardTitle(card: Card): String = when (card) {
    is Card.Liked -> stringResource(R.string.liked_songs)
    is Card.History -> stringResource(R.string.play_history)
    is Card.OfPlaylist -> card.playlist.name
    is Card.OfAccount -> card.playlist.name
}

@Composable
private fun cardSubtitle(card: Card, grid: Boolean): String = when (card) {
    is Card.Liked -> if (grid) songCount(card.count) else stringResource(R.string.kind_playlist, songCount(card.count))
    is Card.History -> lastPlayedText(card.lastPlayedAt)
    is Card.OfPlaylist -> stringResource(R.string.kind_playlist, songCount(card.playlist.trackCount))
    is Card.OfAccount -> card.playlist.subtitle ?: stringResource(R.string.account_filter)
}

@Composable
private fun lastPlayedText(at: Long?): String {
    if (at == null) return ""
    val zone = ZoneId.systemDefault()
    val date = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
    return if (date == LocalDate.now(zone)) {
        stringResource(R.string.history_last_today)
    } else {
        stringResource(R.string.history_last_on, date.format(DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("id"))))
    }
}

// ---------------------------------------------------------------- playlist detail

private fun LazyListScope.playlistDetail(
    playlist: Playlist,
    currentTrackId: String?,
    actions: CollectionActions,
    onBack: () -> Unit,
) {
    item(key = "detail-header") {
        var renaming by rememberSaveable { mutableStateOf(false) }
        var deleting by rememberSaveable { mutableStateOf(false) }
        Column(Modifier.padding(horizontal = Space.page).padding(top = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
            Row(
                Modifier
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .pressClickable(role = Role.Button, onClick = onBack),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                Icon(Symbols.ArrowBack, null, tint = MyoonColors.TextSecondary, modifier = Modifier.size(20.dp))
                Text(stringResource(R.string.back_to_collection), style = MyoonType.LabelMd, color = MyoonColors.TextSecondary)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
                PlaylistCover(playlist.artworks, Modifier.size(96.dp), RoundedCornerShape(Radius.md))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    SectionHeading(playlist.name)
                    val sub = if (playlist.trackCount == 0) {
                        songCount(0)
                    } else {
                        stringResource(R.string.track_subtitle, songCount(playlist.trackCount), totalDuration(playlist.totalMs))
                    }
                    Text(sub, style = MyoonType.ArtistName, color = MyoonColors.TextSecondary)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                val tracks by remember(playlist.id) { actions.playlistTracks(playlist.id) }.collectAsState(emptyList())
                if (tracks.isNotEmpty()) {
                    PillButton(
                        stringResource(R.string.playlist_play),
                        { actions.play(tracks, 0, fromPlaylist = playlist.id) },
                        style = PillStyle.Primary,
                        icon = Symbols.PlayArrowFilled,
                        horizontalPadding = Space.lg,
                    )
                }
                Spacer(Modifier.weight(1f))
                var menu by remember { mutableStateOf(false) }
                Box {
                    IconButton48(Symbols.MoreVert, stringResource(R.string.playlist_options, playlist.name), { menu = true })
                    MyoonMenu(
                        menu,
                        { menu = false },
                        listOf(
                            stringResource(R.string.playlist_rename) to { renaming = true },
                            stringResource(R.string.playlist_delete) to { deleting = true },
                        ),
                    )
                }
            }
        }
        if (renaming) {
            PlaylistNameDialog(
                title = stringResource(R.string.playlist_rename_title),
                initial = playlist.name,
                onDismiss = { renaming = false },
                onSave = { actions.renamePlaylist(playlist.id, it) },
            )
        }
        if (deleting) {
            ConfirmDialog(
                title = stringResource(R.string.playlist_delete_title),
                body = stringResource(R.string.playlist_delete_body, playlist.name),
                confirm = stringResource(R.string.action_delete),
                onConfirm = {
                    actions.deletePlaylist(playlist.id)
                    onBack()
                },
                onDismiss = { deleting = false },
            )
        }
    }
    item(key = "detail-tracks-${playlist.id}") {
        val tracks by remember(playlist.id) { actions.playlistTracks(playlist.id) }.collectAsState(null)
        val list = tracks ?: return@item
        Column(Modifier.padding(horizontal = Space.page).padding(top = Space.sm)) {
            if (list.isEmpty()) {
                StatePanel(
                    Symbols.QueueMusic,
                    stringResource(R.string.playlist_empty_title),
                    stringResource(R.string.playlist_empty_body),
                    action = stringResource(R.string.home_empty_action) to actions::openSearch,
                )
            }
            list.forEachIndexed { i, t ->
                if (i > 0) RowDivider()
                val extra = buildList {
                    if (i > 0) add(stringResource(R.string.playlist_move_up) to { actions.movePlaylistTrack(playlist.id, i, i - 1) })
                    if (i < list.lastIndex) add(stringResource(R.string.playlist_move_down) to { actions.movePlaylistTrack(playlist.id, i, i + 1) })
                    add(stringResource(R.string.playlist_remove_track) to { actions.removeFromPlaylist(playlist.id, t) })
                }
                TrackRow(
                    track = t,
                    onClick = { actions.play(list, i, fromPlaylist = playlist.id) },
                    isCurrent = t.id.value == currentTrackId,
                    menu = trackMenu(t, extra),
                    artShape = RoundedCornerShape(Radius.sm),
                    showDuration = true,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- YouTube Music account (read only)

private fun LazyListScope.accountSection(
    account: AccountUi,
    currentTrackId: String?,
    actions: CollectionActions,
    onRefresh: () -> Unit,
    onOpen: (AccountPlaylist?) -> Unit,
) {
    val open = account.open
    if (open != null) {
        val (playlist, load) = open
        item(key = "acc-detail-header") {
            Column(Modifier.padding(horizontal = Space.page).padding(top = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
                Row(
                    Modifier.heightIn(min = 48.dp).clip(CircleShape).pressClickable(role = Role.Button) { onOpen(null) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    Icon(Symbols.ArrowBack, null, tint = MyoonColors.TextSecondary, modifier = Modifier.size(20.dp))
                    Text(stringResource(R.string.back_to_collection), style = MyoonType.LabelMd, color = MyoonColors.TextSecondary)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
                    AccountArt(playlist, Modifier.size(96.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                        SectionHeading(accountTitle(playlist))
                        Text(stringResource(R.string.account_filter), style = MyoonType.ArtistName, color = MyoonColors.TextSecondary)
                    }
                }
                val tracks = (load as? Load.Ready)?.value.orEmpty()
                if (tracks.isNotEmpty()) {
                    PillButton(
                        stringResource(R.string.playlist_play),
                        { actions.play(tracks, 0, collection = true) },
                        style = PillStyle.Primary,
                        icon = Symbols.PlayArrowFilled,
                        horizontalPadding = Space.lg,
                    )
                }
            }
        }
        when (load) {
            Load.Loading -> item(key = "acc-detail-loading") { AccountLoading() }
            is Load.Failed -> item(key = "acc-detail-failed") { AccountFailed { onOpen(playlist) } }
            is Load.Ready -> if (load.value.isEmpty()) {
                item(key = "acc-detail-empty") { AccountNote(R.string.account_playlist_empty) }
            } else {
                itemsIndexed(load.value, key = { _, t -> "acc-t:${t.id.value}" }) { i, t ->
                    Column(Modifier.padding(horizontal = Space.page).padding(top = if (i == 0) Space.sm else 0.dp)) {
                        if (i > 0) RowDivider()
                        TrackRow(
                            track = t,
                            onClick = { actions.play(load.value, i, collection = true) },
                            isCurrent = t.id.value == currentTrackId,
                            menu = trackMenu(t),
                            showDuration = true,
                        )
                    }
                }
            }
        }
        return
    }
    when (val lists = account.playlists) {
        null, Load.Loading -> item(key = "acc-loading") { AccountLoading() }
        is Load.Failed -> item(key = "acc-failed") { AccountFailed(onRefresh) }
        is Load.Ready -> {
            val cards = listOf(AccountPlaylist(AccountCatalog.LIKED, "")) + lists.value.filter { it.id != AccountCatalog.LIKED }
            itemsIndexed(cards, key = { _, p -> "acc-p:${p.id}" }) { i, p ->
                Column(Modifier.padding(horizontal = Space.page).padding(top = if (i == 0) Space.lg else 0.dp)) {
                    if (i > 0) RowDivider()
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 68.dp)
                            .pressClickable(pressedScale = PressScale.Wide, role = Role.Button) { onOpen(p) }
                            .padding(vertical = Space.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.md),
                    ) {
                        AccountArt(p, Modifier.size(52.dp))
                        Column(Modifier.weight(1f)) {
                            OneLine(accountTitle(p), MyoonType.SongTitle, MyoonColors.TextPrimary)
                            OneLine(p.subtitle ?: stringResource(R.string.account_filter), MyoonType.ArtistName, MyoonColors.TextSecondary)
                        }
                        Icon(Symbols.ChevronRight, null, tint = MyoonColors.TextSecondary, modifier = Modifier.size(20.dp))
                    }
                }
            }
            if (lists.value.none { it.id != AccountCatalog.LIKED }) item(key = "acc-empty") { AccountNote(R.string.account_empty) }
        }
    }
}

@Composable
private fun accountTitle(p: AccountPlaylist): String =
    if (p.id == AccountCatalog.LIKED) stringResource(R.string.account_liked) else p.name

@Composable
private fun AccountArt(p: AccountPlaylist, modifier: Modifier) {
    val shape = RoundedCornerShape(Radius.default)
    if (p.id == AccountCatalog.LIKED || p.artworkUrl == null) {
        Box(modifier.background(MyoonColors.SurfaceElevated, shape), contentAlignment = Alignment.Center) {
            Icon(if (p.id == AccountCatalog.LIKED) Symbols.FavoriteFilled else Symbols.QueueMusic, null, tint = MyoonColors.Primary, modifier = Modifier.size(22.dp))
        }
    } else {
        Artwork(p.artworkUrl, modifier, shape)
    }
}

@Composable
private fun AccountLoading() {
    Box(Modifier.fillMaxWidth().padding(Space.xl), contentAlignment = Alignment.Center) {
        androidx.compose.material3.CircularProgressIndicator(color = MyoonColors.Primary)
    }
}

@Composable
private fun AccountFailed(onRetry: () -> Unit) {
    StatePanel(
        Symbols.Error,
        stringResource(R.string.account_load_failed),
        stringResource(R.string.account_failed_network),
        Modifier.padding(horizontal = Space.page).padding(top = Space.lg),
        action = stringResource(R.string.account_retry) to onRetry,
    )
}

@Composable
private fun AccountNote(text: Int) {
    Text(
        stringResource(text),
        style = MyoonType.BodyMd,
        color = MyoonColors.TextSecondary,
        modifier = Modifier.padding(horizontal = Space.page).padding(top = Space.lg),
    )
}
