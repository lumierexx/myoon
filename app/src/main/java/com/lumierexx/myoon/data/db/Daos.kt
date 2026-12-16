// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface LibraryDao {
    // ---------------------------------------------------------------- tracks

    @Upsert
    suspend fun upsertTracks(tracks: List<TrackEntity>)

    @Query("SELECT * FROM tracks WHERE id = :id")
    suspend fun track(id: String): TrackEntity?

    // ---------------------------------------------------------------- liked

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLiked(liked: LikedEntity)

    @Query("DELETE FROM liked_tracks WHERE trackId = :trackId")
    suspend fun deleteLiked(trackId: String)

    @Query("SELECT t.* FROM tracks t JOIN liked_tracks l ON l.trackId = t.id ORDER BY l.likedAt DESC")
    fun likedTracks(): Flow<List<TrackEntity>>

    @Query("SELECT trackId FROM liked_tracks")
    fun likedIds(): Flow<List<String>>

    @Query("SELECT EXISTS(SELECT 1 FROM liked_tracks WHERE trackId = :trackId)")
    suspend fun isLiked(trackId: String): Boolean

    // ---------------------------------------------------------------- playlists

    @Insert
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name WHERE id = :id")
    suspend fun renamePlaylist(id: Long, name: String)

    @Query("UPDATE playlists SET playedAt = :at WHERE id = :id")
    suspend fun markPlaylistPlayed(id: Long, at: Long)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: Long)

    @Query(
        """
        SELECT p.id, p.name, p.createdAt, p.playedAt,
               COUNT(pt.trackId) AS trackCount, SUM(t.durationMs) AS totalMs
        FROM playlists p
        LEFT JOIN playlist_tracks pt ON pt.playlistId = p.id
        LEFT JOIN tracks t ON t.id = pt.trackId
        GROUP BY p.id
        ORDER BY COALESCE(p.playedAt, p.createdAt) DESC, p.id DESC
        """,
    )
    fun playlists(): Flow<List<PlaylistSummary>>

    @Query(
        """
        SELECT pt.playlistId, t.artworkUrl FROM playlist_tracks pt
        JOIN tracks t ON t.id = pt.trackId
        WHERE pt.position < 4
        ORDER BY pt.playlistId, pt.position
        """,
    )
    fun playlistArtworks(): Flow<List<PlaylistArtwork>>

    @Query(
        """
        SELECT t.* FROM playlist_tracks pt JOIN tracks t ON t.id = pt.trackId
        WHERE pt.playlistId = :playlistId ORDER BY pt.position
        """,
    )
    fun playlistTracks(playlistId: Long): Flow<List<TrackEntity>>

    @Query("SELECT trackId FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position")
    suspend fun playlistTrackIds(playlistId: Long): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPlaylistTrack(item: PlaylistTrackEntity): Long

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun deletePlaylistTrack(playlistId: Long, trackId: String)

    @Query("UPDATE playlist_tracks SET position = :position WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun setPosition(playlistId: Long, trackId: String, position: Int)

    /** Rewrites positions 0..n-1 in the given order. */
    @Transaction
    suspend fun reorder(playlistId: Long, orderedIds: List<String>) {
        orderedIds.forEachIndexed { i, id -> setPosition(playlistId, id, i) }
    }

    // ---------------------------------------------------------------- history

    @Query("UPDATE play_history SET playedAt = :at, playCount = playCount + 1 WHERE trackId = :trackId")
    suspend fun bumpPlay(trackId: String, at: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPlay(entry: PlayHistoryEntity)

    /** Update-or-insert (Android 8–10 ship SQLite without `ON CONFLICT DO UPDATE`). */
    @Transaction
    suspend fun recordPlay(trackId: String, at: Long) {
        if (bumpPlay(trackId, at) == 0) insertPlay(PlayHistoryEntity(trackId, at, 1))
    }

    @Query("SELECT t.* FROM tracks t JOIN play_history h ON h.trackId = t.id ORDER BY h.playedAt DESC LIMIT :limit")
    fun recentTracks(limit: Int): Flow<List<TrackEntity>>

    @Query("SELECT COUNT(*) FROM play_history")
    fun historyCount(): Flow<Int>

    @Query("SELECT MAX(playedAt) FROM play_history")
    fun lastPlayedAt(): Flow<Long?>

    @Query("DELETE FROM play_history")
    suspend fun clearHistory()

    /** Keeps the newest [keep] entries. */
    @Query("DELETE FROM play_history WHERE trackId NOT IN (SELECT trackId FROM play_history ORDER BY playedAt DESC LIMIT :keep)")
    suspend fun trimHistory(keep: Int)
}

@Dao
interface PrefsDao {
    @Query("SELECT query FROM search_history ORDER BY searchedAt DESC LIMIT :limit")
    fun searches(limit: Int): Flow<List<String>>

    @Upsert
    suspend fun upsertSearch(search: SearchEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSearchIfAbsent(search: SearchEntity)

    @Query("DELETE FROM search_history WHERE `key` = :key")
    suspend fun deleteSearch(key: String)

    @Query("DELETE FROM search_history")
    suspend fun clearSearches()

    @Query("DELETE FROM search_history WHERE `key` NOT IN (SELECT `key` FROM search_history ORDER BY searchedAt DESC LIMIT :keep)")
    suspend fun trimSearches(keep: Int)

    @Query("SELECT value FROM settings WHERE `key` = :key")
    fun setting(key: String): Flow<String?>

    @Query("SELECT value FROM settings WHERE `key` = :key")
    suspend fun settingNow(key: String): String?

    @Upsert
    suspend fun putSetting(setting: SettingEntity)
}

@Dao
interface QueueDao {
    @Query("SELECT t.* FROM saved_queue q JOIN tracks t ON t.id = q.trackId ORDER BY q.position")
    suspend fun queueTracks(): List<TrackEntity>

    @Query("DELETE FROM saved_queue")
    suspend fun clear()

    @Insert
    suspend fun insert(items: List<QueueItemEntity>)
}
