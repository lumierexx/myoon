// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.library

import android.app.Application
import android.net.Uri
import com.lumierexx.myoon.data.ImportOutcome
import com.lumierexx.myoon.data.ImportProblem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import android.util.Log
import android.widget.Toast
import com.lumierexx.myoon.data.backup.BackupCodec
import com.lumierexx.myoon.data.backup.BackupFormatException
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

/** What came of "Cadangkan data" or "Pulihkan data". */
data class DataNotice(val title: String, val body: String)

/** A song just taken out of a playlist, and where it stood. */
class RemovedTrack internal constructor(internal val playlistId: Long, internal val track: Track, internal val position: Int)

class LibraryViewModel(private val app: Application) : AndroidViewModel(app) {
    private val repo = app.appGraph.library
    private val backup = app.appGraph.backup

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
        viewModelScope.launch {
            repo.setLiked(track, liked)
            // Signed in: the like also goes to the account, once (never for a file on the device). A failure is shown, not retried.
            val account = app.appGraph.account
            if (account.signedIn && !track.id.isLocal) {
                val ok = runCatching { account.setLiked(track, liked) }.onFailure { if (it is CancellationException) throw it }.isSuccess
                if (!ok) toast(app.getString(if (liked) R.string.account_like_failed else R.string.account_unlike_failed), long = true)
            }
        }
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

    /** "Simpan sebagai playlist" of the queue. */
    fun saveAsPlaylist(name: String, tracks: List<Track>) {
        viewModelScope.launch {
            val songs = tracks.distinctBy { it.id }
            repo.createPlaylistWith(name, songs) ?: return@launch
            toast(app.getString(R.string.queue_saved, name.trim(), songs.size))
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

    private val _removed = MutableStateFlow<RemovedTrack?>(null)

    /** The song just removed from a playlist, while "Urungkan" is offered. */
    val removed: StateFlow<RemovedTrack?> = _removed.asStateFlow()

    fun removeFromPlaylist(playlistId: Long, track: Track) {
        viewModelScope.launch {
            val at = repo.removeFromPlaylist(playlistId, track.id.value) ?: return@launch
            _removed.value = RemovedTrack(playlistId, track, at)
        }
    }

    /** "Urungkan": the song returns to its place in the playlist. */
    fun putBack() {
        val r = _removed.value ?: return
        _removed.value = null
        viewModelScope.launch { repo.putBackInPlaylist(r.playlistId, r.track, r.position) }
    }

    fun forgetRemoved() {
        _removed.value = null
    }

    fun movePlaylistTrack(playlistId: Long, from: Int, to: Int) {
        viewModelScope.launch { repo.movePlaylistTrack(playlistId, from, to) }
    }

    fun markPlaylistPlayed(id: Long) {
        viewModelScope.launch { repo.markPlaylistPlayed(id) }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repo.clearHistory()
            app.appGraph.nowPlaying.historyCleared()
        }
    }

    private val _importing = MutableStateFlow(false)

    /** True while "Impor dari link" is fetching. */
    val importing: StateFlow<Boolean> = _importing.asStateFlow()

    /**
     * Imports a playlist link. The result is also announced as a toast, so it reaches the
     * person even if the dialog was closed meanwhile; [onDone] lets the dialog react.
     */
    fun importPlaylist(link: String, onDone: (ImportOutcome, String) -> Unit) {
        if (_importing.value) return
        _importing.value = true
        viewModelScope.launch {
            val outcome = try {
                app.appGraph.importer.import(link)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "import failed: ${e.javaClass.simpleName}")
                ImportOutcome.Failed(ImportProblem.Unknown)
            } finally {
                _importing.value = false
            }
            val message = when (outcome) {
                is ImportOutcome.Done -> app.getString(R.string.import_done, outcome.name, outcome.added, outcome.skipped)
                is ImportOutcome.Failed -> app.getString(
                    when (outcome.problem) {
                        ImportProblem.NotAPlaylist -> R.string.import_not_playlist
                        ImportProblem.NeedsLogin -> R.string.import_needs_login
                        ImportProblem.Mix -> R.string.import_mix
                        ImportProblem.NotFound -> R.string.import_not_found
                        ImportProblem.Empty -> R.string.import_empty
                        ImportProblem.Network -> R.string.import_network
                        ImportProblem.BotCheck -> R.string.import_bot
                        ImportProblem.Refused -> R.string.import_refused
                        ImportProblem.Unknown -> R.string.import_unknown
                    },
                )
            }
            toast(message, long = true)
            onDone(outcome, message)
        }
    }

    private val _dataNotice = MutableStateFlow<DataNotice?>(null)

    /** The last result of a backup or a restore, until it is closed. Android ends a toast after two lines. */
    val dataNotice: StateFlow<DataNotice?> = _dataNotice.asStateFlow()

    fun closeDataNotice() {
        _dataNotice.value = null
    }

    private fun notice(title: Int, body: String) = DataNotice(app.getString(title), body)

    /** One more line, for those who use "Jangan sarankan lagi". */
    private fun notSuggested(count: Int) = if (count == 0) "" else "\n" + app.getString(R.string.data_not_suggested, count)

    /** "Cadangkan data": likes, playlists and history to the file the person picked. */
    fun backupTo(uri: Uri) {
        viewModelScope.launch {
            _dataNotice.value = try {
                val data = backup.export()
                withContext(Dispatchers.IO) {
                    val out = app.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("no stream")
                    out.bufferedWriter().use { it.write(BackupCodec.encode(data)) }
                }
                val done = app.getString(R.string.backup_done_body, data.liked.size, data.playlists.size, data.history.size)
                notice(R.string.backup_done, done + notSuggested(data.notSuggested.size))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "backup failed: ${e.javaClass.simpleName}")
                notice(R.string.backup_failed, app.getString(R.string.backup_failed_body))
            }
        }
    }

    /**
     * "Pulihkan data": reads and checks the whole file first; only a valid backup is
     * merged (one transaction). A damaged or foreign file changes nothing.
     */
    fun restoreFrom(uri: Uri) {
        viewModelScope.launch {
            _dataNotice.value = try {
                val data = withContext(Dispatchers.IO) {
                    val input = app.contentResolver.openInputStream(uri) ?: throw IOException("no stream")
                    input.use(BackupCodec::decode)
                }
                val r = backup.restore(data, app.appGraph.deviceMusic.scan())
                // A widget that had no song to show may have one now.
                app.appGraph.nowPlaying.redraw()
                val done = app.getString(R.string.restore_done_body, r.liked, r.playlistsNew, r.playlistsMerged, r.history) + notSuggested(r.notSuggested)
                notice(R.string.restore_done, if (r.deviceSkipped == 0) done else done + "\n\n" + app.getString(R.string.restore_device_skipped, r.deviceSkipped))
            } catch (e: CancellationException) {
                throw e
            } catch (e: BackupFormatException) {
                Log.w(TAG, "restore rejected: ${e.message}")
                notice(R.string.restore_failed, app.getString(R.string.restore_bad_file))
            } catch (e: Exception) {
                Log.w(TAG, "restore failed: ${e.javaClass.simpleName}")
                notice(R.string.restore_failed, app.getString(R.string.restore_unreadable))
            }
        }
    }

    private fun toast(text: String, long: Boolean = false) =
        Toast.makeText(app, text, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()

    private companion object {
        const val RECENT_LIMIT = 50
        const val TAG = "MyoonLibrary"
    }
}
