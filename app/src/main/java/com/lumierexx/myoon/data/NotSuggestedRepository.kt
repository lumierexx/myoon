// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import com.lumierexx.myoon.core.discover.NotSuggested
import com.lumierexx.myoon.core.discover.Unwanted
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.data.db.Limits
import com.lumierexx.myoon.data.db.NotSuggestedDao
import com.lumierexx.myoon.data.db.NotSuggestedEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** "Jangan sarankan lagi": kept on this phone until it is taken back in Profil. */
class NotSuggestedRepository(private val dao: NotSuggestedDao, private val now: () -> Long = System::currentTimeMillis) {
    /** Newest first. */
    val entries: Flow<List<Unwanted>> = dao.all().map { it.map(NotSuggestedEntity::toUnwanted) }

    val rules: Flow<NotSuggested> = entries.map(::NotSuggested)

    suspend fun add(entry: Unwanted) {
        dao.put(listOf(entry.toEntity(now())))
    }

    suspend fun remove(entry: Unwanted) = entry.toEntity(0).let { dao.remove(it.kind, it.key) }
}

internal fun NotSuggestedEntity.toUnwanted(): Unwanted =
    if (kind == NotSuggestedEntity.SONG) Unwanted.Song(Track(TrackId(key), title.orEmpty(), artist)) else Unwanted.Artist(artist)

internal fun Unwanted.toEntity(addedAt: Long): NotSuggestedEntity = when (this) {
    is Unwanted.Song -> NotSuggestedEntity(NotSuggestedEntity.SONG, track.id.value, track.title.take(Limits.TEXT), track.artist.take(Limits.TEXT), addedAt)
    is Unwanted.Artist -> name.take(Limits.TEXT).let { NotSuggestedEntity(NotSuggestedEntity.ARTIST, NotSuggested.key(it), null, it, addedAt) }
}
