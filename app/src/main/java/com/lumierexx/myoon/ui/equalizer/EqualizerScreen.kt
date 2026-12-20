// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.equalizer

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.audiofx.AudioEffect
import android.media.audiofx.Equalizer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.core.playback.Eq
import com.lumierexx.myoon.core.playback.EqPreset
import com.lumierexx.myoon.core.playback.EqSettings
import com.lumierexx.myoon.playback.MainAudioSession
import com.lumierexx.myoon.ui.components.FilterChip
import com.lumierexx.myoon.ui.components.IconButton48
import com.lumierexx.myoon.ui.components.RowDivider
import com.lumierexx.myoon.ui.components.StatePanel
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.components.androidxHeading
import com.lumierexx.myoon.ui.library.SettingRow
import com.lumierexx.myoon.ui.library.ToggleRow
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Radius
import com.lumierexx.myoon.ui.theme.Space
import kotlin.math.roundToInt

/** What this device's equalizer offers: band centres (Hz) and the level range (mB). */
data class EqBands(val centersHz: List<Float>, val range: IntRange, val bassBoost: Boolean)

/**
 * Reads the bands from a short-lived equalizer on a session of its own, so the one on
 * the player is left alone. Null when the device has no equalizer.
 */
fun probeBands(context: Context): EqBands? = runCatching {
    val session = context.getSystemService(AudioManager::class.java).generateAudioSessionId()
    val e = Equalizer(0, session)
    try {
        val range = e.bandLevelRange.let { it[0].toInt()..it[1].toInt() }
        val centers = (0 until e.numberOfBands).map { e.getCenterFreq(it.toShort()) / 1000f }
        val bass = runCatching { android.media.audiofx.BassBoost(0, session).let { b -> b.strengthSupported.also { b.release() } } }.getOrDefault(false)
        EqBands(centers, range, bass)
    } finally {
        e.release()
    }
}.getOrNull()?.takeIf { it.centersHz.isNotEmpty() }

private fun systemPanel(context: Context): Intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL)
    .putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
    .putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
    .apply { MainAudioSession.id.takeIf { it != 0 }?.let { putExtra(AudioEffect.EXTRA_AUDIO_SESSION, it) } }

/** Equalizer: switch, presets, one slider per device band, bass boost, Android's own panel. */
@Composable
fun EqualizerScreen(
    settings: EqSettings,
    onEnabled: (Boolean) -> Unit,
    onPreset: (EqPreset) -> Unit,
    onCustom: (List<Int>) -> Unit,
    onBass: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val bands = remember { probeBands(context) }
    val hasPanel = remember { context.packageManager.resolveActivity(systemPanel(context), 0) != null }
    Column(
        modifier
            .fillMaxSize()
            .background(MyoonColors.Surface)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(bottom = Space.xl),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = Space.page, end = Space.page, top = Space.lg, bottom = Space.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton48(Symbols.ArrowBack, stringResource(R.string.action_back), onClose, iconSize = 24.dp)
            Text(
                stringResource(R.string.eq_title),
                style = MyoonType.LabelMd,
                color = MyoonColors.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).androidxHeading(),
            )
            Spacer(Modifier.width(48.dp))
        }
        Column(Modifier.padding(horizontal = Space.page), verticalArrangement = Arrangement.spacedBy(Space.xl)) {
            if (bands == null) {
                StatePanel(Symbols.Equalizer, stringResource(R.string.eq_unsupported_title), stringResource(R.string.eq_unsupported_body))
            } else {
                Card {
                    ToggleRow(
                        Symbols.Equalizer,
                        stringResource(R.string.eq_title),
                        stringResource(if (settings.enabled) R.string.eq_on else R.string.eq_off),
                        settings.enabled,
                        onEnabled,
                    )
                }
                Column(Modifier.alpha(if (settings.enabled) 1f else 0.5f), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        EqPreset.entries.forEach { p ->
                            FilterChip(stringResource(p.label), p == settings.preset) { if (settings.enabled) onPreset(p) }
                        }
                    }
                    val levels = Eq.levels(settings, bands.centersHz, bands.range)
                    Card(Modifier.padding(vertical = Space.sm)) {
                        bands.centersHz.forEachIndexed { i, hz ->
                            if (i > 0) RowDivider()
                            LevelSlider(
                                label = frequencyLabel(hz),
                                valueMb = levels[i],
                                range = bands.range,
                                enabled = settings.enabled,
                            ) { mb -> onCustom(levels.toMutableList().also { it[i] = mb }) }
                        }
                    }
                    if (bands.bassBoost) {
                        Card(Modifier.padding(vertical = Space.sm)) {
                            StrengthSlider(stringResource(R.string.eq_bass_boost), settings.bass, settings.enabled, onBass)
                        }
                    }
                    Text(stringResource(R.string.eq_headroom_note), style = MyoonType.ArtistName, color = MyoonColors.TextSecondary)
                }
            }
            if (hasPanel) {
                Card {
                    SettingRow(Symbols.Tune, stringResource(R.string.eq_system), stringResource(R.string.eq_system_sub), {
                        try {
                            context.startActivity(systemPanel(context))
                        } catch (_: ActivityNotFoundException) {
                        }
                    })
                }
            }
        }
    }
}

private val EqPreset.label: Int
    get() = when (this) {
        EqPreset.Normal -> R.string.eq_preset_normal
        EqPreset.Bass -> R.string.eq_preset_bass
        EqPreset.Vocal -> R.string.eq_preset_vocal
        EqPreset.Rock -> R.string.eq_preset_rock
        EqPreset.Pop -> R.string.eq_preset_pop
        EqPreset.Custom -> R.string.eq_preset_custom
    }

private fun frequencyLabel(hz: Float): String =
    if (hz >= 1000f) "${"%.1f".format(hz / 1000f).removeSuffix(".0").removeSuffix(",0")} kHz" else "${hz.roundToInt()} Hz"

@Composable
private fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(Radius.x2l)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MyoonColors.SurfaceSecondary, shape)
            .border(1.dp, MyoonColors.Outline, shape),
    ) { content() }
}

@Composable
private fun sliderColors() = SliderDefaults.colors(
    thumbColor = MyoonColors.Primary,
    activeTrackColor = MyoonColors.Primary,
    inactiveTrackColor = MyoonColors.SurfaceElevated,
    disabledThumbColor = MyoonColors.TextSecondary,
    disabledActiveTrackColor = MyoonColors.TextSecondary,
    disabledInactiveTrackColor = MyoonColors.SurfaceElevated,
)

/** One band: label, slider (saved when let go) and "+3 dB". */
@Composable
private fun LevelSlider(label: String, valueMb: Int, range: IntRange, enabled: Boolean, onDone: (Int) -> Unit) {
    var dragging by remember { mutableStateOf(false) }
    var local by remember { mutableFloatStateOf(valueMb.toFloat()) }
    val shown = if (dragging) local else valueMb.toFloat()
    val db = shown / 100f
    val text = (if (db > 0.05f) "+" else "") + "%.1f dB".format(db)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Space.lg, vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Text(label, style = MyoonType.LabelMd, color = MyoonColors.TextPrimary, modifier = Modifier.widthIn(min = 64.dp))
        Slider(
            value = shown,
            onValueChange = {
                dragging = true
                local = (it / 50f).roundToInt() * 50f
            },
            onValueChangeFinished = {
                dragging = false
                onDone(local.toInt())
            },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            enabled = enabled,
            colors = sliderColors(),
            modifier = Modifier.weight(1f).semantics {
                contentDescription = label
                stateDescription = text
            },
        )
        Text(text, style = MyoonType.ArtistName, color = MyoonColors.TextSecondary, textAlign = TextAlign.End, modifier = Modifier.widthIn(min = 64.dp))
    }
}

@Composable
private fun StrengthSlider(label: String, value: Int, enabled: Boolean, onDone: (Int) -> Unit) {
    var dragging by remember { mutableStateOf(false) }
    var local by remember { mutableFloatStateOf(value.toFloat()) }
    val shown = if (dragging) local else value.toFloat()
    val text = "${(shown / 10f).roundToInt()}%"
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Space.lg, vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Text(label, style = MyoonType.LabelMd, color = MyoonColors.TextPrimary, modifier = Modifier.widthIn(min = 64.dp))
        Slider(
            value = shown,
            onValueChange = {
                dragging = true
                local = (it / 50f).roundToInt() * 50f
            },
            onValueChangeFinished = {
                dragging = false
                onDone(local.toInt())
            },
            valueRange = 0f..1000f,
            enabled = enabled,
            colors = sliderColors(),
            modifier = Modifier.weight(1f).semantics {
                contentDescription = label
                stateDescription = text
            },
        )
        Text(text, style = MyoonType.ArtistName, color = MyoonColors.TextSecondary, textAlign = TextAlign.End, modifier = Modifier.widthIn(min = 64.dp))
    }
}
