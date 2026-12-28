// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import androidx.room.withTransaction
import com.lumierexx.myoon.core.importing.LinkProblem
import com.lumierexx.myoon.core.importing.LinkResult
import com.lumierexx.myoon.core.importing.PlaylistLink
import com.lumierexx.myoon.core.provider.CatalogException
import com.lumierexx.myoon.core.provider.CatalogProvider
import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import com.lumierexx.myoon.data.db.MyoonDatabase
import com.lumierexx.myoon.data.db.PlaylistEntity
import com.lumierexx.myoon.data.db.PlaylistTrackEntity
import com.lumierexx.myoon.data.db.toEntity

sealed interface ImportOutcome {
    data class Done(val playlistId: Long, val name: String, val added: Int, val skipped: Int) : ImportOutcome
    data class Failed(val problem: ImportProblem) : ImportOutcome
}

enum class ImportProblem { NotAPlaylist, NeedsLogin, Mix, NotFound, Empty, Network, BotCheck, Refused, Unknown }

/**
 * "Impor dari link": reads a public or unlisted playlist without login and saves it
 * as a new local playlist (a same name gets " (2)", " (3)" …). Nothing is written
 * unless at least one song can be played. Bot checks are reported, never worked around.
 */
class PlaylistImporter(
    private val db: MyoonDatabase,
    private val catalog: CatalogProvider,
    private val now: () -> Long = System::currentTimeMillis,
) {
    suspend fun import(link: String): ImportOutcome {
        val listId = when (val parsed = PlaylistLink.parse(link)) {
            is LinkResult.Ok -> parsed.listId
            is LinkResult.Rejected -> return ImportOutcome.Failed(
                when (parsed.problem) {
                    LinkProblem.NotAPlaylist -> ImportProblem.NotAPlaylist
                    LinkProblem.NeedsLogin -> ImportProblem.NeedsLogin
                    LinkProblem.Mix -> ImportProblem.Mix
                },
            )
        }
        val remote = try {
            catalog.playlist(listId)
        } catch (e: CatalogException) {
            return ImportOutcome.Failed(
                when (e.reason) {
                    Reason.NOT_FOUND, Reason.UNAVAILABLE -> ImportProblem.NotFound
                    Reason.LOGIN_REQUIRED -> ImportProblem.NeedsLogin
                    Reason.BOT_CHECK -> ImportProblem.BotCheck
                    Reason.REFUSED -> ImportProblem.Refused
                    Reason.NETWORK -> ImportProblem.Network
                    Reason.UNKNOWN -> ImportProblem.Unknown
                },
            )
        }
        if (remote.tracks.isEmpty()) return ImportOutcome.Failed(ImportProblem.Empty)
        val dao = db.library()
        return db.withTransaction {
            val taken = db.backup().allPlaylists().mapTo(HashSet()) { it.name }
            val base = remote.name.trim().take(MAX_NAME).ifEmpty { "Playlist" }
            val name = generateSequence(1) { it + 1 }.map { if (it == 1) base else "$base ($it)" }.first { it !in taken }
            val id = dao.insertPlaylist(PlaylistEntity(name = name, createdAt = now()))
            dao.upsertTracks(remote.tracks.map { it.toEntity() })
            remote.tracks.forEachIndexed { i, t -> dao.insertPlaylistTrack(PlaylistTrackEntity(id, t.id.value, i)) }
            ImportOutcome.Done(id, name, remote.tracks.size, remote.skipped)
        }
    }

    private companion object {
        const val MAX_NAME = 120
    }
}
