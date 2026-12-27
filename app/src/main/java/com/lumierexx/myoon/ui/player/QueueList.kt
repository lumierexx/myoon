// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.player

import com.lumierexx.myoon.ui.components.shown
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.lumierexx.myoon.R
import com.lumierexx.myoon.ui.components.IconButton48
import com.lumierexx.myoon.ui.components.LocalGlass
import com.lumierexx.myoon.ui.components.OneLine
import com.lumierexx.myoon.ui.components.PressScale
import com.lumierexx.myoon.ui.components.SongCover
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.components.UndoCapsule
import com.lumierexx.myoon.ui.components.UndoOffer
import com.lumierexx.myoon.ui.components.pressClickable
import com.lumierexx.myoon.ui.components.rememberReduceMotion
import com.lumierexx.myoon.ui.library.PlaylistNameDialog
import com.lumierexx.myoon.ui.library.SheetRow
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Radius
import com.lumierexx.myoon.ui.theme.Space

/** The queue, opened at the current song ("Antrean" next to the lyrics). Songs are moved by holding and dragging them. */
@Composable
internal fun QueueList(
    state: PlayerUiState,
    actions: PlayerActions,
    modifier: Modifier = Modifier,
    /** Tells how to move songs; no longer needed once one was moved. */
    hint: Boolean = false,
    /** The song just removed. */
    undo: UndoOffer? = null,
) = Column(modifier) {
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
    val several = state.queue.size > 1
    if (several && (hint || state.shuffle)) {
        Text(
            stringResource(if (state.shuffle) R.string.queue_shuffled else R.string.queue_hint),
            Modifier.padding(bottom = Space.sm),
            style = MyoonType.ArtistName,
            color = MyoonColors.TextSecondary,
        )
    }
    val list = rememberLazyListState((state.currentIndex - 1).coerceAtLeast(0))
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val dp = LocalDensity.current.density
    val drag = remember(list, dp) { QueueDrag(list, scope, haptics, dp) }
    LaunchedEffect(drag, state.queue) { drag.queueChanged(state.queue) }
    val still = LocalGlass.current.lightMode || rememberReduceMotion()
    // Shuffled, the songs do not play in this order: nothing to arrange.
    val movable = several && !state.shuffle
    val queue = rememberUpdatedState(state.queue)
    val noMotion = rememberUpdatedState(still)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val keys = remember(state.queue) { rowKeys(state.queue) }
    val order = drag.order(state.queue)
    SideEffect { drag.keepStill() }
    val nowPlaying = stringResource(R.string.now_playing)
    val up = stringResource(R.string.action_move_up)
    val down = stringResource(R.string.action_move_down)
    Box(Modifier.weight(1f)) {
        LazyColumn(
            Modifier.fillMaxSize().then(if (movable) Modifier.movesRows(drag, rtl, { queue.value }, { noMotion.value }, actions::moveQueueItem) else Modifier),
            list,
            // The last song can be scrolled clear of "Urungkan".
            contentPadding = PaddingValues(bottom = 64.dp),
        ) {
            itemsIndexed(order, key = { _, i -> keys[i] }) { place, i ->
                val entry = state.queue[i]
                val isCurrent = i == state.currentIndex
                val name = entry.shown
                val held = drag.isHeld(place)
                val lifted by animateFloatAsState(if (held && drag.inHand) 1f else 0f, tween(if (still) 0 else 150), label = "lifted")
                val position = stringResource(R.string.a11y_queue_place, place + 1, order.size)
                Row(
                    Modifier
                        // Rows glide out of the way; the held one is moved by the finger alone.
                        .animateItem(fadeInSpec = null, placementSpec = if (held || still) null else spring(stiffness = Spring.StiffnessMediumLow), fadeOutSpec = null)
                        .then(if (held) Modifier.zIndex(1f).graphicsLayer { translationY = drag.shift() } else Modifier)
                        .drawBehind {
                            if (lifted == 0f) return@drawBehind
                            // A little wider than the row; solid, for the rows it passes.
                            val out = Space.sm.toPx()
                            drawRoundRect(MyoonColors.SurfaceElevated, Offset(-out, 0f), Size(size.width + 2 * out, size.height), CornerRadius(Radius.cover.toPx()), alpha = lifted)
                        }
                        .fillMaxWidth().heightIn(min = 64.dp).padding(vertical = Space.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.md),
                ) {
                    Row(
                        Modifier
                            .weight(1f)
                            .pressClickable(pressedScale = PressScale.Wide, role = Role.Button) { actions.playQueueItem(i) }
                            .semantics {
                                stateDescription = if (isCurrent) "$nowPlaying, $position" else position
                                if (movable) customActions = listOfNotNull(
                                    CustomAccessibilityAction(up) { actions.moveQueueItem(i, i - 1); true }.takeIf { place > 0 },
                                    CustomAccessibilityAction(down) { actions.moveQueueItem(i, i + 1); true }.takeIf { place < order.lastIndex },
                                )
                            },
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
        UndoCapsule(undo, Modifier.align(Alignment.BottomCenter).padding(bottom = Space.xs))
    }
}

/** A row keeps its key while songs move around it. The same song can be in the queue more than once. */
private fun rowKeys(queue: List<QueueEntry>): List<String> {
    val times = HashMap<String, Int>()
    return queue.map { "${times.merge(it.mediaId, 1, Int::plus)}:${it.mediaId}" }
}
