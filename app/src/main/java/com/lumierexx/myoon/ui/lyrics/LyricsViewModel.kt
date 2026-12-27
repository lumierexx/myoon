// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.lyrics

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.core.lyrics.Lyrics
import com.lumierexx.myoon.core.lyrics.LyricsOption
import com.lumierexx.myoon.core.lyrics.SongLyrics
import com.lumierexx.myoon.core.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Lyrics of the current song: the screen picks its state from this, never from tabs. */
sealed interface LyricsUiState {
    data object Idle : LyricsUiState
    data class Loading(val trackId: String) : LyricsUiState
    data class Ready(val trackId: String, val song: SongLyrics) : LyricsUiState
    data class Failed(val trackId: String) : LyricsUiState
}

/** "Bukan lirik ini?": the lyrics to choose from instead. */
sealed interface LyricsChoice {
    data object Loading : LyricsChoice
    data class Ready(val options: List<LyricsOption>) : LyricsChoice
    data object Failed : LyricsChoice
}

class LyricsViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = app.appGraph
    private val repo = graph.lyrics
    private val _state = MutableStateFlow<LyricsUiState>(LyricsUiState.Idle)
    val state: StateFlow<LyricsUiState> = _state.asStateFlow()
    private val _choice = MutableStateFlow<LyricsChoice?>(null)

    /** Null while the listener is not choosing. */
    val choice: StateFlow<LyricsChoice?> = _choice.asStateFlow()
    private var job: Job? = null
    private var choiceJob: Job? = null
    private var wordsJob: Job? = null

    /** Whether a screen that lights up every word is open. */
    private var wordsShown = false
    private var track: Track? = null

    /**
     * Loads lyrics for [current] when the song changes. Without its length (some lists carry
     * none) this waits a moment for the player to report it: the length tells versions apart.
     */
    fun follow(current: Track?) {
        val same = current?.id == track?.id
        if (same && (track?.durationMs != null || current?.durationMs == null)) return
        if (!same) closeChoice()
        track = current
        load(wait = current != null && current.durationMs == null)
    }

    fun retry() = load()

    /** The time of every word is asked for only while a screen shows it. */
    fun showWords(shown: Boolean) {
        wordsShown = shown
        if (shown) findWords()
    }

    private fun findWords() {
        val t = track ?: return
        val now = _state.value as? LyricsUiState.Ready ?: return
        if (now.song.fromFile || (now.song.lyrics as? Lyrics.Synced)?.hasWords != false || wordsJob?.isActive == true) return
        wordsJob = viewModelScope.launch {
            val found = try {
                repo.words(t)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "word times failed: ${e.javaClass.simpleName}")
                null
            }
            // Not over what the listener did in the meantime.
            if (found != null) _state.compareAndSet(now, LyricsUiState.Ready(now.trackId, found))
        }
    }

    /** The lines come [ms] later in the song, or earlier when negative. Kept for this song. */
    fun shift(ms: Long) {
        val now = (_state.value as? LyricsUiState.Ready)?.song ?: return
        set(now.copy(shiftMs = (now.shiftMs + ms).coerceIn(-MAX_SHIFT_MS, MAX_SHIFT_MS)))
    }

    /** Looks for other lyrics of this song. */
    fun openChoice() {
        val t = track ?: return
        val shown = (_state.value as? LyricsUiState.Ready)?.song ?: return
        choiceJob?.cancel()
        _choice.value = LyricsChoice.Loading
        choiceJob = viewModelScope.launch {
            _choice.value = try {
                LyricsChoice.Ready(repo.options(t, shown))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "other lyrics failed: ${e.javaClass.simpleName}")
                LyricsChoice.Failed
            }
        }
    }

    /** [option] from now on, or no lyrics at all. */
    fun choose(option: LyricsOption?) {
        val lyrics = option?.lyrics ?: Lyrics.None
        // The ones already shown keep their shift.
        if ((_state.value as? LyricsUiState.Ready)?.song?.lyrics != lyrics) set(SongLyrics(lyrics, fromFile = option?.fromFile == true))
        closeChoice()
    }

    fun closeChoice() {
        choiceJob?.cancel()
        _choice.value = null
    }

    private fun set(song: SongLyrics) {
        val t = track ?: return
        _state.value = LyricsUiState.Ready(t.id.value, song)
        // Not lost when the app is closed right after, and stored in this order.
        graph.appScope.launch(start = CoroutineStart.UNDISPATCHED) { repo.set(t, song) }
    }

    private fun load(wait: Boolean = false) {
        job?.cancel()
        wordsJob?.cancel()
        val t = track ?: run {
            _state.value = LyricsUiState.Idle
            return
        }
        val id = t.id.value
        _state.value = LyricsUiState.Loading(id)
        job = viewModelScope.launch {
            if (wait) delay(LENGTH_WAIT_MS)
            _state.value = try {
                LyricsUiState.Ready(id, repo.lyrics(t))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "lyrics failed: ${e.javaClass.simpleName}")
                LyricsUiState.Failed(id)
            }
            if (wordsShown) findWords()
        }
    }

    private companion object {
        const val TAG = "MyoonLyrics"
        const val LENGTH_WAIT_MS = 6_000L

        /** A video may begin with a scene of its own before the song does. */
        const val MAX_SHIFT_MS = 60_000L
    }
}
