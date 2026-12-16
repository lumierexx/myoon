// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.lumierexx.myoon.AppGraph
import com.lumierexx.myoon.MainActivity
import com.lumierexx.myoon.R
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.core.model.TrackId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch

/**
 * Foreground media service: keeps playing with the screen off or another app
 * in front, and publishes the media notification and lock-screen controls.
 */
@UnstableApi
class PlaybackService : MediaSessionService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: MediaSession? = null
    private lateinit var exo: ExoPlayer

    // Session extras: provider failure reason and sleep timer (see SessionContract).
    private var errorReason: String? = null
    private var timerMinutes = 0
    private var timerEndsAt = 0L
    private var timerEndOfTrack = false
    private var timerJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        val graph = appGraph

        val dataSourceFactory = MediaCache.dataSourceFactory(
            graph.mediaCache,
            TrackDataSource.Factory(DefaultDataSource.Factory(this), graph.streamUrlCache),
        )
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(dataSourceFactory)
                    .setLoadErrorHandlingPolicy(NoRetryOnRefusalPolicy()),
            )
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
        exo = player
        player.addListener(PauseReasonLogger)
        player.addListener(object : Player.Listener {
            override fun onPlayerErrorChanged(error: PlaybackException?) {
                errorReason = error?.let(SessionContract::providerReason)?.name
                publishExtras()
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM && timerEndOfTrack) {
                    Log.i(TAG, "sleep timer: end of track reached")
                    setSleepTimer(minutes = 0, endOfTrack = false)
                }
            }
        })

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply {
                setSmallIcon(R.drawable.ic_notification)
            },
        )

        session = MediaSession.Builder(this, player)
            .setCallback(SessionCallback(graph, scope, packageName, ::setSleepTimer))
            .setSessionActivity(
                PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .build()
    }

    /** Pauses after [minutes], or at the end of the current track, or cancels (both off). */
    private fun setSleepTimer(minutes: Int, endOfTrack: Boolean) {
        timerJob?.cancel()
        timerMinutes = minutes.coerceAtLeast(0)
        timerEndOfTrack = endOfTrack && timerMinutes == 0
        timerEndsAt = if (timerMinutes > 0) SystemClock.elapsedRealtime() + timerMinutes * 60_000L else 0L
        exo.pauseAtEndOfMediaItems = timerEndOfTrack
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
            },
        )
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep playing when swiped away from recents; stop only if idle.
        if (!isPlaybackOngoing) pauseAllPlayersAndStopSelf()
    }

    override fun onDestroy() {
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
        private val scope: CoroutineScope,
        private val ownPackage: String,
        private val setSleepTimer: (minutes: Int, endOfTrack: Boolean) -> Unit,
    ) : MediaSession.Callback {
        /** Only Myōon's own UI may set the sleep timer. */
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            if (controller.packageName != ownPackage) return super.onConnect(session, controller)
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(SessionContract.SLEEP_TIMER)
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller)
                .setAvailableSessionCommands(commands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction != SessionContract.ACTION_SLEEP_TIMER) {
                return super.onCustomCommand(session, controller, customCommand, args)
            }
            setSleepTimer(args.getInt(SessionContract.ARG_MINUTES, 0), args.getBoolean(SessionContract.ARG_END_OF_TRACK, false))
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
                if (item.mediaMetadata.title != null) return@mapNotNull item.buildUpon().setUri(TrackUris.of(id)).build()
                graph.catalog.track(id)?.toMediaItem()
                    // Unknown to the catalog: keep the ID, let resolve report the error.
                    ?: item.buildUpon().setUri(TrackUris.of(id)).build()
            }
        }
    }

    private companion object {
        const val TAG = "MyoonPlayback"
    }

    /** Logs why playback starts or stops, so unexpected pauses can be traced. */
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

    /** Never retry when the provider refused the track (login / bot check). */
    private class NoRetryOnRefusalPolicy : DefaultLoadErrorHandlingPolicy() {
        override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
            var cause: Throwable? = loadErrorInfo.exception
            while (cause != null) {
                if (cause is TrackUnavailableException) return C.TIME_UNSET
                cause = cause.cause
            }
            return super.getRetryDelayMsFor(loadErrorInfo)
        }
    }
}
