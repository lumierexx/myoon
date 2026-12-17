// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.lyrics

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.core.lyrics.Lyrics
import com.lumierexx.myoon.core.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Lyrics of the current song: the screen picks its state from this, never from tabs. */
sealed interface LyricsUiState {
    data object Idle : LyricsUiState
    data class Loading(val trackId: String) : LyricsUiState
    data class Ready(val trackId: String, val lyrics: Lyrics) : LyricsUiState
    data class Failed(val trackId: String) : LyricsUiState
}

class LyricsViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = app.appGraph.lyrics
    private val _state = MutableStateFlow<LyricsUiState>(LyricsUiState.Idle)
    val state: StateFlow<LyricsUiState> = _state.asStateFlow()
    private var job: Job? = null
    private var track: Track? = null

    /** Loads lyrics for [current] when the song changes. */
    fun follow(current: Track?) {
        if (current?.id == track?.id) return
        track = current
        load()
    }

    fun retry() = load()

    private fun load() {
        job?.cancel()
        val t = track ?: run {
            _state.value = LyricsUiState.Idle
            return
        }
        val id = t.id.value
        _state.value = LyricsUiState.Loading(id)
        job = viewModelScope.launch {
            _state.value = try {
                LyricsUiState.Ready(id, repo.lyrics(t))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "lyrics failed: ${e.javaClass.simpleName}")
                LyricsUiState.Failed(id)
            }
        }
    }

    private companion object {
        const val TAG = "MyoonLyrics"
    }
}
