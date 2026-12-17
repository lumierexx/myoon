// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.nav

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DockScrollTest {
    private val dock = DockScroll(thresholdPx = 100f)

    private fun scroll(consumed: Float, available: Float = 0f) {
        dock.connection.onPostScroll(Offset(0f, consumed), Offset(0f, available), NestedScrollSource.UserInput)
    }

    @Test
    fun foldsOnlyAfterTheThreshold() {
        repeat(4) { scroll(-20f) }
        assertFalse(dock.compact)
        scroll(-30f)
        assertTrue(dock.compact)
    }

    @Test
    fun jitterBothWaysDoesNotFlicker() {
        repeat(20) {
            scroll(-60f)
            scroll(50f)
        }
        assertFalse(dock.compact)
    }

    @Test
    fun unfoldsOnScrollUpTopOrTap() {
        scroll(-150f)
        assertTrue(dock.compact)
        scroll(120f)
        assertFalse(dock.compact)

        scroll(-150f)
        scroll(0f, available = 5f)
        assertFalse("pulled past the top", dock.compact)

        scroll(-150f)
        dock.expand()
        assertFalse(dock.compact)
    }
}
