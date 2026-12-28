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

    /** Each length counts within [Limits], so the sum always fits: SQLite fails the whole query otherwise. */
    @Query(
        """
        SELECT p.id, p.name, p.createdAt, p.playedAt,
               COUNT(pt.trackId) AS trackCount, SUM(MAX(0, MIN(t.durationMs, ${Limits.DURATION_MS}))) AS totalMs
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

    @Query("SELECT EXISTS(SELECT 1 FROM playlists WHERE id = :id)")
    suspend fun hasPlaylist(id: Long): Boolean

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

    @Query(
        "SELECT t.*, h.playCount, h.playedAt FROM tracks t JOIN play_history h ON h.trackId = t.id " +
            "ORDER BY h.playedAt DESC LIMIT :limit",
    )
    fun playedRows(limit: Int): Flow<List<PlayedRow>>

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

@Dao
interface DiscoverDao {
    @Query("SELECT t.* FROM tracks t JOIN related_tracks r ON r.trackId = t.id WHERE r.seedId = :seedId ORDER BY r.position")
    suspend fun related(seedId: String): List<TrackEntity>

    @Query("SELECT fetchedAt FROM related_fetches WHERE seedId = :seedId")
    suspend fun fetchedAt(seedId: String): Long?

    @Upsert
    suspend fun upsertTracks(tracks: List<TrackEntity>)

    @Query("DELETE FROM related_tracks WHERE seedId = :seedId")
    suspend fun clearRelated(seedId: String)

    @Insert
    suspend fun insertRelated(rows: List<RelatedEntity>)

    @Upsert
    suspend fun upsertFetch(fetch: RelatedFetchEntity)

    /** Replaces the related songs of one seed in one step. */
    @Transaction
    suspend fun replaceRelated(seedId: String, tracks: List<TrackEntity>, at: Long) {
        upsertTracks(tracks)
        clearRelated(seedId)
        insertRelated(tracks.mapIndexed { i, t -> RelatedEntity(seedId, i, t.id) })
        upsertFetch(RelatedFetchEntity(seedId, at))
    }

    /** Drops seeds fetched before [before]; their tracks stay (other tables may use them). */
    @Query("DELETE FROM related_tracks WHERE seedId IN (SELECT seedId FROM related_fetches WHERE fetchedAt < :before)")
    suspend fun trimRelated(before: Long)

    @Query("DELETE FROM related_fetches WHERE fetchedAt < :before")
    suspend fun trimFetches(before: Long)

    /** Drops lists not stored under [prefix] (older sources, e.g. watch-page "up next"). */
    @Query("DELETE FROM related_tracks WHERE seedId NOT LIKE :prefix || '%'")
    suspend fun dropOtherRelated(prefix: String)

    @Query("DELETE FROM related_fetches WHERE seedId NOT LIKE :prefix || '%'")
    suspend fun dropOtherFetches(prefix: String)

    /** Forgets songs nothing points at any more: not liked, in a playlist, history, queue or a related list. */
    @Query(
        "DELETE FROM tracks WHERE id NOT IN (SELECT trackId FROM liked_tracks UNION SELECT trackId FROM playlist_tracks " +
            "UNION SELECT trackId FROM play_history UNION SELECT trackId FROM saved_queue UNION SELECT trackId FROM related_tracks)",
    )
    suspend fun dropUnusedTracks()

    /** Fires when any related list changes. */
    @Query("SELECT COUNT(*) FROM related_fetches")
    fun fetchCount(): Flow<Int>
}

@Dao
interface MusicCheckDao {
    @Query("SELECT trackId FROM music_check WHERE music = 0")
    fun notMusic(): Flow<List<String>>

    @Query("DELETE FROM music_check WHERE music = 0")
    suspend fun clearNotMusic()

    @Query("SELECT trackId FROM music_check WHERE trackId IN (:ids)")
    suspend fun checked(ids: List<String>): List<String>

    @Upsert
    suspend fun put(rows: List<MusicCheckEntity>)
}

@Dao
interface LyricsDao {
    @Query("SELECT * FROM lyrics WHERE trackId = :trackId")
    suspend fun get(trackId: String): LyricsEntity?

    @Upsert
    suspend fun put(entity: LyricsEntity)

    /** Keeps only the [keep] most recently fetched lyrics. */
    @Query("DELETE FROM lyrics WHERE trackId NOT IN (SELECT trackId FROM lyrics ORDER BY fetchedAt DESC LIMIT :keep)")
    suspend fun trim(keep: Int)

    @Query("SELECT * FROM lyrics_choices WHERE trackId = :trackId")
    suspend fun choice(trackId: String): LyricsChoiceEntity?

    @Upsert
    suspend fun putChoice(entity: LyricsChoiceEntity)
}

@Dao
interface SoundPrintDao {
    @Query("SELECT * FROM sound_prints WHERE trackId = :trackId")
    suspend fun get(trackId: String): SoundPrintEntity?

    @Upsert
    suspend fun put(entity: SoundPrintEntity)

    /** The song is played again: its row stays longer. */
    @Query("UPDATE sound_prints SET updatedAt = :now WHERE trackId = :trackId")
    suspend fun touch(trackId: String, now: Long)

    /** Keeps the [keep] songs heard last. */
    @Query("DELETE FROM sound_prints WHERE trackId NOT IN (SELECT trackId FROM sound_prints ORDER BY updatedAt DESC LIMIT :keep)")
    suspend fun trim(keep: Int)

    @Query("DELETE FROM sound_prints")
    suspend fun clear()
}

@Dao
interface NotSuggestedDao {
    /** Newest first. */
    @Query("SELECT * FROM not_suggested ORDER BY addedAt DESC, `key`")
    fun all(): Flow<List<NotSuggestedEntity>>

    @Query("SELECT * FROM not_suggested ORDER BY addedAt")
    suspend fun list(): List<NotSuggestedEntity>

    /** What is there already stays as it is, and counts as -1. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun put(rows: List<NotSuggestedEntity>): List<Long>

    @Query("DELETE FROM not_suggested WHERE kind = :kind AND `key` = :key")
    suspend fun remove(kind: String, key: String)
}

/** Reading everything for "Cadangkan data" and merging for "Pulihkan data". */
@Dao
interface BackupDao {
    @Query(
        "SELECT * FROM tracks WHERE id IN (SELECT trackId FROM liked_tracks UNION " +
            "SELECT trackId FROM playlist_tracks UNION SELECT trackId FROM play_history)",
    )
    suspend fun referencedTracks(): List<TrackEntity>

    @Query("SELECT * FROM liked_tracks ORDER BY likedAt")
    suspend fun allLiked(): List<LikedEntity>

    @Query("SELECT * FROM playlists ORDER BY createdAt")
    suspend fun allPlaylists(): List<PlaylistEntity>

    @Query("SELECT * FROM playlist_tracks ORDER BY playlistId, position")
    suspend fun allPlaylistTracks(): List<PlaylistTrackEntity>

    @Query("SELECT * FROM play_history ORDER BY playedAt")
    suspend fun allHistory(): List<PlayHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTracksIfAbsent(tracks: List<TrackEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLikedIfAbsent(liked: LikedEntity): Long

    @Query("SELECT * FROM playlists WHERE name = :name ORDER BY createdAt LIMIT 1")
    suspend fun playlistByName(name: String): PlaylistEntity?

    @Insert
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun maxPosition(playlistId: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPlaylistTrack(item: PlaylistTrackEntity): Long

    @Query("SELECT * FROM play_history WHERE trackId = :trackId")
    suspend fun historyEntry(trackId: String): PlayHistoryEntity?

    @Upsert
    suspend fun upsertHistory(entry: PlayHistoryEntity)
}

