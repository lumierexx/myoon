// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.model

/**
 * A playable stream location for one track. URLs from streaming services
 * expire, so [expiresAtMs] (epoch millis) bounds how long it may be reused.
 * A null value means the URL does not expire.
 * [loudnessDb] is the service's loudness of the song against its reference
 * (positive = louder), used for volume normalization; null when unknown.
 * [light] is the same song with fewer bytes ("Hemat data"), from the same
 * answer; null when there is no lighter one.
 */
data class ResolvedStream(
    val trackId: TrackId,
    val url: String,
    val expiresAtMs: Long?,
    val mimeType: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val loudnessDb: Float? = null,
    val light: ResolvedStream? = null,
)
