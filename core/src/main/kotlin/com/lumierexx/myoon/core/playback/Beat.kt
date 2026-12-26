// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.playback

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicIntegerArray
import java.util.concurrent.atomic.AtomicLongArray
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * Listens to PCM on its way to the speaker and reports loudness and bass for every [WINDOW_MS].
 * The windows do not depend on how the sound is cut into buffers. Not thread-safe. It runs on
 * the thread that feeds the speaker, so it allocates nothing and never waits.
 */
class PcmEar(private val onWindow: Listener) {
    fun interface Listener {
        /** Mean squares (1 = full scale) of the whole sound and of what lies below [BASS_HZ]. */
        fun onWindow(timeUs: Long, durationUs: Long, meanSquare: Float, bassMeanSquare: Float)
    }

    /** Also split the sound into [levels]; only worth it while somebody looks. */
    var detailed = false
    private val bands = Bands()

    /** [Bands] of the window just reported; all 0 when not [detailed]. */
    val levels = FloatArray(Bands.BANDS)

    private var sampleRate = 0
    private var channels = 0
    private var windowFrames = 0
    private var keep = 0f

    private var frames = 0
    private var splitting = false
    private var startUs = 0L
    private var nextUs = Long.MIN_VALUE
    private var energy = 0f
    private var bass = 0f
    private var low1 = 0f
    private var low2 = 0f

    fun configure(sampleRate: Int, channels: Int) {
        this.sampleRate = sampleRate
        this.channels = channels
        windowFrames = (sampleRate * WINDOW_MS / 1000).toInt()
        bands.configure(sampleRate)
        keep = (1 - exp(-2 * PI * BASS_HZ / sampleRate.coerceAtLeast(1))).toFloat()
        reset()
    }

    /** What follows does not continue what was heard so far (seek, other song). */
    fun reset() {
        frames = 0
        energy = 0f
        bass = 0f
        low1 = 0f
        low2 = 0f
        bands.reset()
        nextUs = Long.MIN_VALUE
    }

    /** Interleaved channels of 16-bit samples or, with [float], 32-bit ones; the first one sounds at [timeUs]. [buffer] stays as it is. */
    fun hear(timeUs: Long, buffer: ByteBuffer, float: Boolean = false) {
        if (windowFrames <= 0 || channels <= 0) return
        if (nextUs != Long.MIN_VALUE && abs(timeUs - nextUs) > GAP_US) reset()
        val bytes = if (float) 4 else 2
        val frame = channels * bytes
        val total = buffer.remaining() / frame
        val second = if (channels > 1) bytes else 0
        val swap = buffer.order() != ByteOrder.nativeOrder()
        var at = buffer.position()
        // Not in the middle of a window: half of one would look like a softer sound.
        var split = splitting && detailed
        for (f in 0 until total) {
            if (frames == 0) {
                split = detailed
                splitting = split
            }
            if (frames == 0) startUs = timeUs + f * 1_000_000L / sampleRate
            val x = if (float) (floatAt(buffer, at, swap) + floatAt(buffer, at + second, swap)) / 2 else (shortAt(buffer, at, swap) + shortAt(buffer, at + second, swap)) * TO_UNIT
            at += frame
            low1 += keep * (x - low1)
            low2 += keep * (low1 - low2)
            energy += x * x
            bass += low2 * low2
            if (split) bands.sample(x)
            if (++frames == windowFrames) {
                if (split) bands.take(windowFrames, levels) else levels.fill(0f)
                onWindow.onWindow(startUs, windowFrames * 1_000_000L / sampleRate, energy / windowFrames, bass / windowFrames)
                frames = 0
                energy = 0f
                bass = 0f
            }
        }
        nextUs = timeUs + total * 1_000_000L / sampleRate
    }

    private fun shortAt(b: ByteBuffer, i: Int, swap: Boolean): Int = b.getShort(i).let { if (swap) java.lang.Short.reverseBytes(it) else it }.toInt()

    private fun floatAt(b: ByteBuffer, i: Int, swap: Boolean): Float {
        val v = if (swap) Float.fromBits(Integer.reverseBytes(b.getInt(i))) else b.getFloat(i)
        // A damaged file may hold values that are no number; they would never leave the filters again.
        return if (v.isNaN()) 0f else v.coerceIn(-1f, 1f)
    }

    companion object {
        const val WINDOW_MS = 20L
        const val BASS_HZ = 120.0
        private const val GAP_US = 10_000L
        private const val TO_UNIT = 1f / 65_536
    }
}

/**
 * Turns the bass of each [PcmEar] window into a beat between 0 and 1: up at once with a kick,
 * back within about a third of a second. It measures against the song's own bass, so a soft song
 * moves as much as a loud one, and a bass note that simply keeps sounding fades out.
 */
class BassBeat {
    private var peak = 0f
    private var usual = 0f
    private var value = 0f

    fun next(bassMeanSquare: Float): Float {
        val now = sqrt(bassMeanSquare)
        peak = maxOf(now, peak * PEAK_KEEP, QUIET)
        val hit = ((now - usual) / peak * GAIN).coerceIn(0f, 1f)
        usual += (now - usual) * USUAL_STEP
        value = maxOf(hit, value * FALL)
        return value
    }

    fun reset() {
        peak = 0f
        usual = 0f
        value = 0f
    }

    private companion object {
        fun keepPerWindow(seconds: Double) = exp(-PcmEar.WINDOW_MS / 1000.0 / seconds).toFloat()
        val PEAK_KEEP = keepPerWindow(6.0)
        val USUAL_STEP = 1 - keepPerWindow(0.8)
        val FALL = keepPerWindow(0.16)
        const val GAIN = 1.6f

        /** Bass below this (-36 dB) is never blown up to a full beat. */
        const val QUIET = 0.016f
    }
}

/**
 * The beats that are on their way to the speaker. The audio thread writes them ahead of time;
 * the screen asks for the one that sounds right now. Neither ever waits for the other: the
 * writer counts [version] up before and after each change, and a reader that sees it move looks
 * again. Only one thread may write.
 */
class BeatTrack(private val size: Int = 512) {
    private val times = AtomicLongArray(size)
    private val values = AtomicIntegerArray(size)
    private val levels = AtomicIntegerArray(size * Bands.BANDS)
    private val version = AtomicInteger()

    @Volatile private var count = 0
    @Volatile private var end = 0
    @Volatile private var positionUs = 0L
    @Volatile private var positionNanos = 0L
    @Volatile private var running = false

    /** What the screen saw last, should the writer be busy every time it looks. */
    @Volatile private var last = 0f

    /** When the screen last asked for [levels]. */
    @Volatile private var askedNanos = Long.MIN_VALUE

    /** [bands]: how much of each of [Bands] sounds at that time; left out it is none. */
    fun put(timeUs: Long, value: Float, bands: FloatArray? = null) = write {
        times.set(end, timeUs)
        values.set(end, value.toRawBits())
        for (b in 0 until Bands.BANDS) levels.set(end * Bands.BANDS + b, (bands?.get(b) ?: 0f).toRawBits())
        end = (end + 1) % size
        if (count < size) count = count + 1
    }

    fun clear() = write { count = 0 }

    /** The output is at [us] now, on the clock [put] uses. */
    fun position(us: Long, nanos: Long) = write {
        positionUs = us
        positionNanos = nanos
    }

    fun running(on: Boolean, nanos: Long) = write {
        if (running) positionUs = positionUs + passed(nanos)
        positionNanos = nanos
        running = on
    }

    private inline fun write(change: () -> Unit) {
        version.incrementAndGet()
        change()
        version.incrementAndGet()
    }

    /** The beat heard at [nanos] (0..1); 0 when nothing sounds. */
    fun at(nanos: Long): Float {
        repeat(TRIES) {
            val before = version.get()
            if (before and 1 == 0) {
                val value = read(nanos)
                if (version.get() == before) {
                    last = value
                    return value
                }
            }
        }
        return last
    }

    /** True while a screen wants [levels]: no need to work them out for a dark one. */
    fun watched(nanos: Long): Boolean = askedNanos != Long.MIN_VALUE && nanos - askedNanos < WATCHED_NANOS

    /** The bands heard at [nanos], into [out]; all 0 when nothing sounds. Asking keeps them coming. */
    fun levels(nanos: Long, out: FloatArray) {
        askedNanos = nanos
        repeat(TRIES) {
            val before = version.get()
            if (before and 1 == 0) {
                readLevels(nanos, out)
                if (version.get() == before) return
            }
        }
    }

    private fun readLevels(nanos: Long, out: FloatArray) {
        out.fill(0f)
        val count = count
        val end = end
        if (!running || count == 0) return
        val us = positionUs + passed(nanos)
        for (back in 1..count) {
            val i = (end - back + size) % size
            val late = us - times.get(i)
            if (late < 0) continue
            // [SoundWave] smooths them; no need to do it here as well.
            if (late <= STALE_US) for (b in out.indices) out[b] = Float.fromBits(levels.get(i * Bands.BANDS + b))
            return
        }
    }

    private fun read(nanos: Long): Float {
        val count = count
        val end = end
        if (!running || count == 0) return 0f
        val us = positionUs + passed(nanos)
        // The newest entry not later than now; the ones after it are still in the buffer.
        for (back in 1..count) {
            val i = (end - back + size) % size
            val time = times.get(i)
            if (time > us) continue
            val value = Float.fromBits(values.get(i))
            if (back == 1) return if (us - time <= STALE_US) value else 0f
            val j = (i + 1) % size
            val span = times.get(j) - time
            if (span !in 1..STALE_US) return value
            return value + (Float.fromBits(values.get(j)) - value) * (us - time) / span
        }
        return 0f
    }

    private fun passed(nanos: Long): Long = ((nanos - positionNanos) / 1000).coerceIn(0, LOST_US)

    private companion object {
        const val STALE_US = 100_000L

        /** The player reports its position many times a second; without news it stopped. */
        const val LOST_US = 1_000_000L
        const val TRIES = 8
        const val WATCHED_NANOS = 1_000_000_000L
    }
}
