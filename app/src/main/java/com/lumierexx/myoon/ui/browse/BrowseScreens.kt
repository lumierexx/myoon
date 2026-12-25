// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.core.model.CatalogArtist
import com.lumierexx.myoon.core.model.CatalogCollection
import com.lumierexx.myoon.core.model.CatalogItem
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.ui.components.Artwork
import com.lumierexx.myoon.ui.components.IconButton48
import com.lumierexx.myoon.ui.components.OneLine
import com.lumierexx.myoon.ui.components.PillButton
import com.lumierexx.myoon.ui.components.PillStyle
import com.lumierexx.myoon.ui.components.PressScale
import com.lumierexx.myoon.ui.components.RowDivider
import com.lumierexx.myoon.ui.components.SectionHeading
import com.lumierexx.myoon.ui.components.StatePanel
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.components.TrackRow
import com.lumierexx.myoon.ui.components.androidxHeading
import com.lumierexx.myoon.ui.components.failureText
import com.lumierexx.myoon.ui.components.formatDuration
import com.lumierexx.myoon.ui.components.pressClickable
import com.lumierexx.myoon.ui.components.rememberCoverAccent
import com.lumierexx.myoon.ui.library.trackMenu
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Radius
import com.lumierexx.myoon.ui.theme.Space

/** Callbacks of the artist, album and playlist pages. */
class BrowseActions(
    /** [collection]: the songs belong together (album, playlist), like a local playlist. */
    val play: (tracks: List<Track>, index: Int, collection: Boolean) -> Unit,
    val open: (CatalogItem) -> Unit,
    val save: (name: String, tracks: List<Track>) -> Unit,
    val retry: (BrowsePage) -> Unit,
    val back: () -> Unit,
)

@Composable
fun BrowseScreen(page: BrowsePage, currentTrackId: String?, actions: BrowseActions, bottomPadding: Dp, modifier: Modifier = Modifier) {
    when (val item = page.item) {
        is CatalogArtist -> ArtistScreen(page, item, currentTrackId, actions, bottomPadding, modifier)
        is CatalogCollection -> AlbumScreen(page, item, currentTrackId, actions, bottomPadding, modifier)
    }
}

/** Artist: popular songs (five at first), then albums and singles. */
@Composable
private fun ArtistScreen(page: BrowsePage, artist: CatalogArtist, currentTrackId: String?, actions: BrowseActions, bottomPadding: Dp, modifier: Modifier) {
    val tracks = (page.songs as? PageSongs.Ready)?.tracks.orEmpty()
    var all by rememberSaveable { mutableStateOf(false) }
    PageFrame(artist.artworkUrl ?: tracks.firstOrNull()?.artworkUrl, bottomPadding, modifier) {
        item(key = "top") {
            Header(actions.back) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
                    Artwork(artist.artworkUrl ?: tracks.firstOrNull()?.artworkUrl, Modifier.size(96.dp), CircleShape)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                        SectionHeading(artist.name)
                        Text(stringResource(R.string.artist_label), style = MyoonType.ArtistName, color = MyoonColors.TextSecondary)
                    }
                }
                PlayButtons(tracks, collection = false, actions)
            }
        }
        if (tracks.isEmpty()) {
            songsState(page, actions, R.string.artist_loading, R.string.artist_empty_title, R.string.artist_empty_body)
        } else {
            item(key = "heading") { SmallHeading(stringResource(R.string.artist_popular)) }
            val shown = if (all) tracks else tracks.take(FIRST_SONGS)
            songRows(shown, currentTrackId, numbered = false) { i -> actions.play(tracks, i, false) }
            if (shown.size < tracks.size) {
                item(key = "more") {
                    PillButton(
                        stringResource(R.string.artist_more),
                        { all = true },
                        modifier = Modifier.padding(horizontal = Space.page).padding(top = Space.sm),
                        horizontalPadding = Space.lg,
                    )
                }
            }
        }
        if (page.albums.isNotEmpty()) {
            item(key = "albums") {
                Column {
                    SmallHeading(stringResource(R.string.artist_albums))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = Space.page),
                        horizontalArrangement = Arrangement.spacedBy(Space.md),
                        modifier = Modifier.padding(top = Space.md),
                    ) {
                        items(page.albums, key = { it.id }) { album ->
                            Column(
                                Modifier
                                    .width(132.dp)
                                    .clip(RoundedCornerShape(Radius.sm))
                                    .pressClickable(role = Role.Button) { actions.open(album) },
                                verticalArrangement = Arrangement.spacedBy(Space.sm),
                            ) {
                                Artwork(album.artworkUrl, Modifier.size(132.dp), RoundedCornerShape(Radius.xl))
                                Text(album.name, style = MyoonType.SongTitle, color = MyoonColors.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Album or playlist: large cover over its own colour, the songs, and saving them as a local playlist. */
@Composable
private fun AlbumScreen(page: BrowsePage, item: CatalogCollection, currentTrackId: String?, actions: BrowseActions, bottomPadding: Dp, modifier: Modifier) {
    val tracks = (page.songs as? PageSongs.Ready)?.tracks.orEmpty()
    PageFrame(item.artworkUrl, bottomPadding, modifier) {
        item(key = "top") {
            Header(actions.back) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.lg)) {
                    Artwork(item.artworkUrl, Modifier.size(208.dp), RoundedCornerShape(Radius.x2l))
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                        Text(
                            // From a link the name arrives with the songs.
                            item.name.ifBlank { stringResource(if (item.isAlbum) R.string.browse_album else R.string.browse_playlist) },
                            style = MyoonType.SectionHeading,
                            color = MyoonColors.TextPrimary,
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.androidxHeading(),
                        )
                        Text(
                            subtitle(item),
                            style = MyoonType.BodyMd,
                            color = MyoonColors.TextSecondary,
                            textAlign = TextAlign.Center,
                            // An album's artist opens the artist page; a playlist's maker has none.
                            modifier = if (item.isAlbum && item.owner.isNotBlank()) {
                                Modifier.pressClickable(pressedScale = PressScale.Wide, role = Role.Button) { actions.open(CatalogArtist(item.owner, null)) }
                            } else {
                                Modifier
                            },
                        )
                        if (tracks.isNotEmpty()) {
                            Text(
                                stringResource(R.string.browse_count, tracks.size, formatDuration(tracks.sumOf { it.durationMs ?: 0L })),
                                style = MyoonType.MetaSmTabular,
                                color = MyoonColors.TextSecondary,
                            )
                        }
                    }
                }
                PlayButtons(tracks, collection = true, actions, Modifier.align(Alignment.CenterHorizontally)) { actions.save(item.name, tracks) }
            }
        }
        if (tracks.isEmpty()) {
            songsState(page, actions, R.string.browse_loading, R.string.browse_empty_title, R.string.browse_empty_body)
        } else {
            songRows(tracks, currentTrackId, numbered = item.isAlbum) { i -> actions.play(tracks, i, true) }
        }
    }
}

/** Black page with the cover's colour falling from the top edge. */
@Composable
private fun PageFrame(artworkUrl: String?, bottomPadding: Dp, modifier: Modifier, content: LazyListScope.() -> Unit) {
    val accent = rememberCoverAccent(artworkUrl)
    Box(
        modifier
            .fillMaxSize()
            .background(MyoonColors.Surface)
            .drawBehind {
                val h = 420.dp.toPx()
                drawRect(Brush.verticalGradient(listOf(accent.copy(alpha = 0.26f), accent.copy(alpha = 0f)), endY = h))
            },
    ) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = bottomPadding), content = content)
    }
}

@Composable
private fun Header(onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.padding(horizontal = Space.page).padding(top = Space.lg, bottom = Space.sm), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
        IconButton48(Symbols.ArrowBack, stringResource(R.string.action_back), onBack, iconSize = 24.dp)
        content()
    }
}

@Composable
private fun PlayButtons(tracks: List<Track>, collection: Boolean, actions: BrowseActions, modifier: Modifier = Modifier, onSave: (() -> Unit)? = null) {
    if (tracks.isEmpty()) return
    // Scrolls sideways with large text instead of breaking the labels.
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        PillButton(
            stringResource(R.string.artist_play_all),
            { actions.play(tracks, 0, collection) },
            style = PillStyle.Primary,
            icon = Symbols.PlayArrowFilled,
            horizontalPadding = Space.lg,
        )
        PillButton(stringResource(R.string.artist_shuffle), { actions.play(tracks.shuffled(), 0, collection) }, icon = Symbols.Shuffle, horizontalPadding = Space.lg)
        if (onSave != null) {
            val label = stringResource(R.string.browse_save_a11y)
            PillButton(
                stringResource(R.string.browse_save),
                onSave,
                modifier = Modifier.semantics { contentDescription = label },
                icon = Symbols.PlaylistAdd,
                horizontalPadding = Space.lg,
            )
        }
    }
}

@Composable
private fun SmallHeading(text: String) = Text(
    text,
    style = MyoonType.LabelMd,
    color = MyoonColors.TextSecondary,
    modifier = Modifier.padding(horizontal = Space.page).padding(top = Space.xl).androidxHeading(),
)

private fun LazyListScope.songRows(tracks: List<Track>, currentTrackId: String?, numbered: Boolean, onPlay: (Int) -> Unit) {
    itemsIndexed(tracks, key = { _, t -> "song:${t.id.value}" }) { i, t ->
        Column(Modifier.fillMaxWidth().padding(horizontal = Space.page).padding(top = if (i == 0) Space.sm else 0.dp)) {
            if (i > 0) RowDivider()
            TrackRow(
                track = t,
                onClick = { onPlay(i) },
                isCurrent = t.id.value == currentTrackId,
                menu = trackMenu(t),
                showDuration = t.durationMs != null,
                number = if (numbered) i + 1 else null,
            )
        }
    }
}

private fun LazyListScope.songsState(page: BrowsePage, actions: BrowseActions, loading: Int, emptyTitle: Int, emptyBody: Int) {
    item(key = "state") {
        when (val s = page.songs) {
            is PageSongs.Failed -> {
                val text = failureText(s.reason, forSearch = true)
                StatePanel(
                    text.icon,
                    stringResource(text.title),
                    stringResource(text.body),
                    Modifier.padding(horizontal = Space.page),
                    iconTint = MyoonColors.Error,
                    action = stringResource(R.string.action_retry) to { actions.retry(page) },
                )
            }
            PageSongs.Empty -> StatePanel(Symbols.MusicNote, stringResource(emptyTitle), stringResource(emptyBody), Modifier.padding(horizontal = Space.page))
            else -> Text(
                stringResource(loading),
                style = MyoonType.ArtistName,
                color = MyoonColors.TextSecondary,
                modifier = Modifier.padding(horizontal = Space.page).padding(top = Space.xl),
            )
        }
    }
}

@Composable
private fun subtitle(item: CatalogCollection): String {
    val kind = stringResource(if (item.isAlbum) R.string.browse_album else R.string.browse_playlist)
    return if (item.owner.isBlank()) kind else stringResource(R.string.browse_by, kind, item.owner)
}

/** Cari: albums, artists or playlists, each opening its page. */
fun LazyListScope.catalogItems(items: List<CatalogItem>, onOpen: (CatalogItem) -> Unit) {
    itemsIndexed(items, key = { _, item -> BrowsePage.keyOf(item) }) { i, item ->
        Column(Modifier.padding(horizontal = Space.page)) {
            if (i > 0) RowDivider()
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 72.dp)
                    .clip(RoundedCornerShape(Radius.sm))
                    .pressClickable(pressedScale = PressScale.Wide, role = Role.Button) { onOpen(item) }
                    .padding(vertical = Space.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                Artwork(item.artworkUrl, Modifier.size(56.dp), if (item is CatalogArtist) CircleShape else RoundedCornerShape(Radius.default))
                Column(Modifier.weight(1f)) {
                    OneLine(item.name, MyoonType.SongTitle, MyoonColors.TextPrimary)
                    OneLine(if (item is CatalogCollection) subtitle(item) else stringResource(R.string.artist_label), MyoonType.ArtistName, MyoonColors.TextSecondary)
                }
                Icon(Symbols.ChevronRight, null, tint = MyoonColors.TextSecondary, modifier = Modifier.size(20.dp))
            }
        }
    }
}

private const val FIRST_SONGS = 5
