// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import androidx.room.withTransaction
import com.lumierexx.myoon.core.discover.Played
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.data.db.LikedEntity
import com.lumierexx.myoon.data.db.Limits
import com.lumierexx.myoon.data.db.MyoonDatabase
import com.lumierexx.myoon.data.db.PlaylistEntity
import com.lumierexx.myoon.data.db.PlaylistSummary
import com.lumierexx.myoon.data.db.PlaylistTrackEntity
import com.lumierexx.myoon.data.db.TrackEntity
import com.lumierexx.myoon.data.db.toEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** A local playlist as Koleksi shows it. */
data class Playlist(
    val id: Long,
    val name: String,
    val trackCount: Int,
    val totalMs: Long,
    /** Up to four covers of the first songs (mosaic). */
    val artworks: List<String>,
    val createdAt: Long,
    val playedAt: Long?,
)

/** Liked songs, local playlists and play history, all on the device. */
class LibraryRepository(
    private val db: MyoonDatabase,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val dao = db.library()

    // ---------------------------------------------------------------- liked

    /** A song this phone already knows (library, history, queue), without the catalog. */
    suspend fun knownTrack(id: TrackId): Track? = dao.track(id.value)?.toTrack()

    val likedTracks: Flow<List<Track>> = dao.likedTracks().map { it.map(TrackEntity::toTrack) }
    val likedIds: Flow<Set<String>> = dao.likedIds().map { it.toSet() }

    suspend fun setLiked(track: Track, liked: Boolean) = db.withTransaction {
        if (liked) {
            dao.upsertTracks(listOf(track.toEntity()))
            dao.insertLiked(LikedEntity(track.id.value, now()))
        } else {
            dao.deleteLiked(track.id.value)
        }
    }

    suspend fun isLiked(trackId: String): Boolean = dao.isLiked(trackId)

    // ---------------------------------------------------------------- playlists

    val playlists: Flow<List<Playlist>> = combine(dao.playlists(), dao.playlistArtworks()) { rows, arts ->
        val byPlaylist = arts.groupBy({ it.playlistId }, { it.artworkUrl })
        rows.map { it.toPlaylist(byPlaylist[it.id].orEmpty().filterNotNull()) }
    }

    fun playlistTracks(playlistId: Long): Flow<List<Track>> =
        dao.playlistTracks(playlistId).map { it.map(TrackEntity::toTrack) }

    /** Creates a playlist; blank names are refused (returns null). */
    suspend fun createPlaylist(name: String): Long? {
        val clean = Limits.playlistName(name).takeIf { it.isNotEmpty() } ?: return null
        return dao.insertPlaylist(PlaylistEntity(name = clean, createdAt = now()))
    }

    /** A new playlist holding [tracks] in order (repeats once); null for a blank name or no songs. */
    suspend fun createPlaylistWith(name: String, tracks: List<Track>): Long? {
        val songs = tracks.distinctBy { it.id }
        if (songs.isEmpty()) return null
        return db.withTransaction {
            val id = createPlaylist(name) ?: return@withTransaction null
            dao.upsertTracks(songs.map { it.toEntity() })
            songs.forEachIndexed { i, t -> dao.insertPlaylistTrack(PlaylistTrackEntity(id, t.id.value, i)) }
            id
        }
    }

    suspend fun renamePlaylist(id: Long, name: String): Boolean {
        val clean = Limits.playlistName(name).takeIf { it.isNotEmpty() } ?: return false
        dao.renamePlaylist(id, clean)
        return true
    }

    suspend fun deletePlaylist(id: Long) = dao.deletePlaylist(id)

    suspend fun markPlaylistPlayed(id: Long) = dao.markPlaylistPlayed(id, now())

    /** Appends [track]; false when it is already in the playlist. */
    suspend fun addToPlaylist(playlistId: Long, track: Track): Boolean = db.withTransaction {
        dao.upsertTracks(listOf(track.toEntity()))
        val position = dao.playlistTrackIds(playlistId).size
        dao.insertPlaylistTrack(PlaylistTrackEntity(playlistId, track.id.value, position)) != -1L
    }

    /** Answers where the song stood (0-based); null when it was not in the playlist. */
    suspend fun removeFromPlaylist(playlistId: Long, trackId: String): Int? = db.withTransaction {
        val ids = dao.playlistTrackIds(playlistId)
        val at = ids.indexOf(trackId)
        if (at < 0) return@withTransaction null
        dao.deletePlaylistTrack(playlistId, trackId)
        dao.reorder(playlistId, ids - trackId)
        at
    }

    /** Puts a removed song back at [position]. False when the playlist is gone or has the song again. */
    suspend fun putBackInPlaylist(playlistId: Long, track: Track, position: Int): Boolean = db.withTransaction {
        if (!dao.hasPlaylist(playlistId)) return@withTransaction false
        val ids = dao.playlistTrackIds(playlistId)
        if (track.id.value in ids) return@withTransaction false
        dao.upsertTracks(listOf(track.toEntity()))
        dao.insertPlaylistTrack(PlaylistTrackEntity(playlistId, track.id.value, ids.size))
        dao.reorder(playlistId, ids.toMutableList().apply { add(position.coerceIn(0, ids.size), track.id.value) })
        true
    }

    /** Moves the song at [from] to [to] (0-based), shifting the others. */
    suspend fun movePlaylistTrack(playlistId: Long, from: Int, to: Int) = db.withTransaction {
        val ids = dao.playlistTrackIds(playlistId).toMutableList()
        if (from !in ids.indices || to !in ids.indices || from == to) return@withTransaction
        ids.add(to, ids.removeAt(from))
        dao.reorder(playlistId, ids)
    }

    // ---------------------------------------------------------------- history

    fun recentTracks(limit: Int = 50): Flow<List<Track>> = dao.recentTracks(limit).map { it.map(TrackEntity::toTrack) }
    /** History with play counts, newest first: the input of Beranda and Auto-DJ. */
    fun played(limit: Int = 200): Flow<List<Played>> =
        dao.playedRows(limit).map { rows -> rows.map { Played(it.track.toTrack(), it.playCount, it.playedAt) } }
    val historyCount: Flow<Int> = dao.historyCount()
    val lastPlayedAt: Flow<Long?> = dao.lastPlayedAt()

    /** Called by the playback service when a song actually starts playing. */
    suspend fun recordPlay(track: Track) = db.withTransaction {
        dao.upsertTracks(listOf(track.toEntity()))
        dao.recordPlay(track.id.value, now())
        dao.trimHistory(MAX_HISTORY)
    }

    /** The sound prints go too: they also tell which songs were played. */
    suspend fun clearHistory() = db.withTransaction {
        dao.clearHistory()
        db.soundPrints().clear()
    }

    /** Keeps the stored metadata of a song fresh (title, cover). */
    suspend fun remember(tracks: List<Track>) = dao.upsertTracks(tracks.map { it.toEntity() })

    private fun PlaylistSummary.toPlaylist(artworks: List<String>) =
        Playlist(id, name, trackCount, totalMs ?: 0L, artworks.take(4), createdAt, playedAt)

    companion object {
        const val MAX_HISTORY = 500
    }
}
