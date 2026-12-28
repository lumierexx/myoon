// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.library

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.core.discover.Unwanted
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What was just put on the list, or taken off it. */
data class SuggestionChange(val entry: Unwanted, val stopped: Boolean)

/** "Jangan sarankan lagi", and its list in Profil. */
class SuggestionsViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = app.appGraph.notSuggested

    /** Newest first. */
    val entries: StateFlow<List<Unwanted>> = repo.entries.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _change = MutableStateFlow<SuggestionChange?>(null)

    /** The last change, while "Urungkan" is offered. */
    val change: StateFlow<SuggestionChange?> = _change.asStateFlow()

    /** [then] runs once it is stored, so nothing picks such a song again. */
    fun stop(entry: Unwanted, then: () -> Unit = {}) {
        viewModelScope.launch {
            repo.add(entry)
            _change.value = SuggestionChange(entry, stopped = true)
            then()
        }
    }

    fun allow(entry: Unwanted) {
        viewModelScope.launch {
            repo.remove(entry)
            _change.value = SuggestionChange(entry, stopped = false)
        }
    }

    /** "Urungkan". */
    fun undo() {
        val last = _change.value ?: return
        _change.value = null
        viewModelScope.launch { if (last.stopped) repo.remove(last.entry) else repo.add(last.entry) }
    }

    fun forgetChange() {
        _change.value = null
    }
}
