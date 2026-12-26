// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.widget

import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.content.edit
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.kind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** The song the widget shows. [id]: what its button plays; null only when an older version stored the song. */
data class NowPlayingState(val title: String, val artist: String, val artworkUrl: String?, val playing: Boolean, val id: String? = null) {
    /** The song by itself, for when no queue is stored. */
    fun track(): Track? = id?.let { Track(TrackId(it), title, artist, artworkUrl = artworkUrl) }
}

/** Playing or about to: buffering counts, so the widget's button does not flicker. */
val Player.isActive: Boolean
    get() = playWhenReady && (playbackState == Player.STATE_READY || playbackState == Player.STATE_BUFFERING)

/**
 * The last known song, readable at once without the service or the database: the widget is
 * also drawn while Myōon is closed. It stays when the queue is emptied, so its button always
 * has a song to play.
 *
 * [stored]: the song of the stored queue, or the one played last; asked only when none is known here.
 */
@OptIn(UnstableApi::class)
class NowPlaying(private val context: Context, scope: CoroutineScope, private val stored: suspend () -> Track?) {
    private val file = context.getSharedPreferences("now_playing", Context.MODE_PRIVATE)
    private val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST, replay = 1)

    init {
        scope.launch {
            changes.collectLatest {
                try {
                    NowPlayingWidget.draw(context)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("MyoonWidget", "not drawn: ${e.kind()}")
                }
            }
        }
    }

    fun last(): NowPlayingState? {
        val title = file.getString(TITLE, null) ?: return null
        return NowPlayingState(title, file.getString(ARTIST, null).orEmpty(), file.getString(ARTWORK, null), file.getBoolean(PLAYING, false), file.getString(ID, null)?.ifBlank { null })
    }

    /** What the widget shows; null only when there never was a song. */
    suspend fun shown(): NowPlayingState? {
        val known = last()
        if (known?.id != null) return known
        val found = stored()?.let { NowPlayingState(it.title, it.artist, it.artworkUrl, known?.playing == true, it.id.value) }
        // Published meanwhile: that is newer.
        if (last() == known) store(found)
        return last()
    }

    fun publish(state: NowPlayingState?) {
        if (state == last()) return
        store(state)
        redraw()
    }

    /** Nothing is loaded any more. */
    fun stopped() = last()?.let { publish(it.copy(playing = false)) }

    /** The history was cleared: a song that is not in the stored queue either is forgotten here too. */
    suspend fun historyCleared() {
        if (stored() == null) publish(null)
    }

    /** For a change that is not a change of the song. */
    fun redraw() {
        changes.tryEmit(Unit)
    }

    private fun store(state: NowPlayingState?) = file.edit {
        clear()
        if (state != null) {
            putString(ID, state.id)
            putString(TITLE, state.title)
            putString(ARTIST, state.artist)
            putString(ARTWORK, state.artworkUrl)
            putBoolean(PLAYING, state.playing)
        }
    }

    private companion object {
        const val ID = "id"
        const val TITLE = "title"
        const val ARTIST = "artist"
        const val ARTWORK = "artwork"
        const val PLAYING = "playing"
    }
}
