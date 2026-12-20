// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import android.content.Context
import android.os.Looper
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.PlayerMessage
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
 */
class Crossfader(
    private val context: Context,
    private val main: ExoPlayer,
    private val dataSourceFactory: DataSource.Factory,
    private val scope: CoroutineScope,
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
        val ok = item != null && duration != C.TIME_UNSET && Crossfade.applies(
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
        if (!ok) {
            releaseTail()
            return
        }
        val index = main.currentMediaItemIndex
        val start = Crossfade.startAt(duration)
        if (tailFor != item!!.mediaId) releaseTail()
        if (main.currentPosition >= start) return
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
        tail = ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                /* handleAudioFocus = */ false,
            )
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
            .apply {
                setMediaItem(item, start)
                playWhenReady = false
                prepare()
            }
    }

    private fun startFade(mediaId: String, start: Long) {
        val t = tail
        val stillThere = main.currentMediaItem?.mediaId == mediaId && main.isPlaying &&
            main.currentPosition in (start - 1_000)..(start + 1_500)
        if (t == null || tailFor != mediaId || t.playbackState != Player.STATE_READY || !stillThere || !main.hasNextMediaItem()) {
            Log.i(TAG, "crossfade skipped (ending not ready or song changed)")
            releaseTail()
            return
        }
        Log.i(TAG, "crossfade start")
        t.volume = 1f
        t.play()
        main.volume = 0f
        switching = true
        main.seekToNextMediaItem()
        switching = false
        fadeJob = scope.launch {
            val began = System.nanoTime()
            while (true) {
                val f = ((System.nanoTime() - began) / 1_000_000f / Crossfade.DURATION_MS).coerceIn(0f, 1f)
                val (out, `in`) = Crossfade.gains(f)
                t.volume = out
                main.volume = `in`
                if (f >= 1f) break
                delay(STEP_MS)
            }
            finishFade()
            reschedule()
        }
    }

    private fun finishFade() {
        fadeJob?.cancel()
        fadeJob = null
        main.volume = 1f
        releaseTail()
    }

    private fun releaseTail() {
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

    /** Ends a running fade at once (listener action) and plans the next one. */
    private fun interrupt() {
        if (fadeJob?.isActive == true) {
            Log.i(TAG, "crossfade interrupted")
            finishFade()
        }
        reschedule()
    }

    // ---------------------------------------------------------------- main player events

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        if (switching) return
        interrupt()
    }

    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        if (switching) return
        if (reason == Player.DISCONTINUITY_REASON_SEEK || reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT) interrupt()
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (!playWhenReady) interrupt()
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        // Duration becomes known once the song is ready.
        if (playbackState == Player.STATE_READY && fadeJob?.isActive != true && fadeMessage == null) reschedule()
        if (playbackState == Player.STATE_IDLE) interrupt()
    }

    override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
        // Songs added or removed (Auto-DJ refill, queue edits) change "has a next song".
        if (fadeJob?.isActive != true) reschedule()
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
    }
}
