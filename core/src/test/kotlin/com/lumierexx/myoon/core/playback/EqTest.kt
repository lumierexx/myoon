// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EqTest {
    private val centers = listOf(60f, 230f, 910f, 3_600f, 14_000f)
    private val range = -1500..1500

    @Test
    fun presetsFollowTheirCurveOnTheDevicesBands() {
        assertEquals(List(5) { 0 }, Eq.levels(EqSettings(preset = EqPreset.Normal), centers, range))
        val bass = Eq.levels(EqSettings(preset = EqPreset.Bass), centers, range)
        assertEquals(600, bass[0])
        assertTrue(bass[1] in 100..400)
        assertEquals(0, bass[4])
    }

    @Test
    fun customLevelsAreClampedToTheDeviceRange() {
        val s = EqSettings(preset = EqPreset.Custom, custom = listOf(2000, -300))
        assertEquals(listOf(1500, -300, 0, 0, 0), Eq.levels(s, centers, range))
        assertEquals(listOf(300, -150, 0), Eq.decode(Eq.encode(listOf(300, -150, 0))))
    }

    @Test
    fun headroomOnlyWhenOnAndForRaisedBands() {
        assertEquals(0f, Eq.headroomDb(EqSettings(enabled = false, bass = 1000), listOf(600)), 0f)
        assertEquals(6f, Eq.headroomDb(EqSettings(enabled = true), listOf(600, -200)), 0.001f)
        assertEquals(0f, Eq.headroomDb(EqSettings(enabled = true, bass = 500), listOf(-200)), 0.001f)
    }
}
