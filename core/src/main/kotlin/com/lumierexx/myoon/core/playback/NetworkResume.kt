// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.playback

/**
 * Decides whether playback that stopped because of the internet connection may
 * continue by itself.
 *
 * Rules (stage 4):
 * - after a dropped connection, once the device is online again;
 * - after a refusal (HTTP 403), once on another connection than the one it came
 *   on, and once more on each further one;
 * - never after a bot check, a login request or an unavailable song;
 * - only while the user still wants to listen (play was not paused);
 * - only within [windowMs] of the first failure. Repeated failures while waiting
 *   do not extend the window.
 *
 * Connections are numbered: another number is another connection.
 *
 * Not thread-safe: call from the player's thread.
 */
class NetworkResume(
    private val now: () -> Long,
    private val windowMs: Long = DEFAULT_WINDOW_MS,
) {
    private var failedAt: Long? = null

    /** The connection that was refused; null when it dropped. */
    private var refusedOn: Int? = null

    private val isRecent: Boolean
        get() = failedAt?.let { now() - it <= windowMs } ?: false

    /** True while a resume after a dropped connection is armed and not yet expired. */
    val isPending: Boolean
        get() = isRecent && refusedOn == null

    /**
     * The player stopped with an error. [wantsToPlay] is the player's playWhenReady, [refusedOn]
     * the connection on which the song was refused, if it was.
     */
    fun onError(isNetworkFailure: Boolean, wantsToPlay: Boolean, refusedOn: Int? = null) {
        val mayContinue = wantsToPlay && (isNetworkFailure || refusedOn != null)
        failedAt = when {
            !mayContinue -> null
            isRecent -> failedAt
            else -> now()
        }
        this.refusedOn = refusedOn.takeIf { mayContinue }
    }

    /** The user paused (or stopped): never resume on their behalf. */
    fun onUserPaused() {
        failedAt = null
    }

    /** Playback runs again (any cause): nothing left to resume. */
    fun onPlaying() {
        failedAt = null
    }

    /**
     * The device has a working connection, number [connection]. Returns true when the player
     * should be prepared again now; the failure time is kept so a second failure still ends
     * within the same window.
     */
    fun onOnline(connection: Int = 0): Boolean {
        if (failedAt == null) return false
        if (!isRecent) {
            failedAt = null
            return false
        }
        if (connection == refusedOn) return false
        // If this attempt ends without an answer, the same connection is not asked again.
        if (refusedOn != null) refusedOn = connection
        return true
    }

    companion object {
        const val DEFAULT_WINDOW_MS = 10 * 60_000L
    }
}
