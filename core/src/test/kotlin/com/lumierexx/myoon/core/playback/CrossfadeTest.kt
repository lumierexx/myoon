// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.playback

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrossfadeTest {
    private val base = Crossfade.Conditions(
        enabled = true, inCollections = false, collectionQueue = false,
        hasNext = true, repeatOne = false, durationMs = 200_000, stopAtEnd = false,
    )

    @Test
    fun queueAndAutoDjFadeWhenOn() {
        assertTrue(Crossfade.applies(base))
        assertFalse("switched off in Profil", Crossfade.applies(base.copy(enabled = false)))
    }

    @Test
    fun playlistsStayCleanUnlessAllowed() {
        assertFalse(Crossfade.applies(base.copy(collectionQueue = true)))
        assertTrue(Crossfade.applies(base.copy(collectionQueue = true, inCollections = true)))
        assertFalse(Crossfade.applies(base.copy(collectionQueue = true, inCollections = true, enabled = false)))
    }

    @Test
    fun noFadeAtTheEndRepeatOneSleepTimerOrShortSongs() {
        assertFalse(Crossfade.applies(base.copy(hasNext = false)))
        assertFalse(Crossfade.applies(base.copy(repeatOne = true)))
        assertFalse(Crossfade.applies(base.copy(stopAtEnd = true)))
        assertFalse(Crossfade.applies(base.copy(durationMs = 20_000)))
        assertTrue(Crossfade.applies(base.copy(durationMs = Crossfade.MIN_TRACK_MS)))
        assertEquals(null, Crossfade.whyNot(base))
        assertEquals("playlist queue", Crossfade.whyNot(base.copy(collectionQueue = true)))
        assertEquals("repeat one", Crossfade.whyNot(base.copy(repeatOne = true)))
    }

    @Test
    fun fadeTimingAndEvenLoudness() {
        assertEquals(196_000L, Crossfade.startAt(200_000))
        assertEquals(186_000L, Crossfade.prepareAt(200_000))
        assertEquals(1f to 0f, Crossfade.gains(0f).let { (a, b) -> a to (if (abs(b) < 1e-6f) 0f else b) })
        val (outEnd, inEnd) = Crossfade.gains(1f)
        assertTrue(abs(outEnd) < 1e-6f && abs(inEnd - 1f) < 1e-6f)
        listOf(0.1f, 0.5f, 0.9f).forEach { t ->
            val (o, i) = Crossfade.gains(t)
            assertEquals("power stays 1 at $t", 1f, o * o + i * i, 1e-5f)
        }
        assertEquals(Crossfade.gains(1f), Crossfade.gains(2f))
    }
}
