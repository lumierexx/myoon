// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import androidx.annotation.MainThread
import com.lumierexx.myoon.core.playback.EqSettings
import com.lumierexx.myoon.core.playback.SoundPlan

/** One set of controls for all players. Each audio thread reads one immutable snapshot. */
class Tone {
    internal class Snapshot(val settings: EqSettings, val comparing: Boolean, val plan: SoundPlan)

    @Volatile private var sampleRate = 48_000
    @Volatile var quick = false
    @Volatile internal var snapshot = Snapshot(EqSettings(), false, SoundPlan.of(EqSettings(), sampleRate))
        private set

    private var saved = EqSettings()
    private var previewed: EqSettings? = null

    val plan: SoundPlan get() = snapshot.plan

    internal fun useOutputRate(rate: Int) {
        sampleRate = rate
    }

    @MainThread
    fun set(settings: EqSettings) {
        saved = settings
        refresh()
    }

    @MainThread
    fun preview(settings: EqSettings?) {
        previewed = settings
        refresh()
    }

    private fun refresh() {
        val settings = previewed ?: saved
        val current = snapshot
        if (settings != current.settings || current.plan.sampleRate != sampleRate) update(settings, current.comparing)
    }

    @MainThread
    fun compare(on: Boolean) {
        val current = snapshot
        if (on != current.comparing) update(current.settings, on)
    }

    private fun update(settings: EqSettings, comparing: Boolean) {
        snapshot = Snapshot(settings, comparing, SoundPlan.of(settings, sampleRate, comparing))
    }
}
