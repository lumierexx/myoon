// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.library

import android.app.Application
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lumierexx.myoon.R
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.data.Playlist
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Everything Beranda, Koleksi and Profil show from the on-device library. */
data class LibraryUiState(
    val loaded: Boolean = false,
    val liked: List<Track> = emptyList(),
    val likedIds: Set<String> = emptySet(),
    val playlists: List<Playlist> = emptyList(),
    val recent: List<Track> = emptyList(),
    val historyCount: Int = 0,
    val lastPlayedAt: Long? = null,
) {
    val isEmpty: Boolean get() = liked.isEmpty() && playlists.isEmpty() && recent.isEmpty()
}

class LibraryViewModel(private val app: Application) : AndroidViewModel(app) {
    private val repo = app.appGraph.library

    val state: StateFlow<LibraryUiState> = combine(
        repo.likedTracks,
        repo.likedIds,
        repo.playlists,
        repo.recentTracks(RECENT_LIMIT),
        combine(repo.historyCount, repo.lastPlayedAt) { count, last -> count to last },
    ) { liked, ids, playlists, recent, (count, last) ->
        LibraryUiState(true, liked, ids, playlists, recent, count, last)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    fun playlistTracks(id: Long): Flow<List<Track>> = repo.playlistTracks(id)

    fun setLiked(track: Track, liked: Boolean) {
        viewModelScope.launch { repo.setLiked(track, liked) }
    }

    fun toggleLiked(track: Track) = setLiked(track, track.id.value !in state.value.likedIds)

    /** Creates a playlist and, when [thenAdd] is given, puts that song in it. */
    fun createPlaylist(name: String, thenAdd: Track? = null) {
        viewModelScope.launch {
            val id = repo.createPlaylist(name) ?: return@launch
            if (thenAdd != null) {
                repo.addToPlaylist(id, thenAdd)
                toast(app.getString(R.string.playlist_added, name.trim()))
            }
        }
    }

    fun renamePlaylist(id: Long, name: String) {
        viewModelScope.launch { repo.renamePlaylist(id, name) }
    }

    fun deletePlaylist(id: Long) {
        viewModelScope.launch { repo.deletePlaylist(id) }
    }

    fun addToPlaylist(playlist: Playlist, track: Track) {
        viewModelScope.launch {
            val added = repo.addToPlaylist(playlist.id, track)
            toast(app.getString(if (added) R.string.playlist_added else R.string.playlist_already, playlist.name))
        }
    }

    fun removeFromPlaylist(playlistId: Long, track: Track) {
        viewModelScope.launch { repo.removeFromPlaylist(playlistId, track.id.value) }
    }

    fun movePlaylistTrack(playlistId: Long, from: Int, to: Int) {
        viewModelScope.launch { repo.movePlaylistTrack(playlistId, from, to) }
    }

    fun markPlaylistPlayed(id: Long) {
        viewModelScope.launch { repo.markPlaylistPlayed(id) }
    }

    fun clearHistory() {
        viewModelScope.launch { repo.clearHistory() }
    }

    private fun toast(text: String) = Toast.makeText(app, text, Toast.LENGTH_SHORT).show()

    private companion object {
        const val RECENT_LIMIT = 50
    }
}
