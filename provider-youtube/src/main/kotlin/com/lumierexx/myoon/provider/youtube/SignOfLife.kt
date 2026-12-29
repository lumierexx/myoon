// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.provider.youtube

import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

/**
 * How long a connection may stay without a word. Some routers forget an encrypted one that nobody has used
 * for a minute, and tell neither side: what is asked on it gets no answer. On one Wi-Fi in December 2026 it
 * still worked after 60 seconds of silence, and no longer after 75.
 */
internal const val QUIET_MS = 45_000L

/** An open connection says every [everyMs] that it is still there. */
fun OkHttpClient.Builder.signOfLife(everyMs: Long = QUIET_MS): OkHttpClient.Builder = pingInterval(everyMs, TimeUnit.MILLISECONDS)
