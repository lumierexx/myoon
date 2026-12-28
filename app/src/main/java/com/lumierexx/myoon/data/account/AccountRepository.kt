// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data.account

import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.provider.AccountCatalog
import com.lumierexx.myoon.core.provider.AccountException
import com.lumierexx.myoon.core.provider.AccountPlaylist
import com.lumierexx.myoon.core.provider.AccountProblem
import com.lumierexx.myoon.core.provider.AccountProvider
import com.lumierexx.myoon.core.provider.AccountHome
import com.lumierexx.myoon.core.provider.AccountShelf
import com.lumierexx.myoon.core.provider.AccountState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The optional YouTube Music sign-in. Everything works without it; search and streaming
 * never use it. While signed in it reads the account's playlists, liked songs and home
 * recommendations, and the only write is liking or unliking a song.
 *
 * The cookies stay in [store] (encrypted) and in memory; they are handed only to [catalog],
 * which sends them to music.youtube.com and nowhere else. They are never logged.
 */
class AccountRepository(
    private val store: SessionStore,
    private val catalog: AccountCatalog,
    /** Removes the sign-in page's cookies, storage and cache from the WebView. */
    private val clearWebData: suspend () -> Unit,
) : AccountProvider {
    private val _state = MutableStateFlow<AccountState>(AccountState.SignedOut)
    override val state: StateFlow<AccountState> = _state.asStateFlow()

    private val lock = Mutex()
    @Volatile private var session: Session? = null
    @Volatile private var loaded = false

    val signedIn: Boolean get() = _state.value is AccountState.SignedIn

    /** Reads the stored session once (call off the main thread). */
    suspend fun load() = lock.withLock {
        if (loaded) return@withLock
        loaded = true
        session = store.load()
        _state.value = session?.let { AccountState.SignedIn(it.name) } ?: AccountState.SignedOut
    }

    /**
     * Finishes a sign-in with the cookies the sign-in page left. They are checked against
     * the account first and stored only when they work. The WebView's own copy is wiped
     * either way. Returns null on success, else why it failed.
     */
    suspend fun completeLogin(cookies: String): AccountProblem? = lock.withLock {
        loaded = true
        try {
            val s = Session(catalog.accountName(cookies), cookies)
            store.save(s)
            session = s
            _state.value = AccountState.SignedIn(s.name)
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: AccountException) {
            e.problem
        } catch (e: Exception) {
            AccountProblem.Unknown
        } finally {
            withContext(NonCancellable) { clearWebData() }
        }
    }

    /** Wipes the cookies, the encryption key and the WebView's data. */
    override suspend fun signOut() = lock.withLock {
        session = null
        store.clear()
        clearWebData()
        _state.value = AccountState.SignedOut
    }

    suspend fun playlists(): List<AccountPlaylist> = read { catalog.playlists(it) }

    suspend fun playlistTracks(id: String): List<Track> = read { catalog.playlistTracks(it, id) }

    suspend fun home(): AccountHome = read { catalog.home(it) }

    suspend fun photo(): String? = read { catalog.accountPhoto(it) }

    /** Likes or unlikes [track] on the account. Not retried; throws [AccountException]. */
    suspend fun setLiked(track: Track, liked: Boolean) {
        // Files on the device are never sent anywhere.
        if (track.id.isLocal) return
        read { catalog.setLiked(it, track.id, liked) }
    }

    /** Runs [block] with the session; an expired session signs out (nothing to retry). */
    private suspend fun <T> read(block: suspend (String) -> T): T {
        load()
        val cookies = session?.cookies ?: throw AccountException(AccountProblem.SignedOut, "Not signed in")
        try {
            return block(cookies)
        } catch (e: AccountException) {
            if (e.problem == AccountProblem.Expired) signOut()
            throw e
        }
    }
}
