// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId

/**
 * Track metadata as last seen from the catalog. Everything else refers to a
 * track by ID only; this table lets lists render without a network call.
 */
@Entity(tableName = "tracks")
data class TrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val album: String?,
    val durationMs: Long?,
    val artworkUrl: String?,
) {
    fun toTrack() = Track(TrackId(id), title, artist, album, durationMs, artworkUrl)
}

/** Within [Limits], wherever the song comes from: a row too long to read would make every list with it unreadable. */
fun Track.toEntity() = TrackEntity(
    id.value, title.take(Limits.TEXT), artist.take(Limits.TEXT), album?.take(Limits.TEXT),
    durationMs?.takeIf { it in 1..Limits.DURATION_MS }, artworkUrl?.takeIf { it.length <= Limits.URL },
)

@Entity(tableName = "liked_tracks", indices = [Index("likedAt")])
data class LikedEntity(
    @PrimaryKey val trackId: String,
    val likedAt: Long,
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
    /** Last time the playlist was played from Koleksi; null if never. */
    val playedAt: Long? = null,
)

/** A song in a local playlist. A song appears at most once per playlist. */
@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "trackId"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["playlistId", "position"])],
)
data class PlaylistTrackEntity(
    val playlistId: Long,
    val trackId: String,
    val position: Int,
)

/** Play history: one row per song, the latest play wins. */
@Entity(tableName = "play_history", indices = [Index("playedAt")])
data class PlayHistoryEntity(
    @PrimaryKey val trackId: String,
    val playedAt: Long,
    val playCount: Int,
)

/**
 * Related songs per seed song, as YouTube Music listed them (cache for Beranda and
 * Auto-DJ). Added in schema 2.
 */
@Entity(tableName = "related_tracks", primaryKeys = ["seedId", "position"], indices = [Index("trackId")])
data class RelatedEntity(
    val seedId: String,
    val position: Int,
    val trackId: String,
)

/** When the related songs of a seed were last fetched. Added in schema 2. */
@Entity(tableName = "related_fetches")
data class RelatedFetchEntity(
    @PrimaryKey val seedId: String,
    val fetchedAt: Long,
)

/**
 * Lyrics per song from LRCLIB: [kind] is synced, plain or none (no lyrics, an
 * instrumental, or a doubtful match). Synced lyrics are stored as LRC. Added in schema 3.
 */
@Entity(tableName = "lyrics")
data class LyricsEntity(
    @PrimaryKey val trackId: String,
    val kind: String,
    val body: String,
    val fetchedAt: Long,
)

/**
 * Lyrics the listener chose for a song, or moved ([shiftMs]) until they fit what is heard. Not a cache like
 * [LyricsEntity]: nothing found later takes their place, and they are never dropped. Added in schema 7.
 */
@Entity(tableName = "lyrics_choices")
data class LyricsChoiceEntity(
    @PrimaryKey val trackId: String,
    /** As in [LyricsEntity], or "file" for the song's own .lrc file. */
    val kind: String,
    val body: String,
    val shiftMs: Long,
    val setAt: Long,
)

/** Whether a song is music (its catalog category), checked once per song. History keeps every item. */
@Entity(tableName = "music_check")
data class MusicCheckEntity(
    @PrimaryKey val trackId: String,
    val music: Boolean,
    val checkedAt: Long,
)

/**
 * How loud a song is over time (core `SoundPrint`), noted down on this phone while it played.
 * Only for drawing the seek bar: losing a row costs nothing. Added in schema 5.
 */
@Entity(tableName = "sound_prints")
class SoundPrintEntity(
    @PrimaryKey val trackId: String,
    val levels: ByteArray,
    val updatedAt: Long,
)

/**
 * "Jangan sarankan lagi": a song or an artist that Beranda and Auto-DJ leave out. Kept with its name, so it can
 * be shown and matched without the catalog. Added in schema 6.
 */
@Entity(tableName = "not_suggested", primaryKeys = ["kind", "key"])
data class NotSuggestedEntity(
    /** [SONG] or [ARTIST]. */
    val kind: String,
    /** The song's ID, or the artist's name in the form names are compared in. */
    val key: String,
    /** The song's title; null for an artist. */
    val title: String?,
    val artist: String,
    val addedAt: Long,
) {
    companion object {
        const val SONG = "song"
        const val ARTIST = "artist"
    }
}

/** Recent searches. [key] is the lower-cased query, so "Tulus" and "tulus" are one entry. */
@Entity(tableName = "search_history", indices = [Index("searchedAt")])
data class SearchEntity(
    @PrimaryKey val key: String,
    val query: String,
    val searchedAt: Long,
)

/** Small key-value settings ("Mode ringan", saved queue position). */
@Entity(tableName = "settings")
data class SettingEntity(
    @PrimaryKey val key: String,
    val value: String,
)

/** The last queue, restored paused after the app was closed. */
@Entity(tableName = "saved_queue")
data class QueueItemEntity(
    @PrimaryKey val position: Int,
    val trackId: String,
)

/** A playlist row for Koleksi. */
data class PlaylistSummary(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val playedAt: Long?,
    val trackCount: Int,
    val totalMs: Long?,
)

/** Artwork of the first songs of a playlist (cover mosaic). */
data class PlaylistArtwork(
    val playlistId: Long,
    val artworkUrl: String?,
)

/** A history row with its track. */
data class PlayedRow(
    @androidx.room.Embedded val track: TrackEntity,
    val playCount: Int,
    val playedAt: Long,
)
