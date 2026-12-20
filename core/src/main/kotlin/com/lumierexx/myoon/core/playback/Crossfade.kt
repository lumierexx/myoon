// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.playback

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Smooth transition between songs: the last [DURATION_MS] of a song fade out while the
 * next one fades in. On for Auto-DJ and ordinary queues; for a playlist (or liked songs)
 * only when the listener turned that on too.
 */
object Crossfade {
    const val DURATION_MS = 4_000L

    /** Songs shorter than this play whole, without a fade. */
    const val MIN_TRACK_MS = 30_000L

    /** How long before the fade the outgoing song's ending starts loading. */
    const val PREPARE_LEAD_MS = 10_000L

    data class Conditions(
        val enabled: Boolean,
        val inCollections: Boolean,
        /** The queue was started from a playlist or the liked songs. */
        val collectionQueue: Boolean,
        val hasNext: Boolean,
        val repeatOne: Boolean,
        val durationMs: Long,
        /** Sleep timer "end of song": that song must end, not blend. */
        val stopAtEnd: Boolean,
    )

    fun applies(c: Conditions): Boolean = whyNot(c) == null

    /** Why this song ends without a fade, for the log; null when it fades. */
    fun whyNot(c: Conditions): String? = when {
        !c.enabled -> "switched off in Profil"
        c.collectionQueue && !c.inCollections -> "playlist queue"
        !c.hasNext -> "no next song"
        c.repeatOne -> "repeat one"
        c.stopAtEnd -> "sleep timer at end of song"
        c.durationMs < MIN_TRACK_MS -> "song shorter than ${MIN_TRACK_MS / 1000} s"
        else -> null
    }

    /** Song position where the fade starts. */
    fun startAt(durationMs: Long): Long = (durationMs - DURATION_MS).coerceAtLeast(0)

    /** Song position where the ending starts loading in the second player. */
    fun prepareAt(durationMs: Long): Long = (startAt(durationMs) - PREPARE_LEAD_MS).coerceAtLeast(0)

    /** Equal-power gains (outgoing, incoming) at [t] (0..1) of the fade: loudness stays even. */
    fun gains(t: Float): Pair<Float, Float> {
        val x = t.coerceIn(0f, 1f) * (PI / 2)
        return cos(x).toFloat() to sin(x).toFloat()
    }
}
