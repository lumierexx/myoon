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
internal class NoRetryOnRefusalPolicy : DefaultLoadErrorHandlingPolicy() {
    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long =
        when (SessionContract.providerReason(loadErrorInfo.exception)) {
            null, Reason.NETWORK -> super.getRetryDelayMsFor(loadErrorInfo)
            else -> C.TIME_UNSET
        }
}
