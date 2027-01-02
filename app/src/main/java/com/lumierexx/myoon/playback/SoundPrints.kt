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
import androidx.media3.exoplayer.audio.AudioOutputProvider
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import com.lumierexx.myoon.core.playback.BassBeat
import com.lumierexx.myoon.core.playback.BeatTrack
import com.lumierexx.myoon.core.playback.PcmEar
import com.lumierexx.myoon.core.playback.SoundPrint
import com.lumierexx.myoon.core.playback.StepQueue
import com.lumierexx.myoon.data.db.SoundPrintDao
import com.lumierexx.myoon.data.db.SoundPrintEntity
import java.nio.ByteBuffer
import java.util.concurrent.CopyOnWriteArrayList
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
import kotlinx.coroutines.withTimeoutOrNull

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

    /**
     * The songs heard or asked for last. Also the lock for everything about them, which the
     * audio threads never take: what they measure comes through [queues].
     */
    private val songs = object : LinkedHashMap<String, Song>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Song>) = size > IN_MEMORY
    }
    private val prints = MutableStateFlow<Map<String, SoundPrint>>(emptyMap())
    private val toSave = Channel<String>(Channel.UNLIMITED)

    /** One for each player. */
    private val queues = CopyOnWriteArrayList<Heard>()
    private val wake = Channel<Unit>(Channel.CONFLATED)

    init {
        scope.launch {
            while (true) {
                collect()
                // While something plays, about as often as there is a new step; else only when told.
                if (queues.any { it.playing }) withTimeoutOrNull(SoundPrint.STEP_MS) { wake.receive() } else wake.receive()
            }
        }
        // One at a time and always the newest state, so an older print never replaces a newer one.
        scope.launch { for (id in toSave) save(id) }
    }

    /** The print of a song: what is known from before, growing while the song plays. */
    fun of(trackId: String): Flow<SoundPrint?> = prints.map { it[trackId] }.distinctUntilChanged().onStart { song(trackId) }

    /** Players built with this are heard. [beats]: this one also moves the light. */
    internal fun renderers(
        context: Context,
        beats: Boolean,
        tone: Tone,
        outputProvider: () -> AudioOutputProvider = { QuickOutput.provider(context, tone) },
    ): RenderersFactory = object : DefaultRenderersFactory(context) {
        override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioOutputPlaybackParams: Boolean): AudioSink {
            val processor = ToneProcessor(tone, mainPlayer = beats)
            val sink = DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
                .setAudioOutputProvider(outputProvider())
                .setAudioProcessors(arrayOf(processor))
                .build()
            return Tap(sink, beats, processor)
        }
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
                    // Asked for while this was still loading.
                    if (s.loaded && s.unsaved > 0) toSave.trySend(id)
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

    /** What one player heard and nobody has looked at yet. */
    private class Heard {
        val steps = StepQueue()
        @Volatile var playing = false
        @Volatile var released = false
    }

    /** Takes over what the players heard since the last time. */
    private fun collect() = synchronized(songs) {
        val changed = LinkedHashSet<Song>()
        val reader = object : StepQueue.Reader {
            override fun onStarted(id: String) {
                song(id)
            }

            override fun onStep(id: String, step: Int, level: Byte) {
                val s = song(id)
                if (!s.writer.put(step, level)) return
                changed += s
                if (++s.unsaved >= SAVE_EVERY) toSave.trySend(s.id)
            }

            override fun onStopped(id: String) {
                if (song(id).unsaved > 0) toSave.trySend(id)
            }
        }
        for (q in queues) {
            // Asked first: nothing is added after a release.
            val done = q.released
            q.steps.drain(reader)
            if (done) queues.remove(q)
        }
        changed.forEach(::publish)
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

    /**
     * Runs on a player's own thread, between the decoder and the speaker: a wait here can be
     * heard. So nothing in it takes a lock, and nothing that runs for every buffer allocates.
     */
    private inner class Tap(
        sink: AudioSink,
        private val withBeats: Boolean,
        private val tone: ToneProcessor? = null,
    ) : ForwardingAudioSink(sink) {
        private val heard = Heard().also(queues::add)
        private val beat = BassBeat()
        private var song: String? = null
        private var encoding = C.ENCODING_INVALID

        /** Buffer times minus this are times in the song. */
        private var offsetUs = 0L

        /** Already heard, but not fully taken by the speaker yet: it will be offered again. */
        private var pending: ByteBuffer? = null
        private val meter = SoundPrint.Meter { step, level ->
            song?.let { heard.steps.step(it, step, level) }
            if (heard.steps.halfFull) wake.trySend(Unit)
        }
        private val ear: PcmEar = PcmEar { timeUs, durationUs, all, bass ->
            if (song != null) meter.add(timeUs - offsetUs, durationUs, all)
            if (withBeats) beats.put(timeUs, beat.next(bass), levels())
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
            heard.playing = true
            wake.trySend(Unit)
            if (withBeats) beats.running(true, System.nanoTime())
        }

        override fun pause() {
            super.pause()
            rest()
        }

        override fun flush() {
            tone?.clear()
            super.flush()
            jump()
        }

        override fun reset() {
            tone?.clear()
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
            heard.released = true
            wake.trySend(Unit)
        }

        private fun rest() {
            heard.playing = false
            if (withBeats) beats.running(false, System.nanoTime())
            interrupted()
        }

        /** The song stops or jumps here. */
        private fun interrupted() {
            meter.close()
            song?.let(heard.steps::stopped)
            wake.trySend(Unit)
        }

        private fun jump() {
            pending = null
            ear.reset()
            interrupted()
            if (withBeats) {
                beats.clear()
                beat.reset()
            }
        }

        private fun switchTo(id: String?) {
            if (song == id) return
            interrupted()
            song = id
            id?.let(heard.steps::started)
            wake.trySend(Unit)
        }

        private fun hear(buffer: ByteBuffer, timeUs: Long) {
            ear.detailed = withBeats && beats.watched(System.nanoTime())
            when (encoding) {
                C.ENCODING_PCM_16BIT -> ear.hear(timeUs, buffer)
                C.ENCODING_PCM_FLOAT -> ear.hear(timeUs, buffer, float = true)
            }
        }

        private fun levels() = ear.levels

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
