// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.account

import android.app.Application
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lumierexx.myoon.R
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.provider.AccountException
import com.lumierexx.myoon.core.provider.AccountPlaylist
import com.lumierexx.myoon.core.provider.AccountProblem
import com.lumierexx.myoon.core.provider.AccountShelf
import com.lumierexx.myoon.core.provider.Recap
import android.util.Log
import com.lumierexx.myoon.core.provider.AccountState
import com.lumierexx.myoon.core.discover.AutoPickFilter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Loading state of one account read. */
sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ready<T>(val value: T) : Load<T>
    data class Failed(val problem: AccountProblem) : Load<Nothing>
}

data class AccountUi(
    val state: AccountState = AccountState.SignedOut,
    val playlists: Load<List<AccountPlaylist>>? = null,
    /** The open account playlist and its songs. */
    val open: Pair<AccountPlaylist, Load<List<Track>>>? = null,
    val shelves: List<AccountShelf> = emptyList(),
    /** The account's YouTube Music Recap playlist, when its home or library has one. */
    val recap: AccountPlaylist? = null,
    /** Songs of [recap], once its page asked for them. */
    val recapTracks: Load<List<Track>>? = null,
    /** Profile picture of the account, for Profil. */
    val photoUrl: String? = null,
    val signingIn: Boolean = false,
) {
    val signedIn: Boolean get() = state is AccountState.SignedIn
    val name: String? get() = (state as? AccountState.SignedIn)?.displayName
}

/** Sign-in, sign-out and the account's lists for Profil, Koleksi and Beranda. Nothing is cached on disk. */
class AccountViewModel(private val app: Application) : AndroidViewModel(app) {
    private val account = app.appGraph.account
    private val _ui = MutableStateFlow(AccountUi())
    val ui: StateFlow<AccountUi> = _ui.asStateFlow()
    private var openJob: Job? = null
    private var refreshJob: Job? = null
    private var recapJob: Job? = null
    private var loginJob: Job? = null
    private var wipeJob: Job? = null

    init {
        viewModelScope.launch { app.appGraph.webLogin.clearLeftovers() }
        viewModelScope.launch {
            account.load()
            account.state.collect { s ->
                _ui.update { it.copy(state = s) }
                if (s is AccountState.SignedIn) {
                    refresh()
                } else {
                    // Reads still running must not put the old account's lists back.
                    listOf(refreshJob, openJob, recapJob).forEach { it?.cancel() }
                    _ui.update { AccountUi(state = s, signingIn = it.signingIn) }
                }
            }
        }
    }

    /** Reads playlists and home recommendations again. */
    fun refresh() {
        if (!account.signedIn) return
        refreshJob?.cancel()
        _ui.update { it.copy(playlists = Load.Loading) }
        refreshJob = viewModelScope.launch {
            val playlists = attempt { account.playlists() }
            _ui.update { it.copy(playlists = playlists) }
            // Refused: the other two would be as well.
            if (playlists is Load.Failed && playlists.problem == AccountProblem.Refused) return@launch
            val home = attempt { account.home() }
            if (home is Load.Ready) {
                // Recommendations follow the same music-only rule as Auto-DJ: no Shorts, live or plain videos.
                val shelves = home.value.shelves.map { s -> s.copy(tracks = s.tracks.filter(AutoPickFilter::musicKind)) }.filter { it.tracks.size >= 3 }
                _ui.update { it.copy(shelves = shelves) }
            }
            // Recap: read from the two pages already fetched, no extra request. Logged without names.
            val homeLists = (home as? Load.Ready)?.value?.playlists.orEmpty()
            val library = (playlists as? Load.Ready)?.value.orEmpty()
            val recap = Recap.find(homeLists, library)
            Log.i(TAG, "recap: home=${homeLists.any(Recap::isRecap)} library=${library.any(Recap::isRecap)} (home lists ${homeLists.size}, library ${library.size})")
            _ui.update { it.copy(recap = recap) }
            (attempt { account.photo() } as? Load.Ready)?.value?.let { url -> _ui.update { it.copy(photoUrl = url) } }
        }
    }

    /** Reads the Recap playlist's songs (read only); logs the outcome without names. */
    fun loadRecap() {
        val recap = _ui.value.recap ?: return
        if (_ui.value.recapTracks is Load.Ready) return
        recapJob?.cancel()
        _ui.update { it.copy(recapTracks = Load.Loading) }
        recapJob = viewModelScope.launch {
            val tracks = attempt { account.playlistTracks(recap.id) }
            Log.i(TAG, "recap songs: " + when (tracks) {
                is Load.Ready -> "${tracks.value.size}"
                is Load.Failed -> "failed (${tracks.problem})"
                Load.Loading -> "loading"
            })
            _ui.update { it.copy(recapTracks = tracks) }
        }
    }

    fun openPlaylist(playlist: AccountPlaylist?) {
        openJob?.cancel()
        if (playlist == null) {
            _ui.update { it.copy(open = null) }
            return
        }
        _ui.update { it.copy(open = playlist to Load.Loading) }
        openJob = viewModelScope.launch {
            val tracks = attempt { account.playlistTracks(playlist.id) }
            _ui.update { if (it.open?.first?.id == playlist.id) it.copy(open = playlist to tracks) else it }
        }
    }

    /** Before the sign-in page: no earlier session is left in the WebView. */
    suspend fun prepareLogin() {
        // An earlier page's check and wipe finish first, so they cannot wipe this page.
        loginJob?.cancelAndJoin()
        wipeJob?.join()
        app.appGraph.webLogin.begin()
    }

    /** The sign-in page is gone (closed, refused or finished): nothing of it stays, even if this screen does not. */
    fun leaveLogin() {
        // Closed while the account was being checked: that sign-in does not go through.
        loginJob?.cancel()
        wipeJob = app.appGraph.appScope.launch { app.appGraph.webLogin.clear() }
    }

    /** Called by the sign-in screen with the cookies its page left; [onDone] gets null on success. */
    fun completeLogin(cookies: String, onDone: (AccountProblem?) -> Unit) {
        _ui.update { it.copy(signingIn = true) }
        loginJob = viewModelScope.launch {
            val problem = try {
                account.completeLogin(cookies)
            } finally {
                _ui.update { it.copy(signingIn = false) }
            }
            onDone(problem)
        }
    }

    fun signOut() {
        viewModelScope.launch {
            account.signOut()
            toast(R.string.account_signed_out)
        }
    }

    private suspend fun <T> attempt(block: suspend () -> T): Load<T> = try {
        Load.Ready(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: AccountException) {
        if (e.problem == AccountProblem.Expired) toast(R.string.account_expired)
        Load.Failed(e.problem)
    } catch (e: Exception) {
        Load.Failed(AccountProblem.Unknown)
    }

    private fun toast(text: Int) = Toast.makeText(app, text, Toast.LENGTH_LONG).show()
}

private const val TAG = "MyoonAccount"
