// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.theme

import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.TwoWayConverter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionTest {
    private val float = TwoWayConverter<Float, AnimationVector1D>({ AnimationVector1D(it) }, { it.value })

    /** From 0 to 1, one value for every millisecond until it has arrived. */
    private fun way(spec: FiniteAnimationSpec<Float>): List<Float> {
        val v = spec.vectorize(float)
        val from = AnimationVector1D(0f)
        val to = AnimationVector1D(1f)
        val ms = v.getDurationNanos(from, to, from) / 1_000_000
        return (0..ms).map { v.getValueFromNanos(it * 1_000_000, from, to, from).value }
    }

    private val all get() = listOf(way(Motion.small()), way(Motion.screen()), way(Motion.follow(0.001f)))

    @Test
    fun nothingBouncesOrTurnsBack() = all.forEach { way ->
        way.zipWithNext { a, b -> assertTrue("$a, then $b", b >= a - 0.0001f) }
        assertTrue(way.max() <= 1.0001f)
        assertEquals(1f, way.last(), 0.002f)
    }

    @Test
    fun itAnswersAtOnceAndSlowsDownTowardsTheEnd() {
        for (way in listOf(way(Motion.small()), way(Motion.screen()))) {
            assertTrue("two frames later it has clearly moved: ${way[33]}", way[33] > 0.1f)
            assertTrue("most of it is done in half the time", way[way.size / 2] > 0.8f)
        }
    }

    @Test
    fun howLongThingsTake() {
        assertTrue(way(Motion.small()).size in 150..201)
        assertTrue(way(Motion.screen()).size in 250..351)
        // A spring ends slowly: all but a hundredth of the way counts.
        assertTrue(way(Motion.follow(0.001f)).indexOfFirst { it > 0.99f } in 250..350)
    }
}
