// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The seek bar bent along an arc (Busur) and round a full circle. */
class ArcTrackTest {
    private val bowl = ArcTrack.bowl(middle = 500f, bottom = 900f, radius = 850f, halfWidth = 440f)
    private val ring = ArcTrack.ring(Offset(500f, 500f), 300f)

    @Test
    fun theBowlRunsLeftToRightThroughItsLowestPoint() {
        assertEquals(60f, bowl.pointAt(0f).x, 0.1f)
        assertEquals(Offset(500f, 900f).x, bowl.pointAt(0.5f).x, 0.1f)
        assertEquals(900f, bowl.pointAt(0.5f).y, 0.1f)
        assertEquals(940f, bowl.pointAt(1f).x, 0.1f)
        assertEquals("both ends at the same height", bowl.pointAt(0f).y, bowl.pointAt(1f).y, 0.1f)
    }

    @Test
    fun theRingStartsAtTheTopAndRunsClockwise() {
        assertEquals(200f, ring.pointAt(0f).y, 0.1f)
        assertEquals(800f, ring.pointAt(0.25f).x, 0.1f)
        assertEquals(800f, ring.pointAt(0.5f).y, 0.1f)
        assertEquals(200f, ring.pointAt(0.75f).x, 0.1f)
    }

    @Test
    fun everyPlaceIsFoundAgainAlsoBesideTheLine() {
        for (track in listOf(bowl, ring)) for (i in 1..99) {
            val f = i / 100f
            val p = track.pointAt(f)
            val outside = p + (p - track.center) * 0.05f
            assertEquals(f, track.fraction(p), 0.001f)
            assertEquals(f, track.fraction(outside), 0.001f)
            assertEquals(track.radius * 0.05f, track.distance(outside), 0.5f)
        }
    }

    @Test
    fun pastAnEndTheBowlStaysAtThatEnd() {
        assertEquals(0f, bowl.fraction(Offset(0f, 600f)), 0f)
        assertEquals(1f, bowl.fraction(Offset(1000f, 600f)), 0f)
        assertEquals(30f, bowl.distance(bowl.pointAt(1f) + Offset(24f, -18f)), 1f)
        // Above the circle's middle, where neither end is near.
        assertTrue(bowl.distance(Offset(500f, -700f)) > 400f)
    }

    @Test
    fun aFingerOnTheRingStopsAtTheTopInsteadOfJumping() {
        val nearEnd = ring.pointAt(0.97f)
        val pastTop = ring.pointAt(0.03f)
        assertEquals(1f, ring.follow(0.97f, pastTop), 0f)
        assertEquals(0f, ring.follow(0.03f, nearEnd), 0f)
        assertEquals("from the end back again", 0.9f, ring.follow(1f, ring.pointAt(0.9f)), 0.001f)
    }

    @Test
    fun onlyMovingAlongTheLineIsSeeking() {
        assertTrue(bowl.isAlong(bowl.pointAt(0.5f), Offset(20f, 6f)))
        assertFalse("pulling Pemutar down", bowl.isAlong(bowl.pointAt(0.5f), Offset(4f, 20f)))
        assertTrue("down the side of the ring", ring.isAlong(ring.pointAt(0.25f), Offset(2f, 20f)))
        assertFalse(ring.isAlong(ring.pointAt(0.25f), Offset(20f, 2f)))
    }

    @Test
    fun nothingBreaksWithoutASize() {
        val none = ArcTrack.bowl(0f, 0f, 0f, 0f)
        assertEquals(0f, none.fraction(Offset(3f, 3f)), 0f)
    }
}
