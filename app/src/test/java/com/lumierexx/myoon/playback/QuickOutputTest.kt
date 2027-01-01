// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioOutput
import java.lang.reflect.Proxy
import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@UnstableApi
class QuickOutputTest {
    @Test
    fun shortBufferAppliesOnlyOnChangeAndRestoresEachOutputsOriginalSize() {
        var quick = false
        val sizes = mutableListOf<Int>()
        val input = ByteBuffer.allocate(4)
        fun output(rate: Int, frames: Long) = QuickOutput(speaker(rate, frames), { quick }) { sizes += it }
        val first = output(48_000, 12_000L)
        assertTrue(first.write(input, 1, 0L))
        quick = true
        repeat(2) { assertTrue(first.write(input, 1, 0L)) }
        val second = output(44_100, 11_000L)
        assertTrue(second.write(input, 1, 0L))
        quick = false
        assertTrue(first.write(input, 1, 0L))
        assertTrue(second.write(input, 1, 0L))
        assertEquals(listOf(5_760, 5_292, 12_000, 11_000), sizes)
    }

    @Test
    fun anAlreadyShortBufferKeepsItsOriginalSize() {
        val output = QuickOutput(speaker(48_000, 4_800L), { true }) {
            error("An already short buffer does not need to be resized")
        }
        assertTrue(output.write(ByteBuffer.allocate(4), 1, 0L))
    }

    private fun speaker(rate: Int, frames: Long) =
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(AudioOutput::class.java)) { _, method, _ ->
            when (method.name) {
                "getSampleRate" -> rate
                "getBufferSizeInFrames" -> frames
                "write" -> true
                else -> error(method.name)
            }
        } as AudioOutput
}
