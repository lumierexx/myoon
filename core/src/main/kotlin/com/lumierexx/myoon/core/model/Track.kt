// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.model

/**
 * Stable, provider-scoped identifier of a track. The queue only ever stores
 * these IDs; playable URLs are resolved at play time.
 */
@JvmInline
value class TrackId(val value: String) {
    init {
        require(value.isNotBlank()) { "TrackId must not be blank" }
    }

    override fun toString(): String = value

    /** A file on this device ("local:<MediaStore id>"): never sent to a catalog. */
    val isLocal: Boolean get() = value.startsWith(LOCAL_PREFIX)

    companion object {
        const val LOCAL_PREFIX = "local:"
    }
}

data class Track(
    val id: TrackId,
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long? = null,
    val artworkUrl: String? = null,
    /** What the catalog says this item is, when it says; null when unknown (e.g. read from storage). */
    val kind: TrackKind? = null,
)

/** Kind of a catalog item, as far as the catalog tells. */
enum class TrackKind { Song, MusicVideo, Video, Short, Live }
