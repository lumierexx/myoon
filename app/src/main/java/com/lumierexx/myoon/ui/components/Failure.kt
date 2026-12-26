// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import com.lumierexx.myoon.R
import com.lumierexx.myoon.core.provider.StreamResolveException.Reason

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

