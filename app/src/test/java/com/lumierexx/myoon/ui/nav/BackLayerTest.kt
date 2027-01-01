// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.nav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackLayerTest {
    @Test
    fun eachPairClosesTheFrontPageFirst() {
        val frontToBack = listOf(
            BackLayer.Equalizer, BackLayer.LyricsOrQueue, BackLayer.Player, BackLayer.About,
            BackLayer.SignIn, BackLayer.Browse, BackLayer.Recap, BackLayer.NotSuggested,
            BackLayer.Advanced, BackLayer.Profile, BackLayer.Playlist, BackLayer.Tab,
        )
        assertEquals(BackLayer.entries.toSet(), frontToBack.toSet())
        frontToBack.forEachIndexed { index, front ->
            assertEquals(front, topBackLayer(setOf(front)))
            for (back in frontToBack.drop(index + 1)) {
                assertEquals(front, topBackLayer(setOf(back, front)))
            }
        }
    }

    @Test
    fun homeWithoutAnOpenPageLetsAndroidHandleBack() {
        assertNull(topBackLayer(emptySet()))
    }
}
