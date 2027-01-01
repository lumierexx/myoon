// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.nav

/** The app's pages in visual order, top first. Menus and dialogs handle Back themselves. */
internal enum class BackLayer {
    Equalizer, LyricsOrQueue, Player, About, SignIn, Browse, Recap, NotSuggested, Advanced, Profile, Playlist, Tab,
}

internal fun topBackLayer(open: Set<BackLayer>): BackLayer? = BackLayer.entries.firstOrNull(open::contains)
