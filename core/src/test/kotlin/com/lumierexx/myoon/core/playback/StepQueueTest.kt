// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.playback

import java.lang.management.ManagementFactory
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StepQueueTest {
    private class Notes : StepQueue.Reader {
        val all = mutableListOf<String>()
        override fun onStarted(id: String) { all += "+$id" }
        override fun onStep(id: String, step: Int, level: Byte) { all += "$id$step=$level" }
        override fun onStopped(id: String) { all += "-$id" }
    }

    @Test
    fun everythingArrivesInOrderAndWhatDoesNotFitIsLost() {
        val q = StepQueue(size = 4)
        val notes = Notes()
        assertTrue(q.started("a") && q.step("a", 0, 7))
        assertTrue(q.halfFull)
        q.drain(notes)
        assertFalse(q.halfFull)
        assertTrue(q.stopped("a") && q.started("b") && q.step("b", 3, 9) && q.step("b", 4, 9))
        assertFalse("full", q.step("b", 5, 9))
        q.drain(notes)
        q.drain(notes)
        assertTrue(q.stopped("b"))
        q.drain(notes)
        assertEquals(listOf("+a", "a0=7", "-a", "+b", "b3=9", "b4=9", "-b"), notes.all)
    }

    @Test
    fun oneThreadAddsWhileAnotherTakes() {
        val q = StepQueue(size = 64)
        val total = 200_000
        val writer = thread { for (i in 0 until total) while (!q.step(if (i % 2 == 0) "a" else "b", i, (i % 100).toByte())) Thread.onSpinWait() }
        var next = 0
        val check = object : StepQueue.Reader {
            override fun onStarted(id: String) = error("never")
            override fun onStopped(id: String) = error("never")
            override fun onStep(id: String, step: Int, level: Byte) {
                assertEquals(next, step)
                assertEquals((next % 100).toByte(), level)
                assertEquals(if (next % 2 == 0) "a" else "b", id)
                next++
            }
        }
        while (next < total) q.drain(check)
        writer.join()
    }

    /** What runs for every buffer on the audio thread: listening, the beat, the step and the hand-over. */
    @Test
    fun listeningAllocatesNothing() {
        val threads = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
        val q = StepQueue()
        val beat = BassBeat()
        val track = BeatTrack()
        val meter = SoundPrint.Meter { step, level -> q.step("song", step, level) }
        val levels = FloatArray(Bands.BANDS)
        val ear = PcmEar { t, d, all, bass ->
            meter.add(t, d, all)
            track.put(t, beat.next(bass), levels)
        }
        ear.configure(48_000, 2)
        // The wave too.
        ear.detailed = true
        val buffer = ByteBuffer.allocateDirect(19_200).order(ByteOrder.nativeOrder())
        for (i in 0 until 9_600) buffer.putShort((8_000 * sin(i / 40.0)).toInt().toShort())
        buffer.flip()
        var at = 0L
        fun play(buffers: Int) = repeat(buffers) {
            ear.hear(at, buffer)
            track.position(at, 0)
            at += 100_000
        }
        play(200)
        val id = Thread.currentThread().id
        val before = threads.getThreadAllocatedBytes(id)
        play(1_000)
        val used = threads.getThreadAllocatedBytes(id) - before
        // Asking costs a few bytes itself; a single object per buffer would be 16,000.
        assertTrue("$used bytes in 1000 buffers", used < 4_000)
    }
}
