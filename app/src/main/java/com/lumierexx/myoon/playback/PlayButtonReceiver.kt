// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import android.app.ForegroundServiceStartNotAllowedException
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaButtonReceiver
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.kind

/**
 * "Play" while Myōon is closed (system media panel, headset, widget): starts the service with the last queue.
 * Not exported, so only Android and Myōon's own buttons get here; that is what [SessionId] tells the service.
 */
@UnstableApi
class PlayButtonReceiver : MediaButtonReceiver() {
    override fun onReceive(context: Context, intent: Intent?) =
        super.onReceive(context, intent?.let { Intent(it).setData(SessionId.address(context)) })

    /** The service must start playing once started this way, so not without a song to continue. */
    override fun shouldStartForegroundService(context: Context, intent: Intent): Boolean =
        context.appGraph.nowPlaying.last() != null

    @RequiresApi(31)
    override fun onForegroundServiceStartNotAllowedException(context: Context, intent: Intent, e: ForegroundServiceStartNotAllowedException) {
        Log.w("MyoonPlayback", "play refused in the background: ${e.kind()}")
    }
}
