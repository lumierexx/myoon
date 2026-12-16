// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId

/**
 * Queue items carry only a track ID: `myoon://track/<id>`. The real stream
 * URL is looked up by [TrackDataSource] when the item is opened.
 */
object TrackUris {
    const val SCHEME = "myoon"
    private const val HOST = "track"

    fun of(id: TrackId): Uri = Uri.Builder().scheme(SCHEME).authority(HOST).appendPath(id.value).build()

    fun trackIdOf(uri: Uri): TrackId? =
        if (uri.scheme == SCHEME && uri.authority == HOST) uri.lastPathSegment?.let(::TrackId) else null
}

fun Track.toMediaItem(): MediaItem =
    MediaItem.Builder()
        .setMediaId(id.value)
        .setUri(TrackUris.of(id))
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setDurationMs(durationMs)
                .setArtworkUri(artworkUrl?.let(Uri::parse))
                .setIsPlayable(true)
                .setIsBrowsable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                .build(),
        )
        .build()
