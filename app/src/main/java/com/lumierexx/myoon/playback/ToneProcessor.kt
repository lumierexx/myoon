// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.StreamMetadata
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.lumierexx.myoon.core.playback.SoundChain
import com.lumierexx.myoon.core.playback.SoundPlan
import java.nio.ByteBuffer

/** One processor per sink. Format changes take effect only after the old stream drains. */
@UnstableApi
internal class ToneProcessor(private val tone: Tone, private val mainPlayer: Boolean) : BaseAudioProcessor() {
    private val chain = SoundChain()
    private var lastSnapshot: Tone.Snapshot? = null
    private var localPlan: SoundPlan? = null

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) inputAudioFormat else AudioFormat.NOT_SET

    override fun onFlush(streamMetadata: StreamMetadata) {
        if (outputAudioFormat == AudioFormat.NOT_SET) return
        val rate = inputAudioFormat.sampleRate
        chain.configure(rate, inputAudioFormat.channelCount)
        chain.dropHeld()
        if (mainPlayer) tone.useOutputRate(rate)
    }

    /** A seek flushes the sink itself. A gapless stream change only flushes the processor. */
    fun clear() = chain.clear()

    override fun onReset() {
        clear()
        lastSnapshot = null
        localPlan = null
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val output = replaceOutputBuffer(chain.outputBytes(inputBuffer.remaining()))
        chain.process(plan(inputAudioFormat.sampleRate), inputBuffer, output)
        output.flip()
    }

    override fun getOutput(): ByteBuffer {
        if (super.isEnded() && chain.heldFrames > 0) {
            val output = replaceOutputBuffer(chain.outputBytes(0))
            chain.drain(output)
            output.flip()
        }
        return super.getOutput()
    }

    override fun isEnded(): Boolean = super.isEnded() && chain.heldFrames == 0

    private fun plan(rate: Int): SoundPlan {
        val snapshot = tone.snapshot
        if (snapshot.plan.sampleRate == rate) return snapshot.plan
        val cached = localPlan
        if (snapshot === lastSnapshot && cached?.sampleRate == rate) return cached
        return SoundPlan.of(snapshot.settings, rate, snapshot.comparing).also {
            lastSnapshot = snapshot
            localPlan = it
        }
    }
}
