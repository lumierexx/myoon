// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.player

import android.app.Application
import android.content.ComponentName
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.lumierexx.myoon.R
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import com.lumierexx.myoon.playback.PlaybackService
import com.lumierexx.myoon.playback.TrackUnavailableException
import com.lumierexx.myoon.playback.toMediaItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class QueueEntry(val mediaId: String, val title: String, val artist: String)

data class PlayerUiState(
    val connected: Boolean = false,
    val library: List<Track> = emptyList(),
    val queue: List<QueueEntry> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val shuffle: Boolean = false,
    @Player.RepeatMode val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val error: String? = null,
) {
    val current: QueueEntry? get() = queue.getOrNull(currentIndex)
}

@UnstableApi
class PlayerViewModel(app: Application) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(PlayerUiState(library = app.appGraph.testAudio.tracks))
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
    private val controllerFuture = MediaController.Builder(app, token).buildAsync()
    private var controller: MediaController? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = sync(player)

        override fun onPlayerError(error: PlaybackException) {
            _state.update { it.copy(error = describe(error)) }
        }
    }

    init {
        viewModelScope.launch {
            val c = controllerFuture.await()
            controller = c
            c.addListener(listener)
            sync(c)
            _state.update { it.copy(connected = true) }
            while (isActive) {
                if (c.isPlaying) {
                    _state.update { it.copy(positionMs = c.currentPosition, durationMs = c.duration.coerceAtLeast(0)) }
                }
                delay(500)
            }
        }
    }

    fun playFrom(index: Int) = withController { c ->
        Log.d("MyoonPlayback", "ui playFrom index=$index")
        val items = _state.value.library.map(Track::toMediaItem)
        c.setMediaItems(items, index, 0L)
        c.prepare()
        c.play()
    }

    fun enqueue(track: Track) = withController { c ->
        c.addMediaItem(track.toMediaItem())
        if (c.playbackState == Player.STATE_IDLE) c.prepare()
    }

    fun togglePlay() = withController { c ->
        if (c.isPlaying) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            if (c.playbackState == Player.STATE_ENDED) c.seekToDefaultPosition()
            c.play()
        }
    }

    fun next() = withController { it.seekToNext() }

    fun previous() = withController { it.seekToPrevious() }

    fun seekTo(positionMs: Long) = withController {
        it.seekTo(positionMs)
        _state.update { s -> s.copy(positionMs = positionMs) }
    }

    fun toggleShuffle() = withController { it.shuffleModeEnabled = !it.shuffleModeEnabled }

    fun cycleRepeat() = withController {
        it.repeatMode = when (it.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun playQueueItem(index: Int) = withController { c ->
        c.seekToDefaultPosition(index)
        if (c.playbackState == Player.STATE_IDLE) c.prepare()
        c.play()
    }

    fun removeQueueItem(index: Int) = withController { it.removeMediaItem(index) }

    fun dismissError() = _state.update { it.copy(error = null) }

    private inline fun withController(block: (MediaController) -> Unit) {
        controller?.let(block)
    }

    private fun sync(p: Player) {
        val queue = List(p.mediaItemCount) { i ->
            val item = p.getMediaItemAt(i)
            QueueEntry(
                mediaId = item.mediaId,
                title = item.mediaMetadata.title?.toString() ?: item.mediaId,
                artist = item.mediaMetadata.artist?.toString().orEmpty(),
            )
        }
        _state.update {
            it.copy(
                queue = queue,
                currentIndex = if (queue.isEmpty()) -1 else p.currentMediaItemIndex,
                isPlaying = p.isPlaying,
                isBuffering = p.playbackState == Player.STATE_BUFFERING,
                shuffle = p.shuffleModeEnabled,
                repeatMode = p.repeatMode,
                positionMs = p.currentPosition,
                durationMs = p.duration.coerceAtLeast(0),
                error = if (p.playerError == null) it.error else describe(p.playerError!!),
            )
        }
    }

    private fun describe(error: PlaybackException): String {
        val ctx = getApplication<Application>()
        var cause: Throwable? = error
        while (cause != null) {
            if (cause is TrackUnavailableException) {
                return ctx.getString(
                    when (cause.resolveError.reason) {
                        Reason.LOGIN_REQUIRED -> R.string.error_login_required
                        Reason.BOT_CHECK -> R.string.error_bot_check
                        Reason.NOT_FOUND -> R.string.error_not_found
                        Reason.UNAVAILABLE -> R.string.error_unavailable
                        Reason.NETWORK -> R.string.error_network
                        Reason.UNKNOWN -> R.string.error_generic
                    },
                )
            }
            cause = cause.cause
        }
        return ctx.getString(R.string.error_playback, error.errorCodeName)
    }

    override fun onCleared() {
        controller?.removeListener(listener)
        MediaController.releaseFuture(controllerFuture)
    }
}
