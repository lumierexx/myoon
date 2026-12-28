// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

/** Seek position from a tap or a drag on the bar, and where the wave and the track meet. */
class SeekMathTest {
    private val width = 1000f
    private val duration = 200_000L

    @Test
    fun tapSeeksToTheTappedPlace() {
        assertEquals(50_000L, SeekMath.positionMs(SeekMath.fraction(250f, width), duration))
        assertEquals(0L, SeekMath.positionMs(SeekMath.fraction(0f, width), duration))
        assertEquals(duration, SeekMath.positionMs(SeekMath.fraction(width, width), duration))
    }

    @Test
    fun dragFollowsTheFingerAndClampsAtTheEnds() {
        // Finger moves 100 → 600 → past the right edge → back, then lifts at 900.
        val path = listOf(100f, 600f, 1_400f, -50f, 900f)
        val seen = path.map { SeekMath.positionMs(SeekMath.fraction(it, width), duration) }
        assertEquals(listOf(20_000L, 120_000L, 200_000L, 0L, 180_000L), seen)
    }

    @Test
    fun unknownLengthOrEmptyBarNeverSeeksPastZero() {
        assertEquals(0L, SeekMath.positionMs(0.7f, 0))
        assertEquals(0f, SeekMath.fraction(30f, 0f))
    }

    @Test
    fun waveAndTrackMeetAtTheThumbWithoutOverlap() {
        listOf(0f, 0.001f, 0.37f, 0.999f, 1f, 1.2f, -0.1f).forEach { f ->
            val s = SeekMath.split(width, f)
            assertEquals("wave ends where the track starts ($f)", s.playedEnd, s.lineStart)
            assertEquals(width, s.lineEnd)
            assert(s.playedEnd in 0f..width)
        }
        assertEquals(0f, SeekMath.split(width, 0f).playedEnd)       // start: no wave, full track
        assertEquals(width, SeekMath.split(width, 1f).lineStart)  // end: full wave, no track
    }
}
