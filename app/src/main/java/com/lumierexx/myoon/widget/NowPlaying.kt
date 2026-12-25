// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.widget

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.BufferOverflow

/** The song the widget shows. */
data class NowPlayingState(val title: String, val artist: String, val artworkUrl: String?, val playing: Boolean)

/** Playing or about to: buffering counts, so the widget's button does not flicker. */
val Player.isActive: Boolean
    get() = playWhenReady && (playbackState == Player.STATE_READY || playbackState == Player.STATE_BUFFERING)

/**
 * The last known song, readable at once without the service or the database: the widget is
 * also drawn while Myōon is closed.
 */
@OptIn(UnstableApi::class)
class NowPlaying(private val context: Context, scope: CoroutineScope) {
    private val file = context.getSharedPreferences("now_playing", Context.MODE_PRIVATE)
    private val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST, replay = 1)

    init {
        scope.launch { changes.collectLatest { NowPlayingWidget.draw(context, last()) } }
    }

    fun last(): NowPlayingState? {
        val title = file.getString(TITLE, null) ?: return null
        return NowPlayingState(title, file.getString(ARTIST, null).orEmpty(), file.getString(ARTWORK, null), file.getBoolean(PLAYING, false))
    }

    fun publish(state: NowPlayingState?) {
        if (state == last()) return
        file.edit {
            clear()
            if (state != null) {
                putString(TITLE, state.title)
                putString(ARTIST, state.artist)
                putString(ARTWORK, state.artworkUrl)
                putBoolean(PLAYING, state.playing)
            }
        }
        changes.tryEmit(Unit)
    }

    private companion object {
        const val TITLE = "title"
        const val ARTIST = "artist"
        const val ARTWORK = "artwork"
        const val PLAYING = "playing"
    }
}
