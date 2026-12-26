// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import com.lumierexx.myoon.core.playback.BassBeat
import com.lumierexx.myoon.core.playback.BeatTrack
import com.lumierexx.myoon.core.playback.PcmEar
import com.lumierexx.myoon.core.playback.SoundPrint
import com.lumierexx.myoon.data.db.SoundPrintDao
import com.lumierexx.myoon.data.db.SoundPrintEntity
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Hears what the players put out on its way to the speaker. It notes down each song's
 * [SoundPrint] for the seek bar and the beats for Pemutar's light. This needs no permission,
 * keeps no sound (only how loud each half second was) and sends nothing anywhere.
 *
 * The sound passes through untouched. A format it cannot read simply leaves no print.
 */
@OptIn(UnstableApi::class)
class SoundPrints(private val dao: SoundPrintDao, private val scope: CoroutineScope, private val now: () -> Long = System::currentTimeMillis) {
    /** The main player's bass, for the light behind Pemutar. */
    val beats = BeatTrack()

    private class Song(val id: String) {
        val writer = SoundPrint.Writer()
        /** What was stored before has been read; saving earlier would lose it. */
        var loaded = false
        var unsaved = 0
        var saved = false
    }

    /** The songs heard or asked for last. Also the lock for everything about them. */
    private val songs = object : LinkedHashMap<String, Song>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Song>) = size > IN_MEMORY
    }
    private val prints = MutableStateFlow<Map<String, SoundPrint>>(emptyMap())
    private val toSave = Channel<String>(Channel.UNLIMITED)

    init {
        // One at a time and always the newest state, so an older print never replaces a newer one.
        scope.launch { for (id in toSave) save(id) }
    }

    /** The print of a song: what is known from before, growing while the song plays. */
    fun of(trackId: String): Flow<SoundPrint?> = prints.map { it[trackId] }.distinctUntilChanged().onStart { song(trackId) }

    /** Players built with this are heard. [beats]: this one also moves the light. */
    fun renderers(context: Context, beats: Boolean): RenderersFactory = object : DefaultRenderersFactory(context) {
        override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioOutputPlaybackParams: Boolean): AudioSink? =
            super.buildAudioSink(context, enableFloatOutput, enableAudioOutputPlaybackParams)?.let { tap(it, beats) }
    }

    internal fun tap(sink: AudioSink, beats: Boolean): AudioSink = Tap(sink, beats)

    private fun song(id: String): Song = synchronized(songs) {
        songs[id] ?: Song(id).also { s ->
            songs[id] = s
            scope.launch {
                val stored = runCatching { dao.get(id) }
                synchronized(songs) {
                    stored.getOrNull()?.let { s.writer.fillFrom(SoundPrint(it.levels)) }
                    s.saved = stored.getOrNull() != null
                    s.loaded = stored.isSuccess
                    publish(s)
                }
                if (stored.getOrNull() != null) store { dao.touch(id, now()) }
            }
        }
    }

    private fun publish(s: Song) {
        val print = s.writer.snapshot()
        if (print.known() > 0) prints.update { (it + (s.id to print)).filterKeys(songs::containsKey) }
    }

    private fun stepDone(s: Song) {
        publish(s)
        if (++s.unsaved >= SAVE_EVERY) toSave.trySend(s.id)
    }

    private fun heard(s: Song, timeUs: Long, durationUs: Long, meanSquare: Float) = synchronized(songs) {
        if (s.writer.add(timeUs, durationUs, meanSquare)) stepDone(s)
    }

    /** The song stops or jumps here. */
    private fun interrupted(s: Song) = synchronized(songs) {
        if (s.writer.close()) stepDone(s)
        if (s.unsaved > 0) toSave.trySend(s.id)
    }

    private suspend fun save(id: String) {
        val (song, print) = synchronized(songs) {
            val s = songs[id]?.takeIf { it.loaded && it.unsaved > 0 } ?: return
            val print = s.writer.snapshot()
            // Skipped after a few seconds: not worth a row.
            if (print.known() < WORTH_KEEPING) return
            s.unsaved = 0
            s to print
        }
        store {
            dao.put(SoundPrintEntity(id, print.toBytes(), now()))
            if (!song.saved) dao.trim(KEEP)
            song.saved = true
        }
    }

    /** A full or damaged storage costs the drawing, never the music. */
    private suspend fun store(write: suspend () -> Unit) {
        try {
            write()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    private inner class Tap(sink: AudioSink, private val withBeats: Boolean) : ForwardingAudioSink(sink) {
        private val beat = BassBeat()
        private var song: Song? = null
        private var encoding = C.ENCODING_INVALID

        /** Buffer times minus this are times in the song. */
        private var offsetUs = 0L

        /** Already heard, but not fully taken by the speaker yet: it will be offered again. */
        private var pending: ByteBuffer? = null
        private var samples = ShortArray(0)
        private val ear = PcmEar { timeUs, durationUs, all, bass ->
            song?.let { heard(it, timeUs - offsetUs, durationUs, all) }
            if (withBeats) beats.put(timeUs, beat.next(bass))
        }

        override fun configure(config: AudioSink.AudioSinkConfig) {
            super.configure(config)
            val f = config.format
            encoding = if (f.sampleMimeType == MimeTypes.AUDIO_RAW) f.pcmEncoding else C.ENCODING_INVALID
            ear.configure(f.sampleRate, f.channelCount)
            switchTo(songOf(config))
        }

        override fun setOutputStreamOffsetUs(outputStreamOffsetUs: Long) {
            super.setOutputStreamOffsetUs(outputStreamOffsetUs)
            offsetUs = outputStreamOffsetUs
        }

        override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
            if (buffer !== pending) {
                pending = buffer
                hear(buffer, presentationTimeUs)
            }
            val taken = super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
            if (taken) pending = null
            return taken
        }

        override fun getCurrentPositionUs(sourceEnded: Boolean): Long = super.getCurrentPositionUs(sourceEnded).also {
            if (withBeats && it != AudioSink.CURRENT_POSITION_NOT_SET) beats.position(it, System.nanoTime())
        }

        override fun play() {
            super.play()
            if (withBeats) beats.running(true, System.nanoTime())
        }

        override fun pause() {
            super.pause()
            rest()
        }

        override fun flush() {
            super.flush()
            jump()
        }

        override fun reset() {
            super.reset()
            rest()
            jump()
            switchTo(null)
        }

        override fun release() {
            super.release()
            rest()
            jump()
            switchTo(null)
        }

        private fun rest() {
            if (withBeats) beats.running(false, System.nanoTime())
            song?.let(::interrupted)
        }

        private fun jump() {
            pending = null
            ear.reset()
            song?.let(::interrupted)
            if (withBeats) {
                beats.clear()
                beat.reset()
            }
        }

        private fun switchTo(id: String?) {
            if (song?.id == id) return
            song?.let(::interrupted)
            song = id?.let(::song)
        }

        private fun hear(buffer: ByteBuffer, timeUs: Long) {
            // A view of its own: the speaker's position in the buffer stays where it is.
            val view = buffer.duplicate().order(ByteOrder.nativeOrder())
            val count = when (encoding) {
                C.ENCODING_PCM_16BIT -> {
                    val shorts = view.asShortBuffer()
                    shorts.remaining().also { n -> shorts.get(room(n), 0, n) }
                }
                C.ENCODING_PCM_FLOAT -> {
                    val floats = view.asFloatBuffer()
                    val n = floats.remaining()
                    val out = room(n)
                    for (i in 0 until n) out[i] = (floats.get(i).coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
                    n
                }
                else -> return
            }
            ear.hear(timeUs, samples, count)
        }

        private fun room(count: Int): ShortArray {
            if (samples.size < count) samples = ShortArray(count)
            return samples
        }

        private fun songOf(config: AudioSink.AudioSinkConfig): String? {
            val period = config.mediaPeriodId ?: return null
            val index = config.timeline.getIndexOfPeriod(period.periodUid)
            if (index == C.INDEX_UNSET) return null
            val window = config.timeline.getPeriod(index, Timeline.Period()).windowIndex
            return config.timeline.getWindow(window, Timeline.Window()).mediaItem.mediaId.takeIf { it.isNotEmpty() }
        }
    }

    private companion object {
        const val IN_MEMORY = 6

        /** Steps between saves while a song plays: a quarter of a minute. */
        const val SAVE_EVERY = 30

        /** Ten seconds. */
        const val WORTH_KEEPING = 20

        /** About half a kilobyte each. */
        const val KEEP = 2_000
    }
}
