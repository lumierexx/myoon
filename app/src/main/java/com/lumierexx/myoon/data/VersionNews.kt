// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import android.util.Log
import com.lumierexx.myoon.core.update.AppVersion
import com.lumierexx.myoon.data.db.PrefsDao
import com.lumierexx.myoon.data.db.SettingEntity
import com.lumierexx.myoon.kind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * "Kabar versi baru": whether a newer Myōon is out. Asked at most once a day, when the app is opened and the
 * setting is on. It only tells: nothing is downloaded or installed.
 */
class VersionNews(
    private val prefs: LocalPrefs,
    private val dao: PrefsDao,
    scope: CoroutineScope,
    installed: String,
    /** The tags of the versions that are out. */
    private val tags: suspend () -> List<String>,
    /** Whether there is internet, after waiting a moment for it. */
    private val online: suspend () -> Boolean,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val mine = AppVersion.of(installed)
    private val asking = Mutex()

    /** The newer version that is out; null when there is none, or when nobody wants to know. */
    val newer: StateFlow<AppVersion?> = combine(prefs.versionNews, dao.setting(KEY_NEWEST)) { on, newest ->
        // Looked at again: Myōon may have been updated since.
        if (on && mine != null) AppVersion.newest(listOfNotNull(newest), mine) else null
    }.stateIn(scope, SharingStarted.Eagerly, null)

    /** [newer] was not looked at yet. */
    val unseen: StateFlow<Boolean> = combine(newer, dao.setting(KEY_SEEN)) { version, seen -> version != null && version.toString() != seen }
        .stateIn(scope, SharingStarted.Eagerly, false)

    suspend fun markSeen() = quietly { newer.value?.let { put(KEY_SEEN, it.toString()) } }

    /** Asks, when it is time to. */
    suspend fun check() = quietly {
        asking.withLock {
            if (mine == null || !prefs.versionNewsNow()) return@withLock
            val time = now()
            val last = dao.settingNow(KEY_ASKED)?.toLongOrNull()
            // A clock that was set back does not silence it for years.
            if (last != null && time - last in 0 until DAY_MS) return@withLock
            if (last != null && !online()) return@withLock
            // Before the question: one that fails counts too.
            put(KEY_ASKED, time.toString())
            // The first time only starts the day. What was just installed is new, and there is time to turn this off.
            if (last == null) return@withLock
            put(KEY_NEWEST, AppVersion.newest(tags(), mine)?.toString().orEmpty())
        }
    }

    private suspend fun put(key: String, value: String) = dao.putSetting(SettingEntity(key, value))

    /** No news is not worth an error; there is a next day. */
    private suspend fun quietly(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.i("MyoonVersion", "no news: ${e.kind()}")
        }
    }

    companion object {
        const val DAY_MS = 24 * 60 * 60 * 1000L
        const val KEY_NEWEST = "version_newest"
        private const val KEY_ASKED = "version_asked_at"
        private const val KEY_SEEN = "version_seen"
    }
}
