// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import android.content.Intent
import com.lumierexx.myoon.core.importing.MusicLink

/** What Myōon was opened for: a shortcut of its icon, its widget, or a link. */
sealed interface AppRequest {
    data object Player : AppRequest
    data object Resume : AppRequest
    data object Search : AppRequest
    data object Liked : AppRequest
    data object AutoDj : AppRequest
    data class Link(val link: MusicLink) : AppRequest

    /** A link or shared text without a song, album or playlist. */
    data object UnknownLink : AppRequest

    companion object {
        private const val PREFIX = "com.lumierexx.myoon.action."
        private val ACTIONS = mapOf(
            PREFIX + "PLAYER" to Player,
            PREFIX + "RESUME" to Resume,
            PREFIX + "SEARCH" to Search,
            PREFIX + "LIKED" to Liked,
            PREFIX + "AUTO_DJ" to AutoDj,
        )

        @OptIn(UnstableApi::class)
        fun intent(context: Context, request: AppRequest): Intent =
            Intent(context, MainActivity::class.java)
                .setAction(ACTIONS.entries.first { it.value == request }.key)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        /** Another app's intent goes through [OutsideIntent.cleaned] first. */
        fun from(intent: Intent?): AppRequest? {
            // Opened again from the recent apps: the old link was already handled.
            if (intent == null || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
            val text = when (intent.action) {
                Intent.ACTION_VIEW -> intent.dataString
                Intent.ACTION_SEND -> intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
                else -> return ACTIONS[intent.action]
            }
            return text?.take(MAX_TEXT)?.let(MusicLink::parse)?.let(::Link) ?: UnknownLink
        }

        private const val MAX_TEXT = 4_000
    }
}
