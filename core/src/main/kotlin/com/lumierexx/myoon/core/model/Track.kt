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
}

data class Track(
    val id: TrackId,
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long? = null,
    val artworkUrl: String? = null,
)
