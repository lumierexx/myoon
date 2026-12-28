// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

/** The rays of Panggung as numbers: where they are, how far they reach, what is lit. */
class BeamsTest {
    private val arc = ArcTrack.under(Offset(360f, 0f), 480f, 24f, 370f)
    private val beams = Beams(arc, 1f)
    private val loud = { _: Float -> 1f }

    @Test
    fun theyStandAlongTheEdgeAtEvenDistances() {
        val step = arc.radius * -arc.sweepDeg * PI.toFloat() / 180 / beams.gaps
        assertEquals(Beams.GAP, step, 0.2f)
        assertEquals(arc.pointAt(0f).x, beams.centre.x + beams.cosines[0] * arc.radius, 0.1f)
        assertEquals(arc.pointAt(1f).x, beams.centre.x + beams.cosines.last() * arc.radius, 0.1f)
        assertTrue("below the middle", beams.sines.all { it > 0 })
        // A very wide or a very small bar has neither thousands of rays nor hardly any.
        assertEquals(160, Beams(ArcTrack.under(Offset(4_000f, 0f), 5_000f, 24f, 4_000f), 1f).gaps)
        assertEquals(12, Beams(ArcTrack.under(Offset(20f, 0f), 30f, 5f, 35f), 1f).gaps)
    }

    @Test
    fun whatIsPlayedShinesAndReachesFurther() {
        beams.reach(loud, 1f, 0.5f, 0f)
        val here = beams.gaps / 2
        for (i in 0..beams.gaps) when {
            i < here - 1 -> assertEquals("$i", 1f, beams.played[i], 0f)
            i > here + 1 -> assertEquals("$i", 0f, beams.played[i], 0f)
        }
        val before = beams.lengths.copyOf()
        beams.reach(loud, 1f, 1f, 0f)
        for (i in here + 8..beams.gaps - 8) assertTrue("$i", beams.lengths[i] > before[i] * 1.4f)
        // The white ray has its place to itself, and the ones beside it lie low.
        beams.reach(loud, 1f, 0.5f, 0f)
        assertEquals(0f, beams.there[here], 0.5f)
        assertTrue(beams.lengths[here - 1] < beams.lengths.max() * 0.5f)
    }

    @Test
    fun theyFollowTheSoundAndRestWithoutIt() {
        beams.reach(null, 1f, 0.3f, 0f)
        assertTrue(beams.lengths.all { it == Beams.SHORT })
        beams.reach({ 0f }, 1f, 0.3f, 0f)
        assertTrue(beams.lengths.all { it == Beams.SHORT })
        beams.reach({ 0.3f }, 1f, 1f, 0f)
        val soft = beams.lengths.copyOf()
        beams.reach(loud, 1f, 1f, 0f)
        for (i in soft.indices) assertTrue(beams.lengths[i] > soft[i])
        assertTrue(beams.lengths.max() <= Beams.SHORT + Beams.LONG)
        // Bass is in the middle: only there do they reach out.
        beams.reach({ x -> if (x in 0.4f..0.6f) 1f else 0f }, 1f, 1f, 0f)
        assertEquals(Beams.SHORT, beams.lengths[beams.gaps / 4], 0f)
        assertTrue(beams.lengths[beams.gaps / 2] > Beams.SHORT)
        // Low under a finger, so that it is seen where one points.
        beams.reach(loud, 1f, 1f, 1f)
        assertTrue(beams.lengths.max() < Beams.SHORT + Beams.LONG * 0.5f)
    }

    @Test
    fun aFullTurnOfTheSwayIsNoJump() {
        beams.reach(loud, 0f, 0.4f, 0f)
        val start = beams.lengths.copyOf()
        beams.reach(loud, 2 * PI.toFloat(), 0.4f, 0f)
        assertArrayEquals(start, beams.lengths, 0.01f)
    }
}
