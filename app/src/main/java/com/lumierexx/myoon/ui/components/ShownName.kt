// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import android.util.LruCache
import com.lumierexx.myoon.core.discover.SongName
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.ui.player.QueueEntry

/** Names already worked out: lists ask again with every scroll. */
private val names = LruCache<String, SongName>(1_000)

/** Title and artist as they are shown; what is stored and looked up stays the catalog's own. */
fun shownName(title: String, artist: String): SongName {
    val key = "$title\n$artist"
    return names.get(key) ?: SongName.of(title, artist).also { names.put(key, it) }
}

val Track.shown: SongName get() = shownName(title, artist)
val QueueEntry.shown: SongName get() = shownName(title, artist)
