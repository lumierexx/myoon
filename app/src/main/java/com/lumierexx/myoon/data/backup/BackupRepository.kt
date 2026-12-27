// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data.backup

import androidx.room.withTransaction
import com.lumierexx.myoon.core.discover.Unwanted
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.data.LibraryRepository
import com.lumierexx.myoon.data.db.LikedEntity
import com.lumierexx.myoon.data.db.Limits
import com.lumierexx.myoon.data.db.MyoonDatabase
import com.lumierexx.myoon.data.db.NotSuggestedEntity
import com.lumierexx.myoon.data.db.PlayHistoryEntity
import com.lumierexx.myoon.data.db.PlaylistEntity
import com.lumierexx.myoon.data.db.PlaylistTrackEntity
import com.lumierexx.myoon.data.db.TrackEntity
import com.lumierexx.myoon.data.toEntity

/** What a restore added. [deviceSkipped]: songs from the phone's own files that are not (visibly) on this phone. */
data class RestoreResult(
    val liked: Int,
    val playlistsNew: Int,
    val playlistsMerged: Int,
    val playlistSongs: Int,
    val history: Int,
    val deviceSkipped: Int = 0,
    val notSuggested: Int = 0,
)

/**
 * Writes and merges backups. Restoring never removes or replaces anything:
 * likes, history entries and what is not to be suggested are added when missing (history keeps the later
 * time and the higher count), a playlist with the same name gets the songs it
 * lacks appended, other playlists are created. All of it is one transaction.
 *
 * The history holds [LibraryRepository.MAX_HISTORY] plays, and the next play drops the
 * oldest beyond that. So a file only fills the free places, with its newest plays, and
 * no date is later than today: restoring drops none of this phone's plays, and the next
 * play finds its place at the top.
 *
 * Songs from the phone's own files are numbered by each phone, so the same number can be
 * another file here: they are looked up among this phone's songs and otherwise left out.
 */
class BackupRepository(private val db: MyoonDatabase, private val now: () -> Long = System::currentTimeMillis) {
    private val dao = db.backup()

    suspend fun export(): BackupData = db.withTransaction {
        val playlists = dao.allPlaylists()
        val items = dao.allPlaylistTracks().groupBy { it.playlistId }
        BackupData(
            exportedAt = now(),
            tracks = dao.referencedTracks().map { BackupTrack(it.id, it.title, it.artist, it.album, it.durationMs, it.artworkUrl) },
            liked = dao.allLiked().map { BackupLiked(it.trackId, it.likedAt) },
            playlists = playlists.map { p ->
                BackupPlaylist(p.name, p.createdAt, p.playedAt, items[p.id].orEmpty().sortedBy { it.position }.map { it.trackId })
            },
            history = dao.allHistory().map { BackupPlay(it.trackId, it.playedAt, it.playCount) },
            // A song file is another one on another phone, and nothing is lost when it is suggested again.
            notSuggested = db.notSuggested().list().filterNot { it.key.startsWith(TrackId.LOCAL_PREFIX) }
                .map { BackupNotSuggested(it.key.takeIf { _ -> it.kind == NotSuggestedEntity.SONG }, it.title, it.artist, it.addedAt) },
        )
    }

    /** [device]: the songs on this phone, null when they cannot be read. Restoring again later adds what was left out. */
    suspend fun restore(data: BackupData, device: List<Track>? = null): RestoreResult {
        val matched = DeviceMatch.match(data, device.orEmpty())
        return merge(matched).copy(deviceSkipped = data.tracks.size - matched.tracks.size)
    }

    private suspend fun merge(data: BackupData): RestoreResult = db.withTransaction {
        val latest = Limits.latest(now())
        fun Long.past() = coerceIn(0, latest)
        dao.insertTracksIfAbsent(data.tracks.map { TrackEntity(it.id, it.title, it.artist, it.album, it.durationMs, it.artworkUrl) })
        var liked = 0
        data.liked.forEach { if (dao.insertLikedIfAbsent(LikedEntity(it.trackId, it.likedAt.past())) != -1L) liked++ }
        var created = 0
        var merged = 0
        var songs = 0
        data.playlists.forEach { p ->
            val existing = dao.playlistByName(p.name)
            val id = if (existing != null) {
                merged++
                existing.id
            } else {
                created++
                dao.insertPlaylist(PlaylistEntity(name = p.name, createdAt = p.createdAt.past(), playedAt = p.playedAt?.past()))
            }
            var position = dao.maxPosition(id) + 1
            p.trackIds.forEach { trackId ->
                if (dao.insertPlaylistTrack(PlaylistTrackEntity(id, trackId, position)) != -1L) {
                    position++
                    songs++
                }
            }
        }
        var history = 0
        val room = LibraryRepository.MAX_HISTORY - dao.allHistory().size
        data.history.map { it.copy(playedAt = it.playedAt.past()) }.sortedByDescending { it.playedAt }.forEach { h ->
            val current = dao.historyEntry(h.trackId)
            if (current != null) {
                dao.upsertHistory(PlayHistoryEntity(h.trackId, maxOf(current.playedAt, h.playedAt), maxOf(current.playCount, h.playCount)))
            } else if (history < room) {
                dao.upsertHistory(PlayHistoryEntity(h.trackId, h.playedAt, h.playCount))
                history++
            }
        }
        val unwanted = data.notSuggested.filterNot { it.trackId?.startsWith(TrackId.LOCAL_PREFIX) == true }.map { n ->
            (n.trackId?.let { Unwanted.Song(Track(TrackId(it), n.title.orEmpty(), n.artist)) } ?: Unwanted.Artist(n.artist)).toEntity(n.addedAt.past())
        }
        val added = db.notSuggested().put(unwanted).count { it != -1L }
        RestoreResult(liked, created, merged, songs, history, notSuggested = added)
    }
}
