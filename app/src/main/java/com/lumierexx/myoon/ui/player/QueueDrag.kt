// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.player

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Moves a song in the queue: its row is held, then dragged. The other rows make room at once, and near an edge the
 * list rolls on. The player hears of it once, when the finger lets go.
 *
 * A place is where a row stands in the list; an index is where its song stands in the player's queue.
 */
@Stable
internal class QueueDrag(
    private val list: LazyListState,
    private val scope: CoroutineScope,
    private val haptics: HapticFeedback,
    /** Pixels in one dp. */
    private val dp: Float,
) {
    /** The order shown for [queue], until the player answers with the new one. */
    private class Shown(val queue: List<QueueEntry>, val order: List<Int>) {
        /** Songs added at the end meanwhile (Auto-DJ) change nothing. */
        fun fits(now: List<QueueEntry>) = now.size >= queue.size && now.subList(0, queue.size) == queue
    }

    private var shown by mutableStateOf<Shown?>(null)

    /** The place of the row in hand, or of the one still on its way there. */
    private var held by mutableIntStateOf(NONE)

    /** Whether the finger is still holding it. */
    var inHand by mutableStateOf(false)
        private set

    /** The upper edge of the held row, in pixels of the list. */
    private var top by mutableFloatStateOf(0f)
    private var height = 0
    private var from = NONE

    /** The list's first row has another song now, which the list does not know yet. */
    private var firstRowMoved = false

    /** Where the finger is, where it holds the row, and where it last turned around. */
    private var finger = 0f
    private var grip = 0f
    private var turned = 0f

    /** The way the finger goes: down (1), up (-1), or not told yet (0). */
    private var heading by mutableIntStateOf(0)
    private var job: Job? = null

    /**
     * The list keeps still, instead of following the song that was in its first row. Called with the new order in
     * place: told earlier, the list may forget it again, as it can be measured once more with the old order.
     */
    fun keepStill() {
        if (!firstRowMoved) return
        firstRowMoved = false
        list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
    }

    /** The index of the song at each place. */
    fun order(queue: List<QueueEntry>): List<Int> =
        shown?.takeIf { it.fits(queue) }?.let { it.order + (it.queue.size until queue.size) } ?: queue.indices.toList()

    fun isHeld(place: Int) = held == place

    /** How far from its place the held row is drawn. */
    fun shift(): Float = placeOf(held)?.let { top - it.offset } ?: 0f

    private fun placeOf(place: Int) = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == place }

    private fun placeAt(y: Float) = list.layoutInfo.visibleItemsInfo.firstOrNull { y >= it.offset && y < it.offset + it.size }

    /** The row at [y] is held long enough. */
    fun lift(y: Float, queue: List<QueueEntry>): Boolean {
        val row = placeAt(y) ?: return false
        job?.cancel()
        shown = Shown(queue, queue.indices.toList())
        held = row.index
        from = row.index
        top = row.offset.toFloat()
        height = row.size
        finger = y
        grip = y - top
        turned = y
        heading = 0
        inHand = true
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        job = scope.launch { roll() }
        return true
    }

    /** The finger is at [y] now. */
    fun follow(y: Float) {
        if (!inHand) return
        finger = y
        // A finger is never quite still: less than TURN is not a change of mind.
        val gone = y - turned
        when {
            gone * heading > 0 -> turned = y
            abs(gone) > TURN * dp -> {
                heading = if (gone > 0) 1 else -1
                turned = y
            }
        }
        takePlace()
    }

    /** The held row goes where the finger is, within what can be seen, and the place under its middle becomes its own. */
    private fun takePlace() {
        val now = shown ?: return
        val rows = list.layoutInfo.visibleItemsInfo
        val last = rows.lastOrNull() ?: return
        val end = list.layoutInfo.viewportEndOffset.let { if (last.index == now.order.lastIndex) minOf(it, last.offset + last.size) else it }
        top = (finger - grip).coerceAtMost((end - height).toFloat()).coerceAtLeast(0f)
        val over = placeAt(top + height / 2f)?.index ?: return
        if (over == held || over !in now.order.indices) return
        if (minOf(over, held) <= list.firstVisibleItemIndex) firstRowMoved = true
        shown = Shown(now.queue, now.order.toMutableList().apply { add(over, removeAt(held)) })
        held = over
        haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
    }

    /**
     * How far the held row is into the last bit before the edge it is taken to: 1 at the lower edge, -1 at the upper
     * one, 0 anywhere else and as soon as the finger turns back.
     */
    private fun pull(): Float {
        val near = NEAR * dp
        val room = if (heading > 0) list.layoutInfo.viewportEndOffset - (top + height) else top
        return heading * (1f - room / near).coerceIn(0f, 1f)
    }

    /** The list rolls on under the held row: gently at first, then faster the longer it is kept at the edge. */
    private suspend fun roll() = snapshotFlow { pull() }.map { it != 0f }.distinctUntilChanged().collectLatest { rolling ->
        if (!rolling) return@collectLatest
        var last = withFrameNanos { it }
        var time = 0f
        while (true) withFrameNanos { now ->
            // After a late frame the list does not leap.
            val passed = ((now - last) / 1_000_000_000f).coerceAtMost(LATE)
            last = now
            time += passed
            val eager = (time / EAGER_AFTER).coerceAtMost(1f)
            list.dispatchRawDelta(pull() * (GENTLE + (FAST - GENTLE) * eager * eager) * dp * passed)
            takePlace()
        }
    }

    /** The finger let go ([settled]), or the gesture was taken away. [still]: without the way back to its place. */
    fun drop(settled: Boolean, still: Boolean, onMove: (from: Int, to: Int) -> Unit) {
        if (!inHand) return
        if (!settled) return forget()
        inHand = false
        job?.cancel()
        val to = held
        if (to != from) onMove(from, to)
        val place = placeOf(to)?.offset
        job = scope.launch {
            if (place != null && !still) animate(top, place.toFloat(), animationSpec = tween(SETTLE_MS)) { v, _ -> top = v }
            held = NONE
            // The player has long answered by then. If it did not, the queue is shown as it really is.
            delay(ANSWER_MS)
            shown = null
        }
    }

    /** The queue changed under the finger in another way: what is held has no place anymore. */
    fun queueChanged(queue: List<QueueEntry>) {
        if (inHand && shown?.fits(queue) != true) forget()
    }

    private fun forget() {
        job?.cancel()
        inHand = false
        held = NONE
        shown = null
    }

    private companion object {
        const val NONE = -1
        const val SETTLE_MS = 200
        const val ANSWER_MS = 500L

        /** How close to an edge the held row makes the list roll, and how far back the finger goes to stop it, in dp. */
        const val NEAR = 24f
        const val TURN = 6f

        /** Dp a second: at first, and after so many seconds. */
        const val GENTLE = 180f
        const val FAST = 720f
        const val EAGER_AFTER = 2.5f
        const val LATE = 0.05f
    }
}

/** Holding a row lifts it, and it follows the finger from then on. The button at the end of a row is left alone. */
internal fun Modifier.movesRows(
    drag: QueueDrag,
    rtl: Boolean,
    queue: () -> List<QueueEntry>,
    still: () -> Boolean,
    onMove: (from: Int, to: Int) -> Unit,
): Modifier = pointerInput(drag, rtl) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val toEnd = if (rtl) down.position.x else size.width - down.position.x
        if (toEnd < 48.dp.toPx()) return@awaitEachGesture
        if (awaitLongPressOrCancellation(down.id) == null || !drag.lift(down.position.y, queue())) return@awaitEachGesture
        var settled = false
        try {
            while (true) {
                // Before the rows and the list see it: no tap on release, no scrolling.
                val event = awaitPointerEvent(PointerEventPass.Initial)
                event.changes.forEach { it.consume() }
                val finger = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!finger.pressed) {
                    settled = true
                    break
                }
                drag.follow(finger.position.y)
            }
        } finally {
            drag.drop(settled, still(), onMove)
        }
    }
}
