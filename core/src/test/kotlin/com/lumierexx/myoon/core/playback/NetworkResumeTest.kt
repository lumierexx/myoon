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
}
