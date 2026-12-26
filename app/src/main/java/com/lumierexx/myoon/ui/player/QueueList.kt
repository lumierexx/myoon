// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.player

import com.lumierexx.myoon.ui.components.shown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.ui.components.IconButton48
import com.lumierexx.myoon.ui.components.OneLine
import com.lumierexx.myoon.ui.components.PressScale
import com.lumierexx.myoon.ui.components.SongCover
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.components.pressClickable
import com.lumierexx.myoon.ui.library.PlaylistNameDialog
import com.lumierexx.myoon.ui.library.SheetRow
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Space

/** The queue, opened at the current song ("Antrean" next to the lyrics). */
@Composable
internal fun QueueList(state: PlayerUiState, actions: PlayerActions, modifier: Modifier = Modifier) = Column(modifier) {
    if (state.queue.isEmpty()) {
        Text(stringResource(R.string.queue_empty), style = MyoonType.BodyMd, color = MyoonColors.TextSecondary)
        return@Column
    }
    var naming by rememberSaveable { mutableStateOf(false) }
    SheetRow(Symbols.PlaylistAdd, stringResource(R.string.queue_save), { naming = true })
    if (naming) {
        val initial = stringResource(R.string.queue_save_default, java.text.SimpleDateFormat("d MMM", java.util.Locale.forLanguageTag("id")).format(java.util.Date()))
        PlaylistNameDialog(stringResource(R.string.queue_save), initial, onDismiss = { naming = false }, onSave = actions::saveQueue)
    }
    LazyColumn(Modifier.weight(1f), rememberLazyListState((state.currentIndex - 1).coerceAtLeast(0))) {
        itemsIndexed(state.queue, key = { i, e -> "$i:${e.mediaId}" }) { i, entry ->
            val isCurrent = i == state.currentIndex
            val name = entry.shown
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = Space.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                Row(
                    Modifier
                        .weight(1f)
                        .pressClickable(pressedScale = PressScale.Wide, role = Role.Button) { actions.playQueueItem(i) }
                        .semantics { if (isCurrent) stateDescription = "Sedang diputar" },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.md),
                ) {
                    SongCover(entry.artworkUrl, isCurrent)
                    Column(Modifier.weight(1f)) {
                        OneLine(name.title, MyoonType.SongTitle, MyoonColors.TextPrimary)
                        OneLine(name.artist, MyoonType.ArtistName, MyoonColors.TextSecondary)
                    }
                }
                IconButton48(Symbols.Close, stringResource(R.string.queue_remove, name.title), { actions.removeQueueItem(i) }, iconSize = 18.dp)
            }
        }
    }
}
