// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.lumierexx.myoon.core.playback.Eq
import com.lumierexx.myoon.core.playback.EqSettings
import com.lumierexx.myoon.core.playback.Loudness
import com.lumierexx.myoon.kind
import java.util.concurrent.ConcurrentHashMap

/** Loudness of resolved songs by media ID, filled when a stream is resolved (any thread). */
object LoudnessTable {
    private val values = ConcurrentHashMap<String, Float>()
    private val main = Handler(Looper.getMainLooper())
    @Volatile var onChange: ((String) -> Unit)? = null

    fun note(mediaId: String, loudnessDb: Float?) {
        if (loudnessDb == null || values[mediaId] == loudnessDb) return
        values[mediaId] = loudnessDb
        main.post { onChange?.invoke(mediaId) }
    }

    operator fun get(mediaId: String?): Float? = mediaId?.let(values::get)
}

/**
 * Per-player sound: volume normalization and the equalizer with bass boost.
 * The main player and the crossfade's ending player both go through here, so a song
 * sounds the same before, during and after a fade. [setLevel] is the fade's own volume
 * (1 = full); the player's volume is that times the song's normalization cut.
 */
@UnstableApi
class SoundFx(private val normalize: () -> Boolean, private val eq: () -> EqSettings) {
    private inner class Attached(val player: ExoPlayer) : Player.Listener {
        var level = 1f
        var enhancer: LoudnessEnhancer? = null
        var equalizer: Equalizer? = null
        var bass: BassBoost? = null
        /** Band levels currently set (mB), for the headroom. */
        var levels: List<Int> = emptyList()
        var effectsFailed = false
        var boostFailed = false
        var lastLog: String? = null

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = apply(this)

        // The effect engine can refuse a session that has no audio yet (error -3, seen on
        // the crossfade's ending player): try again once the player really plays.
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying && (effectsFailed || boostFailed)) {
                releaseEffects(this)
                apply(this)
            }
        }
        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            releaseEffects(this)
            apply(this)
        }
    }

    private val attached = LinkedHashMap<ExoPlayer, Attached>()

    init {
        LoudnessTable.onChange = { id -> attached.values.filter { it.player.currentMediaItem?.mediaId == id }.forEach(::apply) }
    }

    fun attach(player: ExoPlayer) {
        if (player in attached) return
        val a = Attached(player)
        attached[player] = a
        player.addListener(a)
        apply(a)
    }

    fun detach(player: ExoPlayer) {
        val a = attached.remove(player) ?: return
        player.removeListener(a)
        releaseEffects(a)
    }

    /** The crossfade's volume for [player] (0..1). */
    fun setLevel(player: ExoPlayer, level: Float) {
        val a = attached[player] ?: run { player.volume = level; return }
        a.level = level
        player.volume = level * split(a).volume
    }

    /** Settings changed: every player again. */
    fun refresh() = attached.values.forEach(::apply)

    fun release() {
        attached.keys.toList().forEach(::detach)
        LoudnessTable.onChange = null
    }

    private fun split(a: Attached): Loudness.Split {
        val id = a.player.currentMediaItem?.mediaId
        return Loudness.split(Loudness.gainDb(LoudnessTable[id], normalize()), Eq.headroomDb(eq(), a.levels))
    }

    /** Equalizer and bass boost on the player's session; created when first switched on. */
    private fun applyEq(a: Attached) {
        val settings = eq()
        if (!settings.enabled) {
            a.equalizer?.let { runCatching { it.enabled = false } }
            a.bass?.let { runCatching { it.enabled = false } }
            a.levels = emptyList()
            return
        }
        if (a.effectsFailed) return
        try {
            val e = a.equalizer ?: Equalizer(0, a.player.audioSessionId).also { a.equalizer = it }
            val range = e.bandLevelRange.let { it[0].toInt()..it[1].toInt() }
            val centers = (0 until e.numberOfBands).map { e.getCenterFreq(it.toShort()) / 1000f }
            val levels = Eq.levels(settings, centers, range)
            levels.forEachIndexed { i, mb -> e.setBandLevel(i.toShort(), mb.toShort()) }
            e.enabled = true
            a.levels = levels
            val b = a.bass ?: BassBoost(0, a.player.audioSessionId).also { a.bass = it }
            if (b.strengthSupported) b.setStrength(settings.bass.coerceIn(0, 1000).toShort())
            b.enabled = settings.bass > 0
        } catch (e: Exception) {
            // No effects on this device or session (yet): playback goes on without them.
            Log.w(TAG, "equalizer unavailable: ${e.kind()}")
            a.effectsFailed = true
            a.levels = emptyList()
        }
    }

    private fun apply(a: Attached) {
        applyEq(a)
        val s = split(a)
        a.player.volume = a.level * s.volume
        setBoost(a, s.boostMb)
        val id = a.player.currentMediaItem?.mediaId
        val line = "normalize ${if (normalize()) "on" else "off"}: loudness=${LoudnessTable[id]?.let { "%.1f".format(it) }} volume=${"%.2f".format(s.volume)} boost=${s.boostMb} mB" +
            " eq=${if (eq().enabled) eq().preset.key + a.levels else "off"}"
        if (line != a.lastLog) {
            a.lastLog = line
            Log.i(TAG, line)
        }
    }

    private fun setBoost(a: Attached, mb: Int) {
        if (mb <= 0) {
            a.enhancer?.enabled = false
            return
        }
        val e = a.enhancer ?: runCatching { LoudnessEnhancer(a.player.audioSessionId) }
            .onFailure {
                Log.w(TAG, "loudness enhancer unavailable: ${it.kind()}")
                a.boostFailed = true
            }
            .getOrNull()
            ?.also { a.enhancer = it }
            ?: return
        runCatching {
            e.setTargetGain(mb)
            e.enabled = true
        }
    }

    private fun releaseEffects(a: Attached) {
        listOfNotNull(a.enhancer, a.equalizer, a.bass).forEach { runCatching { it.release() } }
        a.enhancer = null
        a.equalizer = null
        a.bass = null
        a.effectsFailed = false
        a.boostFailed = false
    }

    private companion object {
        const val TAG = "MyoonSound"
    }
}
