// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.provider.youtube

import com.lumierexx.myoon.provider.youtube.YouTubeMusicProvider.Companion.pickAudio
import com.lumierexx.myoon.provider.youtube.YouTubeMusicProvider.Companion.pickLightAudio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod

/** Which of a song's audio files is played, and which one with "Hemat data". */
class PickAudioTest {
    private fun audio(kbps: Int, type: AudioTrackType? = null, delivery: DeliveryMethod = DeliveryMethod.PROGRESSIVE_HTTP) =
        AudioStream.Builder()
            .setId("$kbps $type $delivery")
            .setContent("https://example.invalid/$kbps", true)
            .setMediaFormat(MediaFormat.WEBMA_OPUS)
            .setDeliveryMethod(delivery)
            .setAverageBitrate(kbps)
            .setAudioTrackType(type)
            .build()

    private fun best(vararg streams: AudioStream) = pickAudio(streams.toList())?.averageBitrate
    private fun light(vararg streams: AudioStream) = pickLightAudio(streams.toList())?.averageBitrate

    @Test
    fun theUsualSong() {
        val streams = listOf(48, 128, 50, 70, 160).map { audio(it) }.toTypedArray()
        assertEquals(160, best(*streams))
        assertEquals("the best of the light ones", 70, light(*streams))
        assertEquals("not one that sounds worse than needed", 50, light(audio(32), audio(50), audio(160)))
    }

    @Test
    fun whenAllAreHeavyTheLowest() {
        assertEquals(128, light(audio(160), audio(128), audio(256)))
        assertEquals(160, light(audio(160)))
    }

    @Test
    fun neverADubbedOneWhenTheOriginalIsThere() {
        val streams = arrayOf(audio(70, AudioTrackType.DUBBED), audio(160, AudioTrackType.ORIGINAL), audio(128, AudioTrackType.ORIGINAL))
        assertEquals(160, best(*streams))
        assertEquals(128, light(*streams))
        assertEquals("only dubbed ones", 70, light(audio(70, AudioTrackType.DUBBED), audio(160, AudioTrackType.DUBBED)))
    }

    @Test
    fun manifestsAndUnknownBitratesDoNotCount() {
        assertEquals(160, light(audio(50, delivery = DeliveryMethod.DASH), audio(160)))
        assertEquals(160, light(audio(AudioStream.UNKNOWN_BITRATE), audio(160)))
        assertNull(light(audio(AudioStream.UNKNOWN_BITRATE)))
        assertEquals("it still plays", AudioStream.UNKNOWN_BITRATE, best(audio(AudioStream.UNKNOWN_BITRATE)))
        assertNull(light())
        assertNull(best())
    }
}
