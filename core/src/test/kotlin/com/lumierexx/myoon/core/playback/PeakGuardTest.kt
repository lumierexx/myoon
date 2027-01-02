// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.playback

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PeakGuardTest {
    private val rate = 48_000
    private val delay = PeakGuard.DELAY

    /** [song] is one array per channel. What comes out, with what was held at the end. */
    private fun guarded(song: Array<FloatArray>, block: Int = 32, guard: PeakGuard = PeakGuard(rate, song.size)): Array<FloatArray> {
        val out = Array(song.size) { FloatArray(song[0].size) }
        val x = Array(song.size) { FloatArray(delay) }
        var at = 0
        var done = 0
        fun take(count: Int) {
            for (ch in x.indices) x[ch].copyInto(out[ch], done, 0, count)
            done += count
        }
        while (at < song[0].size) {
            val n = min(block, song[0].size - at)
            for (ch in x.indices) song[ch].copyInto(x[ch], 0, at, at + n)
            at += n
            take(guard.run(x, n))
        }
        assertEquals(song[0].size, done + guard.held)
        take(guard.drain(x))
        assertEquals(song[0].size, done)
        return out
    }

    /** Loud and soft places by turns, up to eight times too loud. */
    private fun wild(frames: Int, channels: Int): Array<FloatArray> {
        val random = Random(3)
        var level = 1f
        val song = Array(channels) { FloatArray(frames) }
        for (n in 0 until frames) {
            if (random.nextInt(300) == 0) level = random.nextFloat() * if (random.nextBoolean()) 8f else 0.9f
            for (ch in song) ch[n] = level * (random.nextFloat() * 2 - 1)
        }
        return song
    }

    /** The rule written down plainly: every frame looks at the 64 before it again. */
    private fun plainly(song: Array<FloatArray>): Array<FloatArray> {
        val frames = song[0].size
        val need = DoubleArray(frames + delay) { n -> if (n < frames) min(1.0, 0.985 / song.maxOf { abs(it[n]) }) else 1.0 }
        val k = 1 - exp(-1 / (0.150 * rate))
        val r = DoubleArray(need.size)
        for (n in need.indices) {
            val before = if (n == 0) 1.0 else r[n - 1]
            val up = before + (1 - before) * k
            r[n] = min((maxOf(0, n - delay)..n).minOf { need[it] }, if (up > 0.99999) 1.0 else up)
        }
        return Array(song.size) { ch -> FloatArray(frames) { n -> (song[ch][n] * (n..n + delay).sumOf { r[it] } / (delay + 1)).toFloat() } }
    }

    @Test
    fun itDoesWhatTheRuleSays() {
        for (channels in listOf(1, 2, 6)) {
            val song = wild(30_000, channels)
            val expected = plainly(song)
            val out = guarded(song)
            for (ch in song.indices) assertArrayEquals(expected[ch], out[ch], 1e-6f)
        }
    }

    @Test
    fun nothingEverPassesTheLimit() {
        val out = guarded(wild(400_000, 2))
        val top = out.maxOf { ch -> ch.maxOf { abs(it) } }
        assertTrue("$top", top <= 0.985001f)
        assertTrue("$top", top > 0.98f)
    }

    @Test
    fun theBlocksDoNotMatter() {
        val song = wild(5_000, 2)
        val one = guarded(song, 1)
        for (block in listOf(7, 32, 64)) for (ch in 0..1) assertArrayEquals(one[ch], guarded(song, block)[ch], 0f)
    }

    @Test
    fun whatIsNotTooLoudIsNotTouched() {
        val song = arrayOf(FloatArray(20_000) { 0.985f * sin(it / 9f) })
        assertArrayEquals(song[0], guarded(song)[0], 0f)
    }

    @Test
    fun aSongShorterThanTheDelayIsGuardedToo() {
        for (frames in listOf(1, 10, 63, 64, 65)) {
            val out = guarded(arrayOf(FloatArray(frames) { if (it % 2 == 0) 3f else -3f }))
            assertTrue("$frames", out[0].all { abs(it) in 0.9f..0.985001f })
        }
    }

    /** Calm: what comes is the song itself. Its peaks are let through, and the way back to full volume is straight. */
    @Test
    fun calmItReturnsToFullVolumeIn30Milliseconds() {
        val guard = PeakGuard(rate, 1)
        guarded(arrayOf(FloatArray(5_000) { 2f }), guard = guard)
        assertTrue(!guard.still)
        guard.calm = true
        val out = guarded(arrayOf(FloatArray(4_000) { 1f }), guard = guard)[0]
        assertTrue(guard.still)
        assertTrue("${out[0]}", out[0] in 0.49f..0.6f)
        for (n in 1 until out.size) assertTrue("$n", out[n] >= out[n - 1] && out[n] - out[n - 1] < 0.0006f)
        assertEquals(0.75f, out[720], 0.03f)
        assertEquals(1f, out[1_600], 0f)
    }

    @Test
    fun afterAnotherPlaceOfTheSongNothingIsLeft() {
        val guard = PeakGuard(rate, 1)
        val x = arrayOf(FloatArray(delay) { 4f })
        guard.run(x, 50)
        guard.dropHeld()
        assertEquals(0, guard.held)
        assertEquals(0, guard.drain(x))
        guard.run(arrayOf(FloatArray(delay) { 4f }), 50)
        guard.clear()
        assertEquals(0, guard.held)
        assertTrue(guard.still)
        val song = arrayOf(FloatArray(300) { 0.9f })
        assertArrayEquals(song[0], guarded(song, guard = guard)[0], 0f)
    }
}
