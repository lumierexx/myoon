// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.player

import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.util.lerp
import com.lumierexx.myoon.ui.theme.Radius
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Where a released gesture goes. Velocities in px/s, [fling] is the speed that decides by itself. */
internal object MotionMath {
    /** Share of the way that is enough to open or close Pemutar. */
    const val SETTLE = 0.25f
    /** Share of the width that is enough to change the song. */
    const val SWIPE = 0.28f

    /** True: Pemutar opens (or stays open). [velocityY] is positive downwards. */
    fun opens(progress: Float, wasOpen: Boolean, velocityY: Float, fling: Float): Boolean = when {
        velocityY < -fling -> true
        velocityY > fling -> false
        wasOpen -> progress > 1f - SETTLE
        else -> progress > SETTLE
    }

    /** 1: next song, -1: previous, 0: stay. A fling against the drag direction cancels it. */
    fun swipe(offset: Float, width: Float, velocityX: Float, fling: Float, hasPrevious: Boolean, hasNext: Boolean): Int {
        val step = when {
            offset == 0f || width <= 0f -> 0
            abs(velocityX) > fling -> if (velocityX < 0 == offset < 0) (if (offset < 0) 1 else -1) else 0
            abs(offset) > width * SWIPE -> if (offset < 0) 1 else -1
            else -> 0
        }
        return if (step == 1 && !hasNext || step == -1 && !hasPrevious) 0 else step
    }
}

/**
 * Pemutar between the mini player ([progress] 0) and the full screen (1). A drag on either
 * end moves it with the finger; [show] and [settle] finish with a spring. The value is read
 * in draw only, so moving it recomposes nothing.
 */
@Stable
class PlayerMotion(open: Boolean, private val scope: CoroutineScope) {
    var progress by mutableFloatStateOf(if (open) 1f else 0f)
        private set

    /** Mini player and its cover, in window coordinates; written by the dock. */
    var mini by mutableStateOf<Rect?>(null)
    var cover by mutableStateOf<Rect?>(null)

    /** Pemutar has to be on screen. */
    val visible by derivedStateOf { progress > 0f }

    /** Nothing of what lies behind can be seen. */
    val fullyOpen by derivedStateOf { progress >= 1f }

    /** That cover, relative to the top of Pemutar while that top still sits on the mini player. */
    val coverStart: Rect? get() {
        val m = mini ?: return null
        return cover?.translate(0f, -m.top)
    }

    private var target = open
    private var job: Job? = null
    /** Finger travel between the ends. */
    private val range: Float get() = mini?.top?.takeIf { it > 1f } ?: 1_500f

    /** Moves by [dy] px (down is positive); returns how much of it was used. */
    fun dragBy(dy: Float): Float {
        job?.cancel()
        val old = progress
        progress = (old - dy / range).coerceIn(0f, 1f)
        return (old - progress) * range
    }

    /** The finger left: decides, animates on with its speed, and returns whether Pemutar ends open. */
    fun settle(wasOpen: Boolean, velocityY: Float, fling: Float): Boolean {
        val open = MotionMath.opens(progress, wasOpen, velocityY, fling)
        animateTo(open, -velocityY / range)
        return open
    }

    /** Opens or closes, unless it is already there or on its way. */
    fun show(open: Boolean) {
        val there = progress == if (open) 1f else 0f
        if (target == open && (there || job?.isActive == true)) return
        animateTo(open, 0f)
    }

    private fun animateTo(open: Boolean, velocity: Float) {
        target = open
        job?.cancel()
        job = scope.launch {
            val end = if (open) 1f else 0f
            animate(progress, end, velocity, spring(Spring.DampingRatioNoBouncy, 380f, 0.001f)) { v, _ -> progress = v.coerceIn(0f, 1f) }
            progress = end
        }
    }
}

/** The mini player hands over to Pemutar within the first few steps, so its cover is never seen twice. */
internal fun Modifier.handOver(motion: PlayerMotion): Modifier = graphicsLayer { alpha = (1f - motion.progress * HAND_OVER).coerceIn(0f, 1f) }

internal const val HAND_OVER = 14f

/** Pulls Pemutar down once its content is at the top, and gives upward movement back to it first. */
internal class PullDown(private val motion: PlayerMotion, private val onRelease: (Float) -> Unit) : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
        if (source == NestedScrollSource.UserInput && available.y < 0 && motion.progress < 1f) Offset(0f, motion.dragBy(available.y)) else Offset.Zero

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        if (source == NestedScrollSource.UserInput && available.y > 0) Offset(0f, motion.dragBy(available.y)) else Offset.Zero

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (motion.progress >= 1f) return Velocity.Zero
        onRelease(available.y)
        return available
    }
}

/**
 * Dragging the sung lines in Pemutar: up opens [lyrics] out of it, down pulls Pemutar
 * itself away. Whatever has already left its place is moved back first.
 */
@Composable
internal fun Modifier.pullCard(
    player: PlayerMotion,
    lyrics: PlayerMotion,
    onStart: () -> Unit,
    onPlayerRelease: (velocityY: Float) -> Unit,
    onLyricsRelease: (velocityY: Float) -> Unit,
): Modifier = draggable(
    rememberDraggableState { dy ->
        if (lyrics.progress == 0f && (dy > 0f || player.progress < 1f)) player.dragBy(dy) else lyrics.dragBy(dy)
    },
    Orientation.Vertical,
    onDragStarted = { onStart() },
    onDragStopped = { v -> if (player.progress < 1f) onPlayerRelease(v) else onLyricsRelease(v) },
)

/** Sideways position of Pemutar's cover while it is swiped; one per song, so a new song starts centred. */
@Stable
internal class CoverSwipe {
    var offset by mutableFloatStateOf(0f)
        private set
    private var raw = 0f

    fun start() {
        raw = offset
    }

    /** Follows the finger; without a song on that side it only gives a little. */
    fun dragBy(dx: Float, hasPrevious: Boolean, hasNext: Boolean) {
        raw += dx
        offset = if (raw < 0 && !hasNext || raw > 0 && !hasPrevious) raw * 0.2f else raw
    }

    suspend fun animateTo(end: Float, velocity: Float = 0f) =
        animate(offset, end, velocity, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow, 0.5f)) { v, _ -> offset = v }
}

/**
 * The full-width cover growing out of the mini player's small one: at [progress] 0 its middle
 * square is shrunk to [from] with that cover's corners, at 1 it is untouched.
 */
internal fun Modifier.growFromMini(progress: () -> Float, from: () -> Rect?): Modifier = graphicsLayer {
    val p = progress()
    val start = from()
    if (p >= 1f || start == null || start.isEmpty || size.minDimension <= 0f) return@graphicsLayer
    val side = size.minDimension
    val s = lerp(start.height / side, 1f, p)
    scaleX = s
    scaleY = s
    translationX = (start.center.x - size.width / 2) * (1f - p)
    translationY = (start.center.y - size.height / 2) * (1f - p)
    clip = true
    shape = CentreShape(Size(lerp(side, size.width, p), lerp(side, size.height, p)), lerp(MINI_CORNER.toPx() * side / start.height, 0f, p))
}

/** Corners of the cover in the mini player. */
internal val MINI_CORNER = Radius.cover

private class CentreShape(private val box: Size, private val corner: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(
            RoundRect(
                Rect(Offset((size.width - box.width) / 2, (size.height - box.height) / 2), box),
                CornerRadius(corner),
            ),
        )
}
