// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioOffloadSupport
import androidx.media3.exoplayer.audio.AudioOutput
import androidx.media3.exoplayer.audio.AudioOutputProvider.OutputConfig
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.AudioTrackAudioOutputProvider
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioOutputProvider
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.SinglePeriodTimeline
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.playback.EqSettings
import com.lumierexx.myoon.core.playback.SoundPrint
import com.lumierexx.myoon.data.LibraryRepository
import com.lumierexx.myoon.data.db.MyoonDatabase
import com.lumierexx.myoon.data.db.SoundPrintDao
import com.lumierexx.myoon.data.db.SoundPrintEntity
import com.lumierexx.myoon.data.testDatabase
import java.io.ByteArrayOutputStream
import java.io.File
import java.lang.reflect.Proxy
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Duration
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/** A real ExoPlayer plays real sound files; only the speaker is replaced by one that is done at once. */
@OptIn(UnstableApi::class)
@RunWith(AndroidJUnit4::class)
class SoundPrintsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val db: MyoonDatabase = testDatabase()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prints = SoundPrints(db.soundPrints(), scope)
    private val players = mutableListOf<ExoPlayer>()

    @After
    fun tearDown() {
        players.forEach { it.release() }
        scope.cancel()
        db.close()
    }

    // ---------------------------------------------------------------- helpers

    /** 16-bit WAV: seconds to loudness (dB below full scale), a 220 Hz tone. */
    private fun wav(vararg sections: Pair<Int, Float>, rate: Int = 44_100, channels: Int = 2): Uri {
        val frames = sections.sumOf { it.first } * rate
        val frameSize = channels * 2
        val dataSize = frames * frameSize
        val b = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + dataSize).put("WAVEfmt ".toByteArray()).putInt(16)
        b.putShort(1).putShort(channels.toShort()).putInt(rate).putInt(rate * frameSize)
        b.putShort(frameSize.toShort()).putShort(16)
        b.put("data".toByteArray()).putInt(dataSize)
        var n = 0
        for ((seconds, db) in sections) {
            // A sine is 3 dB below its peak.
            val peak = 10.0.pow((db + 3.01) / 20) * 32_767
            repeat(seconds * rate) {
                val v = (peak * sin(2 * PI * 220 * n++ / rate)).toInt().toShort()
                repeat(channels) { b.putShort(v) }
            }
        }
        return Uri.fromFile(File.createTempFile("sound", ".wav").apply { writeBytes(b.array()); deleteOnExit() })
    }

    /** Takes every buffer on the second offer, like a full audio track does. */
    private class Speaker {
        var positionUs = AudioSink.CURRENT_POSITION_NOT_SET
        var offers = 0
        private var ended = false
        private var refused: ByteBuffer? = null
        private var bytesPerSecond = 176_400

        val sink: AudioSink = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(AudioSink::class.java)) { _, method, args ->
            when (method.name) {
                "supportsFormat" -> (args[0] as Format).sampleMimeType == MimeTypes.AUDIO_RAW
                "getFormatSupport" -> AudioSink.SINK_FORMAT_SUPPORTED_DIRECTLY
                "getFormatOffloadSupport" -> AudioOffloadSupport.DEFAULT_UNSUPPORTED
                "configure" -> (args[0] as? AudioSink.AudioSinkConfig)?.format?.let { bytesPerSecond = it.sampleRate * it.channelCount * 2 }
                "handleBuffer" -> {
                    val b = args[0] as ByteBuffer
                    offers++
                    if (refused !== b) {
                        refused = b
                        false
                    } else {
                        refused = null
                        positionUs = args[1] as Long + b.remaining() * 1_000_000L / bytesPerSecond
                        b.position(b.limit())
                        true
                    }
                }
                "getCurrentPositionUs" -> positionUs
                "playToEndOfStream" -> ended = true
                "isEnded" -> ended
                "hasPendingData" -> !ended
                "flush", "reset" -> {
                    ended = false
                    refused = null
                    positionUs = AudioSink.CURRENT_POSITION_NOT_SET
                }
                "getPlaybackParameters" -> PlaybackParameters.DEFAULT
                "getAudioAttributes" -> AudioAttributes.DEFAULT
                "getSkipSilenceEnabled" -> false
                "getAudioTrackBufferSizeUs" -> C.TIME_UNSET
                else -> null
            }.takeUnless { it == Unit }
        } as AudioSink
    }

    private fun player(prints: SoundPrints = this.prints): ExoPlayer {
        val renderers = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioOutputPlaybackParams: Boolean) =
                prints.tap(Speaker().sink, beats = true)
        }
        return ExoPlayer.Builder(context, renderers).build().also(players::add)
    }

    /** Let Media3 configure and feed the sink as usual and collect the PCM at its final output. */
    private class PcmCapture(context: Context) :
        ForwardingAudioOutputProvider(AudioTrackAudioOutputProvider.Builder(context).build()) {
        val bytes = ByteArrayOutputStream()
        val afterSeek = ByteArrayOutputStream()
        @Volatile var hold = false
        @Volatile var blocked = false
        private var outputs = 0

        override fun getAudioOutput(config: OutputConfig): AudioOutput {
            val first = ++outputs == 1
            val frameSize = Integer.bitCount(config.channelMask) * 2
            var frames = 0L
            return Proxy.newProxyInstance(javaClass.classLoader, arrayOf(AudioOutput::class.java)) { _, method, args ->
                when (method.name) {
                    "write" -> {
                        if (hold && first && frames > 0) {
                            blocked = true
                            false
                        } else {
                            val buffer = args[0] as ByteBuffer
                            val data = ByteArray(buffer.remaining()).also(buffer::get)
                            frames += data.size / frameSize
                            bytes.write(data)
                            if (!first) afterSeek.write(data)
                            true
                        }
                    }
                    "flush" -> { frames = 0; null }
                    "getPositionUs" -> frames * 1_000_000 / config.sampleRate
                    "getSampleRate" -> config.sampleRate
                    "getBufferSizeInFrames" -> (config.bufferSize / frameSize).toLong()
                    "getAudioSessionId" -> config.audioSessionId
                    "getPlaybackParameters" -> PlaybackParameters.DEFAULT
                    "canReuseAudioOutput" -> args[0] == args[2]
                    "isOffloadedPlayback", "isStalled" -> false
                    else -> null
                }
            } as AudioOutput
        }
    }

    private fun pcmPlayer(capture: PcmCapture, tone: Tone? = null, main: Boolean = true): ExoPlayer {
        val renderers = if (tone != null) {
            prints.renderers(context, beats = main, tone = tone) { capture }
        } else {
            object : DefaultRenderersFactory(context) {
                override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioOutputPlaybackParams: Boolean) =
                    DefaultAudioSink.Builder(context).setAudioOutputProvider(capture).build()
            }
        }
        return ExoPlayer.Builder(context, renderers).build().also(players::add)
    }

    private fun capture(items: List<MediaItem>, tone: Tone? = null, main: Boolean = true): ByteArray {
        val output = PcmCapture(context)
        pcmPlayer(output, tone, main).apply {
            setMediaItems(items)
            playToEnd()
            release()
        }
        return output.bytes.toByteArray()
    }

    private fun song(id: String, uri: Uri) = MediaItem.Builder().setMediaId(id).setUri(uri).build()

    private fun ExoPlayer.playToEnd() {
        prepare()
        play()
        awaitPlayback { playbackState == Player.STATE_ENDED }
    }

    private fun ExoPlayer.awaitPlayback(done: () -> Boolean) {
        val until = System.nanoTime() + 20_000_000_000
        while (!done()) {
            assertNull(playerError)
            assertTrue("still at $currentPosition ms of song $currentMediaItemIndex", System.nanoTime() < until)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20))
            Thread.sleep(1)
        }
    }

    private fun print(id: String, prints: SoundPrints = this.prints, until: (SoundPrint) -> Boolean): SoundPrint =
        runBlocking { withTimeout(5_000) { prints.of(id).first { it != null && until(it) }!! } }

    private fun SoundPrint.rounded() = (0 until steps).map { i -> db(i).let { if (it.isNaN()) null else Math.round(it) } }

    // ---------------------------------------------------------------- tests

    @Test
    fun disabledEqualizerMatchesTheRealSinkAcrossTracksAndFormats() {
        for (rate in listOf(44_100, 48_000)) {
            for (channels in listOf(1, 2)) {
                val uri = wav(1 to -18f, rate = rate, channels = channels)
                val queue = listOf(song("first", uri), song("second", uri))
                val baseline = capture(queue)
                assertEquals(2 * rate * channels * 2, baseline.size)
                assertArrayEquals(baseline, capture(queue, Tone()))
            }
        }
    }

    @Test
    fun equalizedToneContinuesAcrossTracksWithoutDroppingFrames() {
        val tone = Tone().apply { set(EqSettings(enabled = true, bass = 500)) }
        val oneSecond = wav(1 to -24f, rate = 48_000)
        val queue = listOf(song("first", oneSecond), song("second", oneSecond))
        val joined = capture(listOf(song("joined", wav(2 to -24f, rate = 48_000))), tone)
        val split = capture(queue, tone)
        assertEquals(2 * 48_000 * 4, split.size)
        assertArrayEquals(joined, split)
        val dry = capture(listOf(song("dry", wav(2 to -24f, rate = 48_000))), Tone())
        assertTrue(!dry.contentEquals(joined))
        assertEquals(print("dry") { it.known() >= 4 }.rounded(), print("joined") { it.known() >= 4 }.rounded())
    }

    @Test
    fun seekIntoSilenceDiscardsEqualizerHistory() {
        val output = PcmCapture(context).apply { hold = true }
        val tone = Tone().apply { set(EqSettings(enabled = true, bass = 1_000)) }
        val p = pcmPlayer(output, tone)
        p.setMediaItem(song("seek", wav(2 to -12f, 1 to Float.NEGATIVE_INFINITY, rate = 48_000)))
        p.prepare()
        p.play()
        p.awaitPlayback { output.blocked }
        p.seekTo(2_000)
        p.awaitPlayback { p.playbackState == Player.STATE_ENDED }
        val silent = output.afterSeek.toByteArray()
        assertEquals(48_000 * 4, silent.size)
        val samples = ByteBuffer.wrap(silent).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        while (samples.hasRemaining()) assertTrue(samples.get().toInt() in -1..1)
    }

    @Test
    fun mainAndCrossfadeTailCanRenderTogetherAtSeparateRates() {
        val tone = Tone().apply { set(EqSettings(enabled = true, bass = 500)) }
        val mainItem = song("main", wav(2 to -20f, rate = 48_000))
        val tailItem = song("tail", wav(2 to -35f, rate = 44_100))
        val mainBaseline = capture(listOf(mainItem), tone)
        val tailBaseline = capture(listOf(tailItem), tone, main = false)
        val mainOutput = PcmCapture(context).apply { hold = true }
        val tailOutput = PcmCapture(context).apply { hold = true }
        val main = pcmPlayer(mainOutput, tone)
        val tail = pcmPlayer(tailOutput, tone, main = false)
        main.setMediaItem(mainItem)
        tail.setMediaItem(tailItem)
        main.prepare()
        tail.prepare()
        main.play()
        tail.play()
        main.awaitPlayback { mainOutput.blocked && tailOutput.blocked }
        mainOutput.hold = false
        tailOutput.hold = false
        main.awaitPlayback { main.playbackState == Player.STATE_ENDED }
        tail.awaitPlayback { tail.playbackState == Player.STATE_ENDED }
        assertArrayEquals(mainBaseline, mainOutput.bytes.toByteArray())
        assertArrayEquals(tailBaseline, tailOutput.bytes.toByteArray())
    }

    @Test
    fun eachSongOfAQueueGetsItsOwnShapeAtTheRightPlace() {
        val p = player()
        p.setMediaItems(listOf(song("a", wav(4 to -30f, 4 to -6f)), song("b", wav(3 to -14f, 3 to -40f))))
        p.playToEnd()
        assertEquals(List(8) { -30 } + List(8) { -6 }, print("a") { it.known() >= 16 }.rounded())
        assertEquals(List(6) { -14 } + List(6) { -40 }, print("b") { it.known() >= 12 }.rounded())
    }

    @Test
    fun aSeekLeavesAGapThatTheNextPlayFills() {
        val item = song("a", wav(6 to -20f, 6 to -8f, 6 to -20f))
        val p = player()
        p.setMediaItem(item, 12_000)
        p.playToEnd()
        val first = print("a") { it.known() >= 12 }
        assertEquals(List(24) { null } + List(12) { -20 }, first.rounded())
        p.setMediaItem(item, 0)
        p.playToEnd()
        assertEquals(List(12) { -20 } + List(12) { -8 } + List(12) { -20 }, print("a") { it.known() >= 36 }.rounded())
    }

    @Test
    fun theShapeIsStillThereAfterARestart() = runBlocking {
        val p = player()
        p.setMediaItem(song("a", wav(8 to -12f, 8 to -24f)))
        p.playToEnd()
        p.release()
        withTimeout(5_000) { while (db.soundPrints().get("a") == null) Thread.sleep(5) }
        val fresh = SoundPrints(db.soundPrints(), scope)
        assertEquals(List(16) { -12 } + List(16) { -24 }, print("a", fresh) { true }.rounded())
        // Heard again from the middle only: what was known stays.
        val q = player(fresh)
        q.setMediaItem(song("a", wav(16 to -12f)), 14_000)
        q.playToEnd()
        assertEquals(32, print("a", fresh) { it.db(31) > -13f }.known())
    }

    @Test
    fun playingAKnownSongAgainWritesNothingButKeepsItLonger() = runBlocking {
        var puts = 0
        val dao = object : SoundPrintDao by db.soundPrints() {
            override suspend fun put(entity: SoundPrintEntity) {
                puts++
                db.soundPrints().put(entity)
            }
        }
        val uri = wav(20 to -12f, 20 to -24f)
        var clock = 1L
        suspend fun playOnce(): Long {
            val now = clock++
            val p = player(SoundPrints(dao, scope) { now })
            p.setMediaItem(song("a", uri))
            p.playToEnd()
            p.release()
            withTimeout(5_000) { while (dao.get("a")?.updatedAt != now) Thread.sleep(5) }
            Thread.sleep(100)
            return puts.toLong()
        }
        val first = playOnce()
        assertTrue("saved: $first", first >= 1)
        assertEquals("nothing new the second time", first, playOnce())
        // When room runs out, the songs not played for longest go first.
        dao.put(SoundPrintEntity("b", byteArrayOf(1), 1))
        dao.touch("a", 5)
        dao.trim(1)
        assertNull(dao.get("b"))
        assertEquals(80, SoundPrint(dao.get("a")!!.levels).known())
    }

    @Test
    fun aSongIsSavedWhileItStillPlays() = runBlocking {
        val tap = prints.tap(Speaker().sink, beats = true)
        val item = song("a", Uri.EMPTY)
        val timeline = SinglePeriodTimeline(60_000_000, true, false, false, null, item)
        val format = Format.Builder().setSampleMimeType(MimeTypes.AUDIO_RAW).setSampleRate(48_000).setChannelCount(2).setPcmEncoding(C.ENCODING_PCM_16BIT).build()
        tap.configure(AudioSink.AudioSinkConfig.Builder(format).setTimeline(timeline).setMediaPeriodId(MediaSource.MediaPeriodId(timeline.getUidOfPeriod(0))).build())
        tap.play()
        // Seventeen seconds, and it neither pauses nor ends.
        for (part in 0 until 170) {
            val bytes = ByteBuffer.allocateDirect(19_200).order(ByteOrder.nativeOrder())
            for (i in 0 until 9_600) bytes.putShort(8_000)
            bytes.flip()
            while (!tap.handleBuffer(bytes, part * 100_000L, 1)) Unit
        }
        withTimeout(5_000) { while (db.soundPrints().get("a") == null) Thread.sleep(5) }
        assertTrue(SoundPrint(db.soundPrints().get("a")!!.levels).known() >= 30)
        tap.release()
    }

    @Test
    fun songsSkippedAfterAMomentAreNotStoredAndClearingTheHistoryRemovesShapes() = runBlocking {
        val p = player()
        p.setMediaItems(listOf(song("short", wav(5 to -10f)), song("long", wav(12 to -10f))))
        p.playToEnd()
        p.release()
        withTimeout(5_000) { while (db.soundPrints().get("long") == null) Thread.sleep(5) }
        assertNull(db.soundPrints().get("short"))
        LibraryRepository(db).clearHistory()
        assertNull(db.soundPrints().get("long"))
    }

    @Test
    fun theSoundReachesTheSpeakerUntouchedAndIsHeardOnlyOnce() {
        val speaker = Speaker()
        val tap = prints.tap(speaker.sink, beats = true)
        val format = Format.Builder().setSampleMimeType(MimeTypes.AUDIO_RAW).setSampleRate(48_000).setChannelCount(2).setPcmEncoding(C.ENCODING_PCM_16BIT).build()
        tap.configure(AudioSink.AudioSinkConfig.Builder(format).build())
        tap.play()
        // One second: silence, with a 60 Hz thump in the middle.
        val sound = ShortArray(96_000) { i ->
            val t = i / 2 / 48_000.0
            if (t in 0.5..0.58) (28_000 * sin(2 * PI * 60 * t)).toInt().toShort() else 0
        }
        for (part in 0 until 10) {
            val bytes = ByteBuffer.allocateDirect(19_200).order(ByteOrder.nativeOrder())
            for (i in 0 until 9_600) bytes.putShort(sound[part * 9_600 + i])
            bytes.flip()
            val before = ByteArray(19_200).also { bytes.duplicate().get(it) }
            val time = 7_000_000L + part * 100_000
            assertTrue("refused once", !tap.handleBuffer(bytes, time, 1))
            assertEquals("position untouched", 0, bytes.position())
            assertTrue(tap.handleBuffer(bytes, time, 1))
            assertArrayEquals(before, ByteArray(19_200).also { bytes.duplicate().apply { position(0) }.get(it) })
        }
        assertEquals(20, speaker.offers)
        // All of it is in the buffer already; the light follows what sounds now.
        fun lightAt(us: Long): Float {
            speaker.positionUs = us
            tap.getCurrentPositionUs(false)
            return prints.beats.at(System.nanoTime())
        }
        assertEquals(0f, lightAt(7_300_000), 0.01f)
        assertTrue("on the thump: ${lightAt(7_560_000)}", lightAt(7_560_000) > 0.8f)
        assertTrue("after it: ${lightAt(7_980_000)}", lightAt(7_980_000) < 0.2f)
        tap.pause()
        assertEquals("paused", 0f, lightAt(7_560_000), 0f)
        tap.play()
        tap.flush()
        assertEquals("after a seek", 0f, lightAt(7_560_000), 0f)
    }

    @Test
    fun aFormatItCannotReadStillPlays() {
        val speaker = Speaker()
        val tap = prints.tap(speaker.sink, beats = true)
        val format = Format.Builder().setSampleMimeType(MimeTypes.AUDIO_E_AC3).setSampleRate(48_000).setChannelCount(6).build()
        tap.configure(AudioSink.AudioSinkConfig.Builder(format).build())
        val b = ByteBuffer.allocateDirect(1_000)
        tap.handleBuffer(b, 0, 1)
        assertTrue(tap.handleBuffer(b, 0, 1))
        assertEquals(0f, prints.beats.at(System.nanoTime()), 0f)
    }
}
