// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.playback

import java.lang.management.ManagementFactory
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundChainTest {
    private val rock = EqSettings(enabled = true, preset = EqPreset.Rock)
    private val sizes = listOf(1, 7, 480, 4096)

    private fun custom(vararg mb: Int, bass: Int = 0) = EqSettings(enabled = true, preset = EqPreset.Custom, custom = mb.toList(), bass = bass)

    private fun curves(count: Int): List<EqSettings> {
        val random = Random(4)
        return List(count) { EqSettings(true, EqPreset.Custom, List(10) { random.nextInt(-1500, 1501) }, random.nextInt(0, 1001)) }
    }

    private fun chain(rate: Int = 48_000, channels: Int = 2) = SoundChain().apply { configure(rate, channels) }

    /** Plays [song] in buffers of [size] frames. From each frame of [plans] on its settings are used. What was held at the end is not in it. */
    private fun SoundChain.play(
        song: ShortArray,
        plans: List<Pair<Int, SoundPlan>>,
        channels: Int = 2,
        size: Int = 480,
        end: Boolean = false,
    ): ShortArray {
        val frames = song.size / channels
        val input = ByteBuffer.allocateDirect(size * channels * 2).order(ByteOrder.nativeOrder())
        val out = ByteBuffer.allocateDirect((frames + 64) * channels * 2).order(ByteOrder.nativeOrder())
        var at = 0
        while (at < frames) {
            val plan = plans.last { it.first <= at }.second
            val next = plans.firstOrNull { it.first > at }?.first ?: frames
            val n = min(size, min(next, frames) - at)
            input.clear()
            for (i in at * channels until (at + n) * channels) input.putShort(song[i])
            input.flip()
            val held = heldFrames
            val room = outputBytes(input.remaining())
            val before = out.position()
            process(plan, input, out)
            assertEquals("the input is used up", 0, input.remaining())
            assertTrue("fits", out.position() - before <= room)
            assertEquals("frames", n + held - heldFrames, (out.position() - before) / 2 / channels)
            at += n
        }
        if (end) {
            val before = out.position()
            val held = heldFrames
            drain(out)
            assertEquals(held, (out.position() - before) / 2 / channels)
            assertEquals(0, heldFrames)
        }
        out.flip()
        return ShortArray(out.remaining() / 2) { out.getShort() }
    }

    private fun SoundChain.play(song: ShortArray, s: EqSettings, channels: Int = 2, size: Int = 480, rate: Int = 48_000) =
        play(song, listOf(0 to SoundPlan.of(s, rate)), channels, size, end = true)

    private fun noise(samples: Int, seed: Int = 5): ShortArray {
        val random = Random(seed)
        return ShortArray(samples) { random.nextInt(-32768, 32768).toShort() }.also { if (samples > 9) it[9] = -32768 }
    }

    private fun tone(hz: Double, level: Double, frames: Int, rate: Int = 48_000, channels: Int = 1) =
        ShortArray(frames * channels) { (level * 32768 * sin(2 * PI * hz * (it / channels) / rate)).roundToInt().coerceIn(-32768, 32767).toShort() }

    @Test
    fun stereoMatchesTwoIndependentMonoChannels() {
        val left = tone(79.0, 0.15, 5_000)
        val right = tone(2_350.0, 0.26, 5_000)
        val stereo = ShortArray(left.size * 2) { if (it % 2 == 0) left[it / 2] else right[it / 2] }
        val expectedLeft = chain(channels = 1).play(left, rock, channels = 1)
        val expectedRight = chain(channels = 1).play(right, rock, channels = 1)
        val actual = chain().play(stereo, rock)
        assertEquals(stereo.size, actual.size)
        for (frame in left.indices) {
            assertTrue("left frame $frame", abs(actual[2 * frame] - expectedLeft[frame]) <= 2)
            assertTrue("right frame $frame", abs(actual[2 * frame + 1] - expectedRight[frame]) <= 2)
        }
    }

    /** A song made far too loud and cut off at both ends, as many are. */
    private fun clipped(frames: Int, channels: Int = 2): ShortArray {
        val random = Random(6)
        return ShortArray(frames * channels) {
            val t = it / channels / 48_000.0
            val beat = (1 - t * 2 % 1)
            val drum = beat * (sin(2 * PI * 55 * t) + 0.3 * (random.nextDouble() * 2 - 1))
            val x = drum + 0.5 * sin(2 * PI * 440 * t + it % channels) + 0.4 * sin(2 * PI * 3_300 * t)
            (x * 2.5 * 32768).roundToInt().coerceIn(-32768, 32767).toShort()
        }
    }

    // 1
    @Test
    fun withNothingToDoEveryByteStaysAsItIs() {
        val nothing = listOf(rock.copy(enabled = false, bass = 800), EqSettings(enabled = true), custom(0, 0, 0, 0, 0, 0, 0, 0, 0, 0))
        for (channels in listOf(1, 2, 6)) for (s in nothing) for (size in sizes) {
            val song = noise(10_000 * channels)
            val chain = chain(channels = channels)
            assertArrayEquals("$channels channels, $size", song, chain.play(song, listOf(0 to SoundPlan.of(s, 48_000)), channels, size))
            assertEquals(0, chain.heldFrames)
        }
    }

    // 2
    @Test
    fun halfASecondAfterTheEqualizerTheSongIsItselfAgain() {
        val song = clipped(48_000 * 3)
        assertTrue(song.count { it == 32767.toShort() } > 1000 && song.count { it == (-32768).toShort() } > 1000)
        val off = SoundPlan.of(rock.copy(enabled = false), 48_000)
        var worst = 0
        val zigzag = List(10) { if (it % 2 == 0) 1500 else -1500 }.toIntArray()
        val hard = listOf(EqSettings(true, EqPreset.Bass, bass = 1000), custom(*zigzag, bass = 1000), custom(*zigzag.reversedArray()))
        for (s in listOf(rock, rock.copy(bass = 1000)) + hard + curves(40)) {
            val offAt = 48_000 + 11
            val chain = chain()
            val out = chain.play(song, listOf(0 to off, 20_003 to SoundPlan.of(s, 48_000), offAt to off))
            assertEquals(song.size, out.size)
            assertEquals(0, chain.heldFrames)
            assertTrue("before it was on", (0 until 40_006).all { song[it] == out[it] })
            val last = song.indices.last { song[it] != out[it] }
            worst = maxOf(worst, last / 2 - offAt)
        }
        assertTrue("$worst frames", worst in 1..24_000)
    }

    // 3
    @Test
    fun everyToneGetsAsLoudAsThePlanSays() {
        var worst = 0.0
        for (rate in listOf(44_100, 48_000, 96_000)) for (s in listOf(rock.copy(bass = 600), EqSettings(true, EqPreset.Vocal)) + curves(3)) {
            val plan = SoundPlan.of(s, rate)
            for (i in 0..30) {
                val hz = 20 * 1000.0.pow(i / 30.0)
                val frames = rate * 9 / 10
                val out = chain(rate, 1).play(tone(hz, 0.5, frames, rate), s, 1, 4096, rate)
                // The last half of it, when the filters have swung in.
                val from = frames - rate / 2
                var re = 0.0
                var im = 0.0
                var weight = 0.0
                for (n in from until frames) {
                    val w = 0.5 - 0.5 * cos(2 * PI * (n - from) / (frames - from))
                    re += w * out[n] / 32768 * cos(2 * PI * hz * n / rate)
                    im += w * out[n] / 32768 * sin(2 * PI * hz * n / rate)
                    weight += w
                }
                val db = 20 * log10(2 * hypot(re, im) / weight / 0.5)
                worst = maxOf(worst, abs(db - plan.responseDb(hz.toFloat()) - plan.preampDb))
            }
        }
        assertTrue("worst $worst dB", worst <= 0.05)
    }

    // 6
    @Test
    fun nothingEverGetsTooLoud() {
        var top = 0
        for (song in listOf(noise(96_000), clipped(48_000), ShortArray(40_000) { if (it / 2 / 300 % 2 == 0) 32767 else -32768 })) {
            for (s in listOf(rock, rock.copy(bass = 1000), custom(0, 0, 0, 0, -1)) + curves(60)) {
                top = maxOf(top, chain().play(song, s).maxOf { abs(it.toInt()) })
            }
        }
        assertTrue("$top", top in 32_000..32_279)
    }

    // 7
    @Test
    fun noClickWhenAnythingChanges() {
        val flat = custom()
        val raised = custom(0, 0, 0, 0, 0, 1200)
        fun plan(s: EqSettings) = SoundPlan.of(s, 48_000)
        val changes = mapOf(
            "1k up" to listOf(0 to plan(flat.copy(bass = 1)), 24_000 to plan(raised)),
            "1k down" to listOf(0 to plan(raised), 24_000 to plan(flat.copy(bass = 1))),
            "on" to listOf(0 to plan(raised.copy(enabled = false)), 24_000 to plan(raised)),
            "off" to listOf(0 to plan(raised), 24_000 to plan(raised.copy(enabled = false))),
            // Here it is the high bands that have something to do, not the one that sounds.
            "rock on" to listOf(0 to plan(rock.copy(enabled = false)), 24_000 to plan(rock)),
            "rock off" to listOf(0 to plan(rock), 24_000 to plan(rock.copy(enabled = false))),
            "highs up" to listOf(0 to plan(flat), 24_000 to plan(custom(0, 0, 0, 0, 0, 0, 0, 0, 1500, 1500))),
            "on with bass" to listOf(0 to plan(rock.copy(enabled = false)), 24_000 to plan(rock.copy(bass = 1000))),
            "off with bass" to listOf(0 to plan(rock.copy(bass = 1000)), 24_000 to plan(rock.copy(enabled = false))),
            "bass up" to listOf(0 to plan(flat), 24_000 to plan(flat.copy(bass = 1000))),
            "bass down" to listOf(0 to plan(flat.copy(bass = 1000)), 24_000 to plan(flat)),
            "turned round half way" to listOf(0 to plan(flat), 24_000 to plan(raised), 24_700 to plan(flat), 25_111 to plan(raised)),
            "compare" to listOf(0 to plan(raised), 24_000 to SoundPlan.of(raised, 48_000, compare = true), 30_000 to plan(raised)),
            "compare to off" to listOf(0 to SoundPlan.of(raised, 48_000, compare = true), 24_000 to plan(raised.copy(enabled = false))),
        )
        val song = tone(1_000.0, 0.2, 60_000)
        for ((name, plans) in changes) {
            val out = chain(channels = 1).play(song, plans, 1, end = true)
            val worst = (18_000..44_000 step 128).maxOf { highEnergyDb(out, it) }
            assertTrue("$name: $worst dBFS", worst <= -80)
        }
    }

    /** What lies above 8 kHz in 4096 samples from [from] on. 0 dB is a full tone. */
    private fun highEnergyDb(pcm: ShortArray, from: Int): Double {
        val n = 4096
        val re = DoubleArray(n) { (0.5 - 0.5 * cos(2 * PI * it / n)) * pcm[from + it] / 32768 }
        val im = DoubleArray(n)
        fft(re, im)
        var sum = 0.0
        for (k in n / 2 downTo 8_000 * n / 48_000 + 1) sum += re[k] * re[k] + im[k] * im[k]
        // Two halves, the window's own energy (3/8 n), and a full tone is 1/2.
        return 10 * log10(2 * sum / n / (0.375 * n) / 0.5)
    }

    private fun fft(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        for (i in 0 until n) {
            val j = Integer.reverse(i) ushr (Integer.numberOfLeadingZeros(n) + 1)
            if (j > i) {
                re[i] = re[j].also { re[j] = re[i] }
                im[i] = im[j].also { im[j] = im[i] }
            }
        }
        var half = 1
        while (half < n) {
            for (k in 0 until half) {
                val c = cos(-PI * k / half)
                val s = sin(-PI * k / half)
                for (a in k until n step 2 * half) {
                    val b = a + half
                    val x = re[b] * c - im[b] * s
                    val y = re[b] * s + im[b] * c
                    re[b] = re[a] - x
                    im[b] = im[a] - y
                    re[a] += x
                    im[a] += y
                }
            }
            half *= 2
        }
    }

    /** Left out with sound still in its memory, a filter would end in a jump. */
    @Test
    fun aFilterIsLeftOutOnlyWhenNothingOfItIsLeft() {
        fun flattened(downAt: Int, leaveOut: Boolean): FloatArray {
            val filters = Biquads(48_000, 1)
            val out = FloatArray(24_000)
            val x = arrayOf(FloatArray(32))
            var none = false
            for (at in out.indices step 32) {
                filters.arrive()
                // Up at once, down again after a while.
                if (at == 0) filters.glide(1, 15.0, 32)
                if (at == downAt) filters.glide(1, 0.0, 32)
                if (leaveOut) none = filters.settle()
                for (n in 0 until 32) x[0][n] = 0.5f * sin((at + n) * 2 * PI.toFloat() * 31 / 48_000)
                filters.run(x, 32)
                x[0].copyInto(out, at)
            }
            assertEquals(leaveOut, none)
            return out
        }
        // At any point of the wave, and to a third of the smallest step of 16-bit sound.
        for (downAt in 9_600 until 11_200 step 32) assertArrayEquals("$downAt", flattened(downAt, false), flattened(downAt, true), 1e-5f)
    }

    // 8
    @Test
    fun theSizeOfTheBuffersDoesNotMatter() {
        val off = SoundPlan.of(rock.copy(enabled = false), 48_000)
        val loud = SoundPlan.of(custom(1200, 0, -900, 0, 0, 1500, bass = 400), 48_000)
        val plans = listOf(
            0 to off, 1_001 to loud, 1_600 to SoundPlan.of(rock, 48_000), 1_610 to loud, 9_000 to off, 9_500 to loud, 12_000 to off, 45_000 to loud,
        )
        for (channels in listOf(1, 2, 6)) {
            val song = clipped(50_000, channels)
            val one = chain(channels = channels).play(song, plans, channels, 1, end = true)
            for (size in sizes) assertArrayEquals("$size", one, chain(channels = channels).play(song, plans, channels, size, end = true))
        }
    }

    // 9
    @Test
    fun noFrameIsLostOrAdded() {
        for (channels in 1..8) for (frames in listOf(0, 1, 63, 64, 65, 1_000)) {
            // play() also checks every single buffer.
            val song = noise(frames * channels)
            val chain = chain(channels = channels)
            assertEquals(song.size, chain.play(song, rock, channels, 7).size)
            assertEquals(song.size, chain.play(song, rock.copy(enabled = false), channels, 7).size)
        }
        val chain = chain()
        chain.play(noise(2_000), listOf(0 to SoundPlan.of(rock, 48_000)))
        assertEquals(64, chain.heldFrames)
        chain.dropHeld()
        assertEquals(0, chain.heldFrames)
        chain.drain(ByteBuffer.allocate(0))
        chain.process(SoundPlan.of(rock, 48_000), ByteBuffer.allocate(0), ByteBuffer.allocate(0))
        assertEquals(0, chain.heldFrames)
    }

    @Test
    fun afterASeekTheChainIsLikeNew() {
        val before = clipped(20_000)
        val after = clipped(30_000).reversedArray()
        for (s in listOf(rock, rock.copy(enabled = false), rock.copy(bass = 1000))) {
            val plan = SoundPlan.of(s, 48_000)
            val expected = chain().play(after, listOf(0 to plan), end = true)
            // In the middle of a change, with the filters ringing and the peaks held back.
            val chain = chain()
            chain.play(before, listOf(0 to SoundPlan.of(rock, 48_000), 15_000 to SoundPlan.of(custom(1500, -1500, 1500), 48_000), 19_700 to plan))
            chain.clear()
            assertEquals(0, chain.heldFrames)
            assertArrayEquals(expected, chain.play(after, listOf(0 to plan), end = true))
            // Another plan than the last one.
            chain.play(before, curves(1)[0])
            chain.clear()
            assertArrayEquals(expected, chain.play(after, listOf(0 to plan), end = true))
        }
    }

    /** Two songs without a gap: the first is drained, and the next goes on where the filters are. */
    @Test
    fun theNextSongGoesOnWithTheSameFilters() {
        val plans = listOf(0 to SoundPlan.of(rock.copy(bass = 1000), 48_000))
        val song = tone(50.0, 0.4, 40_000, channels = 2)
        val whole = chain().play(song, plans, end = true)
        val chain = chain()
        val first = chain.play(song.copyOfRange(0, 40_002), plans, end = true)
        chain.configure(48_000, 2)
        chain.dropHeld()
        val second = chain.play(song.copyOfRange(40_002, song.size), plans, end = true)
        assertArrayEquals(whole, first + second)
    }

    @Test
    fun anotherFormatStartsAfresh() {
        val chain = chain()
        chain.play(clipped(10_000), listOf(0 to SoundPlan.of(rock, 48_000)))
        chain.configure(44_100, 1)
        assertEquals(0, chain.heldFrames)
        val song = clipped(10_000, 1)
        assertArrayEquals(chain(44_100, 1).play(song, rock, 1, rate = 44_100), chain.play(song, rock, 1, rate = 44_100))
    }

    /** The bytes are the machine's own, whatever a buffer says about its order. */
    @Test
    fun theOrderABufferClaimsDoesNotMatter() {
        val song = clipped(1_000)
        fun bytes(order: ByteOrder, s: EqSettings): ByteArray {
            val input = ByteBuffer.allocate(song.size * 2).order(ByteOrder.nativeOrder())
            song.forEach(input::putShort)
            input.flip()
            val out = ByteBuffer.allocate(song.size * 2).order(order)
            chain().process(SoundPlan.of(s, 48_000), input.order(order), out)
            return out.array()
        }
        for (s in listOf(rock, rock.copy(enabled = false))) assertArrayEquals(bytes(ByteOrder.nativeOrder(), s), bytes(ByteOrder.BIG_ENDIAN, s))
    }

    // 10
    @Test
    fun nothingIsAllocatedWhileItPlays() {
        val threads = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
        val chain = chain()
        val off = SoundPlan.of(rock.copy(enabled = false), 48_000)
        val plans = listOf(SoundPlan.of(rock.copy(bass = 1000), 48_000), SoundPlan.of(rock, 48_000))
        val song = clipped(960)
        val input = ByteBuffer.allocateDirect(song.size * 2).order(ByteOrder.nativeOrder())
        song.forEach(input::putShort)
        val out = ByteBuffer.allocateDirect(song.size * 2 + 64 * 4).order(ByteOrder.nativeOrder())
        fun play(buffers: Int, way: List<SoundPlan>) = repeat(buffers) {
            input.rewind()
            out.clear()
            chain.process(way[it % way.size], input, out)
        }
        val ways = mapOf(
            "on" to listOf(plans[0]),
            "off" to listOf(off),
            "changing" to listOf(plans[0], plans[0], plans[0], plans[1], plans[1]),
            "on and off" to List(50) { plans[0] } + List(50) { off },
        )
        for (way in ways.values) play(300, way)
        val id = Thread.currentThread().id
        for ((name, way) in ways) {
            val before = threads.getThreadAllocatedBytes(id)
            play(1_000, way)
            val used = threads.getThreadAllocatedBytes(id) - before
            assertTrue("$name: $used bytes in 1000 buffers", used < 4_000)
        }
    }
}
