// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioManager
import android.media.audiofx.Equalizer
import android.util.Log
import androidx.room.withTransaction
import com.lumierexx.myoon.data.db.MyoonDatabase
import com.lumierexx.myoon.data.db.SearchEntity
import com.lumierexx.myoon.data.db.SettingEntity
import com.lumierexx.myoon.kind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import com.lumierexx.myoon.core.playback.Eq
import com.lumierexx.myoon.core.playback.EqCurve
import com.lumierexx.myoon.core.playback.EqPreset
import com.lumierexx.myoon.core.playback.EqSettings
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/** How Pemutar is arranged: "Busur" or "Sorot". [key] is what is stored, and stays when a name changes. */
enum class PlayerLook(val key: String) {
    Arc("arc"),
    Stage("stage");

    companion object {
        /** Busur unless something else was chosen, also for a word this version does not know. */
        fun of(key: String?): PlayerLook = entries.firstOrNull { it.key == key } ?: Arc
    }
}

data class DeviceEqBands(val centersHz: List<Float>, val range: IntRange)

/**
 * "Mode ringan" and recent searches, stored in the Room database. Values
 * from before stage 4 (SharedPreferences "myoon_prefs") are moved over once
 * by [migrateLegacy] and only then removed from the old file.
 */
class LocalPrefs(
    private val db: MyoonDatabase,
    private val scope: CoroutineScope,
    private val legacy: SharedPreferences? = null,
    private val readEqBands: () -> DeviceEqBands? = { null },
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val dao = db.prefs()

    val lightMode: StateFlow<Boolean> = dao.setting(KEY_LIGHT_MODE)
        .map { it == "1" }
        .stateIn(scope, SharingStarted.Eagerly, legacy?.getBoolean(LEGACY_LIGHT_MODE, false) ?: false)

    /** Chosen in Pemutar under ⋮. */
    val playerLook: StateFlow<PlayerLook> = dao.setting(KEY_PLAYER_LOOK)
        .map { PlayerLook.of(it) }
        .stateIn(scope, SharingStarted.Eagerly, PlayerLook.Arc)

    /** Crossfade between songs (Auto-DJ and queues); on unless turned off in Profil. */
    val crossfade: StateFlow<Boolean> = dao.setting(KEY_CROSSFADE)
        .map { it != "0" }
        .stateIn(scope, SharingStarted.Eagerly, true)

    /** Crossfade also inside playlists and liked songs; off unless turned on. */
    val crossfadeCollections: StateFlow<Boolean> = dao.setting(KEY_CROSSFADE_COLLECTIONS)
        .map { it == "1" }
        .stateIn(scope, SharingStarted.Eagerly, false)

    /** Volume normalization (main player and the crossfade's ending); on unless turned off. */
    val normalize: StateFlow<Boolean> = dao.setting(KEY_NORMALIZE)
        .map { it != "0" }
        .stateIn(scope, SharingStarted.Eagerly, true)

    /** "Hemat data": the lighter version of songs while on mobile data; off unless turned on. */
    val dataSaver: StateFlow<Boolean> = dao.setting(KEY_DATA_SAVER)
        .map { it == "1" }
        .stateIn(scope, SharingStarted.Eagerly, false)

    /** "Kabar versi baru" ([VersionNews]); on unless turned off. */
    val versionNews: StateFlow<Boolean> = dao.setting(KEY_VERSION_NEWS)
        .map { it != "0" }
        .stateIn(scope, SharingStarted.Eagerly, true)

    /** What is stored, also in the first moment after the start. */
    suspend fun versionNewsNow(): Boolean = dao.settingNow(KEY_VERSION_NEWS) != "0"

    /** Equalizer (Profil and Pemutar ⋮ → Equalizer); off unless turned on. */
    val eq: StateFlow<EqSettings> = combine(
        dao.setting(KEY_EQ_ON), dao.setting(KEY_EQ_PRESET), dao.setting(KEY_EQ_CURVE), dao.setting(KEY_EQ_BASS),
    ) { on, preset, custom, bass ->
        EqSettings(on == "1", EqPreset.of(preset), custom?.let(::decodeCurve).orEmpty(), bass?.toIntOrNull()?.coerceIn(0, 1000) ?: 0)
    }.stateIn(scope, SharingStarted.Eagerly, EqSettings())

    /** The audio permission of "Di perangkat" was asked once already (it is never asked on its own again). */
    val deviceAsked: StateFlow<Boolean> = dao.setting(KEY_DEVICE_ASKED)
        .map { it == "1" }
        .stateIn(scope, SharingStarted.Eagerly, false)

    /** A song was moved in the queue once: how to do that needs no telling anymore. */
    val queueMoved: StateFlow<Boolean> = dao.setting(KEY_QUEUE_MOVED)
        .map { it == "1" }
        .stateIn(scope, SharingStarted.Eagerly, true)

    /** The current queue was started from a playlist or the liked songs (kept for a restored queue). */
    val queueFromCollection: StateFlow<Boolean> = dao.setting(KEY_QUEUE_COLLECTION)
        .map { it == "1" }
        .stateIn(scope, SharingStarted.Eagerly, false)

    val searchHistory: StateFlow<List<String>> = dao.searches(MAX_HISTORY)
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** Writes run one by one in call order (a later search must stay newer). */
    private val writes = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    init {
        scope.launch {
            for (write in writes) runCatching { write() }.onFailure { Log.w(TAG, "prefs write failed: ${it.kind()}") }
        }
        if (legacy != null) write { migrateLegacy() }
        write { migrateEqCurve() }
    }

    private fun write(block: suspend () -> Unit) {
        writes.trySend(block)
    }

    fun setLightMode(on: Boolean) = write { dao.putSetting(SettingEntity(KEY_LIGHT_MODE, if (on) "1" else "0")) }

    fun setPlayerLook(look: PlayerLook) = write { dao.putSetting(SettingEntity(KEY_PLAYER_LOOK, look.key)) }

    fun setCrossfade(on: Boolean) = write { dao.putSetting(SettingEntity(KEY_CROSSFADE, if (on) "1" else "0")) }

    fun setCrossfadeCollections(on: Boolean) = write { dao.putSetting(SettingEntity(KEY_CROSSFADE_COLLECTIONS, if (on) "1" else "0")) }

    fun setNormalize(on: Boolean) = write { dao.putSetting(SettingEntity(KEY_NORMALIZE, if (on) "1" else "0")) }

    fun setDataSaver(on: Boolean) = write { dao.putSetting(SettingEntity(KEY_DATA_SAVER, if (on) "1" else "0")) }

    fun setVersionNews(on: Boolean) = write { dao.putSetting(SettingEntity(KEY_VERSION_NEWS, if (on) "1" else "0")) }

    fun setEqEnabled(on: Boolean) = write { dao.putSetting(SettingEntity(KEY_EQ_ON, if (on) "1" else "0")) }

    fun selectEqPreset(preset: EqPreset) = write {
        db.withTransaction {
            dao.putSetting(SettingEntity(KEY_EQ_ON, "1"))
            dao.putSetting(SettingEntity(KEY_EQ_PRESET, preset.key))
        }
    }

    fun restoreEqCurve(previous: EqSettings) = write {
        db.withTransaction {
            dao.putSetting(SettingEntity(KEY_EQ_CURVE, Eq.encode(curvePoints(previous.custom))))
            dao.putSetting(SettingEntity(KEY_EQ_PRESET, previous.preset.key))
        }
    }

    /** Saves the custom band levels and selects the custom preset. */
    fun setEqCustom(levels: List<Int>) = write {
        db.withTransaction {
            dao.putSetting(SettingEntity(KEY_EQ_CURVE, Eq.encode(curvePoints(levels))))
            dao.putSetting(SettingEntity(KEY_EQ_PRESET, EqPreset.Custom.key))
        }
    }

    private suspend fun migrateEqCurve() {
        if (dao.settingNow(KEY_EQ_CURVE) != null) return
        val stored = dao.settingNow(KEY_EQ_CUSTOM)?.takeIf(String::isNotBlank) ?: return
        val levels = stored.split(',').map { it.trim().toIntOrNull() ?: 0 }
        val bands = withContext(Dispatchers.IO) { readEqBands() } ?: FALLBACK_BANDS.takeIf { levels.size == it.centersHz.size } ?: return
        val curve = EqCurve.fromDeviceBands(levels, bands.centersHz, bands.range)
        db.withTransaction {
            if (dao.settingNow(KEY_EQ_CURVE) == null) dao.putSetting(SettingEntity(KEY_EQ_CURVE, Eq.encode(curve)))
        }
    }

    fun setEqBass(strength: Int) = write { dao.putSetting(SettingEntity(KEY_EQ_BASS, strength.coerceIn(0, 1000).toString())) }

    fun setDeviceAsked() = write { dao.putSetting(SettingEntity(KEY_DEVICE_ASKED, "1")) }

    fun setQueueMoved() = write { dao.putSetting(SettingEntity(KEY_QUEUE_MOVED, "1")) }

    fun setQueueFromCollection(on: Boolean) = write { dao.putSetting(SettingEntity(KEY_QUEUE_COLLECTION, if (on) "1" else "0")) }

    /** Most recent first, case-insensitive de-duplication, at most [MAX_HISTORY]. */
    fun addSearch(query: String) {
        val q = query.trim().replace('\n', ' ')
        if (q.isEmpty()) return
        val at = now()
        write { insertSearch(q, at) }
    }

    fun removeSearch(query: String) = write { dao.deleteSearch(keyOf(query)) }

    fun clearSearches() = write { dao.clearSearches() }

    private suspend fun insertSearch(query: String, at: Long) = db.withTransaction {
        dao.upsertSearch(SearchEntity(keyOf(query), query, at))
        dao.trimSearches(MAX_HISTORY)
    }

    /**
     * Copies the stage-3 SharedPreferences into the database, then clears
     * them. Safe to run again: if the process dies in between, the copy
     * repeats with the same keys and no entry is lost or doubled.
     */
    suspend fun migrateLegacy() {
        val old = legacy ?: return
        if (!old.contains(LEGACY_LIGHT_MODE) && !old.contains(LEGACY_HISTORY)) return
        val history = old.getString(LEGACY_HISTORY, null)?.split('\n')?.filter { it.isNotBlank() }.orEmpty()
        val base = now()
        db.withTransaction {
            if (old.contains(LEGACY_LIGHT_MODE) && dao.settingNow(KEY_LIGHT_MODE) == null) {
                dao.putSetting(SettingEntity(KEY_LIGHT_MODE, if (old.getBoolean(LEGACY_LIGHT_MODE, false)) "1" else "0"))
            }
            // Old list is newest first; keep that order with descending timestamps.
            history.take(MAX_HISTORY).forEachIndexed { i, q ->
                // Insert-if-absent: a search made after an interrupted migration stays newer.
                dao.insertSearchIfAbsent(SearchEntity(keyOf(q), q.trim(), base - MIGRATION_OFFSET_MS - i))
            }
            dao.trimSearches(MAX_HISTORY)
        }
        old.edit().remove(LEGACY_LIGHT_MODE).remove(LEGACY_HISTORY).commit()
    }

    companion object {
        const val MAX_HISTORY = 20
        private const val TAG = "MyoonPrefs"
        const val LEGACY_FILE = "myoon_prefs"
        private const val LEGACY_LIGHT_MODE = "light_mode"
        private const val LEGACY_HISTORY = "search_history"
        private const val KEY_LIGHT_MODE = "light_mode"
        private const val KEY_PLAYER_LOOK = "player_look"
        private const val KEY_CROSSFADE = "crossfade"
        private const val KEY_CROSSFADE_COLLECTIONS = "crossfade_collections"
        private const val KEY_QUEUE_COLLECTION = "queue_collection"
        private const val KEY_NORMALIZE = "normalize"
        private const val KEY_DATA_SAVER = "data_saver"
        private const val KEY_VERSION_NEWS = "version_news"
        private const val KEY_EQ_ON = "eq_on"
        private const val KEY_DEVICE_ASKED = "device_asked"
        private const val KEY_QUEUE_MOVED = "queue_moved"
        private const val KEY_EQ_PRESET = "eq_preset"
        private const val KEY_EQ_CUSTOM = "eq_custom"
        private const val KEY_EQ_CURVE = "eq_curve"
        private const val KEY_EQ_BASS = "eq_bass"
        private const val MIGRATION_OFFSET_MS = 1_000L
        private val FALLBACK_BANDS = DeviceEqBands(listOf(60f, 230f, 910f, 3_600f, 14_000f), -1500..1500)

        private fun curvePoints(values: List<Int>) = List(EqCurve.CENTERS_HZ.size) { index ->
            values.getOrElse(index) { 0 }.coerceIn(-EqCurve.LIMIT_MB, EqCurve.LIMIT_MB)
        }

        private fun decodeCurve(value: String) = curvePoints(
            value.split(',', limit = EqCurve.CENTERS_HZ.size + 1).map { it.trim().toIntOrNull() ?: 0 },
        )

        internal fun deviceEqBands(context: Context): DeviceEqBands? = runCatching {
            val session = context.getSystemService(AudioManager::class.java).generateAudioSessionId()
            val equalizer = Equalizer(0, session)
            try {
                val range = equalizer.bandLevelRange.let { it[0].toInt()..it[1].toInt() }
                val centers = (0 until equalizer.numberOfBands).map { equalizer.getCenterFreq(it.toShort()) / 1_000f }
                DeviceEqBands(centers, range).takeIf { centers.isNotEmpty() && !range.isEmpty() }
            } finally {
                equalizer.release()
            }
        }.getOrNull()

        fun legacyPrefs(context: Context): SharedPreferences =
            context.getSharedPreferences(LEGACY_FILE, Context.MODE_PRIVATE)

        private fun keyOf(query: String) = query.trim().lowercase(Locale.ROOT)
    }
}
