// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.StreamMetadata
import androidx.media3.common.util.UnstableApi
import com.lumierexx.myoon.core.playback.EqPreset
import com.lumierexx.myoon.core.playback.EqSettings
import com.lumierexx.myoon.core.playback.SoundChain
import com.lumierexx.myoon.core.playback.SoundPlan
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@UnstableApi
class ToneProcessorTest {
    private val rock = EqSettings(enabled = true, preset = EqPreset.Rock, bass = 800)

    @Test
    fun offKeepsEveryByteForBothRatesAndChannelCounts() {
        for (rate in listOf(44_100, 48_000)) for (channels in listOf(1, 2)) {
            val processor = processor(Tone(), rate, channels)
            assertTrue(processor.isActive)
            val song = song(257, channels)
            repeat(2) {
                assertArrayEquals(song, processor.play(song))
                processor.flush(StreamMetadata.DEFAULT)
            }
        }
    }

    @Test
    fun aPendingFormatDoesNotAffectTheLastFramesOfTheOldSong() {
        val settings = rock
        val tone = Tone().apply { set(settings) }
        val processor = processor(tone)
        val song = song(141)
        processor.queueInput(buffer(song))
        val first = processor.output.bytes()
        processor.configure(AudioFormat(44_100, 1, C.ENCODING_PCM_16BIT))
        processor.queueEndOfStream()
        assertFalse(processor.isEnded)
        val oldTail = processor.output.bytes()
        assertTrue(processor.isEnded)
        assertArrayEquals(expected(song, settings, 48_000, 2), first + oldTail)

        processor.flush(StreamMetadata.DEFAULT)
        val mono = song(615, channels = 1)
        assertArrayEquals(expected(mono, settings, 44_100, 1), processor.play(mono))
    }

    @Test
    fun twoPlayersUseTheSameControlsAtTheirOwnRateAndSeekClearsOldAudio() {
        val settings = rock.copy(preset = EqPreset.Custom, custom = List(10) { if (it == 9) 1_500 else -1_200 })
        val tone = Tone().apply { set(settings) }
        val main = processor(tone)
        val tail = processor(tone, rate = 96_000, main = false)
        val song = song(1_800)
        assertArrayEquals(expected(song, settings, 96_000, 2), tail.play(song))
        assertArrayEquals(expected(song, settings, 48_000, 2), main.play(song))
        main.clear()
        main.flush(StreamMetadata.DEFAULT)
        val silence = ByteArray(song.size)
        val afterSeek = buffer(main.play(silence))
        while (afterSeek.hasRemaining()) assertTrue(abs(afterSeek.getShort().toInt()) <= 1)
    }

    @Test
    fun compareAppliesOnlyThePlansPreamp() {
        val tone = Tone().apply { set(rock); compare(true) }
        val processor = processor(tone)
        val signal = song(400)
        assertArrayEquals(expected(signal, rock, 48_000, 2, compare = true), processor.play(signal))
        assertTrue(tone.plan.preampDb < 0f)
        assertEquals(0f, tone.plan.responseDb(1_000f), 0f)
    }

    private fun processor(tone: Tone, rate: Int = 48_000, channels: Int = 2, main: Boolean = true) =
        ToneProcessor(tone, mainPlayer = main).apply {
            val format = AudioFormat(rate, channels, C.ENCODING_PCM_16BIT)
            assertEquals(format, configure(format))
            flush(StreamMetadata.DEFAULT)
        }

    private fun ToneProcessor.play(song: ByteArray): ByteArray {
        val input = buffer(song.copyOf())
        queueInput(input)
        assertEquals(0, input.remaining())
        assertArrayEquals(song, input.array())
        queueEndOfStream()
        val first = output.bytes()
        val second = output.bytes()
        assertTrue(isEnded)
        return first + second
    }

    private fun expected(song: ByteArray, settings: EqSettings, rate: Int, channels: Int, compare: Boolean = false): ByteArray {
        val chain = SoundChain().apply { configure(rate, channels) }
        val output = ByteBuffer.allocate(song.size).order(ByteOrder.nativeOrder())
        chain.process(SoundPlan.of(settings, rate, compare), buffer(song), output)
        chain.drain(output)
        assertEquals(song.size, output.position())
        return output.array()
    }

    private fun song(frames: Int, channels: Int = 2): ByteArray =
        buffer(ByteArray(frames * channels * 2)).apply {
            repeat(frames) { frame ->
                repeat(channels) { channel -> putShort((9_000 * sin(2 * PI * (channel + 1) * frame / 23)).toInt().toShort()) }
            }
        }.array()

    private fun buffer(bytes: ByteArray) = ByteBuffer.wrap(bytes).order(ByteOrder.nativeOrder())

    private fun ByteBuffer.bytes() = ByteArray(remaining()).also(::get)
}
