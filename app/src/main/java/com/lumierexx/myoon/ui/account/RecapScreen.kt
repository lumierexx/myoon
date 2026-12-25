// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.account

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.provider.AccountPlaylist
import com.lumierexx.myoon.ui.components.Artwork
import com.lumierexx.myoon.ui.components.IconButton48
import com.lumierexx.myoon.ui.components.PillButton
import com.lumierexx.myoon.ui.components.PillStyle
import com.lumierexx.myoon.ui.components.RowDivider
import com.lumierexx.myoon.ui.components.SectionHeading
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.components.TrackRow
import com.lumierexx.myoon.ui.components.androidxHeading
import com.lumierexx.myoon.ui.library.trackMenu
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Radius
import com.lumierexx.myoon.ui.theme.Space

/** The full yearly Recap lives on YouTube Music's own page; Myōon only links to it. */
const val RECAP_URL = "https://music.youtube.com/recap"
private const val MUSIC_APP = "com.google.android.apps.youtube.music"

/** Opens the Recap page in the YouTube Music app when installed, else in the browser. Never in Myōon's WebView. */
fun openFullRecap(context: Context) {
    val view = Intent(Intent.ACTION_VIEW, Uri.parse(RECAP_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(Intent(view).setPackage(MUSIC_APP))
    } catch (e: ActivityNotFoundException) {
        runCatching { context.startActivity(view) }
    }
}

/**
 * "Recap YouTube Music": the songs of the account's Recap playlist, playable like any
 * playlist, and a button to the full Recap. Read only. If the songs cannot be read the
 * page hands over to the full Recap at once.
 */
@Composable
fun RecapScreen(
    playlist: AccountPlaylist,
    load: Load<List<Track>>?,
    currentTrackId: String?,
    onPlay: (List<Track>, Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    bottomPadding: androidx.compose.ui.unit.Dp = Space.xl,
) {
    val context = LocalContext.current
    LaunchedEffect(load) {
        if (load is Load.Failed || (load is Load.Ready && load.value.isEmpty())) {
            openFullRecap(context)
            onClose()
        }
    }
    val tracks = (load as? Load.Ready)?.value.orEmpty()
    LazyColumn(
        modifier.fillMaxSize().background(MyoonColors.Surface).statusBarsPadding(),
        contentPadding = PaddingValues(bottom = bottomPadding),
    ) {
        item(key = "top") {
            Column(Modifier.padding(horizontal = Space.page).padding(top = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    IconButton48(Symbols.ArrowBack, stringResource(R.string.action_back), onClose, iconSize = 24.dp)
                    Text(
                        stringResource(R.string.home_recap_title),
                        style = MyoonType.SectionHeading,
                        color = MyoonColors.TextPrimary,
                        modifier = Modifier.androidxHeading(),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
                    Artwork(playlist.artworkUrl, Modifier.size(96.dp), RoundedCornerShape(Radius.default))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                        SectionHeading(playlist.name)
                        Text(stringResource(R.string.account_filter), style = MyoonType.ArtistName, color = MyoonColors.TextSecondary)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    if (tracks.isNotEmpty()) {
                        PillButton(
                            stringResource(R.string.playlist_play),
                            { onPlay(tracks, 0) },
                            style = PillStyle.Primary,
                            icon = Symbols.PlayArrowFilled,
                            horizontalPadding = Space.lg,
                        )
                    }
                    PillButton(
                        stringResource(R.string.recap_full),
                        { openFullRecap(context) },
                        style = PillStyle.Elevated,
                        horizontalPadding = Space.lg,
                    )
                }
            }
        }
        if (load == null || load is Load.Loading) {
            item(key = "loading") {
                Text(
                    stringResource(R.string.recap_loading),
                    style = MyoonType.ArtistName,
                    color = MyoonColors.TextSecondary,
                    modifier = Modifier.padding(horizontal = Space.page).padding(top = Space.xl),
                )
            }
        }
        itemsIndexed(tracks, key = { _, t -> "recap:${t.id.value}" }) { i, t ->
            Column(Modifier.padding(horizontal = Space.page).padding(top = if (i == 0) Space.lg else 0.dp)) {
                if (i > 0) RowDivider()
                TrackRow(
                    track = t,
                    onClick = { onPlay(tracks, i) },
                    isCurrent = t.id.value == currentTrackId,
                    menu = trackMenu(t),
                    showDuration = t.durationMs != null,
                )
            }
        }
        item(key = "bottom") { Column(Modifier.navigationBarsPadding()) {} }
    }
}
