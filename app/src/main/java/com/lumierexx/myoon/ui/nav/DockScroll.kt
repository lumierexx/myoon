// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.nav

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalContext

/**
 * Folds the dock while a list scrolls down and unfolds it when it scrolls back up or
 * hits the top. Only scrolling that really moved the list counts, and only after
 * [thresholdPx] in one direction, so small jitters do not make the dock flicker.
 * Lists that cannot scroll never send anything, so the dock stays full on them.
 */
class DockScroll(private val thresholdPx: Float) {
    var compact by mutableStateOf(false)
        private set

    private var travel = 0f

    val connection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            val dy = consumed.y
            // Pulling past the top: the list is at its start.
            if (available.y > 0f) {
                expand()
                return Offset.Zero
            }
            if (dy == 0f) return Offset.Zero
            // Restart the count when the direction changes.
            if (dy < 0f != travel < 0f) travel = 0f
            travel += dy
            when {
                travel <= -thresholdPx -> compact = true
                travel >= thresholdPx -> compact = false
            }
            return Offset.Zero
        }
    }

    fun expand() {
        compact = false
        travel = 0f
    }
}

/** True while TalkBack (touch exploration) is on; the dock then stays full. */
@Composable
fun rememberTouchExploration(): Boolean {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager }
    var enabled by remember { mutableStateOf(manager.isTouchExplorationEnabled) }
    DisposableEffect(manager) {
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { enabled = it }
        manager.addTouchExplorationStateChangeListener(listener)
        enabled = manager.isTouchExplorationEnabled
        onDispose { manager.removeTouchExplorationStateChangeListener(listener) }
    }
    return enabled
}
