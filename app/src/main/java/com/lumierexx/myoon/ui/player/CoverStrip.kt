// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.player

import androidx.compose.animation.core.animate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.lumierexx.myoon.ui.theme.Motion
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** One cover and its place in the row. */
internal data class CoverPlace(val slot: Int, val song: QueueEntry?)

/**
 * Pemutar's covers side by side in play order. The screen shows one of them and glides on to
 * the cover of the song that plays now, whether a finger, a button or the end of a song brought
 * it there. A cover that is on its way out keeps its place until it is out of sight, so another
 * change halfway goes on from there.
 */
@Stable
internal class CoverStrip(private val scope: CoroutineScope) {
    /** The part of the row that is on screen, in covers. Read it while drawing. */
    var at by mutableFloatStateOf(0f)
        private set

    /** Where the cover of the current song is. */
    var slot = 0
        private set
    private var goal = 0
    private var speed = 0f
    private var job: Job? = null
    private var last: PlayerUiState? = null
    private var leaving = emptyMap<Int, QueueEntry?>()
    private var arrivals by mutableIntStateOf(0)

    /** The covers to show for [state], the current one first. Asked while composing; the same state changes nothing. */
    fun arrange(state: PlayerUiState): List<CoverPlace> {
        arrivals
        val before = last
        if (before == null) {
            last = state
        } else if (before !== state) {
            val from = before.current
            val to = state.current
            val turned = from?.mediaId != to?.mediaId || goal != slot && before.currentIndex != state.currentIndex
            if (turned && from != null && to != null) {
                leaving = leaving + (slot to from)
                if (goal != slot) {
                    // The finger already took the row there.
                    slot = goal
                } else {
                    val step = if (goesBack(before, state)) -1 else 1
                    do slot += step while (slot in leaving && leaving[slot]?.mediaId != to.mediaId)
                }
            }
            last = state
        }
        fun neighbour(side: Int, index: Int): CoverPlace? {
            val place = slot + side
            return if (place in leaving) null else state.queue.getOrNull(index)?.let { CoverPlace(place, it) }
        }
        return listOfNotNull(CoverPlace(slot, state.current), neighbour(-1, state.previousIndex), neighbour(1, state.nextIndex)) +
            leaving.filterKeys { it != slot }.map { (place, song) -> CoverPlace(place, song) }
    }

    /** Moves on to the cover in [place] with [velocity] in covers per second, from wherever it is. */
    fun glide(place: Int, velocity: Float = speed) {
        if (goal == place && job?.isActive == true) return
        goal = place
        job?.cancel()
        job = scope.launch {
            if (at != place.toFloat()) animate(at, place.toFloat(), velocity, Motion.follow(0.0005f)) { v, s -> at = v; speed = s }
            at = place.toFloat()
            speed = 0f
            if (place == slot && leaving.isNotEmpty()) {
                leaving = emptyMap()
                arrivals++
            }
        }
    }

    // The finger.
    private var raw = 0f
    private var began = 0f

    /** How far the current cover is from its place, to the right, in covers. */
    val offset: Float get() = slot - at

    fun start() {
        job?.cancel()
        speed = 0f
        raw = offset
        began = raw
    }

    /** Follows the finger by [dx] covers; without a song on that side it only gives a little. */
    fun dragBy(dx: Float, hasPrevious: Boolean, hasNext: Boolean) {
        raw += dx
        at = slot - if (raw < 0 && !hasNext || raw > 0 && !hasPrevious) raw * 0.2f else raw
    }

    /**
     * The finger let go: 1 for the next song, -1 for the previous one, 0 to stay. The row goes there at once,
     * and comes back if the player does not follow. [velocity] in covers per second, to the right.
     */
    fun release(velocity: Float, fling: Float, hasPrevious: Boolean, hasNext: Boolean): Int {
        val step = MotionMath.swipe(offset, 1f, velocity, fling, hasPrevious, hasNext)
            // Taken hold of on its way: only the way the finger went counts.
            .let { if (it * (raw - began) > 0f) 0 else it }
        glide(slot + step, -velocity)
        if (step != 0) {
            val place = slot
            scope.launch {
                delay(FOLLOWS_MS)
                if (slot == place && goal != slot) glide(slot, 0f)
            }
        }
        return step
    }

    private fun goesBack(before: PlayerUiState, now: PlayerUiState): Boolean {
        val id = now.current?.mediaId
        if (before.queue.getOrNull(before.nextIndex)?.mediaId == id) return false
        return before.queue.getOrNull(before.previousIndex)?.mediaId == id || now.currentIndex < before.currentIndex
    }

    private companion object {
        const val FOLLOWS_MS = 1_000L
    }
}

/** True while any part of the cover in [place] is on screen. */
internal fun CoverStrip.shows(place: Int): Boolean = abs(place - at) < 1f

@Composable
internal fun rememberCoverStrip(state: PlayerUiState): Pair<CoverStrip, List<CoverPlace>> {
    val scope = rememberCoroutineScope()
    val strip = remember { CoverStrip(scope) }
    val places = strip.arrange(state)
    val slot = strip.slot
    LaunchedEffect(strip, slot) { strip.glide(slot) }
    return strip to places
}
