// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.lumierexx.myoon.R
import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** How a provider failure is explained to the user. */
data class FailureText(val icon: ImageVector, @param:StringRes val title: Int, @param:StringRes val body: Int)

/**
 * One clear reason per failure. Login, bot checks and refusals are stated as they are;
 * Myōon never tries to get around them.
 */
fun failureText(reason: Reason, forSearch: Boolean): FailureText = when (reason) {
    Reason.NETWORK -> FailureText(
        Symbols.WifiOff,
        R.string.fail_network_title,
        if (forSearch) R.string.fail_network_search else R.string.fail_network_play,
    )
    Reason.BOT_CHECK -> FailureText(Symbols.VerifiedUser, R.string.fail_bot_title, R.string.fail_bot_body)
    Reason.REFUSED -> FailureText(Symbols.Block, R.string.fail_refused_title, R.string.fail_refused_body)
    Reason.LOGIN_REQUIRED -> FailureText(Symbols.Lock, R.string.fail_login_title, R.string.fail_login_body)
    Reason.UNAVAILABLE, Reason.NOT_FOUND -> FailureText(Symbols.Block, R.string.fail_unavailable_title, R.string.fail_unavailable_body)
    Reason.UNKNOWN -> FailureText(
        Symbols.Error,
        R.string.fail_unknown_title,
        if (forSearch) R.string.fail_unknown_search else R.string.fail_unknown_play,
    )
}

/** [com.lumierexx.myoon.data.OnlineSignal.connection]; never changes in previews. */
val LocalConnection = staticCompositionLocalOf<StateFlow<Int>> { MutableStateFlow(0) }

/**
 * On a page that could not load because of the internet connection, or was refused on it: [ask] runs once by
 * itself on another connection, like "Coba lagi". Not in the background, and not when it failed longer than
 * [withinMs] ago.
 */
@Composable
fun AskAgainOnNewConnection(withinMs: Long = Long.MAX_VALUE, ask: () -> Unit) {
    val connection = LocalConnection.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val current by rememberUpdatedState(ask)
    LaunchedEffect(connection, lifecycle) {
        val failedAt = SystemClock.elapsedRealtime()
        var last = connection.value
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            connection.collect {
                if (it != last && SystemClock.elapsedRealtime() - failedAt <= withinMs) current()
                last = it
            }
        }
    }
}

/** What another connection can change. A bot check or a login request is asked for again only by the person. */
val Reason.isOfConnection: Boolean get() = this == Reason.NETWORK || this == Reason.REFUSED
