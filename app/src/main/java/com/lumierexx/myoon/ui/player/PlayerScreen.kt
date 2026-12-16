// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.player

import android.media.MediaRouter2
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.lumierexx.myoon.R
import com.lumierexx.myoon.ui.components.Artwork
import com.lumierexx.myoon.ui.components.MyoonIconButton
import com.lumierexx.myoon.ui.components.MyoonIcons
import com.lumierexx.myoon.ui.components.PlayButton
import com.lumierexx.myoon.ui.components.TrackRow
import com.lumierexx.myoon.ui.components.WaveSeekBar
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType

/**
 * Pemutar (layar/5-pemutar.png). Like, share, lyrics line and timer are left
 * out until the stages that make them work; the background switches to the
 * artwork colour in stage 5.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    state: PlayerUiState,
    onClose: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Float) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onPlayQueueItem: (Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
) {
    val current = state.current
    var queueOpen by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val durationText = formatTime(state.durationMs)
    val timeOf = stringResource(R.string.a11y_time_of)

    // Controls sit at the bottom, near the thumb; with large fonts the whole
    // screen scrolls instead of clipping.
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(MyoonColors.Background),
    ) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .heightIn(min = maxHeight)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
      Column {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        ) {
            Artwork(Modifier.fillMaxSize(), shape = RectangleShape, iconSize = 96.dp)
            MyoonIconButton(
                icon = MyoonIcons.ChevronDown,
                contentDescription = stringResource(R.string.action_close_player),
                onClick = onClose,
                visualSize = 46.dp,
                background = MyoonColors.GlassTranslucent,
                border = true,
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(start = 16.dp, top = 12.dp),
            )
        }

        Column(Modifier.padding(horizontal = 24.dp)) {
            Spacer(Modifier.height(32.dp))
            Text(
                current?.title.orEmpty(),
                style = MyoonType.ScreenTitle,
                color = MyoonColors.OnBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                current?.artist.orEmpty(),
                style = MyoonType.Body.copy(fontSize = MyoonType.SectionTitle.fontSize * 0.86f),
                color = MyoonColors.OnBackgroundMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
      }
        Column(Modifier.padding(horizontal = 24.dp)) {
            Spacer(Modifier.height(24.dp))
            WaveSeekBar(
                progress = state.progress,
                description = stringResource(R.string.a11y_seek),
                valueText = { f -> timeOf.format(formatTime((f * state.durationMs).toLong()), durationText) },
                onSeek = onSeek,
                enabled = current != null && state.durationMs > 0,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatTime(state.positionMs), style = MyoonType.Small, color = MyoonColors.OnBackgroundMuted)
                Text(durationText, style = MyoonType.Small, color = MyoonColors.OnBackgroundMuted)
            }
            Spacer(Modifier.height(28.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MyoonIconButton(
                    Icons.Rounded.Shuffle,
                    stringResource(if (state.shuffle) R.string.shuffle_on else R.string.shuffle_off),
                    onToggleShuffle,
                    tint = if (state.shuffle) MyoonColors.OnBackground else MyoonColors.OnBackgroundMuted,
                    iconSize = 26.dp,
                )
                MyoonIconButton(Icons.Rounded.SkipPrevious, stringResource(R.string.action_previous), onPrevious, iconSize = 40.dp, visualSize = 56.dp)
                PlayButton(state.isPlaying, onTogglePlay, size = 76.dp, enabled = current != null)
                MyoonIconButton(Icons.Rounded.SkipNext, stringResource(R.string.action_next), onNext, iconSize = 40.dp, visualSize = 56.dp)
                MyoonIconButton(
                    if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    stringResource(
                        when (state.repeatMode) {
                            Player.REPEAT_MODE_ALL -> R.string.repeat_all
                            Player.REPEAT_MODE_ONE -> R.string.repeat_one
                            else -> R.string.repeat_off
                        },
                    ),
                    onCycleRepeat,
                    tint = if (state.repeatMode != Player.REPEAT_MODE_OFF) MyoonColors.OnBackground else MyoonColors.OnBackgroundMuted,
                    iconSize = 26.dp,
                )
            }
            Spacer(Modifier.height(28.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(MyoonIcons.Queue, stringResource(R.string.queue), Modifier.weight(1f)) { queueOpen = true }
                // The system output switcher is public API from Android 14.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    SecondaryButton(MyoonIcons.Output, stringResource(R.string.output), Modifier.weight(1f)) {
                        MediaRouter2.getInstance(context).showSystemOutputSwitcher()
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    }

    if (queueOpen) {
        ModalBottomSheet(
            onDismissRequest = { queueOpen = false },
            sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden),
            containerColor = MyoonColors.Surface,
            contentColor = MyoonColors.OnBackground,
        ) {
            QueueSheet(state, onPlayQueueItem, onRemoveQueueItem)
        }
    }
}

@Composable
private fun SecondaryButton(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MyoonColors.SurfaceHigh)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MyoonColors.OnBackground, modifier = Modifier.size(22.dp))
        Text(label, style = MyoonType.Button, color = MyoonColors.OnBackground, modifier = Modifier.padding(start = 10.dp), maxLines = 1)
    }
}

@Composable
private fun QueueSheet(
    state: PlayerUiState,
    onPlayQueueItem: (Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
) {
    Column(Modifier.navigationBarsPadding()) {
        Text(
            stringResource(R.string.queue),
            style = MyoonType.SectionTitle,
            color = MyoonColors.OnBackground,
            modifier = Modifier
                .padding(start = 20.dp, end = 20.dp, bottom = 8.dp)
                .semantics { heading() },
        )
        if (state.queue.isEmpty()) {
            Text(
                stringResource(R.string.queue_empty),
                style = MyoonType.ListArtist,
                color = MyoonColors.OnBackgroundMuted,
                modifier = Modifier.padding(20.dp),
            )
        }
        LazyColumn {
            itemsIndexed(state.queue, key = { i, e -> "$i-${e.mediaId}" }) { index, entry ->
                TrackRow(
                    title = entry.title,
                    artist = entry.artist,
                    active = index == state.currentIndex,
                    onClick = { onPlayQueueItem(index) },
                    trailing = {
                        MyoonIconButton(
                            Icons.Rounded.Close,
                            stringResource(R.string.action_remove_from_queue, entry.title),
                            onClick = { onRemoveQueueItem(index) },
                            tint = MyoonColors.OnBackgroundMuted,
                        )
                    },
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
