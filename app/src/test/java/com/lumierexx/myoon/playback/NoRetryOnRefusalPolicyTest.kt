// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy.LoadErrorInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.provider.StreamResolveException
import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** What the players load again by themselves, also while they prepare a crossfade. */
@RunWith(AndroidJUnit4::class)
class NoRetryOnRefusalPolicyTest {
    private val spec = DataSpec(Uri.parse("https://example.com/a"))

    private fun retries(e: IOException): Boolean =
        NoRetryOnRefusalPolicy().getRetryDelayMsFor(LoadErrorInfo(LoadEventInfo(1, spec, 0), MediaLoadData(C.DATA_TYPE_MEDIA), e, 1)) != C.TIME_UNSET

    /** The player may stop at the song much later, on another connection. */
    @Test
    fun itKnowsOnWhichConnectionTheLastSongWasRefused() {
        var connection = 1
        val policy = NoRetryOnRefusalPolicy { connection }
        fun failed(e: IOException) = policy.getRetryDelayMsFor(LoadErrorInfo(LoadEventInfo(1, spec, 0), MediaLoadData(C.DATA_TYPE_MEDIA), e, 1))
        failed(answer(403))
        connection = 2
        failed(answer(503))
        failed(TrackUnavailableException(StreamResolveException(Reason.BOT_CHECK, "x")))
        assertEquals(1, policy.refusedOn)
        failed(TrackUnavailableException(StreamResolveException(Reason.REFUSED, "x")))
        assertEquals(2, policy.refusedOn)
    }

    private fun answer(code: Int) = HttpDataSource.InvalidResponseCodeException(code, null, null, emptyMap(), spec, ByteArray(0))

    @Test
    fun onlyADroppedConnectionIsTriedAgain() {
        for (reason in Reason.entries) {
            assertEquals("$reason", reason == Reason.NETWORK, retries(TrackUnavailableException(StreamResolveException(reason, "x"))))
        }
        assertEquals(false, retries(answer(403)))
        assertEquals(false, retries(answer(429)))
        assertEquals("inside another", false, retries(IOException(answer(403))))
        assertEquals("a server in trouble", true, retries(answer(503)))
        assertEquals(true, retries(DataSourceException(IOException("reset"), 2000)))
    }
}
