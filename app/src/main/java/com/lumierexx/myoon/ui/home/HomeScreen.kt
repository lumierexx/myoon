// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.ui.components.MyoonIconButton
import com.lumierexx.myoon.ui.components.MyoonIcons
import com.lumierexx.myoon.ui.components.SectionTitle
import com.lumierexx.myoon.ui.components.TrackRow
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType

/**
 * Beranda. Stage 2B shows the logo, the account button and, temporarily, the
 * bundled test audio. Auto-DJ card, "Terakhir diputar" and "Mirip …" arrive
 * with the stages that make them work.
 */
@Composable
fun HomeScreen(
    tracks: List<Track>,
    currentId: String?,
    contentPadding: PaddingValues,
    onPlay: (Int) -> Unit,
    onEnqueue: (Track) -> Unit,
    onAccount: () -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 14.dp, end = 20.dp, top = 40.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painterResource(R.drawable.myoon_logo),
                    contentDescription = stringResource(R.string.app_name),
                    modifier = Modifier.width(128.dp),
                )
                Spacer(Modifier.weight(1f))
                MyoonIconButton(
                    icon = MyoonIcons.Account,
                    contentDescription = stringResource(R.string.action_account),
                    onClick = onAccount,
                    visualSize = 44.dp,
                    background = MyoonColors.SurfaceHighest,
                )
            }
        }
        item { SectionTitle(stringResource(R.string.section_test_audio), Modifier.padding(top = 12.dp)) }
        item {
            Text(
                stringResource(R.string.test_audio_hint),
                style = MyoonType.ListArtist,
                color = MyoonColors.OnBackgroundMuted,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
            )
        }
        itemsIndexed(tracks, key = { _, t -> t.id.value }) { index, track ->
            TrackRow(
                title = track.title,
                artist = track.artist,
                active = track.id.value == currentId,
                onClick = { onPlay(index) },
                trailing = { TrackMenu(track, onEnqueue) },
            )
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun TrackMenu(track: Track, onEnqueue: (Track) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        MyoonIconButton(
            icon = MyoonIcons.More,
            contentDescription = stringResource(R.string.action_more, track.title),
            onClick = { open = true },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = MyoonColors.SurfaceHighest) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_enqueue), style = MyoonType.ListTitle) },
                leadingIcon = { androidx.compose.material3.Icon(MyoonIcons.Queue, null) },
                onClick = {
                    open = false
                    onEnqueue(track)
                },
            )
        }
    }
}
