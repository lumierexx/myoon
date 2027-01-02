// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.playback

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * What one player's sound goes through: turned down by the preamp, then bass, bands and [PeakGuard], and back to 16 bit
 * with a little noise (TPDF dither) in place of rounding errors. While a plan is idle every byte is passed on as it is.
 *
 * New settings are reached in 30 ms, in steps of [STEP] frames. They are counted from the first frame on, so the sound
 * does not depend on how it is cut into buffers. Not thread-safe: everything is called on the thread that feeds the
 * speaker. Only [configure] allocates, and nothing waits.
 */
class SoundChain {
    private var sampleRate = 0
    private var channels = 0
    private lateinit var tone: Biquads
    private lateinit var guard: PeakGuard
    private lateinit var block: Array<FloatArray>

    /** What comes next follows on nothing, so its plan is used at once. */
    private var fresh = true

    /** Nothing to do and nothing on its way: bytes are copied. */
    private var copying = false

    // Gains in dB, the preamp last: where a change began and where it is.
    private var target: SoundPlan? = null
    private val from = DoubleArray(Filter.COUNT + 1)
    private val now = DoubleArray(Filter.COUNT + 1)
    private var steps = 1
    private var step = 0
    private var untilStep = 0

    // The preamp as a factor. Like the filters it moves with every frame from one step to the next.
    private var volume = 1f
    private var volumeTo = 1f
    private var volumeStep = 0f
    private var seed = SEED

    init {
        configure(48_000, 2)
    }

    /** The format of what follows. The same one again changes nothing; another one starts afresh. */
    fun configure(sampleRate: Int, channels: Int) {
        if (sampleRate == this.sampleRate && channels == this.channels) return
        this.sampleRate = sampleRate
        this.channels = channels
        tone = Biquads(sampleRate, channels)
        guard = PeakGuard(sampleRate, channels)
        block = Array(channels) { FloatArray(maxOf(STEP, PeakGuard.DELAY)) }
        steps = (CHANGE_S * sampleRate / STEP).toInt().coerceAtLeast(1)
        now.fill(0.0)
        clear()
    }

    /** Room that is enough for [process] with [inputBytes]. */
    fun outputBytes(inputBytes: Int): Int = inputBytes + heldFrames * channels * 2

    /** Frames that came in and have not come out yet. */
    val heldFrames: Int get() = guard.held

    /** Uses up [input], whole frames of 16-bit samples, and adds what is ready to [output]. */
    fun process(plan: SoundPlan, input: ByteBuffer, output: ByteBuffer) {
        if (!input.hasRemaining()) return
        if (fresh) start(plan)
        if (copying && !plan.idle) {
            copying = false
            untilStep = 0
        }
        var left = input.remaining() / (channels * 2)
        while (left > 0 && !copying) {
            if (untilStep == 0) step(plan)
            if (copying) {
                drain(output)
                break
            }
            val count = minOf(left, untilStep)
            read(input, count)
            tone.run(block, count)
            // Sound that moves around the head belongs here: after the tone, before the guard.
            write(guard.run(block, count), output)
            untilStep -= count
            left -= count
        }
        if (copying) output.put(input) else input.position(input.limit())
    }

    /** The end of a song: what is still held. */
    fun drain(output: ByteBuffer) = write(guard.drain(block), output)

    /** Forgets what is still held. What follows goes on with the same filters. */
    fun dropHeld() = guard.dropHeld()

    /** Another place of the song: nothing of the old one is left, and a change under way is over. */
    fun clear() {
        tone.clear()
        guard.clear()
        seed = SEED
        fresh = true
    }

    private fun start(plan: SoundPlan) {
        fresh = false
        target = plan
        step = steps
        for (i in now.indices) move(i, plan)
        tone.arrive()
        volume = factor()
        volumeTo = volume
        volumeStep = 0f
        untilStep = 0
        copying = plan.idle
    }

    /** Every [STEP] frames: the next bit of a change, or the end of the work. */
    private fun step(plan: SoundPlan) {
        untilStep = STEP
        if (plan !== target) {
            target = plan
            now.copyInto(from)
            step = 0
        }
        tone.arrive()
        volume = volumeTo
        volumeStep = 0f
        if (step < steps) {
            step++
            for (i in now.indices) move(i, plan)
            volumeTo = factor()
            volumeStep = (volumeTo - volume) / STEP
        }
        val done = tone.settle() && plan.idle && step == steps && volume == 1f && volumeStep == 0f
        guard.calm = done
        copying = done && guard.still
    }

    private fun move(i: Int, plan: SoundPlan) {
        val to = if (i < Filter.COUNT) plan.gainDb(i) else plan.preampDb.toDouble()
        val value = if (step == steps) to else from[i] + (to - from[i]) * step / steps
        if (value == now[i]) return
        now[i] = value
        if (i < Filter.COUNT) tone.glide(i, value, STEP)
    }

    private fun factor() = 10.0.pow(now[Filter.COUNT] / 20).toFloat()

    private fun read(input: ByteBuffer, count: Int) {
        val swap = input.order() != ByteOrder.nativeOrder()
        for (n in 0 until count) {
            for (ch in 0 until channels) block[ch][n] = native(input.getShort(), swap) * (volume / FULL)
            volume += volumeStep
        }
    }

    private fun write(count: Int, output: ByteBuffer) {
        val swap = output.order() != ByteOrder.nativeOrder()
        for (n in 0 until count) for (ch in 0 until channels) {
            val x = block[ch][n] * FULL + dither()
            output.putShort(native(x.roundToInt().coerceIn(-32768, 32767).toShort(), swap))
        }
    }

    private fun native(sample: Short, swap: Boolean): Short = if (swap) java.lang.Short.reverseBytes(sample) else sample

    /** The difference of two random numbers from 0 to 1 (xorshift64*). */
    private fun dither(): Float {
        seed = seed xor (seed ushr 12)
        seed = seed xor (seed shl 25)
        seed = seed xor (seed ushr 27)
        val random = seed * 2685821657736338717L
        return ((random ushr 32) - (random and 0xFFFFFFFFL)).toFloat() / 4_294_967_296f
    }

    private companion object {
        /** Frames from one step of a change to the next. */
        const val STEP = 32
        const val CHANGE_S = 0.030
        const val FULL = 32768f
        const val SEED = 0x4D796F6F6EL
    }
}
