// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.provider.AccountPlaylist
import com.lumierexx.myoon.data.Playlist
import com.lumierexx.myoon.ui.account.Load
import com.lumierexx.myoon.ui.browse.PageFrame
import com.lumierexx.myoon.ui.browse.PageTop
import com.lumierexx.myoon.ui.components.IconButton48
import com.lumierexx.myoon.ui.components.MyoonMenu
import com.lumierexx.myoon.ui.components.PillButton
import com.lumierexx.myoon.ui.components.PillStyle
import com.lumierexx.myoon.ui.components.StatePanel
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.components.TrackRow
import com.lumierexx.myoon.ui.components.androidxHeading
import com.lumierexx.myoon.ui.components.screenOver
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Radius
import com.lumierexx.myoon.ui.theme.Space

/** A playlist of this phone: its songs in order, to play, sort by hand, rename or delete. */
@Composable
internal fun PlaylistPage(playlist: Playlist, currentTrackId: String?, actions: CollectionActions, bottomPadding: Dp, onBack: () -> Unit) {
    var renaming by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val tracks by remember(playlist.id) { actions.playlistTracks(playlist.id) }.collectAsState(null)
    val list = tracks.orEmpty()
    PageFrame(playlist.artworks.firstOrNull(), bottomPadding, Modifier.screenOver(playlist.name)) {
        item(key = "top") {
            PageTop(onBack) {
                Heading(
                    playlist.name,
                    if (playlist.trackCount == 0) songCount(0) else stringResource(R.string.track_subtitle, songCount(playlist.trackCount), totalDuration(playlist.totalMs)),
                ) { PlaylistCover(playlist.artworks, Modifier.size(COVER), RoundedCornerShape(Radius.cover)) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (playlist.trackCount > 0) PlayAll { if (list.isNotEmpty()) actions.play(list, 0, fromPlaylist = playlist.id) }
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
        }
        if (tracks?.isEmpty() == true) {
            item(key = "empty") {
                StatePanel(
                    Symbols.QueueMusic,
                    stringResource(R.string.playlist_empty_title),
                    stringResource(R.string.playlist_empty_body),
                    Modifier.padding(horizontal = Space.page),
                    action = stringResource(R.string.home_empty_action) to actions::openSearch,
                )
            }
        }
        songs(list, currentTrackId, { actions.play(list, it, fromPlaylist = playlist.id) }) { i, t ->
            buildList {
                if (i > 0) add(stringResource(R.string.action_move_up) to { actions.movePlaylistTrack(playlist.id, i, i - 1) })
                if (i < list.lastIndex) add(stringResource(R.string.action_move_down) to { actions.movePlaylistTrack(playlist.id, i, i + 1) })
                add(stringResource(R.string.playlist_remove_track) to { actions.removeFromPlaylist(playlist.id, t) })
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

/** A playlist of the signed-in account, to play only. */
@Composable
internal fun AccountPlaylistPage(
    playlist: AccountPlaylist,
    load: Load<List<Track>>,
    currentTrackId: String?,
    actions: CollectionActions,
    bottomPadding: Dp,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    val list = (load as? Load.Ready)?.value.orEmpty()
    val name = accountTitle(playlist)
    PageFrame(playlist.artworkUrl ?: list.firstOrNull()?.artworkUrl, bottomPadding, Modifier.screenOver(name)) {
        item(key = "top") {
            PageTop(onBack) {
                Heading(name, stringResource(R.string.account_filter)) { AccountArt(playlist, Modifier.size(COVER)) }
                if (list.isNotEmpty()) PlayAll { actions.play(list, 0, collection = true) }
            }
        }
        when (load) {
            Load.Loading -> item(key = "loading") { AccountLoading() }
            is Load.Failed -> item(key = "failed") { AccountFailed(load.problem, onRetry) }
            is Load.Ready -> if (list.isEmpty()) item(key = "empty") { AccountNote(R.string.account_playlist_empty) }
        }
        songs(list, currentTrackId, { actions.play(list, it, collection = true) })
    }
}

@Composable
private fun Heading(name: String, about: String, cover: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
        cover()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Text(name, style = MyoonType.PageHeading, color = MyoonColors.TextPrimary, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.androidxHeading())
            Text(about, style = MyoonType.ArtistName, color = MyoonColors.TextSecondary)
        }
    }
}

@Composable
private fun PlayAll(onClick: () -> Unit) =
    PillButton(stringResource(R.string.playlist_play), onClick, style = PillStyle.Primary, icon = Symbols.PlayArrowFilled, horizontalPadding = Space.lg)

private fun LazyListScope.songs(
    list: List<Track>,
    currentTrackId: String?,
    onPlay: (Int) -> Unit,
    more: @Composable (Int, Track) -> List<Pair<String, () -> Unit>> = { _, _ -> emptyList() },
) = itemsIndexed(list, key = { _, t -> "song:${t.id.value}" }) { i, t ->
    Column(Modifier.fillMaxWidth().padding(horizontal = Space.page).padding(top = if (i == 0) Space.sm else 0.dp)) {
        TrackRow(track = t, onClick = { onPlay(i) }, isCurrent = t.id.value == currentTrackId, menu = trackMenu(t, more(i, t)), showDuration = true)
    }
}

private val COVER = 96.dp
