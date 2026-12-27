// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.lumierexx.myoon.core.model.Covers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** [com.lumierexx.myoon.data.OnlineSignal.count]; never changes in previews. */
val LocalOnline = staticCompositionLocalOf<StateFlow<Int>> { MutableStateFlow(0) }

/**
 * Which address of a cover to load now. A failed one is followed by the next of
 * [Covers.candidates]; when all failed they are tried again once after a short while, and
 * then each time a connection comes back.
 */
@Stable
class CoverSource(private val candidates: List<String>) {
    private var index by mutableIntStateOf(0)

    /** Changes with every new round, so the same address is really requested again. */
    var round by mutableIntStateOf(0)
        private set
    var failed by mutableStateOf(false)
        private set
    val url: String? get() = candidates.getOrNull(index)

    /** There is none, or none that can be had for now. */
    val missing: Boolean get() = failed || candidates.isEmpty()

    /** A file on the device answers at once: only worth asking again after a signal. */
    val remote: Boolean = candidates.any { it.startsWith("http") }

    fun onError() {
        if (index < candidates.lastIndex) index++ else failed = true
    }

    fun again() {
        index = 0
        round++
        failed = false
    }
}

@Composable
fun rememberCoverSource(url: String?, px: Int = Covers.DEFAULT_PX): CoverSource {
    val source = remember(url, px) { CoverSource(Covers.candidates(url, px)) }
    val online = LocalOnline.current
    // Runs only while a cover is missing.
    if (source.failed) {
        LaunchedEffect(source, online) {
            awaitCoverRetry(online, if (source.remote) source.round else 1)
            source.again()
        }
    }
    return source
}

/** Waits until a failed cover is worth asking for again: [round] 0 soon, later rounds only after the next signal. */
suspend fun awaitCoverRetry(online: StateFlow<Int>, round: Int) {
    if (round == 0) withTimeoutOrNull(FIRST_RETRY_MS) { online.drop(1).first() } else online.drop(1).first()
}

private const val FIRST_RETRY_MS = 8_000L
