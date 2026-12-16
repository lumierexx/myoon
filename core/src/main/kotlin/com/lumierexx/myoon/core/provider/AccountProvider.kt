// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.provider

import kotlinx.coroutines.flow.StateFlow

/**
 * Optional account session. The app must stay fully usable while
 * [state] is [AccountState.SignedOut]; search and streaming never use it.
 */
interface AccountProvider {
    val state: StateFlow<AccountState>

    /** Wipes all session data (cookies, keys, web storage). */
    suspend fun signOut()
}

sealed interface AccountState {
    data object SignedOut : AccountState

    data class SignedIn(val displayName: String?) : AccountState
}
