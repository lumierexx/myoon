// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import androidx.media3.common.Player
import androidx.room.withTransaction
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.data.db.MyoonDatabase
import com.lumierexx.myoon.data.db.QueueItemEntity
import com.lumierexx.myoon.data.db.SettingEntity
import com.lumierexx.myoon.data.db.toEntity

/** The queue as it was when the app was closed. [ended]: it had played to its end, and goes on from the beginning of its song. */
data class SavedQueue(val tracks: List<Track>, val index: Int, val positionMs: Long, val ended: Boolean = false)

/** "Acak" and "Ulangi", the latter as the player counts it. */
data class PlayModes(val shuffle: Boolean = false, @param:Player.RepeatMode val repeat: Int = Player.REPEAT_MODE_OFF)

/** Keeps the last queue (IDs plus metadata), the playback position and the [PlayModes]. */
class QueueStore(private val db: MyoonDatabase) {
    private val queue = db.queue()
    private val prefs = db.prefs()

    suspend fun save(tracks: List<Track>, index: Int, positionMs: Long, ended: Boolean = false) = db.withTransaction {
        db.library().upsertTracks(tracks.distinctBy { it.id }.map { it.toEntity() })
        queue.clear()
        queue.insert(tracks.mapIndexed { i, t -> QueueItemEntity(i, t.id.value) })
        savePosition(index, positionMs, ended)
    }

    suspend fun savePosition(index: Int, positionMs: Long, ended: Boolean = false) = db.withTransaction {
        prefs.putSetting(SettingEntity(KEY_INDEX, index.toString()))
        prefs.putSetting(SettingEntity(KEY_POSITION, positionMs.coerceAtLeast(0).toString()))
        prefs.putSetting(SettingEntity(KEY_ENDED, if (ended) "1" else "0"))
    }

    /**
     * Null when nothing was saved. The index is clamped to the restored list. Up to 1.2.1 the end of the last song was
     * stored like any other position, and playing on from there ends at once. Since then it is stored as the end.
     */
    suspend fun load(): SavedQueue? {
        val tracks = queue.queueTracks().map { it.toTrack() }
        if (tracks.isEmpty()) return null
        val index = prefs.settingNow(KEY_INDEX)?.toIntOrNull()?.coerceIn(tracks.indices) ?: 0
        val position = prefs.settingNow(KEY_POSITION)?.toLongOrNull()?.coerceAtLeast(0) ?: 0L
        val length = tracks[index].durationMs
        val ended = when (val stored = prefs.settingNow(KEY_ENDED)) {
            null -> index == tracks.lastIndex && length != null && position >= maxOf(length - LAST_MOMENT_MS, length / 2)
            else -> stored == "1"
        }
        return SavedQueue(tracks, index, if (ended) 0L else position, ended)
    }

    suspend fun saveShuffle(on: Boolean) = prefs.putSetting(SettingEntity(KEY_SHUFFLE, if (on) "1" else "0"))

    suspend fun saveRepeat(@Player.RepeatMode mode: Int) = prefs.putSetting(SettingEntity(KEY_REPEAT, mode.toString()))

    suspend fun modes(): PlayModes {
        val repeat = prefs.settingNow(KEY_REPEAT)?.toIntOrNull()?.takeIf { it == Player.REPEAT_MODE_ONE || it == Player.REPEAT_MODE_ALL }
        return PlayModes(prefs.settingNow(KEY_SHUFFLE) == "1", repeat ?: Player.REPEAT_MODE_OFF)
    }

    private companion object {
        const val KEY_INDEX = "queue.index"
        const val KEY_POSITION = "queue.position_ms"
        const val KEY_ENDED = "queue.ended"
        const val KEY_SHUFFLE = "queue.shuffle"
        const val KEY_REPEAT = "queue.repeat"

        /** Catalog lengths are whole seconds, so the end of a song may lie this much before its length. */
        const val LAST_MOMENT_MS = 1_000L
    }
}
