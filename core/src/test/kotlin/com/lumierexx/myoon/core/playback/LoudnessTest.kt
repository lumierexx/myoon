// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class LoudnessTest {
    @Test
    fun loudSongsGoDownQuietOnesUpCapped() {
        assertEquals(-6.5f, Loudness.gainDb(6.5f, true), 0.001f)
        assertEquals(3f, Loudness.gainDb(-3f, true), 0.001f)
        assertEquals(Loudness.MAX_BOOST_DB, Loudness.gainDb(-20f, true), 0.001f)
        assertEquals(-Loudness.MAX_CUT_DB, Loudness.gainDb(30f, true), 0.001f)
    }

    @Test
    fun offOrUnknownKeepsTheSongsLevel() {
        assertEquals(0f, Loudness.gainDb(6f, false), 0f)
        assertEquals(0f, Loudness.gainDb(null, true), 0f)
        assertEquals(Loudness.Split(1f, 0), Loudness.split(0f))
    }

    @Test
    fun cutIsVolumeBoostIsEnhancerAndHeadroomComesOff() {
        val cut = Loudness.split(-6f)
        assertEquals(0.501f, cut.volume, 0.001f)
        assertEquals(0, cut.boostMb)
        assertEquals(Loudness.Split(1f, 300), Loudness.split(3f))
        // A 4 dB equalizer band turns a 3 dB boost into a 1 dB cut.
        assertEquals(0.891f, Loudness.split(3f, headroomDb = 4f).volume, 0.001f)
    }
}
