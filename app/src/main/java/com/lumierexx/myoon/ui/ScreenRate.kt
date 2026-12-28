// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.view.MotionEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** Pictures per second: [rest] nearly always, [fast] while something follows the finger. */
internal data class ScreenRates(val rest: Float, val fast: Float)

private const val REST_HZ = 60f
private const val FAST_HZ = 120f

/**
 * What to choose from among the rates [offered] by the display in its present size, or null when
 * there is nothing to choose. [allowed]: the highest rate the phone's own display settings let
 * through; someone who chose 60 there gets 60.
 */
internal fun screenRates(offered: List<Float>, allowed: Float?): ScreenRates? {
    val usable = offered.filter { it <= minOf(FAST_HZ, allowed ?: FAST_HZ) + 1f }
    val rest = usable.filter { it <= REST_HZ + 1f }.maxOrNull() ?: return null
    val fast = usable.max()
    return if (fast >= rest * 1.25f) ScreenRates(rest, fast) else null
}

/**
 * Whether something moves under the finger: from the touch until a list has stopped rolling, or
 * the page that a tap opened has arrived. What moves by itself (the wave, the lyrics) does not count.
 */
internal class Movement(private val scope: CoroutineScope, private val now: () -> Long = SystemClock::uptimeMillis) : NestedScrollConnection {
    private val _going = MutableStateFlow(false)
    val going: StateFlow<Boolean> = _going.asStateFlow()

    private var touching = false
    private var last = 0L
    private var ending: Job? = null

    fun onTouch(action: Int) {
        when (action) {
            MotionEvent.ACTION_DOWN -> {
                touching = true
                _going.value = true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                touching = false
                moved()
            }
        }
    }

    /** Every bit a list moves passes here, also while it rolls on after the finger has left. */
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (consumed != Offset.Zero) moved()
        return Offset.Zero
    }

    private fun moved() {
        last = now()
        _going.value = true
        if (ending?.isActive == true) return
        ending = scope.launch {
            while (true) {
                val left = last + ARRIVE_MS - now()
                if (left <= 0) break
                delay(left)
            }
            if (!touching) _going.value = false
        }
    }

    companion object {
        /**
         * After a tap everything stands still within 680 ms on the test phone, the mark in the dock
         * last. Going back to rest while something still moves skips a picture.
         */
        const val ARRIVE_MS = 700L
    }
}

/** Android's Battery Saver, now and whenever it changes. */
internal fun batterySaver(context: Context): Flow<Boolean> = callbackFlow {
    val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            trySend(power.isPowerSaveMode)
        }
    }
    ContextCompat.registerReceiver(context, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
    trySend(power.isPowerSaveMode)
    awaitClose { context.unregisterReceiver(receiver) }
}.distinctUntilChanged()

/** Asks the display for [ScreenRates.fast] while [going], and for [ScreenRates.rest] otherwise and always when [spare]. */
internal suspend fun Activity.followMovement(going: Flow<Boolean>, spare: Flow<Boolean>, saver: Flow<Boolean>) {
    combine(going, spare, saver) { moving, light, saving -> moving && !light && !saving }
        .distinctUntilChanged()
        .collect { fast ->
            val rates = ratesNow()
            val wanted = when {
                rates == null -> 0f
                fast -> rates.fast
                else -> rates.rest
            }
            if (window.attributes.preferredRefreshRate != wanted) {
                window.attributes = window.attributes.apply { preferredRefreshRate = wanted }
            }
        }
}

private fun Activity.ratesNow(): ScreenRates? {
    @Suppress("DEPRECATION")
    val display = windowManager.defaultDisplay ?: return null
    val mode = display.mode
    val offered = display.supportedModes
        .filter { it.physicalWidth == mode.physicalWidth && it.physicalHeight == mode.physicalHeight }
        .map { it.refreshRate }
    // Not every phone keeps its choice here, or lets it be read. Android itself holds to it either way.
    val allowed = runCatching { Settings.System.getFloat(contentResolver, "peak_refresh_rate") }.getOrNull()?.takeIf { it > 1f }
    return screenRates(offered, allowed)
}
