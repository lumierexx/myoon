// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import android.os.Build
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.lumierexx.myoon.ui.theme.Motion
import com.lumierexx.myoon.ui.theme.MyoonColors

/**
 * Seek bar bent along [track], an arc or a full ring, looking like [draw]: [neonLine] or [rays].
 * Only the [NEON_TOUCH] band round the track takes touches, and only a finger moving along it
 * seeks; anything else belongs to what lies below.
 *
 * [progress] and [valueText] are read while drawing or by TalkBack only, so playing on
 * recomposes nothing. For TalkBack it is the same adjustable bar as [SeekBar].
 */
@Composable
internal fun ArcSeekBar(
    track: Density.(Size) -> ArcTrack,
    progress: () -> Float,
    onSeek: (Float) -> Unit,
    /** The fraction under the finger while dragging, null when the drag ends. */
    onScrub: (Float?) -> Unit,
    description: String,
    valueText: () -> String,
    modifier: Modifier = Modifier,
    /** The place shown now and, 0 to 1, how much a finger is on the bar; read them while drawing. */
    draw: CacheDrawScope.(arc: ArcTrack, shown: () -> Float, swell: () -> Float) -> DrawResult,
) {
    var dragged by remember { mutableStateOf<Float?>(null) }
    val shown = { (dragged ?: progress()).coerceIn(0f, 1f) }
    val still = LocalGlass.current.lightMode || rememberReduceMotion()
    val swell = animateFloatAsState(if (dragged != null) 1f else 0f, if (still) snap() else Motion.small(), label = "neonSwell")
    val seek by rememberUpdatedState(onSeek)
    val scrub by rememberUpdatedState(onScrub)
    val shape by rememberUpdatedState(track)

    Spacer(
        modifier
            .pointerInput(Unit) {
                fun move(to: Float?) {
                    dragged = to
                    scrub(to)
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val arc = shape(size.toSize())
                    if (arc.distance(down.position) > NEON_TOUCH.toPx() / 2) return@awaitEachGesture
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                        if (change == null || change.isConsumed) return@awaitEachGesture
                        if (change.changedToUp()) {
                            change.consume()
                            seek(arc.fraction(change.position))
                            return@awaitEachGesture
                        }
                        val way = change.position - down.position
                        if (way.getDistance() > viewConfiguration.touchSlop) {
                            if (!arc.isAlong(down.position, way)) return@awaitEachGesture
                            change.consume()
                            move(arc.follow(arc.fraction(down.position), change.position))
                            break
                        }
                    }
                    try {
                        // The finger is kept until it lifts, also while it rests: Compose's own drag() lets that by,
                        // and the cover or the page around the bar would take the finger over.
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                            if (change == null || change.isConsumed) break
                            val lifted = change.changedToUp()
                            change.consume()
                            if (lifted) {
                                dragged?.let(seek)
                                break
                            }
                            move(arc.follow(dragged ?: 0f, change.position))
                        }
                    } finally {
                        move(null)
                    }
                }
            }
            .semantics {
                contentDescription = description
                stateDescription = valueText()
                progressBarRangeInfo = ProgressBarRangeInfo(shown(), 0f..1f)
                setProgress { target ->
                    seek(target.coerceIn(0f, 1f))
                    true
                }
            }
            .drawWithCache { draw(track(size), shown) { swell.value } },
    )
}

/**
 * A glowing line up to the position, a thin dim one after it, and a dot between them; [wave]
 * lets light rise from it with the music. [rim]: how bright the picture behind it is, 0 to 1.
 */
internal fun CacheDrawScope.neonLine(arc: ArcTrack, shown: () -> Float, swell: () -> Float, color: () -> Color, wave: NeonWave?, rim: Float): DrawResult {
    val pen = if (wave != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) WavePen(arc) else null
    val bright = inkShare(rim)
    return onDrawBehind {
        val glow = inkOf(color(), bright)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pen != null && wave != null && wave.frame > 0) pen.draw(this, wave.sound.heights, shown(), glow, swell(), bright)
        neon(arc, shown(), glow, swell())
    }
}

/** Height of the band round the track that takes touches. */
internal val NEON_TOUCH = 48.dp

/** Widths (dp) and strengths of the light, outside in: a glow without any blur. */
private val GLOW = listOf(18f to 0.07f, 12f to 0.13f, 7.5f to 0.30f)

private fun DrawScope.neon(arc: ArcTrack, fraction: Float, color: Color, swell: Float) {
    val at = arc.angleAt(fraction)
    val done = arc.sweepDeg * fraction
    fun line(from: Float, sweep: Float, width: Float, color: Color) = drawArc(
        color, from, sweep, useCenter = false,
        topLeft = arc.center - Offset(arc.radius, arc.radius),
        size = Size(arc.radius * 2, arc.radius * 2),
        style = Stroke(width.dp.toPx(), cap = StrokeCap.Round),
    )
    line(at, arc.sweepDeg - done, 2f, MyoonColors.TextPrimary.copy(alpha = 0.32f))
    for ((width, alpha) in GLOW) line(arc.startDeg, done, width + 3f * swell, color.copy(alpha = alpha))
    line(arc.startDeg, done, 3.5f + swell, lerp(color, Color.White, 0.55f))
    val dot = arc.pointAt(fraction)
    // A thin dark ring keeps the dot apart from the light around it.
    drawCircle(MyoonColors.Surface.copy(alpha = 0.32f), (12.5f + 5f * swell).dp.toPx(), dot)
    drawCircle(color.copy(alpha = 0.35f), (11f + 5f * swell).dp.toPx(), dot)
    drawCircle(Color.White, (7f + 3f * swell).dp.toPx(), dot)
}
