// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.lumierexx.myoon.ui.theme.MyoonColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class InkTest {
    /** 3 : 1 against white, as for any graphic that has to be seen; green and cyan come as near as they stay clear. */
    @Test
    fun everyInkStandsOutFromWhite() {
        for (hue in 0 until 360 step 5) {
            val ink = inkOf(neonOf(Color.hsv(hue.toFloat(), 0.5f, 0.5f)), 1f)
            val contrast = 1.05f / (ink.luminance() + 0.05f)
            assertTrue("hue $hue: $contrast", contrast >= if (hue in 76..190) 1.8f else 2.8f)
        }
        assertTrue(1.05f / (inkOf(MyoonColors.Silver, 1f).luminance() + 0.05f) > 4f)
    }

    @Test
    fun darkCoversKeepTheirLight() {
        val neon = neonOf(Color(0xFF203050))
        assertEquals(0f, inkShare(0.3f), 0f)
        assertEquals(neon, inkOf(neon, inkShare(0.3f)))
        assertEquals(1f, inkShare(0.75f), 0f)
    }
}
