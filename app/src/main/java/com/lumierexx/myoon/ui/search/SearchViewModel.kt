// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.search

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.provider.CatalogException
import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the Search screen shows; chosen from the query and request state, never by hand. */
sealed interface SearchContent {
    /** Empty field: recent searches (may be empty). */
    data class History(val items: List<String>) : SearchContent

    /** Typing: completions for the current text. */
    data class Suggestions(val items: List<String>) : SearchContent

    data object Loading : SearchContent

    data class Results(val tracks: List<Track>) : SearchContent

    data object Empty : SearchContent

    data class Failed(val reason: Reason) : SearchContent
}

data class SearchUiState(val query: String = "", val content: SearchContent = SearchContent.History(emptyList()))

/**
 * Typing shows suggestions (debounced 250 ms); submitting (keyboard search,
 * a suggestion, or a history entry) searches YouTube Music songs and stores
 * the query in the recent-search list.
 */
class SearchViewModel(app: Application) : AndroidViewModel(app) {
    private val catalog = app.appGraph.catalog
    private val prefs = app.appGraph.prefs

    private val query = MutableStateFlow("")
    private val request = MutableStateFlow<SearchContent?>(null)
    private var job: Job? = null
    private var lastSubmitted: String? = null

    val state: StateFlow<SearchUiState> = combine(query, request, prefs.searchHistory) { q, r, history ->
        SearchUiState(q, if (q.isBlank()) SearchContent.History(history) else r ?: SearchContent.Suggestions(emptyList()))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState())

    fun onQueryChange(text: String) {
        if (text == query.value) return
        query.value = text
        job?.cancel()
        lastSubmitted = null
        if (text.isBlank()) {
            request.value = null
            return
        }
        // Keep showing earlier suggestions until new ones arrive.
        if (request.value !is SearchContent.Suggestions) request.value = SearchContent.Suggestions(emptyList())
        job = viewModelScope.launch {
            delay(250)
            val items = catalog.suggestions(text.trim())
            if (query.value == text) request.value = SearchContent.Suggestions(items)
        }
    }

    /** Runs the search for [text] (or the current query). */
    fun submit(text: String = query.value) {
        val q = text.trim()
        if (q.isEmpty()) return
        query.value = text
        lastSubmitted = q
        prefs.addSearch(q)
        job?.cancel()
        request.value = SearchContent.Loading
        job = viewModelScope.launch {
            request.value = try {
                val tracks = catalog.search(q)
                if (tracks.isEmpty()) SearchContent.Empty else SearchContent.Results(tracks)
            } catch (e: CancellationException) {
                throw e
            } catch (e: CatalogException) {
                SearchContent.Failed(e.reason)
            } catch (e: Exception) {
                SearchContent.Failed(Reason.UNKNOWN)
            }
        }
    }

    fun retry() = submit(lastSubmitted ?: query.value)

    fun removeHistory(item: String) = prefs.removeSearch(item)

    fun clearHistory() = prefs.clearSearches()
}
