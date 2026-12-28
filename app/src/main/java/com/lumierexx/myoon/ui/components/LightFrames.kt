// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent

/**
 * The next frame, at least two 60 Hz frames after [last], in which the background light moves.
 * That light is large, soft and slow: more often cannot be seen, and each time the whole screen
 * is drawn. It still wakes for every frame, so the phone does not slow down: with all light at
 * this pace, gestures began late.
 */
internal suspend fun nextGlowFrame(last: Long): Long {
    while (true) {
        val now = withInfiniteAnimationFrameNanos { it }
        // A clock that went back starts afresh.
        if (now - last >= GLOW_STEP_NANOS || now < last) return now
    }
}

/** Two frames at 60 Hz, three at 90 and four at 120, with room for uneven ones. */
private const val GLOW_STEP_NANOS = 28_000_000L

/** Draws nothing while [hidden], for what lies whole behind another screen. */
internal fun Modifier.notDrawnWhile(hidden: () -> Boolean): Modifier = drawWithContent { if (!hidden()) drawContent() }
