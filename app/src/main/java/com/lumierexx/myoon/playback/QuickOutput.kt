// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.audio.AudioOutput
import androidx.media3.exoplayer.audio.AudioOutputProvider
import androidx.media3.exoplayer.audio.AudioTrackAudioOutputProvider
import androidx.media3.exoplayer.audio.ForwardingAudioOutput
import androidx.media3.exoplayer.audio.ForwardingAudioOutputProvider
import java.nio.ByteBuffer

/** Reduce the output delay while the person is adjusting the sound. */
@UnstableApi
internal class QuickOutput(
    output: AudioOutput,
    private val quick: () -> Boolean,
    private val resize: (Int) -> Unit,
) : ForwardingAudioOutput(output) {
    private val normalFrames = output.bufferSizeInFrames.toInt()
    private val shortFrames = (output.sampleRate * 120 / 1_000).coerceAtMost(normalFrames)
    private var requestedShortBuffer = false

    override fun write(buffer: ByteBuffer, encodedAccessUnitCount: Int, presentationTimeUs: Long): Boolean {
        val wanted = quick()
        if (shortFrames < normalFrames && wanted != requestedShortBuffer) {
            resize(if (wanted) shortFrames else normalFrames)
            requestedShortBuffer = wanted
        }
        return super.write(buffer, encodedAccessUnitCount, presentationTimeUs)
    }

    companion object {
        fun provider(context: Context, tone: Tone): AudioOutputProvider {
            val platform = AudioTrackAudioOutputProvider.Builder(context).build()
            return object : ForwardingAudioOutputProvider(platform) {
                override fun getAudioOutput(config: AudioOutputProvider.OutputConfig): AudioOutput {
                    val output = platform.getAudioOutput(config)
                    if (output.isOffloadedPlayback || !Util.isEncodingLinearPcm(config.encoding) ||
                        output.bufferSizeInFrames !in 1L..Int.MAX_VALUE.toLong()
                    ) return output
                    return QuickOutput(output, { tone.quick }) { frames ->
                        output.audioTrack.setBufferSizeInFrames(frames)
                    }
                }
            }
        }
    }
}
