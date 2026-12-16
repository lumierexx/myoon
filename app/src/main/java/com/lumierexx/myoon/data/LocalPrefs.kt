// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Small on-device preferences: "Mode ringan" and recent searches. Stays on
 * the device (the app has allowBackup=false). Moves to Room/DataStore when
 * stage 4 adds the database.
 */
class LocalPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("myoon_prefs", Context.MODE_PRIVATE)

    private val _lightMode = MutableStateFlow(prefs.getBoolean(KEY_LIGHT_MODE, false))
    val lightMode: StateFlow<Boolean> = _lightMode.asStateFlow()

    fun setLightMode(on: Boolean) {
        prefs.edit().putBoolean(KEY_LIGHT_MODE, on).apply()
        _lightMode.value = on
    }

    private val _history = MutableStateFlow(readHistory())
    val searchHistory: StateFlow<List<String>> = _history.asStateFlow()

    /** Most recent first, case-insensitive de-duplication, at most [MAX_HISTORY]. */
    fun addSearch(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        writeHistory((listOf(q) + _history.value.filterNot { it.equals(q, ignoreCase = true) }).take(MAX_HISTORY))
    }

    fun removeSearch(query: String) = writeHistory(_history.value - query)

    fun clearSearches() = writeHistory(emptyList())

    private fun readHistory(): List<String> =
        prefs.getString(KEY_HISTORY, null)?.split('\n')?.filter { it.isNotBlank() }.orEmpty()

    private fun writeHistory(list: List<String>) {
        prefs.edit().putString(KEY_HISTORY, list.joinToString("\n") { it.replace('\n', ' ') }).apply()
        _history.value = list
    }

    private companion object {
        const val KEY_LIGHT_MODE = "light_mode"
        const val KEY_HISTORY = "search_history"
        const val MAX_HISTORY = 20
    }
}
