// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.provider

import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId

/** A playlist of the signed-in account. [id] is the catalog's list ID ("LM" = liked songs). */
data class AccountPlaylist(
    val id: String,
    val name: String,
    val artworkUrl: String? = null,
    val subtitle: String? = null,
)

/** One recommendation row of the account's home page, songs only. */
data class AccountShelf(val title: String, val tracks: List<Track>)

/** Why an account request failed. Nothing is retried on its own. */
enum class AccountProblem { SignedOut, Expired, Network, Refused, Unknown }

class AccountException(val problem: AccountProblem, message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * The signed-in side of the catalog. Reads the account's playlists, liked songs and
 * home recommendations; the only write is liking or unliking a song.
 * Search and streaming never use this.
 */
interface AccountCatalog {
    /** Display name of the session [cookies] belong to; throws [AccountException] (Expired) when not signed in. */
    suspend fun accountName(cookies: String): String?

    suspend fun playlists(cookies: String): List<AccountPlaylist>

    suspend fun playlistTracks(cookies: String, id: String): List<Track>

    suspend fun home(cookies: String): List<AccountShelf>

    suspend fun setLiked(cookies: String, id: TrackId, liked: Boolean)

    companion object {
        /** The account's "liked songs" list. */
        const val LIKED = "LM"
    }
}
