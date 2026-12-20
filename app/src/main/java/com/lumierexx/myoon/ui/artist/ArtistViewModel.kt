// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.artist

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.provider.CatalogException
import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What the artist page shows. */
sealed interface ArtistContent {
    data object Loading : ArtistContent
    data class Songs(val tracks: List<Track>) : ArtistContent
    data object Empty : ArtistContent
    data class Failed(val reason: Reason) : ArtistContent
}

data class ArtistUi(val name: String? = null, val content: ArtistContent = ArtistContent.Loading)

/** Popular songs of one artist from the catalog, without login; the last few pages are kept in memory. */
class ArtistViewModel(app: Application) : AndroidViewModel(app) {
    private val catalog = app.appGraph.catalog
    private val _ui = MutableStateFlow(ArtistUi())
    val ui: StateFlow<ArtistUi> = _ui.asStateFlow()
    private var job: Job? = null
    private val cache = object : LinkedHashMap<String, List<Track>>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Track>>) = size > 8
    }

    fun open(name: String) {
        job?.cancel()
        cache[name]?.let { _ui.value = ArtistUi(name, content(it)); return }
        _ui.value = ArtistUi(name, ArtistContent.Loading)
        job = viewModelScope.launch {
            val result = try {
                catalog.artistSongs(name).also { cache[name] = it }.let(::content)
            } catch (e: CancellationException) {
                throw e
            } catch (e: CatalogException) {
                ArtistContent.Failed(e.reason)
            } catch (e: Exception) {
                ArtistContent.Failed(Reason.UNKNOWN)
            }
            if (_ui.value.name == name) _ui.value = ArtistUi(name, result)
        }
    }

    fun retry() = _ui.value.name?.let(::open)

    private fun content(tracks: List<Track>) = if (tracks.isEmpty()) ArtistContent.Empty else ArtistContent.Songs(tracks)
}
