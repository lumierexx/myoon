// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.playback

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BeatTest {
    private data class Window(val timeUs: Long, val power: Float, val bass: Float)

    private val rate = 48_000

    private fun stereo(seconds: Double, wave: (Double) -> Double): ShortArray {
        val n = (seconds * rate).toInt()
        return ShortArray(n * 2) { (wave((it / 2).toDouble() / rate) * 32_767).toInt().coerceIn(-32_768, 32_767).toShort() }
    }

    private fun listen(sound: ShortArray, chunk: Int = 4_608): List<Window> {
        val out = mutableListOf<Window>()
        val ear = PcmEar { t, _, all, bass -> out += Window(t, all, bass) }
        ear.configure(rate, 2)
        var at = 0
        while (at < sound.size) {
            val part = sound.copyOfRange(at, minOf(at + chunk, sound.size))
            ear.hear(at / 2 * 1_000_000L / rate, part, part.size)
            at += chunk
        }
        return out
    }

    private fun PcmEar.hear(timeUs: Long, samples: ShortArray, count: Int) =
        hear(timeUs, ByteBuffer.allocate(count * 2).order(ByteOrder.nativeOrder()).apply { asShortBuffer().put(samples, 0, count) })

    private fun db(power: Float) = 10 * log10(power)

    private fun kicks(bpm: Int, level: Double = 0.8): (Double) -> Double = { t ->
        val since = t % (60.0 / bpm)
        level * exp(-since / 0.09) * sin(2 * PI * 55 * since) + level * 0.15 * sin(2 * PI * 900 * t)
    }

    @Test
    fun measuresLoudnessAndTellsBassFromTheRest() {
        val low = listen(stereo(1.0) { 0.5 * sin(2 * PI * 60 * it) }).drop(10)
        val high = listen(stereo(1.0) { 0.5 * sin(2 * PI * 2_000 * it) }).drop(10)
        assertEquals(-9f, low.map { db(it.power) }.average().toFloat(), 0.3f)
        assertEquals(-9f, high.map { db(it.power) }.average().toFloat(), 0.3f)
        assertTrue("60 Hz is bass", low.all { it.bass > it.power * 0.4f })
        assertTrue("2 kHz is not", high.all { it.bass < it.power * 0.001f })
    }

    @Test
    fun windowsDoNotDependOnTheBufferSize() {
        val sound = stereo(0.7, kicks(120))
        val a = listen(sound, chunk = 4_608)
        val b = listen(sound, chunk = 334)
        assertEquals(35, a.size)
        assertEquals(a.map { it.power to it.bass }, b.map { it.power to it.bass })
        a.zip(b).forEach { (x, y) -> assertTrue("$x $y", kotlin.math.abs(x.timeUs - y.timeUs) <= 40) }
    }

    @Test
    fun aJumpInTimeStartsAFreshWindow() {
        val out = mutableListOf<Long>()
        val ear = PcmEar { t, _, _, _ -> out += t }
        ear.configure(rate, 2)
        val half = ShortArray(960)
        ear.hear(0, half, half.size)
        ear.hear(5_000_000, half, half.size)
        assertEquals("two halves from different places are not one window", emptyList<Long>(), out)
        ear.hear(5_010_000, half, half.size)
        assertEquals(listOf(5_000_000L), out)
    }

    @Test
    fun kicksMoveTheLightAndItRestsBetweenThem() {
        for (level in listOf(0.8, 0.08)) {
            val beat = BassBeat()
            val values = listen(stereo(8.0, kicks(120, level))).map { it.timeUs / 1000 to beat.next(it.bass) }.filter { it.first >= 3_000 }
            val onKick = values.groupBy { it.first / 500 }.values.map { b -> b.maxOf { it.second } }
            val before = values.filter { it.first % 500 >= 460 }.map { it.second }
            assertTrue("level $level: weakest kick ${onKick.min()}", onKick.min() > 0.75f)
            assertTrue("level $level: rest ${before.max()}", before.max() < 0.3f)
        }
    }

    @Test
    fun aHeldNoteAndSilenceDoNotKeepTheLightOn() {
        val held = BassBeat()
        val note = listen(stereo(5.0) { 0.6 * sin(2 * PI * 50 * it) }).map { held.next(it.bass) }
        assertTrue("held ${note.takeLast(50).max()}", note.takeLast(50).max() < 0.1f)
        val silent = BassBeat()
        assertEquals(0f, listen(ShortArray(rate * 2)).maxOf { silent.next(it.bass) })
        // A barely audible rumble is not blown up.
        val rumble = BassBeat()
        val r = listen(stereo(4.0, kicks(120, 0.003))).map { rumble.next(it.bass) }
        assertTrue("rumble ${r.max()}", r.max() < 0.25f)
    }

    @Test
    fun theScreenGetsTheBeatThatSoundsNowNotTheOneInTheBuffer() {
        val track = BeatTrack()
        for (i in 0..50) track.put(1_000_000L + i * 20_000, if (i == 25) 1f else 0f)
        assertEquals("not running", 0f, track.at(0))
        track.running(true, 0)
        track.position(1_000_000, 0)
        assertEquals(0f, track.at(0))
        assertEquals(1f, track.at(500_000_000), 0.001f)
        assertEquals(0.5f, track.at(490_000_000), 0.001f)
        // Newer position from the player wins over counting on.
        track.position(1_500_000, 510_000_000)
        assertEquals(1f, track.at(510_000_000), 0.001f)
        // Paused: rest. Resumed: carries on from where it stopped.
        track.running(false, 510_000_000)
        assertEquals(0f, track.at(900_000_000))
        track.running(true, 2_000_000_000)
        assertEquals(0.5f, track.at(2_010_000_000), 0.001f)
        track.clear()
        assertEquals(0f, track.at(2_010_000_000))
    }

    @Test
    fun theRingKeepsTheNewestBeats() {
        val track = BeatTrack(size = 16)
        for (i in 0 until 100) track.put(i * 20_000L, i / 100f)
        track.running(true, 0)
        track.position(99 * 20_000L, 0)
        assertEquals(0.99f, track.at(0), 0.001f)
        track.position(90 * 20_000L, 0)
        assertEquals(0.90f, track.at(0), 0.001f)
        track.position(10 * 20_000L, 0)
        assertEquals("already overwritten", 0f, track.at(0))
    }

    @Test
    fun floatAndForeignByteOrderSoundTheSameAndTheBufferIsLeftAlone() {
        val sound = stereo(0.2, kicks(120))
        val out = List(3) { mutableListOf<Float>() }
        val foreign = if (ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN) ByteOrder.BIG_ENDIAN else ByteOrder.LITTLE_ENDIAN
        val shorts = ByteBuffer.allocateDirect(sound.size * 2).order(ByteOrder.nativeOrder()).also { it.asShortBuffer().put(sound) }
        // The same bytes under the other label: the speaker takes them in the phone's own order either way.
        val labelled = shorts.duplicate().order(foreign)
        val floats = ByteBuffer.allocateDirect(sound.size * 4 + 8).order(ByteOrder.nativeOrder())
        floats.position(8)
        sound.forEach { floats.putFloat(it / 32_768f) }
        floats.position(8)
        for ((i, b) in listOf(shorts, labelled, floats).withIndex()) {
            val at = b.position()
            PcmEar { _, _, all, bass -> out[i] += all; out[i] += bass }.apply { configure(rate, 2) }.hear(0, b, float = i == 2)
            assertEquals(at, b.position())
        }
        assertEquals(20, out[0].size)
        assertEquals(out[0], out[1])
        out[0].zip(out[2]).forEach { (a, b) -> assertEquals(a, b, 1e-6f) }
    }

    @Test
    fun theScreenNeverSeesAHalfWrittenBeat() {
        val track = BeatTrack(size = 8)
        val done = AtomicBoolean()
        track.running(true, 0)
        // Every beat and the position that goes with it: 1.0 at even times, clear and refill all the time.
        val writer = thread {
            for (i in 1..400_000L) {
                track.put(i * 20_000, 1f)
                track.position(i * 20_000, 0)
                if (i % 5 == 0L) track.clear()
            }
            done.set(true)
        }
        var seen = 0
        while (!done.get()) {
            val v = track.at(0)
            assertTrue("$v", v == 0f || v == 1f)
            seen++
        }
        writer.join()
        assertTrue(seen > 0)
    }

    @Test
    fun aDamagedFileIsHeardAsSilenceNotAsNothingEverAfter() {
        val b = ByteBuffer.allocateDirect(rate * 2 * 4).order(ByteOrder.nativeOrder())
        for (i in 0 until rate * 2) b.putFloat(when (i) { 700 -> Float.NaN; 900 -> Float.POSITIVE_INFINITY; else -> 0.25f })
        b.flip()
        val steps = mutableListOf<Int>()
        val meter = SoundPrint.Meter { step, level -> steps += step; assertTrue(level != 0.toByte()) }
        val beat = BassBeat()
        PcmEar { t, d, all, bass ->
            assertTrue("$all $bass ${beat.next(bass)}", all.isFinite() && bass.isFinite())
            meter.add(t, d, all)
        }.apply { configure(rate, 2) }.hear(0, b, float = true)
        meter.close()
        assertEquals(listOf(0, 1), steps)
    }
}
