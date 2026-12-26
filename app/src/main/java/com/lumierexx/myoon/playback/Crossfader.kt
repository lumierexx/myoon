// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import android.content.Context
import android.os.Looper
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.PlayerMessage
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.lumierexx.myoon.core.playback.Crossfade
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Crossfade with the queue and the media session left on the one main player.
 *
 * Ten seconds before the fade, a second, session-less player loads the ending of the
 * current song (same track URI, so the cached stream URL is reused) and waits paused at
 * the fade point. When the main player reaches that point, the second player plays the
 * last [Crossfade.DURATION_MS] fading out while the main player moves on to the next song
 * fading in (equal power). The second player never takes audio focus. Anything the
 * listener does during the fade (pause, seek, skip, an error) ends it at once: the second
 * player is released and the main volume is back to full.
 *
 * If the ending is not ready in time, that transition simply stays gapless.
 *
 * Every song change logs one line under [TAG]: the fade started and finished, the
 * reason it was cancelled, or why that song ended without one.
 */
@UnstableApi
class Crossfader(
    private val context: Context,
    private val main: ExoPlayer,
    /** For the second player: the song's ending is part of its sound print too. */
    private val tailRenderers: RenderersFactory,
    private val dataSourceFactory: DataSource.Factory,
    private val scope: CoroutineScope,
    /** Normalization and effects of both players; the fade only sets their level. */
    private val sound: SoundFx,
    /** Crossfade switched on, playlists allowed, queue from a playlist, sleep timer at end of song. */
    private val settings: () -> Settings,
) : Player.Listener {
    data class Settings(val enabled: Boolean, val inCollections: Boolean, val collectionQueue: Boolean, val stopAtEnd: Boolean)

    private var prepareMessage: PlayerMessage? = null
    private var fadeMessage: PlayerMessage? = null
    private var tail: ExoPlayer? = null
    private var tailFor: String? = null
    private var fadeJob: Job? = null
    /** True while this class itself moves the main player to the next song. */
    private var switching = false
    /** The song the running fade moved to: its own late events (prepared, position adjusted) are not the listener's. */
    private var fadingTo: String? = null
    /** Why the current song will end without a fade (for the log), or null when one is planned. */
    private var offReason: String? = null

    init {
        main.addListener(this)
    }

    /** Plans the fade for the current song again (after any change of song, settings or position). */
    fun reschedule() {
        cancelMessages()
        if (fadeJob?.isActive == true) return
        val duration = main.duration
        val item = main.currentMediaItem
        val s = settings()
        val why = if (item == null || duration == C.TIME_UNSET) "song not loaded" else Crossfade.whyNot(
            Crossfade.Conditions(
                enabled = s.enabled,
                inCollections = s.inCollections,
                collectionQueue = s.collectionQueue,
                hasNext = main.hasNextMediaItem(),
                repeatOne = main.repeatMode == Player.REPEAT_MODE_ONE,
                durationMs = duration,
                stopAtEnd = s.stopAtEnd,
            ),
        )
        offReason = why
        if (why != null) {
            releaseTail()
            return
        }
        val index = main.currentMediaItemIndex
        val start = Crossfade.startAt(duration)
        if (tailFor != item!!.mediaId) releaseTail()
        if (main.currentPosition >= start) {
            offReason = "position already inside the last ${Crossfade.DURATION_MS / 1000} s"
            return
        }
        val prepareAt = Crossfade.prepareAt(duration)
        if (main.currentPosition >= prepareAt) {
            prepareTail(item, start)
        } else {
            prepareMessage = main.createMessage { _, _ -> prepareTail(item, start) }
                .setLooper(Looper.getMainLooper())
                .setPosition(index, prepareAt)
                .setDeleteAfterDelivery(true)
                .send()
        }
        fadeMessage = main.createMessage { _, _ -> startFade(item.mediaId, start) }
            .setLooper(Looper.getMainLooper())
            .setPosition(index, start)
            .setDeleteAfterDelivery(true)
            .send()
    }

    private fun prepareTail(item: MediaItem, start: Long) {
        if (tailFor == item.mediaId && tail != null) return
        releaseTail()
        tailFor = item.mediaId
        tail = ExoPlayer.Builder(context, tailRenderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                /* handleAudioFocus = */ false,
            )
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
            .apply {
                sound.attach(this)
                setMediaItem(item, start)
                playWhenReady = false
                prepare()
            }
    }

    private fun startFade(mediaId: String, start: Long) {
        val t = tail
        val stillThere = main.currentMediaItem?.mediaId == mediaId && main.isPlaying &&
            main.currentPosition in (start - 1_000)..(start + 1_500)
        val skip = when {
            t == null || tailFor != mediaId -> "ending not loaded"
            t.playbackState != Player.STATE_READY -> "ending not ready in time (state ${t.playbackState})"
            main.currentMediaItem?.mediaId != mediaId -> "song changed"
            !main.isPlaying -> "not playing"
            !stillThere -> "position moved (${main.currentPosition} ms, fade at $start ms)"
            !main.hasNextMediaItem() -> "no next song"
            else -> null
        }
        if (skip != null || t == null) {
            offReason = "cancelled: $skip"
            releaseTail()
            return
        }
        // The fade point arrives on this thread a little late; the ending carries on from
        // where the main player actually is (plus the time its own output takes to start),
        // so no part of the old song is heard twice.
        val from = main.currentPosition + TAIL_START_MS
        val late = from - start
        if (late > SEEK_TOLERANCE_MS) t.seekTo(from)
        Log.i(TAG, "crossfade start (${Crossfade.DURATION_MS} ms, ending from +$late ms)")
        offReason = null
        // The new song starts silent; the old one is at full volume and only reaches 0 at the end.
        sound.setLevel(main, 0f)
        sound.setLevel(t, 1f)
        t.play()
        switching = true
        main.seekToNextMediaItem()
        switching = false
        fadingTo = main.currentMediaItem?.mediaId
        fadeJob = scope.launch {
            val began = System.nanoTime()
            while (true) {
                val f = ((System.nanoTime() - began) / 1_000_000f / Crossfade.DURATION_MS).coerceIn(0f, 1f)
                val (out, `in`) = Crossfade.gains(f)
                sound.setLevel(t, out)
                sound.setLevel(main, `in`)
                if (f >= 1f) break
                delay(STEP_MS)
            }
            Log.i(TAG, "crossfade done")
            finishFade()
            reschedule()
        }
    }

    private fun finishFade() {
        fadeJob?.cancel()
        fadeJob = null
        fadingTo = null
        sound.setLevel(main, 1f)
        releaseTail()
    }

    private fun releaseTail() {
        tail?.let(sound::detach)
        tail?.release()
        tail = null
        tailFor = null
    }

    private fun cancelMessages() {
        prepareMessage?.cancel()
        fadeMessage?.cancel()
        prepareMessage = null
        fadeMessage = null
    }

    private val fading get() = fadeJob?.isActive == true

    /** Ends a running fade at once (listener action) and plans the next one. */
    private fun interrupt(reason: String) {
        if (fading) {
            Log.i(TAG, "crossfade cancelled: $reason")
            finishFade()
        }
        reschedule()
    }

    // ---------------------------------------------------------------- main player events

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        if (switching) return
        // The song the fade moved to, reported again once it is prepared: still the same fade.
        if (fading && mediaItem?.mediaId == fadingTo) return
        if (!fading && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
            Log.i(TAG, "crossfade off: ${offReason ?: "not planned"}")
        }
        interrupt("song changed")
    }

    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        if (switching) return
        // The move to the next song itself, if the player reports it late.
        if (fading && newPosition.mediaItem?.mediaId == fadingTo && oldPosition.mediaItem?.mediaId != fadingTo) return
        // Only a seek by the listener ends a fade. SEEK_ADJUSTMENT is the player settling the
        // position of the song the fade itself moved to, once that song is prepared.
        when (reason) {
            Player.DISCONTINUITY_REASON_SEEK -> interrupt("seek")
            Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT -> if (!fading) reschedule()
        }
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (!playWhenReady) interrupt("paused")
    }

    /** A call or the assistant silences the main player without pausing it: the ending must stop too. */
    override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
        if (playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) interrupt("suppressed")
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        // Duration becomes known once the song is ready.
        if (playbackState == Player.STATE_READY && !fading && fadeMessage == null) reschedule()
        if (playbackState == Player.STATE_IDLE) interrupt("player stopped or error")
    }

    override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
        // Songs added or removed (Auto-DJ refill, queue edits) change "has a next song".
        if (!fading) reschedule()
    }

    override fun onRepeatModeChanged(repeatMode: Int) = reschedule()

    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = reschedule()

    fun release() {
        cancelMessages()
        finishFade()
        main.removeListener(this)
    }

    private companion object {
        const val TAG = "MyoonCrossfade"
        const val STEP_MS = 40L
        /** About how long the second player's audio output takes to be heard after play(). */
        const val TAIL_START_MS = 60L
        /** Below this the ending is already close enough; a seek would only cost a rebuffer. */
        const val SEEK_TOLERANCE_MS = 30L
    }
}
