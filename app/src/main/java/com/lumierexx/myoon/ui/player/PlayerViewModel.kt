// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.player

import com.lumierexx.myoon.core.playback.Bands
import com.lumierexx.myoon.ui.components.shown
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.ExperimentalCoroutinesApi
import com.lumierexx.myoon.core.playback.SoundPrint
import android.app.Application
import android.widget.Toast
import android.content.ComponentName
import android.os.Bundle
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.lumierexx.myoon.R
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.core.discover.NotSuggested
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import com.lumierexx.myoon.playback.PlaybackService
import com.lumierexx.myoon.playback.SessionContract
import com.lumierexx.myoon.provider.testaudio.TestAudioProvider
import com.lumierexx.myoon.playback.toMediaItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class QueueEntry(
    val mediaId: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val artworkUrl: String? = null,
    val durationMs: Long? = null,
    /** Public link for "Bagikan"; null for tracks without one (debug test tones). */
    val shareUrl: String? = null,
) {
    /** "Artist · Album" as under the Pemutar title. */
    val subtitle: String get() = listOfNotNull(artist.takeIf { it.isNotBlank() }, album?.takeIf { it.isNotBlank() }).joinToString(" · ")

    fun toTrack(): Track = Track(TrackId(mediaId), title, artist, album, durationMs, artworkUrl)
}

/** Why the current track stopped, as far as Myōon can tell. */
data class PlaybackFailure(
    val reason: Reason,
    /** A dropped connection that the service will retry by itself once online. */
    val autoResume: Boolean = false,
)

sealed interface SleepTimerOption {
    data class Minutes(val minutes: Int) : SleepTimerOption
    data object EndOfTrack : SleepTimerOption
    data object Off : SleepTimerOption
}

/** Active sleep timer; [endsAtElapsed] is SystemClock.elapsedRealtime() for minute timers. */
data class SleepTimer(val option: SleepTimerOption, val endsAtElapsed: Long? = null)

data class PlayerUiState(
    val connected: Boolean = false,
    val library: List<Track> = emptyList(),
    val queue: List<QueueEntry> = emptyList(),
    val currentIndex: Int = -1,
    /** Neighbours in play order (shuffle and repeat included), -1 when there is none. */
    val previousIndex: Int = -1,
    val nextIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    /** Buffering on the way to playing (after a seek or a new song), not while paused. */
    val isLoading: Boolean = false,
    val shuffle: Boolean = false,
    @param:Player.RepeatMode val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val durationMs: Long = 0,
    val failure: PlaybackFailure? = null,
    /** Stopped by a dropped connection and set to resume once online; shown as playing so it can be paused. */
    val waitingForNetwork: Boolean = false,
    val sleepTimer: SleepTimer? = null,
) {
    /** What play/pause buttons show: pause while playing or while waiting to resume. */
    val showsPause: Boolean get() = isPlaying || isLoading || waitingForNetwork

    val current: QueueEntry? get() = queue.getOrNull(currentIndex)
}

/** Songs just taken out of the queue, with what is needed to put them back as they were. */
class RemovedSongs internal constructor(
    /** With their places in the queue as it was, first to last. */
    internal val songs: List<IndexedValue<MediaItem>>,
    /** The queue without them. Once that changes, their old places mean nothing anymore. */
    internal val left: List<String>,
    /** Where the first one was, if it was the song playing. */
    internal val positionMs: Long?,
    /** The song playing in its stead. */
    internal val next: Int,
) {
    /** Songs added at the end change nothing. */
    internal fun fits(queue: List<QueueEntry>): Boolean =
        if (left.isEmpty()) queue.isEmpty() else queue.size >= left.size && left.indices.all { queue[it].mediaId == left[it] }
}

@UnstableApi
class PlayerViewModel(app: Application) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(PlayerUiState(library = app.appGraph.testAudio?.tracks.orEmpty()))
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    /**
     * Playback position, ticking every 500 ms while playing and when a lyric line begins. Kept apart
     * from [state] so the tick only recomposes the seek bar, not every screen that reads [state].
     */
    private val _position = MutableStateFlow(0L)

    /** 500 ms normally; 200 ms while synced lyrics are on screen. */
    @Volatile
    private var tickMs = 500L

    /** When in the song the lines on screen begin, in order. */
    @Volatile
    var lineStarts: List<Long> = emptyList()

    fun setFastPosition(fast: Boolean) {
        tickMs = if (fast) 200L else 500L
        // Start the lyrics from the true position instead of waiting for the next tick.
        if (fast) controller?.let { _position.value = it.currentPosition }
    }

    /**
     * Seeks to [ms] in the current song (a tapped lyric line); a paused song stays paused. The song is named
     * along with it: without that, Media3 refuses to seek in one that is not loaded yet, like the last queue's.
     */
    fun seekTo(ms: Long) = withController { c ->
        c.seekTo(c.currentMediaItemIndex, ms)
        _position.value = ms
    }
    val position: StateFlow<Long> = _position.asStateFlow()

    /** Where the song is at this very moment, between two ticks of [position] too. */
    fun now(): Long = controller?.currentPosition ?: _position.value

    /** Shape of the current song's sound for the seek bar; null until something of it was heard. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val soundPrint: StateFlow<SoundPrint?> = state.map { it.current?.mediaId }.distinctUntilChanged()
        .flatMapLatest { id -> if (id == null) flowOf(null) else app.appGraph.soundPrints.of(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Bass sounding right now (0..1), for the light behind Pemutar and Lirik. */
    fun beat(): Float = getApplication<Application>().appGraph.soundPrints.beats.at(System.nanoTime())

    /** How much of each sound band ([Bands]) sounds right now, for the wave along Pemutar's seek bar. */
    fun wave(out: FloatArray) = getApplication<Application>().appGraph.soundPrints.beats.levels(System.nanoTime(), out)

    private val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
    private val controllerFuture = MediaController.Builder(app, token)
        .setListener(
            object : MediaController.Listener {
                override fun onExtrasChanged(controller: MediaController, extras: Bundle) = sync(controller)
            },
        )
        .buildAsync()
    private var controller: MediaController? = null

    /** Error the user closed; hidden until a different error happens. */
    private var dismissedError: PlaybackException? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = sync(player)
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
                    _position.value = c.currentPosition
                    val duration = c.duration
                    if (duration > 0 && duration != _state.value.durationMs) _state.update { it.copy(durationMs = duration) }
                }
                delay(if (c.isPlaying) untilNextLine(c.currentPosition).coerceAtMost(tickMs) else tickMs)
            }
        }
    }

    /** Lyric lines begin on time, not at the next tick after it. */
    private fun untilNextLine(position: Long): Long = lineStarts.firstOrNull { it > position }?.minus(position) ?: Long.MAX_VALUE

    /** Something is chosen to play. A station or a link still being looked up gives way to it. */
    private fun choose(): Long = getApplication<Application>().appGraph.autoDj.letGo()

    /**
     * A manual play: replaces the queue and ends a running Auto-DJ station.
     * [collection]: started from a playlist or the liked songs (no crossfade unless allowed in Profil).
     */
    fun playTracks(tracks: List<Track>, index: Int, collection: Boolean = false) = play { c ->
        forgetRemoved()
        Log.i(TAG, "ui play index=$index of ${tracks.size} collection=$collection")
        val graph = getApplication<Application>().appGraph
        graph.autoDj.stop()
        graph.prefs.setQueueFromCollection(collection)
        c.setMediaItems(tracks.map(Track::toMediaItem), index, 0L)
        c.prepare()
        c.play()
    }

    /** Continues [tracks] at [index] from [positionMs]; just plays when that song is already loaded. */
    fun resume(tracks: List<Track>, index: Int, positionMs: Long) = play { c ->
        if (c.currentMediaItem?.mediaId == tracks[index].id.value) {
            val over = c.playbackState == Player.STATE_ENDED
            // This song, said outright: after the end, play alone goes on with what was added since. Paused midway it
            // is not over, and moving it would throw away what is loaded of it.
            val midway = c.playbackState != Player.STATE_IDLE && c.currentPosition > 0
            if (over || !c.playWhenReady && !midway) c.seekTo(c.currentMediaItemIndex, if (over) positionMs else c.currentPosition)
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.play()
        } else {
            forgetRemoved()
            getApplication<Application>().appGraph.autoDj.stop()
            c.setMediaItems(tracks.map(Track::toMediaItem), index, positionMs)
            c.prepare()
            c.play()
        }
    }

    /** Plays the last queue again; false when there is nothing to continue. */
    suspend fun resumeLast(): Boolean {
        awaitSong { true } ?: return false
        choose()
        if (!_state.value.showsPause) togglePlay()
        return true
    }

    /**
     * A song opened from a link. Songs this phone knows keep their stored details. When the
     * details cannot be read in time it is still tried, so the error card can say why (login,
     * bot check, connection), and they are filled in once it plays. False when something else was
     * chosen meanwhile, which plays on.
     */
    suspend fun playLinked(id: TrackId): Boolean {
        val choice = choose()
        val app = getApplication<Application>()
        val graph = app.appGraph
        val placeholder = app.getString(R.string.link_song)
        val stored = runCatching { graph.library.knownTrack(id) }.getOrNull()?.takeIf { it.title != placeholder }
        // Apart from this coroutine: the page read cannot be cancelled, only no longer waited for.
        val track = stored ?: withTimeoutOrNull(LINK_WAIT_MS) { viewModelScope.async { graph.catalog.track(id) }.await() }
        if (!graph.autoDj.isLastChoice(choice)) return false
        playTracks(listOf(track ?: Track(id, placeholder, "")), 0)
        awaitSong { it == id.value }
        if (track == null) viewModelScope.launch { completeLinked(id) }
        return true
    }

    private suspend fun completeLinked(id: TrackId) {
        state.first { it.current?.mediaId != id.value || it.isPlaying }
        val track = getApplication<Application>().appGraph.catalog.track(id) ?: return
        withController { c ->
            val at = (0 until c.mediaItemCount).firstOrNull { c.getMediaItemAt(it).mediaId == id.value }
            if (at != null) c.replaceMediaItem(at, track.toMediaItem())
        }
    }

    /** Waits until a song accepted by [match] is loaded (the last queue comes back after the start). */
    suspend fun awaitSong(match: (String) -> Boolean): QueueEntry? =
        withTimeoutOrNull(4_000) { state.mapNotNull { it.current }.first { match(it.mediaId) } }

    /** Plays an Auto-DJ station's opening queue (built by [com.lumierexx.myoon.data.AutoDjController]). */
    fun playStation(tracks: List<Track>) = play { c ->
        Log.i(TAG, "ui station of ${tracks.size}")
        forgetRemoved()
        getApplication<Application>().appGraph.prefs.setQueueFromCollection(false)
        c.setMediaItems(tracks.map(Track::toMediaItem), 0, 0L)
        c.prepare()
        c.play()
    }

    fun enqueue(track: Track) = withController { c ->
        c.addMediaItem(track.toMediaItem())
        load(c)
        toast(R.string.queue_added, track.shown.title)
    }

    /** Puts [track] right after the current one, in the list and in the shuffled order. */
    fun playNext(track: Track) = withController { c ->
        c.sendCustomCommand(SessionContract.PLAY_NEXT, SessionContract.argsOf(track.toMediaItem()))
        load(c)
        toast(R.string.queue_play_next, track.shown.title)
    }

    /** After an addition. A song that could not be played is not asked for again by that, only by a press. */
    private fun load(c: MediaController) {
        if (c.playbackState == Player.STATE_IDLE && c.playerError == null) c.prepare()
    }

    private fun toast(text: Int, title: String) {
        val app = getApplication<Application>()
        Toast.makeText(app, app.getString(text, title), Toast.LENGTH_SHORT).show()
    }

    override fun onCleared() {
        // Also stops the service from being held once nothing plays.
        controller?.removeListener(listener)
        controller = null
        MediaController.releaseFuture(controllerFuture)
    }

    fun togglePlay() = withController { c ->
        // Pausing while waiting for the network cancels the automatic resume; while loading, the start.
        if (c.isPlaying || _state.value.waitingForNetwork || c.playbackState == Player.STATE_BUFFERING && c.playWhenReady) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            if (c.playbackState == Player.STATE_ENDED) c.seekToDefaultPosition()
            c.play()
        }
    }

    /** The service prepares again after an error, so a skip from any controller plays. */
    fun next() = withController { it.seekToNext() }

    fun previous() = withController { it.seekToPrevious() }

    /** The swiped-in cover's song; a paused player stays paused. */
    fun skipTo(index: Int) = withController { c ->
        when (index) {
            !in 0 until c.mediaItemCount -> Unit
            // Back and forth, not a song chosen out of turn: shuffled, that one would change what comes after it.
            c.nextMediaItemIndex -> c.seekToNextMediaItem()
            c.previousMediaItemIndex -> c.seekToPreviousMediaItem()
            else -> c.seekToDefaultPosition(index)
        }
    }

    fun seekToFraction(fraction: Float) = withController { c ->
        val duration = c.duration.takeIf { it > 0 } ?: _state.value.durationMs
        // Of an unknown length there is no part to go to.
        if (duration > 0) seekTo((duration * fraction).toLong())
    }

    fun toggleShuffle() = withController { it.shuffleModeEnabled = !it.shuffleModeEnabled }

    fun cycleRepeat() = withController {
        it.repeatMode = when (it.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun playQueueItem(index: Int) = play { c ->
        c.seekToDefaultPosition(index)
        if (c.playbackState == Player.STATE_IDLE) c.prepare()
        c.play()
    }

    /** Moves a song to another place in the queue. The one playing plays on. */
    fun moveQueueItem(from: Int, to: Int) = withController { c ->
        if (from in 0 until c.mediaItemCount && to in 0 until c.mediaItemCount) c.moveMediaItem(from, to)
    }

    private val _removed = MutableStateFlow<RemovedSongs?>(null)

    /** What was just removed from the queue, as long as "Urungkan" can put it back exactly. */
    val removed: StateFlow<RemovedSongs?> = _removed.asStateFlow()

    fun removeQueueItem(index: Int) = withController { c -> if (index in 0 until c.mediaItemCount) takeOut(c, listOf(index)) }

    /** "Jangan sarankan lagi": what Auto-DJ had lined up of it goes. The song playing, and those the person chose, stay. */
    fun leaveOut(unwanted: NotSuggested) = withController { c ->
        val station = getApplication<Application>().appGraph.autoDj.state.value.session ?: return@withController
        val picked = station.seen - station.base.id
        takeOut(
            c,
            (0 until c.mediaItemCount).filter { i ->
                i != c.currentMediaItemIndex && entry(c.getMediaItemAt(i)).toTrack().let { it.id in picked && it in unwanted }
            },
        )
    }

    private fun takeOut(c: MediaController, places: List<Int>) {
        if (places.isEmpty()) return
        val songs = places.map { IndexedValue(it, c.getMediaItemAt(it)) }
        val position = c.currentPosition.takeIf { places.first() == c.currentMediaItemIndex }
        for (i in places.asReversed()) c.removeMediaItem(i)
        _removed.value = RemovedSongs(songs, List(c.mediaItemCount) { c.getMediaItemAt(it).mediaId }, position, c.currentMediaItemIndex)
    }

    /** "Urungkan": the songs return to their places, and the music to the one that was playing if nothing else was chosen since. */
    fun putBack() = withController { c ->
        val r = _removed.value ?: return@withController
        _removed.value = null
        val wentOn = c.mediaItemCount == 0 || c.currentMediaItemIndex == r.next
        for ((index, item) in r.songs) c.addMediaItem(index, item)
        if (r.positionMs != null && wentOn) c.seekTo(r.songs.first().index, r.positionMs)
    }

    fun forgetRemoved() {
        _removed.value = null
    }

    fun setSleepTimer(option: SleepTimerOption) = withController { c ->
        val args = Bundle()
        when (option) {
            is SleepTimerOption.Minutes -> args.putInt(SessionContract.ARG_MINUTES, option.minutes)
            SleepTimerOption.EndOfTrack -> args.putBoolean(SessionContract.ARG_END_OF_TRACK, true)
            SleepTimerOption.Off -> Unit
        }
        c.sendCustomCommand(SessionContract.SLEEP_TIMER, args)
    }

    /** "Coba lagi" after an error: prepare the same item again and play. */
    fun retry() = withController { c ->
        dismissedError = null
        c.prepare()
        c.play()
    }

    fun dismissError() {
        dismissedError = controller?.playerError
        _state.update { it.copy(failure = null) }
    }

    /**
     * Runs [block] once the controller is connected. Taps made before the
     * connection completes used to be dropped silently; now they wait.
     */
    private fun play(block: (MediaController) -> Unit) {
        choose()
        withController(block)
    }

    private fun withController(block: (MediaController) -> Unit) {
        val c = controller
        if (c != null) {
            block(c)
        } else {
            viewModelScope.launch { block(controllerFuture.await()) }
        }
    }

    private fun entry(item: MediaItem): QueueEntry {
        val meta = item.mediaMetadata
        return QueueEntry(
            mediaId = item.mediaId,
            title = meta.title?.toString() ?: item.mediaId,
            artist = meta.artist?.toString().orEmpty(),
            album = meta.albumTitle?.toString(),
            artworkUrl = meta.artworkUri?.toString(),
            durationMs = meta.durationMs,
            shareUrl = shareUrl(item.mediaId),
        )
    }

    private fun sync(p: Player) {
        val queue = List(p.mediaItemCount) { entry(p.getMediaItemAt(it)) }
        if (_removed.value?.fits(queue) == false) forgetRemoved()
        val extras = (p as? MediaController)?.sessionExtras ?: Bundle.EMPTY
        val waiting = p.playerError != null && p.playWhenReady && extras.getBoolean(SessionContract.EXTRA_AUTO_RESUME, false)
        val error = p.playerError?.takeUnless { it === dismissedError }
        _position.value = p.currentPosition
        _state.update {
            it.copy(
                queue = queue,
                currentIndex = if (queue.isEmpty()) -1 else p.currentMediaItemIndex,
                previousIndex = p.previousMediaItemIndex.takeIf { i -> i in queue.indices } ?: -1,
                nextIndex = p.nextMediaItemIndex.takeIf { i -> i in queue.indices } ?: -1,
                isPlaying = p.isPlaying,
                isBuffering = p.playbackState == Player.STATE_BUFFERING,
                isLoading = p.playbackState == Player.STATE_BUFFERING && p.playWhenReady,
                shuffle = p.shuffleModeEnabled,
                repeatMode = p.repeatMode,
                // Before prepare (restored queue) the player has no duration yet: use the catalog's.
                durationMs = p.duration.takeIf { d -> d > 0 } ?: queue.getOrNull(p.currentMediaItemIndex)?.durationMs ?: 0L,
                failure = error?.let { e ->
                    PlaybackFailure(reasonOf(e, extras), extras.getBoolean(SessionContract.EXTRA_AUTO_RESUME, false))
                },
                waitingForNetwork = waiting,
                sleepTimer = sleepTimerOf(extras),
            )
        }
    }

    private companion object {
        const val TAG = "MyoonPlayback"

        /** How long a link waits for the song's details before it plays without them. */
        const val LINK_WAIT_MS = 6_000L

        /** The provider's reason (from the service) or, failing that, the player's error code. */
        fun reasonOf(error: PlaybackException, extras: Bundle): Reason {
            extras.getString(SessionContract.EXTRA_ERROR_REASON)
                ?.let { name -> Reason.entries.firstOrNull { it.name == name } }
                ?.let { return it }
            return when (error.errorCode) {
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                PlaybackException.ERROR_CODE_TIMEOUT,
                -> Reason.NETWORK
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
                PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
                -> Reason.UNAVAILABLE
                else -> Reason.UNKNOWN
            }
        }

        fun sleepTimerOf(extras: Bundle): SleepTimer? = when {
            extras.getInt(SessionContract.EXTRA_TIMER_MINUTES, 0) > 0 -> SleepTimer(
                SleepTimerOption.Minutes(extras.getInt(SessionContract.EXTRA_TIMER_MINUTES)),
                extras.getLong(SessionContract.EXTRA_TIMER_ENDS_AT),
            )
            extras.getBoolean(SessionContract.EXTRA_TIMER_END_OF_TRACK, false) -> SleepTimer(SleepTimerOption.EndOfTrack)
            else -> null
        }

        /** Public YouTube Music link for catalog tracks; none for local test tones. */
        fun shareUrl(id: String): String? =
            if (id.isBlank() || id.startsWith(TestAudioProvider.ID_PREFIX) || id.startsWith(TrackId.LOCAL_PREFIX)) null else "https://music.youtube.com/watch?v=$id"
    }
}
