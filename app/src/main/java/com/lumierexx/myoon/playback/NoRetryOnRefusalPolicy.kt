// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import com.lumierexx.myoon.core.provider.StreamResolveException.Reason

/**
 * Never retry when the provider refused the track (login, bot check, HTTP 403), nor when its stream was
 * refused: after a 403 [TrackDataSource] already looked the URL up again once. A dropped connection is retried.
 */
@UnstableApi
internal class NoRetryOnRefusalPolicy(
    /** The connection in use: see [com.lumierexx.myoon.data.OnlineSignal.connection]. */
    private val connection: () -> Int = { 0 },
) : DefaultLoadErrorHandlingPolicy() {
    /** The connection of the last refusal. The song may have been loaded ahead: the player stops at it only later. */
    @Volatile var refusedOn = 0
        private set

    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        val reason = SessionContract.providerReason(loadErrorInfo.exception)
        if (reason == Reason.REFUSED) refusedOn = connection()
        return if (reason == null || reason == Reason.NETWORK) super.getRetryDelayMsFor(loadErrorInfo) else C.TIME_UNSET
    }
}
