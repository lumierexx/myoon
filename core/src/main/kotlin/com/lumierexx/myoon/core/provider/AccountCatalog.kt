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
data class AccountShelf(val title: String, val tracks: List<Track>) {
    /** With the songs [keep] lets through; null when too few are left to be a row. */
    fun only(keep: (Track) -> Boolean): AccountShelf? = copy(tracks = tracks.filter(keep)).takeIf { it.tracks.size >= 3 }
}

/** The account's home page: song rows, and the playlists it links to (mixes, Recap). */
data class AccountHome(val shelves: List<AccountShelf>, val playlists: List<AccountPlaylist> = emptyList())

/** The yearly "Recap" playlist YouTube Music makes for an account, when it shows one. */
object Recap {
    private val name = Regex("\\b(recap|rekap)\\b", RegexOption.IGNORE_CASE)

    fun isRecap(p: AccountPlaylist): Boolean = name.containsMatchIn(p.name)

    /** From the home page first, then the library; the newest-looking (highest year in the name) wins. */
    fun find(home: List<AccountPlaylist>, library: List<AccountPlaylist>): AccountPlaylist? =
        (home + library).filter(::isRecap).maxByOrNull { year(it.name) }

    private fun year(s: String) = Regex("(20\\d\\d)").findAll(s).maxOfOrNull { it.value.toInt() } ?: 0
}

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

    /** The account's profile picture (URL), shown in Profil; null when it has none. */
    suspend fun accountPhoto(cookies: String): String? = null

    suspend fun playlists(cookies: String): List<AccountPlaylist>

    suspend fun playlistTracks(cookies: String, id: String): List<Track>

    suspend fun home(cookies: String): AccountHome

    suspend fun setLiked(cookies: String, id: TrackId, liked: Boolean)

    companion object {
        /** The account's "liked songs" list. */
        const val LIKED = "LM"
    }
}
