// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.playback

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundWaveTest {
    private val rate = 48_000

    private fun levels(seconds: Double = 0.5, wave: (Double) -> Double): FloatArray {
        val bands = Bands().apply { configure(rate) }
        val n = (seconds * rate).toInt()
        val out = FloatArray(Bands.BANDS)
        for (i in 0 until n) bands.sample(wave(i.toDouble() / rate).toFloat())
        bands.take(n, out)
        // Once more, with the filters settled.
        for (i in n until 2 * n) bands.sample(wave(i.toDouble() / rate).toFloat())
        bands.take(n, out)
        return out
    }

    private fun tone(hz: Double, level: Double): (Double) -> Double = { level * sin(2 * PI * hz * it) }

    private fun SoundWave.run(levels: FloatArray, seconds: Float, on: Boolean = true) = repeat((seconds * 60).toInt()) { advance(levels, 1 / 60f, on) }

    /** Something like a mix: every band with its usual share. */
    private fun mix(level: Double): (Double) -> Double = { t ->
        level * (0.5 * sin(2 * PI * 60 * t) + 0.35 * sin(2 * PI * 190 * t) + 0.28 * sin(2 * PI * 450 * t) + 0.2 * sin(2 * PI * 1_100 * t) + 0.13 * sin(2 * PI * 2_900 * t) + 0.08 * sin(2 * PI * 7_000 * t))
    }

    @Test
    fun eachToneLiftsItsOwnBand() {
        for ((band, hz) in listOf(50.0, 180.0, 440.0, 1_100.0, 2_900.0, 9_000.0).withIndex()) {
            val l = levels(wave = tone(hz, 0.1))
            assertTrue("$hz: ${l.toList()}", l[band] > 0.3f)
        }
        assertTrue("deep sounds stay out of the bright end", levels(wave = tone(50.0, 0.1)).let { it[0] > it[5] + 0.5f })
    }

    @Test
    fun aLoudPartIsAliveAndASoftOneGentle() {
        val loud = SoundWave().apply { run(levels(wave = mix(0.7)), 3f) }
        val soft = SoundWave().apply { run(levels(wave = mix(0.05)), 3f) }
        assertTrue("loud ${loud.heights.max()}", loud.heights.max() > 0.55f)
        assertTrue("soft ${soft.heights.max()}", soft.heights.max() in 0.03f..0.35f)
        assertTrue("clearly apart", loud.heights.average() > soft.heights.average() * 2.5)
    }

    @Test
    fun silenceLiesStill() {
        val wave = SoundWave().apply { run(levels { 0.0 }, 5f) }
        assertEquals(0f, wave.heights.max(), 0f)
        // Hiss at -75 dB is silence too.
        val noise = java.util.Random(3)
        wave.run(levels { noise.nextGaussian() * 0.00018 }, 5f)
        assertEquals(0f, wave.heights.max(), 0f)
    }

    @Test
    fun itNeverFlashes() {
        val wave = SoundWave()
        val loud = levels(wave = mix(0.8))
        val none = FloatArray(Bands.BANDS)
        var before = wave.heights.clone()
        var down = 0f
        var up = 0f
        // The worst there is: full sound and nothing in turn, eight times a second.
        for (frame in 0 until 600) {
            wave.advance(if (frame / 4 % 2 == 0) loud else none, 1 / 60f, on = true)
            for (p in wave.heights.indices) {
                up = maxOf(up, wave.heights[p] - before[p])
                down = maxOf(down, before[p] - wave.heights[p])
            }
            before = wave.heights.clone()
        }
        assertTrue("up $up", up < 0.2f)
        assertTrue("sinks slowly: $down", down < 0.07f)
    }

    @Test
    fun afterAPauseItSinksWithinSixTenthsAndIsDone() {
        val wave = SoundWave()
        val loud = levels(wave = mix(0.7))
        wave.run(loud, 2f)
        val top = wave.heights.max()
        wave.run(loud, 0.3f, on = false)
        assertTrue("half way ${wave.heights.max()} of $top", wave.heights.max() in top * 0.2f..top * 0.8f)
        assertTrue(!wave.still)
        wave.run(loud, 0.35f, on = false)
        assertTrue(wave.still)
        assertEquals(0f, wave.heights.max(), 0f)
    }

    @Test
    fun theLineEndsAreAtRestAndNeighboursStayClose() {
        val wave = SoundWave().apply { run(levels(wave = tone(60.0, 0.5)), 2f) }
        assertEquals(0f, wave.heights.first(), 0.001f)
        assertEquals(0f, wave.heights.last(), 0.001f)
        for (p in 1 until SoundWave.POINTS) assertTrue(abs(wave.heights[p] - wave.heights[p - 1]) < 0.3f)
        assertTrue("bass lifts the middle", wave.heights[12] > wave.heights[3])
    }

    @Test
    fun aLateFrameDoesNotMakeItJump() {
        val loud = levels(wave = mix(0.7))
        val wave = SoundWave().apply { run(loud, 2f) }
        val before = wave.heights.clone()
        wave.advance(loud, 5f, on = true)
        for (p in before.indices) assertTrue(abs(before[p] - wave.heights[p]) < 0.15f)
    }

    /** From the buffers to the screen: only while it looks, and at the time it sounds. */
    @Test
    fun theScreenGetsTheBandsThatSoundNow() {
        val track = BeatTrack()
        lateinit var ear: PcmEar
        ear = PcmEar { t, _, _, _ -> track.put(t, 0f, ear.levels) }
        ear.configure(rate, 2)
        val second = java.nio.ByteBuffer.allocate(rate * 4).order(java.nio.ByteOrder.nativeOrder())
        for (i in 0 until rate) (tone(60.0, 0.4)(i.toDouble() / rate) * 32_767).toInt().toShort().let { second.putShort(it).putShort(it) }
        second.flip()
        val out = FloatArray(Bands.BANDS)
        track.running(true, 0)
        ear.hear(0, second)
        track.position(900_000, 0)
        assertTrue("nobody had asked", !track.watched(0))
        track.levels(0, out)
        assertEquals(0f, out.max(), 0f)
        assertTrue(track.watched(500_000_000) && !track.watched(1_500_000_000))
        ear.detailed = true
        ear.hear(1_000_000, second)
        track.position(1_900_000, 0)
        track.levels(0, out)
        assertTrue("${out.toList()}", out[0] > 0.6f && out[5] < 0.2f)
        track.running(false, 0)
        track.levels(0, out)
        assertEquals("paused", 0f, out.max(), 0f)
    }
}
