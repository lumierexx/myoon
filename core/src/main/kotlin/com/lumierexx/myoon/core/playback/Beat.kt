// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.playback

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * Listens to 16-bit PCM on its way to the speaker and reports loudness and bass for every
 * [WINDOW_MS]. The windows do not depend on how the sound is cut into buffers. Not thread-safe.
 */
class PcmEar(private val onWindow: Listener) {
    fun interface Listener {
        /** Mean squares (1 = full scale) of the whole sound and of what lies below [BASS_HZ]. */
        fun onWindow(timeUs: Long, durationUs: Long, meanSquare: Float, bassMeanSquare: Float)
    }

    private var sampleRate = 0
    private var channels = 0
    private var windowFrames = 0
    private var keep = 0f

    private var frames = 0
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
        nextUs = Long.MIN_VALUE
    }

    /** [count] values of interleaved channels, the first one at [timeUs]. */
    fun hear(timeUs: Long, samples: ShortArray, count: Int) {
        if (windowFrames <= 0 || channels <= 0) return
        if (nextUs != Long.MIN_VALUE && abs(timeUs - nextUs) > GAP_US) reset()
        val total = count / channels
        val second = if (channels > 1) 1 else 0
        for (f in 0 until total) {
            if (frames == 0) startUs = timeUs + f * 1_000_000L / sampleRate
            val at = f * channels
            val x = (samples[at] + samples[at + second]) * TO_UNIT
            low1 += keep * (x - low1)
            low2 += keep * (low1 - low2)
            energy += x * x
            bass += low2 * low2
            if (++frames == windowFrames) {
                onWindow.onWindow(startUs, windowFrames * 1_000_000L / sampleRate, energy / windowFrames, bass / windowFrames)
                frames = 0
                energy = 0f
                bass = 0f
            }
        }
        nextUs = timeUs + total * 1_000_000L / sampleRate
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
 * the screen asks for the one that sounds right now. Safe to use from both.
 */
class BeatTrack(private val size: Int = 512) {
    private val times = LongArray(size)
    private val values = FloatArray(size)
    private var count = 0
    private var end = 0

    private var positionUs = 0L
    private var positionNanos = 0L
    private var running = false

    @Synchronized
    fun put(timeUs: Long, value: Float) {
        times[end] = timeUs
        values[end] = value
        end = (end + 1) % size
        if (count < size) count++
    }

    @Synchronized
    fun clear() {
        count = 0
    }

    /** The output is at [us] now, on the clock [put] uses. */
    @Synchronized
    fun position(us: Long, nanos: Long) {
        positionUs = us
        positionNanos = nanos
    }

    @Synchronized
    fun running(on: Boolean, nanos: Long) {
        if (running) positionUs += passed(nanos)
        positionNanos = nanos
        running = on
    }

    /** The beat heard at [nanos] (0..1); 0 when nothing sounds. */
    @Synchronized
    fun at(nanos: Long): Float {
        if (!running || count == 0) return 0f
        val us = positionUs + passed(nanos)
        // The newest entry not later than now; the ones after it are still in the buffer.
        for (back in 1..count) {
            val i = (end - back + size) % size
            if (times[i] > us) continue
            if (back == 1) return if (us - times[i] <= STALE_US) values[i] else 0f
            val j = (i + 1) % size
            val span = times[j] - times[i]
            if (span !in 1..STALE_US) return values[i]
            return values[i] + (values[j] - values[i]) * (us - times[i]) / span
        }
        return 0f
    }

    private fun passed(nanos: Long): Long = ((nanos - positionNanos) / 1000).coerceIn(0, LOST_US)

    private companion object {
        const val STALE_US = 100_000L

        /** The player reports its position many times a second; without news it stopped. */
        const val LOST_US = 1_000_000L
    }
}
