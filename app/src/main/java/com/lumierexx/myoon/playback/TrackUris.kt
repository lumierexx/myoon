// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.data.device.DeviceMusic

/**
 * Queue items carry only a track ID: `myoon://track/<id>`. The real stream
 * URL is looked up by [TrackDataSource] when the item is opened.
 */
object TrackUris {
    const val SCHEME = "myoon"
    private const val HOST = "track"

    fun of(id: TrackId): Uri = Uri.Builder().scheme(SCHEME).authority(HOST).appendPath(id.value).build()

    /** Where a queue item plays from: device songs straight from MediaStore, catalog songs resolved at play time. */
    fun playUri(id: TrackId): Uri = DeviceMusic.contentUri(id) ?: of(id)

    fun trackIdOf(uri: Uri): TrackId? =
        if (uri.scheme == SCHEME && uri.authority == HOST) uri.lastPathSegment?.let(::TrackId) else null
}

fun Track.toMediaItem(): MediaItem =
    MediaItem.Builder()
        .setMediaId(id.value)
        .setUri(TrackUris.playUri(id))
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setDurationMs(durationMs)
                .setArtworkUri((artworkUrl ?: fallbackCover(id))?.let(Uri::parse))
                .setIsPlayable(true)
                .setIsBrowsable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                .build(),
        )
        .build()

/** Back from a queue item to the catalog model (for history and the saved queue). */
fun MediaItem.toTrack(): Track {
    val meta = mediaMetadata
    return Track(
        id = TrackId(mediaId),
        title = meta.title?.toString() ?: mediaId,
        artist = meta.artist?.toString().orEmpty(),
        album = meta.albumTitle?.toString(),
        durationMs = meta.durationMs,
        artworkUrl = meta.artworkUri?.toString(),
    )
}

/** A catalog song without a cover URL still has the video's own thumbnail. */
private fun fallbackCover(id: TrackId): String? =
    if (id.isLocal || id.value.startsWith("uji-")) null else "https://i.ytimg.com/vi/${id.value}/hqdefault.jpg"
