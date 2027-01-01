// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaLibraryInfo
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.SessionCommand
import com.lumierexx.myoon.core.provider.StreamResolveException.Reason

/**
 * What Myōon's own UI and the playback service exchange beyond the standard
 * player state. Exception causes do not cross the session, so the failure
 * reason and the sleep timer travel as session extras.
 */
object SessionContract {
    /** Custom command: set the sleep timer. Args: [ARG_MINUTES] (> 0), or [ARG_END_OF_TRACK], or neither to cancel. */
    const val ACTION_SLEEP_TIMER = "com.lumierexx.myoon.SLEEP_TIMER"
    val SLEEP_TIMER = SessionCommand(ACTION_SLEEP_TIMER, Bundle.EMPTY)
    const val ARG_MINUTES = "minutes"
    const val ARG_END_OF_TRACK = "end_of_track"

    /**
     * Custom command: "Putar berikutnya". Args: the song, by [argsOf]. In a shuffled queue the place in the list alone
     * does not say that a song is to be next.
     */
    const val ACTION_PLAY_NEXT = "com.lumierexx.myoon.PLAY_NEXT"
    val PLAY_NEXT = SessionCommand(ACTION_PLAY_NEXT, Bundle.EMPTY)

    @OptIn(UnstableApi::class)
    fun argsOf(song: MediaItem): Bundle = song.toBundle(MediaLibraryInfo.INTERFACE_VERSION)

    /** The song in [args] again. Its metadata came along; only the URI is lost on the way. */
    @OptIn(UnstableApi::class)
    fun songIn(args: Bundle): MediaItem = MediaItem.fromBundle(args, MediaLibraryInfo.INTERFACE_VERSION).toTrack().toMediaItem()

    /** Session extra: [Reason] name of the current player error, when the provider gave one. */
    const val EXTRA_ERROR_REASON = "myoon.error_reason"

    /** Session extra: true while a network failure will be retried by itself once online (within 10 minutes). */
    const val EXTRA_AUTO_RESUME = "myoon.auto_resume"

    /** Session extras: active timer. Minutes timer ends at [EXTRA_TIMER_ENDS_AT] (elapsedRealtime). */
    const val EXTRA_TIMER_MINUTES = "myoon.timer_minutes"
    const val EXTRA_TIMER_ENDS_AT = "myoon.timer_ends_at"
    const val EXTRA_TIMER_END_OF_TRACK = "myoon.timer_end_of_track"

    /** The provider's reason inside a playback error, if any. A stream its server refuses is refused too. */
    @OptIn(UnstableApi::class)
    fun providerReason(error: Throwable): Reason? {
        var cause: Throwable? = error
        while (cause != null) {
            if (cause is TrackUnavailableException) return cause.resolveError.reason
            if (TrackDataSource.isRefusal(cause)) return Reason.REFUSED
            cause = cause.cause
        }
        return null
    }
}
