// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import android.util.Log
import com.lumierexx.myoon.core.discover.Played
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.CatalogProvider
import com.lumierexx.myoon.data.db.MusicCheckEntity
import com.lumierexx.myoon.data.db.MyoonDatabase
import com.lumierexx.myoon.data.db.SettingEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps non-music items of the play history (vlogs, explainers, episodes that older Auto-DJ
 * versions queued) out of Auto-DJ's "Dasar" choices and Beranda's recommendation inputs.
 * History and Koleksi still show them; nothing is deleted.
 *
 * Screens filter with the stored verdicts ([notMusic]) and ask [check] about the songs they
 * are about to use; a new "not music" verdict updates [notMusic], so the screen recomputes.
 * Each song is looked up once (its catalog category); a failed lookup is not stored and
 * the song stays in.
 */
class MusicCheck(
    private val db: MyoonDatabase,
    private val catalog: CatalogProvider,
    private val blocked: () -> Boolean = { false },
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val dao = db.musicCheck()
    private val lookups = Mutex()

    /** Songs known not to be music. */
    val notMusic: Flow<Set<TrackId>> = dao.notMusic().map { ids -> ids.mapTo(HashSet(), ::TrackId) }

    /**
     * Until 2026-12-20 every category other than Music counted as "not music", which hid
     * DJ remixes and covers the listener played. Those verdicts are dropped once.
     */
    private suspend fun dropOldVerdicts() {
        val prefs = db.prefs()
        if (prefs.settingNow(KEY_RULES) == RULES_VERSION) return
        dao.clearNotMusic()
        prefs.putSetting(SettingEntity(KEY_RULES, RULES_VERSION))
    }

    /** Looks up the songs of [tracks] not checked yet (at most [MAX_CHECKS] per call). */
    suspend fun check(tracks: List<Track>) = lookups.withLock {
        dropOldVerdicts()
        val ids = tracks.map { it.id }.distinct()
        if (ids.isEmpty() || blocked()) return@withLock
        val checked = dao.checked(ids.map { it.value }).toHashSet()
        val unknown = ids.filter { it.value !in checked }.take(MAX_CHECKS)
        if (unknown.isEmpty()) return@withLock
        // Refused at one song, the others are not asked for.
        val verdicts = unknown.mapNotNull { id -> if (blocked()) null else catalog.isMusic(id)?.let { MusicCheckEntity(id.value, it, now()) } }
        if (verdicts.isNotEmpty()) dao.put(verdicts)
        val hidden = verdicts.count { !it.music }
        if (hidden > 0) Log.i(TAG, "checked ${verdicts.size}, hidden $hidden not-music")
    }

    private companion object {
        const val TAG = "MyoonMusicCheck"
        const val MAX_CHECKS = 6
        const val KEY_RULES = "music_check_rules"
        const val RULES_VERSION = "2"
    }
}

/** [this] history without songs in [notMusic]. */
fun List<Played>.musicOnly(notMusic: Set<TrackId>): List<Played> =
    if (notMusic.isEmpty()) this else filter { it.track.id !in notMusic }
