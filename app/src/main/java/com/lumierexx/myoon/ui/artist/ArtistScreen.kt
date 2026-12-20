// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.artist

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.ui.components.Artwork
import com.lumierexx.myoon.ui.components.IconButton48
import com.lumierexx.myoon.ui.components.PillButton
import com.lumierexx.myoon.ui.components.PillStyle
import com.lumierexx.myoon.ui.components.RowDivider
import com.lumierexx.myoon.ui.components.SectionHeading
import com.lumierexx.myoon.ui.components.StatePanel
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.components.TrackRow
import com.lumierexx.myoon.ui.components.failureText
import com.lumierexx.myoon.ui.library.trackMenu
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Space

/** Artist page: popular songs from the catalog (no login), Putar semua and Acak. */
@Composable
fun ArtistScreen(
    ui: ArtistUi,
    currentTrackId: String?,
    onPlay: (List<Track>, Int) -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val name = ui.name.orEmpty()
    val tracks = (ui.content as? ArtistContent.Songs)?.tracks.orEmpty()
    LazyColumn(
        modifier.fillMaxSize().background(MyoonColors.Surface).statusBarsPadding(),
        contentPadding = PaddingValues(bottom = Space.xl),
    ) {
        item(key = "top") {
            Column(Modifier.padding(horizontal = Space.page).padding(top = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
                IconButton48(Symbols.ArrowBack, stringResource(R.string.action_back), onClose, iconSize = 24.dp)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
                    Artwork(tracks.firstOrNull()?.artworkUrl, Modifier.size(96.dp), CircleShape)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                        SectionHeading(name)
                        Text(stringResource(R.string.artist_label), style = MyoonType.ArtistName, color = MyoonColors.TextSecondary)
                    }
                }
                if (tracks.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        PillButton(
                            stringResource(R.string.artist_play_all),
                            { onPlay(tracks, 0) },
                            style = PillStyle.Primary,
                            icon = Symbols.PlayArrowFilled,
                            horizontalPadding = Space.lg,
                        )
                        PillButton(
                            stringResource(R.string.artist_shuffle),
                            { onPlay(tracks.shuffled(), 0) },
                            style = PillStyle.Elevated,
                            icon = Symbols.Shuffle,
                            horizontalPadding = Space.lg,
                        )
                    }
                }
            }
        }
        when (val c = ui.content) {
            ArtistContent.Loading -> item(key = "loading") {
                Text(
                    stringResource(R.string.artist_loading),
                    style = MyoonType.ArtistName,
                    color = MyoonColors.TextSecondary,
                    modifier = Modifier.padding(horizontal = Space.page).padding(top = Space.xl),
                )
            }
            ArtistContent.Empty -> item(key = "empty") {
                StatePanel(Symbols.MusicNote, stringResource(R.string.artist_empty_title), stringResource(R.string.artist_empty_body), Modifier.padding(horizontal = Space.page))
            }
            is ArtistContent.Failed -> item(key = "failed") {
                val text = failureText(c.reason, forSearch = true)
                StatePanel(
                    text.icon,
                    stringResource(text.title),
                    stringResource(text.body),
                    Modifier.padding(horizontal = Space.page),
                    iconTint = MyoonColors.Error,
                    action = stringResource(R.string.action_retry) to onRetry,
                )
            }
            is ArtistContent.Songs -> {
                item(key = "heading") {
                    Text(
                        stringResource(R.string.artist_popular),
                        style = MyoonType.LabelMd,
                        color = MyoonColors.TextSecondary,
                        modifier = Modifier.padding(horizontal = Space.page).padding(top = Space.xl),
                    )
                }
                itemsIndexed(c.tracks, key = { _, t -> "artist:${t.id.value}" }) { i, t ->
                    Column(Modifier.fillMaxWidth().padding(horizontal = Space.page).padding(top = if (i == 0) Space.sm else 0.dp)) {
                        if (i > 0) RowDivider()
                        TrackRow(
                            track = t,
                            onClick = { onPlay(c.tracks, i) },
                            isCurrent = t.id.value == currentTrackId,
                            menu = trackMenu(t),
                            showDuration = t.durationMs != null,
                        )
                    }
                }
            }
        }
        item(key = "bottom") { Spacer(Modifier.navigationBarsPadding().height(Space.sm)) }
    }
}
