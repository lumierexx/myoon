// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.equalizer

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.lumierexx.myoon.R
import com.lumierexx.myoon.core.playback.EqCurve
import com.lumierexx.myoon.core.playback.EqPreset
import com.lumierexx.myoon.core.playback.EqSettings
import com.lumierexx.myoon.ui.components.CoverGlow
import com.lumierexx.myoon.ui.components.FilterChip
import com.lumierexx.myoon.ui.components.IconButton48
import com.lumierexx.myoon.ui.components.LocalGlass
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.components.UndoCapsule
import com.lumierexx.myoon.ui.components.UndoOffer
import com.lumierexx.myoon.ui.components.pressClickable
import com.lumierexx.myoon.ui.components.rememberNeon
import com.lumierexx.myoon.ui.components.rememberReduceMotion
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Space
import kotlin.math.roundToInt

/** Drag the ten bands directly, with a live preview and a single saved change when released. */
@Composable
internal fun EqualizerScreen(
    settings: EqSettings,
    onEnabled: (Boolean) -> Unit,
    onPreset: (EqPreset) -> Unit,
    onCustom: (List<Int>) -> Unit,
    onRestore: (EqSettings) -> Unit,
    onBass: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onPreview: (EqSettings?) -> Unit = {},
    onCompare: (Boolean) -> Unit = {},
    artworkUrl: String? = null,
    playing: Boolean = false,
    beat: (() -> Float)? = null,
    wave: ((FloatArray) -> Unit)? = null,
    visible: Boolean = true,
) {
    var selected by rememberSaveable { mutableIntStateOf(2) }
    var dragStart by remember { mutableStateOf<EqSettings?>(null) }
    var live by remember { mutableStateOf<EqSettings?>(null) }
    var pending by remember { mutableStateOf<EqSettings?>(null) }
    var replaced by remember { mutableStateOf<EqSettings?>(null) }
    var comparing by remember { mutableStateOf(false) }
    val preview by rememberUpdatedState(onPreview)
    val compare by rememberUpdatedState(onCompare)
    val settingsShown = live ?: pending ?: settings
    val points = EqCurve.points(settingsShown)
    val dragging = dragStart != null
    val fade = if (dragging) 0.35f else 1f
    val still = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || LocalGlass.current.lightMode || rememberReduceMotion()
    val neon by rememberNeon(artworkUrl)
    // CoverGlow darkens its pools for readable text. The light can keep its hue if the line
    // itself clears the contrast required for a control on the brightest part of that backdrop.
    val line = if ((neon.luminance() + 0.05f) / (0.11f + 0.05f) >= 3f) neon else MyoonColors.TextPrimary

    fun compareToOriginal(active: Boolean) {
        if (comparing != active) {
            comparing = active
            compare(active)
        }
    }

    fun stopPreview() {
        dragStart = null
        live = null
        preview(pending)
        compareToOriginal(false)
    }

    LifecycleResumeEffect(Unit) {
        onPauseOrDispose { stopPreview(); preview(null) }
    }
    DisposableEffect(Unit) {
        onDispose { preview(null); compare(false) }
    }
    LaunchedEffect(visible, settings.enabled) {
        if (!visible || !settings.enabled) {
            stopPreview()
            if (!visible) preview(null)
        }
    }
    LaunchedEffect(settings) {
        if (pending == settings) {
            pending = null
            if (live == null) preview(null)
        }
    }

    fun withValue(initial: EqSettings, band: Int, value: Int): EqSettings =
        initial.copy(
            preset = EqPreset.Custom,
            custom = EqCurve.points(initial).toMutableList().apply {
                this[band] = value.coerceIn(-EqCurve.LIMIT_MB, EqCurve.LIMIT_MB)
            },
        )

    fun saveCurve(original: EqSettings, changed: EqSettings) {
        if (EqCurve.points(original) == changed.custom) {
            preview(pending)
            return
        }
        if (original.preset != EqPreset.Custom && original.custom.any { it != 0 } && original.custom != changed.custom) {
            replaced = original
        }
        pending = changed
        preview(changed)
        onCustom(changed.custom)
    }

    val undo = replaced?.let { saved ->
        UndoOffer(stringResource(R.string.eq_custom_replaced)) {
            pending = saved
            preview(saved)
            onRestore(saved)
            replaced = null
        }
    }

    BoxWithConstraints(modifier.fillMaxSize().background(MyoonColors.Surface)) {
        CoverGlow(artworkUrl, visible && playing, Modifier.fillMaxSize(), beat)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Color.Transparent,
            0.40f to Color.Transparent,
            1f to MyoonColors.Surface.copy(alpha = 0.90f),
        )))
        val landscape = maxWidth > maxHeight
        val compact = maxWidth < 360.dp
        val large = LocalDensity.current.fontScale >= 1.5f
        val graph: @Composable () -> Unit = {
            EqualizerGraph(
                settings = settingsShown,
                selected = selected,
                dragging = dragging,
                still = still,
                playing = visible && playing,
                neon = line,
                glow = neon,
                listen = wave,
                onSelect = { selected = it },
                onDrag = { band, amount ->
                    val original = dragStart ?: settingsShown.also { dragStart = it }
                    val draft = withValue(original, band, amount)
                    if (live != draft) {
                        live = draft
                        preview(draft)
                    }
                },
                onFinish = { completed ->
                    val original = dragStart
                    val draft = live
                    dragStart = null
                    live = null
                    if (completed && original != null && draft != null) saveCurve(original, draft)
                    else preview(pending)
                },
                onStep = { band, amount ->
                    val original = live ?: pending ?: settings
                    if (visible && original.enabled) saveCurve(original, withValue(original, band, amount))
                },
                modifier = Modifier.testTag("equalizer-curve"),
            )
            FrequencyCaptions(selected, settingsShown.enabled, compact || landscape, large)
        }

        val title: @Composable () -> Unit = {
            Row(Modifier.fillMaxWidth().alpha(fade), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.eq_title),
                    Modifier.weight(1f).semantics { heading() },
                    style = MyoonType.PageHeading,
                    color = MyoonColors.TextPrimary,
                )
                SoundSwitch(stringResource(R.string.eq_title), settingsShown.enabled) {
                    stopPreview()
                    val updated = settingsShown.copy(enabled = it)
                    pending = updated.takeUnless { draft -> draft == settings }
                    preview(pending)
                    onEnabled(it)
                }
            }
        }

        val presets: @Composable () -> Unit = {
            Presets(settingsShown.preset) { chosen ->
                val updated = settingsShown.copy(enabled = true, preset = chosen)
                pending = updated.takeUnless { it == settings }
                preview(pending)
                onPreset(chosen)
            }
        }

        val controls: @Composable () -> Unit = {
            val enabled = settingsShown.enabled
            val name = frequencyName(selected)
            val toneColor = if (enabled) MyoonColors.TextPrimary else MyoonColors.TextSecondary
            Column(Modifier.alpha(fade), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                if (large) Text(name, color = toneColor, style = MyoonType.SongTitle)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    if (!large) Text(name, Modifier.weight(1f), color = toneColor, style = MyoonType.SongTitle)
                    else Box(Modifier.weight(1f))
                    BandButton("−", stringResource(R.string.eq_lower), enabled) {
                        val original = live ?: pending ?: settings
                        saveCurve(original, withValue(original, selected, EqCurve.points(original)[selected] - BAND_STEP))
                    }
                    Text(
                        gainText(if (enabled) points[selected] else 0),
                        Modifier.heightIn(min = Space.md).padding(horizontal = Space.sm),
                        color = toneColor, style = MyoonType.TitleLg, textAlign = TextAlign.Center,
                    )
                    BandButton("+", stringResource(R.string.eq_raise), enabled) {
                        val original = live ?: pending ?: settings
                        saveCurve(original, withValue(original, selected, EqCurve.points(original)[selected] + BAND_STEP))
                    }
                }
                BassControl(
                    value = settingsShown.bass,
                    enabled = enabled,
                    stacked = large,
                    onValue = {
                        val original = live ?: pending ?: settings
                        val draft = original.copy(bass = it)
                        live = draft
                        preview(draft)
                    },
                    onDone = {
                        live?.let { draft ->
                            pending = draft.takeUnless { it == settings }
                            preview(pending)
                            onBass(draft.bass)
                        }
                        live = null
                    },
                )
                OriginalButton(enabled, comparing, ::compareToOriginal)
                Text(stringResource(R.string.eq_system_note), color = MyoonColors.TextSecondary, style = MyoonType.ArtistName)
            }
        }
        val body = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
        if (landscape) {
            Row(body.padding(horizontal = Space.page), horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
                Column(Modifier.weight(0.6f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SoundBack(onClose, Modifier.alpha(fade))
                        if (dragging) DragValue(selected, points[selected], Modifier.weight(1f), large)
                    }
                    graph()
                }
                Column(Modifier.weight(0.4f).verticalScroll(rememberScrollState()).padding(bottom = Space.xl),
                    verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    title()
                    if (!dragging) presets()
                    controls()
                }
            }
        } else {
            Column(body.verticalScroll(rememberScrollState()).padding(horizontal = Space.page).padding(bottom = Space.xl),
                verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                SoundBack(onClose, Modifier.alpha(fade))
                title()
                Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
                    if (dragging) DragValue(selected, points[selected], Modifier.fillMaxWidth().wrapContentHeight(Alignment.Bottom, unbounded = true), large)
                    else presets()
                }
                graph()
                controls()
            }
        }
        UndoCapsule(undo, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(Space.md))
    }
}

@Composable
private fun SoundBack(onClose: () -> Unit, modifier: Modifier = Modifier) {
    IconButton48(Symbols.ArrowBack, stringResource(R.string.action_back), onClose, modifier, tint = MyoonColors.TextPrimary)
}

@Composable
private fun SoundSwitch(label: String, on: Boolean, change: (Boolean) -> Unit) {
    Switch(
        checked = on, onCheckedChange = change,
        modifier = Modifier.semantics { contentDescription = label },
        colors = SwitchDefaults.colors(checkedThumbColor = MyoonColors.OnPrimary, checkedTrackColor = MyoonColors.Primary,
            uncheckedThumbColor = MyoonColors.TextSecondary, uncheckedTrackColor = MyoonColors.Active, uncheckedBorderColor = Color.Transparent),
    )
}

@Composable
private fun Presets(active: EqPreset, choose: (EqPreset) -> Unit) {
    val requesters = remember { EqPreset.entries.associateWith { BringIntoViewRequester() } }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        EqPreset.entries.forEach { preset ->
            Box(Modifier.bringIntoViewRequester(requesters.getValue(preset))) {
                FilterChip(stringResource(preset.label), active == preset) { choose(preset) }
            }
        }
    }
    LaunchedEffect(active) {
        withFrameNanos {}
        requesters.getValue(active).bringIntoView()
    }
}

@Composable
private fun DragValue(band: Int, level: Int, modifier: Modifier, large: Boolean) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(frequencyName(band), color = MyoonColors.TextSecondary, style = MyoonType.ArtistName)
        val style = if (large) MyoonType.TitleLg else MyoonType.ScrubTime
        Text(stringResource(R.string.eq_db_display, gainText(level)), color = MyoonColors.TextPrimary, style = style, maxLines = 1)
    }
}

@Composable
private fun BandButton(symbol: String, label: String, enabled: Boolean, click: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(MyoonColors.Active)
            .pressClickable(enabled = enabled, role = Role.Button, onClick = click)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, color = if (enabled) MyoonColors.TextPrimary else MyoonColors.TextSecondary, style = MyoonType.SectionHeading)
    }
}

@Composable
private fun BassControl(value: Int, enabled: Boolean, stacked: Boolean, onValue: (Int) -> Unit, onDone: () -> Unit) {
    val label = stringResource(R.string.eq_bass_boost)
    val color = if (enabled) MyoonColors.TextPrimary else MyoonColors.TextSecondary
    val slider: @Composable (Modifier) -> Unit = { modifier ->
        Slider(
            value = value.toFloat(),
            onValueChange = { onValue((it / 50f).roundToInt() * 50) },
            onValueChangeFinished = onDone,
            enabled = enabled,
            valueRange = 0f..1000f,
            modifier = modifier.semantics { contentDescription = label; stateDescription = "${value / 10}%" },
            colors = SliderDefaults.colors(
                thumbColor = MyoonColors.Primary, activeTrackColor = MyoonColors.Primary,
                inactiveTrackColor = MyoonColors.Active, disabledThumbColor = MyoonColors.TextSecondary,
                disabledActiveTrackColor = MyoonColors.TextSecondary, disabledInactiveTrackColor = MyoonColors.Active,
            ),
        )
    }
    if (stacked) {
        Text(label, color = color, style = MyoonType.SongTitle)
        slider(Modifier.fillMaxWidth())
    } else Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.md), Alignment.CenterVertically) {
        Text(label, color = color, style = MyoonType.SongTitle)
        slider(Modifier.weight(1f))
    }
}

@Composable
private fun OriginalButton(enabled: Boolean, comparing: Boolean, onChange: (Boolean) -> Unit) {
    val change by rememberUpdatedState(onChange)
    val hold = if (!enabled) Modifier else Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (!down.isConsumed) {
                change(true)
                try {
                    waitForUpOrCancellation()
                } finally {
                    change(false)
                }
            }
        }
    }
    Box(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(CircleShape)
            .background(if (comparing) MyoonColors.Active else MyoonColors.Card)
            .then(hold)
            .semantics(mergeDescendants = true) {
                role = Role.Switch
                toggleableState = ToggleableState(comparing)
                if (enabled) onClick { change(!comparing); true } else disabled()
            }
            .padding(Space.sm),
        contentAlignment = Alignment.Center,
    ) {
        Text(stringResource(R.string.eq_compare), color = if (enabled) MyoonColors.TextPrimary else MyoonColors.TextSecondary,
            style = MyoonType.SongTitle, textAlign = TextAlign.Center)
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
