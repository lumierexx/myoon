// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionCommands
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.lumierexx.myoon.AppGraph
import com.lumierexx.myoon.MainActivity
import com.lumierexx.myoon.OutsideIntent
import com.lumierexx.myoon.R
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.core.discover.AutoDj
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.playback.NetworkResume
import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import com.lumierexx.myoon.data.AutoDjProblem
import com.lumierexx.myoon.data.PlayModes
import com.lumierexx.myoon.data.QueueStore
import com.lumierexx.myoon.data.SavedQueue
import com.lumierexx.myoon.kind
import com.lumierexx.myoon.ui.components.shown
import com.lumierexx.myoon.widget.NowPlayingState
import com.lumierexx.myoon.widget.isActive
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Foreground media service: keeps playing with the screen off or another app
 * in front, and publishes the media notification and lock-screen controls.
 *
 * A library service only so that the system media panel can offer the last song after a
 * restart ([SessionCallback.onPlaybackResumption]); it has no browsable catalog.
 */
@UnstableApi
class PlaybackService : MediaLibraryService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: MediaLibrarySession? = null
    private lateinit var exo: ExoPlayer

    /** [exo] as the session has it: songs are added and modes set through this one. */
    private lateinit var queue: QueuePlayer
    private val apps by lazy { KnownApps(applicationContext) }
    private val notifications by lazy {
        DefaultMediaNotificationProvider.Builder(this).build().apply { setSmallIcon(R.drawable.ic_notification) }
    }

    // Session extras: provider failure reason and sleep timer (see SessionContract).
    private var errorReason: String? = null
    private var timerMinutes = 0
    private var timerEndsAt = 0L
    private var timerEndOfTrack = false
    private var timerJob: Job? = null
    private var crossfader: Crossfader? = null
    private var sound: SoundFx? = null

    // Stage 4: history, saved queue, resume after a dropped connection.
    private val networkResume = NetworkResume(now = SystemClock::elapsedRealtime)
    private var recordedItemId: String? = null
    /** Whether anything was heard since the service is there. */
    private var played = false

    /** Song continued by [SessionCallback.onPlaybackResumption]: already in the history. */
    private var continuedItemId: String? = null
    private var resumeCheck: Job? = null
    private var resumeWaitMs = RESUME_CHECK_MS
    private var positionJob: Job? = null
    private var restoring = true

    /** Database writes in call order; drained on the app scope, so they finish after onDestroy too. */
    private val dbWrites = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    override fun onCreate() {
        super.onCreate()
        val graph = appGraph
        val prefs = graph.prefs

        // No audio cache: every play streams (seeks use range requests on the resolved URL).
        val retries = NoRetryOnRefusalPolicy { graph.online.connection.value }
        val tracks = TrackDataSource.Factory(DefaultDataSource.Factory(this), graph.streamUrlCache) {
            prefs.dataSaver.value && graph.online.mobileData
        }
        val sources = DefaultMediaSourceFactory(tracks).setLoadErrorHandlingPolicy(retries)
        val player = ExoPlayer.Builder(this, graph.soundPrints.renderers(this, beats = true, tone = graph.tone))
            .setMediaSourceFactory(sources)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.addAnalyticsListener(object : AnalyticsListener {
            override fun onAudioUnderrun(
                eventTime: AnalyticsListener.EventTime,
                bufferSize: Int,
                bufferSizeMs: Long,
                elapsedSinceLastFeedMs: Long,
            ) {
                Log.i("MyoonSound", "underrun bufferMs=$bufferSizeMs")
            }
        })
        exo = player
        queue = QueuePlayer(player)
        val fx = SoundFx(normalize = { prefs.normalize.value })
        sound = fx
        fx.attach(player)
        scope.launch { prefs.normalize.collect { fx.refresh() } }
        scope.launch { prefs.eq.collect(graph.tone::set) }
        // "Coba lagi" on the Auto-DJ page: more songs for the running station.
        scope.launch { graph.autoDj.asked.collect { maybeRefillAutoDj() } }
        crossfader = Crossfader(this, player, graph.soundPrints.renderers(this, beats = false, tone = graph.tone), sources, scope, fx) {
            Crossfader.Settings(
                enabled = prefs.crossfade.value,
                inCollections = prefs.crossfadeCollections.value,
                collectionQueue = prefs.queueFromCollection.value,
                stopAtEnd = timerEndOfTrack,
            )
        }
        // A changed setting (Profil, or a new queue's source) plans the fade again.
        scope.launch {
            combine(prefs.crossfade, prefs.crossfadeCollections, prefs.queueFromCollection) { a, b, c -> Triple(a, b, c) }
                .collect { crossfader?.reschedule() }
        }
        player.addListener(PauseReasonLogger)
        player.addListener(object : Player.Listener {
            override fun onPlayerErrorChanged(error: PlaybackException?) {
                val reason = error?.let(SessionContract::providerReason)
                errorReason = reason?.name
                if (error != null) {
                    networkResume.onError(isNetworkFailure(error), player.playWhenReady, retries.refusedOn.takeIf { reason == Reason.REFUSED })
                    Log.i(TAG, "error code=${error.errorCode} reason=$errorReason autoResume=${networkResume.isPending}")
                }
                publishExtras()
                if (error != null) scheduleResumeCheck() else resumeCheck?.cancel()
                // Refused while it was loaded ahead, and the connection is another one by now.
                if (reason == Reason.REFUSED) scope.launch(Dispatchers.Main) { maybeResume() }
                if (error != null) {
                    stoppedAt = SystemClock.elapsedRealtime()
                    passOver(error)
                }
            }

            override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                // Next, previous or another song chosen after an error (from any controller): play it.
                if (reason == Player.DISCONTINUITY_REASON_SEEK && player.playerError != null && player.playWhenReady) player.prepare()
                // Moved while paused: Myōon may be closed before it plays from there.
                if (reason == Player.DISCONTINUITY_REASON_SEEK) savePosition()
                // Somebody else moved on: the count starts again.
                if (reason == Player.DISCONTINUITY_REASON_SEEK && newPosition.mediaItemIndex != passedTo) passedOver = 0
                passedTo = C.INDEX_UNSET
            }

            override fun onEvents(player: Player, events: Player.Events) {
                if (events.containsAny(
                        Player.EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_MEDIA_METADATA_CHANGED,
                        Player.EVENT_PLAY_WHEN_READY_CHANGED, Player.EVENT_PLAYBACK_STATE_CHANGED,
                    )
                ) publishNowPlaying()
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                dbWrites.trySend { graph.queueStore.saveShuffle(shuffleModeEnabled) }
                maybeRefillAutoDj()
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                dbWrites.trySend { graph.queueStore.saveRepeat(repeatMode) }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    played = true
                    passedOver = 0
                    networkResume.onPlaying()
                    resumeWaitMs = RESUME_CHECK_MS
                    recordCurrentPlay()
                    publishExtras()
                }
                savePosition()
            }

            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) {
                    saveQueue()
                    maybeRefillAutoDj()
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) passedOver = 0
                // Each start of a song counts, including repeats.
                recordedItemId = continuedItemId?.takeIf { it == mediaItem?.mediaId && reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED }
                continuedItemId = null
                if (player.isPlaying) recordCurrentPlay()
                savePosition()
                maybeRefillAutoDj()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState != Player.STATE_ENDED) return
                stoppedAt = SystemClock.elapsedRealtime()
                // Also when it was moved there while paused.
                savePosition()
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady) {
                    networkResume.onUserPaused()
                    publishExtras()
                }
                if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM && timerEndOfTrack) {
                    Log.i(TAG, "sleep timer: end of track reached")
                    setSleepTimer(minutes = 0, endOfTrack = false)
                }
            }
        })

        setMediaNotificationProvider(notifications)

        session = MediaLibrarySession.Builder(this, queue, SessionCallback(graph, apps, scope, ::setSleepTimer, queue::playNext) { continuedItemId = it })
            .setId(SessionId.of(this))
            // Square covers through Coil for the notification and lock screen.
            .setBitmapLoader(CacheBitmapLoader(ArtworkBitmapLoader(this)))
            .setSessionActivity(
                PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .build()

        graph.appScope.launch {
            for (write in dbWrites) runCatching { write() }.onFailure { Log.w(TAG, "database write failed: ${it.kind()}") }
        }
        restoreQueue(graph)
        watchNetwork(graph)
        positionJob = scope.launch {
            while (true) {
                delay(POSITION_SAVE_INTERVAL_MS)
                if (player.isPlaying) savePosition()
            }
        }
    }

    // ---------------------------------------------------------------- stage 4

    /**
     * The last queue comes back paused, at the saved song and position. Nothing is resolved until play. Shuffle and
     * repeat come back also for a queue that was there first: one chosen meanwhile, or a button's.
     */
    private fun restoreQueue(graph: AppGraph) {
        scope.launch {
            val modes = withContext(Dispatchers.IO) { runCatching { graph.queueStore.modes() } }.getOrDefault(PlayModes())
            // What is on already was turned on just now.
            if (modes.shuffle) queue.shuffleModeEnabled = true
            if (exo.repeatMode == Player.REPEAT_MODE_OFF) exo.repeatMode = modes.repeat
            val saved = runCatching { withContext(Dispatchers.IO) { graph.queueStore.load() } }
                .onFailure { Log.w(TAG, "queue restore failed: ${it.kind()}") }
                .getOrNull()
            // A controller may already have set a new queue meanwhile: never overwrite it.
            if (saved != null && exo.mediaItemCount == 0) {
                exo.setMediaItems(saved.tracks.map(Track::toMediaItem), saved.index, saved.positionMs)
                exo.playWhenReady = false
                // Shuffled, the others come after it again.
                queue.ended = saved.ended && !exo.shuffleModeEnabled
                // Continuing it is the same listen, already in the history.
                if (saved.positionMs > 0) recordedItemId = saved.tracks.getOrNull(saved.index)?.id?.value
                Log.i(TAG, "queue restored: ${saved.tracks.size} items, index=${saved.index}, position=${saved.positionMs}")
            }
            restoring = false
            if (exo.mediaItemCount == 0) publishNowPlaying()
        }
    }

    /** For the home-screen widget. */
    private fun publishNowPlaying(stopping: Boolean = false) {
        val item = exo.currentMediaItem
        if (item == null) {
            if (!restoring) appGraph.nowPlaying.stopped()
            return
        }
        val track = item.toTrack()
        appGraph.nowPlaying.publish(NowPlayingState(track.title, track.artist, track.artworkUrl, playing = exo.isActive && !stopping, track.id.value))
    }

    /** When the music last stopped by itself: at the end of the queue, or at a song that cannot be played. */
    private var stoppedAt = 0L

    /** Songs passed over since the last one that played, and the place in the list the last of them led to. */
    private var passedOver = 0
    private var passedTo = C.INDEX_UNSET
    private var passedToast: Toast? = null

    /**
     * The song is not there any more: the next one plays, if there is one. Never after a refusal, a login, a bot check
     * or without internet; those stop, and say why. Nor after [MAX_PASSED_OVER] songs in a row: each one asks YouTube.
     */
    private fun passOver(error: PlaybackException) {
        val song = exo.currentMediaItem ?: return
        val next = exo.nextMediaItemIndex
        if (!exo.playWhenReady || passedOver >= MAX_PASSED_OVER || next == C.INDEX_UNSET || next == exo.currentMediaItemIndex || !isGone(song, error)) return
        passedOver++
        passedTo = next
        passedToast?.cancel()
        passedToast = Toast.makeText(this, getString(R.string.queue_passed_over, song.toTrack().shown.title), Toast.LENGTH_SHORT).apply { show() }
        exo.seekToNextMediaItem()
    }

    private fun isGone(song: MediaItem, error: PlaybackException): Boolean = when (SessionContract.providerReason(error)) {
        Reason.UNAVAILABLE, Reason.NOT_FOUND -> true
        // A file on the phone. Without access to the music it may well be there, and the player offers to allow it.
        null -> error.errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND && TrackId(song.mediaId).isLocal && appGraph.deviceMusic.hasPermission()
        Reason.LOGIN_REQUIRED, Reason.BOT_CHECK, Reason.REFUSED, Reason.NETWORK, Reason.UNKNOWN -> false
    }

    private fun saveQueue() {
        if (restoring && exo.mediaItemCount == 0) return
        val tracks = List(exo.mediaItemCount) { exo.getMediaItemAt(it).toTrack() }
        savePlace { store, index, position, ended -> store.save(tracks, index, position, ended) }
    }

    private fun savePosition() {
        if (exo.mediaItemCount > 0) savePlace(QueueStore::savePosition)
    }

    /** Where the next press of play goes on. After the end that is the song's beginning, or what was added since. */
    private fun savePlace(save: suspend (store: QueueStore, index: Int, positionMs: Long, ended: Boolean) -> Unit) {
        val added = queue.addedSince
        val ended = queue.ended && added == C.INDEX_UNSET
        val index = if (added == C.INDEX_UNSET) exo.currentMediaItemIndex else added
        val position = if (queue.ended) 0L else exo.currentPosition
        val store = appGraph.queueStore
        dbWrites.trySend { save(store, index, position, ended) }
    }

    /** Adds the song that just started playing to the history, once per start (pause/resume does not count). */
    private fun recordCurrentPlay() {
        val item = exo.currentMediaItem ?: return
        if (item.mediaId == recordedItemId) return
        recordedItemId = item.mediaId
        val track = item.toTrack()
        val library = appGraph.library
        dbWrites.trySend { library.recordPlay(track) }
    }

    /** On a new connection, asks once more for what the last one stopped (see [NetworkResume]). */
    private fun watchNetwork(graph: AppGraph) {
        scope.launch {
            graph.online.connection.drop(1).collect {
                maybeResume()
                val autoDj = graph.autoDj
                if (autoDj.isActive && autoDj.state.value.problem == AutoDjProblem.Refused) autoDj.askAgain()
            }
        }
    }

    private fun maybeResume() {
        if (exo.playerError == null || !exo.playWhenReady) return
        if (!networkResume.onOnline(appGraph.online.connection.value)) {
            // Too late to continue by itself: the error card must stop promising it.
            publishExtras()
            return
        }
        Log.i(TAG, "online: resuming after a failure of the connection")
        exo.prepare()
    }

    /**
     * After a network error. The connection may already be back (the failure can belong to a song
     * loaded ahead), and then no callback comes: look again a few times, further apart, until the
     * window ends; the last look updates the error card.
     */
    private fun scheduleResumeCheck() {
        resumeCheck?.cancel()
        if (!networkResume.isPending) return
        resumeCheck = scope.launch {
            while (networkResume.isPending) {
                delay(resumeWaitMs)
                resumeWaitMs = (resumeWaitMs * 2).coerceAtMost(60_000L)
                // Preparing clears the error and ends this job; a new failure starts the next one.
                if (isOnline()) maybeResume()
            }
            publishExtras()
        }
    }

    private fun isOnline(): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return false
        return cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }

    /** Pauses after [minutes], or at the end of the current track, or cancels (both off). */
    private fun setSleepTimer(minutes: Int, endOfTrack: Boolean) {
        timerJob?.cancel()
        timerMinutes = minutes.coerceAtLeast(0)
        timerEndOfTrack = endOfTrack && timerMinutes == 0
        timerEndsAt = if (timerMinutes > 0) SystemClock.elapsedRealtime() + timerMinutes * 60_000L else 0L
        exo.pauseAtEndOfMediaItems = timerEndOfTrack
        crossfader?.reschedule()
        if (timerMinutes > 0) {
            // elapsedRealtime keeps counting in deep sleep; poll so a late wake still pauses.
            timerJob = scope.launch {
                while (SystemClock.elapsedRealtime() < timerEndsAt) {
                    delay((timerEndsAt - SystemClock.elapsedRealtime()).coerceIn(1L, 15_000L))
                }
                Log.i(TAG, "sleep timer: $timerMinutes min elapsed, pausing")
                exo.pause()
                setSleepTimer(minutes = 0, endOfTrack = false)
            }
        }
        Log.i(TAG, "sleep timer: minutes=$timerMinutes endOfTrack=$timerEndOfTrack")
        publishExtras()
    }

    private fun publishExtras() {
        session?.setSessionExtras(
            Bundle().apply {
                errorReason?.let { putString(SessionContract.EXTRA_ERROR_REASON, it) }
                if (timerMinutes > 0) {
                    putInt(SessionContract.EXTRA_TIMER_MINUTES, timerMinutes)
                    putLong(SessionContract.EXTRA_TIMER_ENDS_AT, timerEndsAt)
                }
                if (timerEndOfTrack) putBoolean(SessionContract.EXTRA_TIMER_END_OF_TRACK, true)
                if (errorReason != null || exo.playerError != null) {
                    putBoolean(SessionContract.EXTRA_AUTO_RESUME, networkResume.isPending)
                }
            },
        )
    }

    override fun onBind(intent: Intent?): IBinder? =
        super.onBind(intent)?.let { if (Build.VERSION.SDK_INT < 33) Door(it, apps) else it }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    /**
     * Any app can start this service. Only a start that carries the [SessionId] counts: the buttons Media3 makes,
     * and [PlayButtonReceiver]. Any other does nothing.
     *
     * Except "play" on a headset after the phone was restarted: until something plays, Android 10 and 11 know the
     * service only by its name. Another app could send that too, but then it can press Android's own media key as well.
     */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val own = intent?.data == SessionId.address(this)
        if (intent != null && !own && !isPlaybackOngoing) answerForegroundStart()
        val headset = intent != null && !own && !played && Build.VERSION.SDK_INT in 29..30 && OutsideIntent.isPlay(intent)
        return super.onStartCommand(if (headset) SessionId.playButton(this) else intent.takeIf { own }, flags, startId)
    }

    /** Media3 starts the service itself, to play in the foreground. */
    override fun startForegroundService(service: Intent): ComponentName? =
        super.startForegroundService(Intent(service).setData(SessionId.address(this)))

    /**
     * The start may have been one "for the foreground", also by another app: Android then closes Myōon unless the
     * service gets there. It does so for a moment, with a notification that is over before it shows.
     */
    private fun answerForegroundStart() {
        try {
            val channel = notifications.notificationChannelInfo
            Util.ensureNotificationChannel(getSystemService(NotificationManager::class.java), channel.id, channel.name)
            val notification = NotificationCompat.Builder(this, channel.id)
                .setSmallIcon(R.drawable.ic_notification)
                .setVisibility(NotificationCompat.VISIBILITY_SECRET)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_DEFERRED)
                .build()
            Util.setForegroundServiceNotification(this, START_NOTIFICATION, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK, "mediaPlayback")
            Util.stopForeground(this, /* removeNotification = */ true)
        } catch (e: RuntimeException) {
            // An ordinary start while Myōon is in the background: refused, and not needed either.
            Log.i(TAG, "start not answered: ${e.kind()}")
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep playing when swiped away from recents; stop only if idle.
        if (!isPlaybackOngoing) pauseAllPlayersAndStopSelf()
    }

    override fun onDestroy() {
        if (exo.mediaItemCount > 0) {
            saveQueue()
            publishNowPlaying(stopping = true)
        }
        dbWrites.close()
        crossfader?.release()
        crossfader = null
        sound?.release()
        sound = null
        scope.cancel()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    /**
     * Controllers send items with only a media ID (URIs are stripped across
     * the session boundary). Rebuild each item from the catalog so the queue
     * holds IDs and the URL is resolved at play time.
     */
    private class SessionCallback(
        private val graph: AppGraph,
        private val apps: KnownApps,
        private val scope: CoroutineScope,
        private val setSleepTimer: (minutes: Int, endOfTrack: Boolean) -> Unit,
        private val playNext: (MediaItem) -> Unit,
        private val onContinue: (mediaId: String) -> Unit,
    ) : MediaLibrarySession.Callback {
        /**
         * "Play" from the system media panel, a headset or the widget while nothing is loaded: the last queue. If that is
         * empty, the song the widget shows, because Android closes an app whose service was started to play and does not.
         */
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            isForPlayback: Boolean,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
            val saved = withContext(Dispatchers.IO) { runCatching { graph.queueStore.load() }.getOrNull() }
                ?: graph.nowPlaying.last()?.takeIf { isForPlayback }?.track()?.let { SavedQueue(listOf(it), 0, 0L) }
                ?: error("Nothing to resume")
            Log.i(TAG, "resumption: ${saved.tracks.size} items, index=${saved.index}, play=$isForPlayback")
            if (isForPlayback && saved.positionMs > 0) onContinue(saved.tracks[saved.index].id.value)
            MediaSession.MediaItemsWithStartPosition(saved.tracks.map(Track::toMediaItem), saved.index, saved.positionMs)
        }

        /**
         * Myōon's own screen gets everything. [KnownApps] get the normal controls, but the queue is the person's
         * and the sleep timer Myōon's. An app that is neither cannot connect.
         *
         * Except with the session's token, which Android gives only to system apps and apps with notification
         * access: some phones control music from an app of their own that Android does not name to Myōon. It
         * keeps the transport buttons.
         */
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            val result = MediaSession.ConnectionResult.AcceptedResultBuilder(session)
            val name = controller.packageName.takeIf { controller.isPackageNameVerified }
            return when {
                controller.uid == Process.myUid() -> {
                    // Also passed on to the system media panel, which needs the library commands to find the last song.
                    val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
                    if (!session.isMediaNotificationController(controller)) commands.add(SessionContract.SLEEP_TIMER).add(SessionContract.PLAY_NEXT)
                    result.setAvailableSessionCommands(commands.build()).build()
                }
                controller.isTrusted || apps.has(controller.uid, name) -> result.setAvailablePlayerCommands(
                    MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon()
                        .removeAll(Player.COMMAND_SET_MEDIA_ITEM, Player.COMMAND_CHANGE_MEDIA_ITEMS).build(),
                ).build()
                controller.controllerVersion == MediaSession.ControllerInfo.LEGACY_CONTROLLER_VERSION ->
                    result.setAvailableSessionCommands(SessionCommands.EMPTY).setAvailablePlayerCommands(TRANSPORT_ONLY).build()
                else -> MediaSession.ConnectionResult.reject().also { Log.i(TAG, "connection refused: uid=${controller.uid}") }
            }
        }

        /**
         * Android passes on the keys of headsets, and those any app sends. True: done with, so nothing happens.
         * This stops apps that say who they are. Android believes one that claims to be the system, and sends the
         * keys of any app here while Myōon is closed; only Android could change that.
         */
        override fun onMediaButtonEvent(session: MediaSession, controllerInfo: MediaSession.ControllerInfo, intent: Intent): Boolean {
            if (!apps.has(controllerInfo.uid, controllerInfo.packageName)) return true
            // After the end there is nothing to pause. Media3 would do so first, and play only at the second press.
            if (session.player.playbackState == Player.STATE_ENDED && OutsideIntent.isPlayPause(intent)) session.player.pause()
            return false
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                SessionContract.ACTION_SLEEP_TIMER ->
                    setSleepTimer(args.getInt(SessionContract.ARG_MINUTES, 0), args.getBoolean(SessionContract.ARG_END_OF_TRACK, false))
                SessionContract.ACTION_PLAY_NEXT -> playNext(SessionContract.songIn(args))
                else -> return super.onCustomCommand(session, controller, customCommand, args)
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            Log.i(TAG, "setMediaItems from=${controller.packageName} count=${mediaItems.size} startIndex=$startIndex")
            return super.onSetMediaItems(mediaSession, controller, mediaItems, startIndex, startPositionMs)
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
        ): ListenableFuture<List<MediaItem>> = scope.future {
            mediaItems.mapNotNull { item ->
                val id = item.mediaId.takeIf { it.isNotBlank() }?.let(::TrackId) ?: return@mapNotNull null
                // Metadata survives the session boundary; only the URI is lost.
                if (item.mediaMetadata.title != null) return@mapNotNull item.buildUpon().setUri(TrackUris.playUri(id)).build()
                graph.catalog.track(id)?.toMediaItem()
                    // Unknown to the catalog: keep the ID, let resolve report the error.
                    ?: item.buildUpon().setUri(TrackUris.playUri(id)).build()
            }
        }
    }

    private companion object {
        const val TAG = "MyoonPlayback"
        val TRANSPORT_ONLY: Player.Commands = Player.Commands.Builder().addAll(
            Player.COMMAND_PLAY_PAUSE, Player.COMMAND_STOP,
            Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
            Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
            Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM, Player.COMMAND_SEEK_BACK, Player.COMMAND_SEEK_FORWARD,
        ).build()
        const val START_NOTIFICATION = 1002
        const val RESUME_CHECK_MS = 4_000L
        const val POSITION_SAVE_INTERVAL_MS = 15_000L

        /** More than this in a row is more likely YouTube than the songs. */
        const val MAX_PASSED_OVER = 3

        /** A dropped or missing connection: the only failure Myōon may retry by itself. */
        fun isNetworkFailure(error: PlaybackException): Boolean {
            when (SessionContract.providerReason(error)) {
                Reason.NETWORK -> return true
                null -> Unit
                else -> return false
            }
            return error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                error.errorCode == PlaybackException.ERROR_CODE_TIMEOUT
        }
    }

    /** Logs why playback starts or stops, so unexpected pauses can be traced. */
    private var autoDjJob: Job? = null

    /**
     * Auto-DJ: adds related songs before the queue runs out. Runs here, not in the
     * screen, so the station keeps going with the app closed or the screen off.
     */
    private fun maybeRefillAutoDj() {
        val autoDj = appGraph.autoDj
        if (!autoDj.isActive || autoDjJob?.isActive == true) return
        if (!AutoDj.needsRefill(songsLeft())) return
        val station = autoDj.sessionId
        val artists = (0 until exo.mediaItemCount).map { exo.getMediaItemAt(it).mediaMetadata.artist?.toString().orEmpty() }
        autoDjJob = scope.launch {
            val more = withContext(Dispatchers.IO) { runCatching { autoDj.refill(artists) }.getOrDefault(emptyList()) }
            // Only the station that asked: "Ganti" or a new one meanwhile leaves these out.
            if (more.isNotEmpty() && autoDj.sessionId == station) {
                // Whether the music stopped for want of them, and not long ago. A song the person added waits for a
                // press, and these wait with it.
                val awaited = songsLeft() == 0 && SystemClock.elapsedRealtime() - stoppedAt <= NetworkResume.DEFAULT_WINDOW_MS
                queue.addMediaItems(more.map { it.toMediaItem() })
                // Unless somebody paused.
                if (awaited && exo.playWhenReady) {
                    if (queue.ended) queue.play()
                    exo.playerError?.let(::passOver)
                }
            }
        }.also { it.invokeOnCompletion { scope.launch { if (autoDj.sessionId != station) maybeRefillAutoDj() } } }
    }

    /** Songs still to come in play order (shuffle included), counted up to the refill limit. */
    private fun songsLeft(): Int {
        val timeline = exo.currentTimeline
        if (timeline.isEmpty) return AutoDj.REFILL_WHEN_LEFT
        var index = exo.currentMediaItemIndex
        var left = 0
        while (left < AutoDj.REFILL_WHEN_LEFT) {
            index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, exo.shuffleModeEnabled)
            if (index == C.INDEX_UNSET) break
            left++
        }
        return left
    }

    private object PauseReasonLogger : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            val why = when (reason) {
                Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST -> "user/controller"
                Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS -> "audio focus loss"
                Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY -> "audio becoming noisy"
                Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE -> "remote"
                Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM -> "end of item"
                Player.PLAY_WHEN_READY_CHANGE_REASON_SUPPRESSED_TOO_LONG -> "suppressed too long"
                else -> "reason $reason"
            }
            Log.i(TAG, "playWhenReady=$playWhenReady ($why)")
        }

        override fun onPlaybackSuppressionReasonChanged(reason: Int) {
            Log.i(TAG, "suppression=$reason")
        }
    }
}
