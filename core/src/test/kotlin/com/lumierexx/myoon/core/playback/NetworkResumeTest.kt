// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkResumeTest {
    private var clock = 1_000_000L
    private val resume = NetworkResume(now = { clock })

    @Test
    fun resumesAfterNetworkFailureWhenOnlineAgain() {
        resume.onError(isNetworkFailure = true, wantsToPlay = true)
        clock += 60_000
        assertTrue(resume.onOnline())
    }

    @Test
    fun notWhenNothingFailed() {
        assertFalse(resume.onOnline())
    }

    @Test
    fun neverForBotCheckLoginOrUnavailable() {
        resume.onError(isNetworkFailure = false, wantsToPlay = true)
        assertFalse(resume.onOnline())
    }

    @Test
    fun notWhenUserHadPaused() {
        resume.onError(isNetworkFailure = true, wantsToPlay = false)
        assertFalse(resume.onOnline())
    }

    @Test
    fun pauseAfterFailureCancels() {
        resume.onError(isNetworkFailure = true, wantsToPlay = true)
        resume.onUserPaused()
        assertFalse(resume.onOnline())
    }

    @Test
    fun expiresTenMinutesAfterFailure() {
        resume.onError(isNetworkFailure = true, wantsToPlay = true)
        clock += 10 * 60_000L
        assertTrue(resume.isPending)
        clock += 1
        assertFalse(resume.onOnline())
        assertFalse(resume.isPending)
    }

    @Test
    fun repeatedFailuresDoNotExtendTheWindow() {
        resume.onError(isNetworkFailure = true, wantsToPlay = true)
        clock += 6 * 60_000L
        assertTrue(resume.onOnline())
        // Resume attempt failed again while still offline-ish.
        resume.onError(isNetworkFailure = true, wantsToPlay = true)
        clock += 5 * 60_000L
        assertFalse(resume.onOnline())
    }

    @Test
    fun playingClearsAndNextFailureStartsFresh() {
        resume.onError(isNetworkFailure = true, wantsToPlay = true)
        clock += 9 * 60_000L
        resume.onPlaying()
        resume.onError(isNetworkFailure = true, wantsToPlay = true)
        clock += 9 * 60_000L
        assertTrue(resume.onOnline())
    }

    @Test
    fun laterNonNetworkErrorCancels() {
        resume.onError(isNetworkFailure = true, wantsToPlay = true)
        resume.onError(isNetworkFailure = false, wantsToPlay = true)
        assertFalse(resume.onOnline())
    }

    /** YouTube refused the song on Wi-Fi (1): mobile data (2) is worth one attempt, Wi-Fi is not. */
    @Test
    fun afterARefusalOnlyAnotherConnectionIsTriedAndOnlyOnce() {
        resume.onError(isNetworkFailure = false, wantsToPlay = true, refusedOn = 1)
        assertFalse("the error card promises nothing", resume.isPending)
        repeat(3) { assertFalse(resume.onOnline(1)) }
        assertTrue(resume.onOnline(2))
        repeat(3) { assertFalse("once", resume.onOnline(2)) }

        // Refused there too: the next connection is worth one again.
        resume.onError(isNetworkFailure = false, wantsToPlay = true, refusedOn = 2)
        assertFalse(resume.onOnline(2))
        assertTrue(resume.onOnline(3))
    }

    @Test
    fun aRefusalFollowsTheSameLimits() {
        fun refused() = resume.onError(isNetworkFailure = false, wantsToPlay = true, refusedOn = 1)
        refused()
        resume.onUserPaused()
        assertFalse("paused", resume.onOnline(2))

        resume.onError(isNetworkFailure = false, wantsToPlay = false, refusedOn = 1)
        assertFalse("was paused", resume.onOnline(2))

        refused()
        resume.onPlaying()
        assertFalse("plays already", resume.onOnline(2))

        refused()
        clock += 10 * 60_000L + 1
        assertFalse("long ago", resume.onOnline(2))
    }

    /** On the way from Wi-Fi to mobile data both happen, in any order: still one wait of ten minutes. */
    @Test
    fun aRefusalAndADroppedConnectionShareTheWindow() {
        resume.onError(isNetworkFailure = false, wantsToPlay = true, refusedOn = 1)
        clock += 6 * 60_000L
        assertTrue(resume.onOnline(2))
        resume.onError(isNetworkFailure = true, wantsToPlay = true)
        assertTrue(resume.isPending)
        assertTrue("the same connection, back again", resume.onOnline(2))
        clock += 5 * 60_000L
        assertFalse(resume.onOnline(3))
        assertFalse(resume.isPending)
    }
}
