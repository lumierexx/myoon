// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerMotionTest {
    @Test
    fun aShortPullSpringsBackAndALongOneOrAFlingGoesOn() {
        assertFalse(MotionMath.opens(0.2f, wasOpen = false, velocityY = 0f, fling = 1_000f))
        assertTrue(MotionMath.opens(0.3f, wasOpen = false, velocityY = 0f, fling = 1_000f))
        assertTrue(MotionMath.opens(0.8f, wasOpen = true, velocityY = 0f, fling = 1_000f))
        assertFalse(MotionMath.opens(0.7f, wasOpen = true, velocityY = 0f, fling = 1_000f))
        // The fling's direction wins over the distance.
        assertTrue(MotionMath.opens(0.05f, wasOpen = false, velocityY = -2_000f, fling = 1_000f))
        assertFalse(MotionMath.opens(0.95f, wasOpen = true, velocityY = 2_000f, fling = 1_000f))
    }

    @Test
    fun aSwipeChangesTheSongOnlyFarOrFastEnoughAndWhereThereIsOne() {
        fun go(offset: Float, v: Float = 0f, prev: Boolean = true, next: Boolean = true) =
            MotionMath.swipe(offset, 1_000f, v, 1_500f, prev, next)
        assertEquals(1, go(-300f))
        assertEquals(-1, go(300f))
        assertEquals(0, go(-200f))
        assertEquals(1, go(-50f, v = -3_000f))
        // Thrown back the other way: stay.
        assertEquals(0, go(-400f, v = 3_000f))
        assertEquals(0, go(-600f, next = false))
        assertEquals(0, go(600f, prev = false))
        assertEquals(0, go(0f, v = -3_000f))
    }

    @Test
    fun aCoverWithoutANeighbourOnlyGivesALittle() {
        val swipe = CoverSwipe()
        swipe.start()
        swipe.dragBy(-100f, hasPrevious = true, hasNext = false)
        assertEquals(-20f, swipe.offset, 0.01f)
        swipe.dragBy(200f, hasPrevious = true, hasNext = false)
        assertEquals(100f, swipe.offset, 0.01f)
    }
}
