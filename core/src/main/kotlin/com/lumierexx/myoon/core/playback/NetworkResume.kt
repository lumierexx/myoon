// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.playback

/**
 * Decides whether playback that stopped because the connection dropped may
 * continue by itself once the device is online again.
 *
 * Rules (stage 4):
 * - only network failures; never a bot check, a login request or an
 *   unavailable song;
 * - only while the user still wants to listen (play was not paused);
 * - only within [windowMs] of the first failure. Repeated network failures
 *   while waiting do not extend the window.
 *
 * Not thread-safe: call from the player's thread.
 */
class NetworkResume(
    private val now: () -> Long,
    private val windowMs: Long = DEFAULT_WINDOW_MS,
) {
    private var failedAt: Long? = null

    /** True while a resume is armed and not yet expired. */
    val isPending: Boolean
        get() = failedAt?.let { now() - it <= windowMs } ?: false

    /** The player stopped with an error. [wantsToPlay] is the player's playWhenReady. */
    fun onError(isNetworkFailure: Boolean, wantsToPlay: Boolean) {
        failedAt = when {
            !isNetworkFailure || !wantsToPlay -> null
            isPending -> failedAt
            else -> now()
        }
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
     * The device has a working connection. Returns true when the player
     * should be prepared again now; the failure time is kept so a second
     * network failure still ends within the same window.
     */
    fun onOnline(): Boolean {
        if (failedAt == null) return false
        if (!isPending) {
            failedAt = null
            return false
        }
        return true
    }

    companion object {
        const val DEFAULT_WINDOW_MS = 10 * 60_000L
    }
}
