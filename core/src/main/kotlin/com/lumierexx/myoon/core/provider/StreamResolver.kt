// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.provider

import com.lumierexx.myoon.core.model.ResolvedStream
import com.lumierexx.myoon.core.model.TrackId

/** Turns a track ID into a playable stream. Called right before playback. */
interface StreamResolver {
    /** @throws StreamResolveException when no stream can be produced. */
    suspend fun resolve(id: TrackId): ResolvedStream
}

/**
 * Why a stream could not be resolved. [Reason.LOGIN_REQUIRED],
 * [Reason.BOT_CHECK] and [Reason.REFUSED] (HTTP 403, no reason given) must be
 * shown to the user as-is: Myōon never tries to work around them.
 */
class StreamResolveException(
    val reason: Reason,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    enum class Reason { NOT_FOUND, UNAVAILABLE, LOGIN_REQUIRED, BOT_CHECK, REFUSED, NETWORK, UNKNOWN }
}
