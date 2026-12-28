// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.lyrics

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.core.lyrics.Lyrics
import com.lumierexx.myoon.core.lyrics.LyricsOption
import com.lumierexx.myoon.core.lyrics.SongLyrics
import com.lumierexx.myoon.ui.components.OneLine
import com.lumierexx.myoon.ui.components.PillButton
import com.lumierexx.myoon.ui.components.PressScale
import com.lumierexx.myoon.ui.components.SkeletonBlock
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.components.formatDuration
import com.lumierexx.myoon.ui.components.pressScale
import com.lumierexx.myoon.ui.components.pressSelectable
import com.lumierexx.myoon.ui.components.rememberPressSource
import com.lumierexx.myoon.ui.library.MyoonSheet
import com.lumierexx.myoon.ui.library.SheetFrame
import com.lumierexx.myoon.ui.library.SheetRow
import com.lumierexx.myoon.ui.theme.IconSize
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Radius
import com.lumierexx.myoon.ui.theme.Space
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** Where [position] is in the lyrics, whose lines the listener moved by [shiftMs]. */
@Composable
internal fun lyricsTime(position: State<Long>, shiftMs: Long): State<Long> {
    val shift by rememberUpdatedState(shiftMs)
    return remember(position) { derivedStateOf { position.value - shift } }
}

/** What can be put right about [song]: when its lines come, and which lyrics they are. */
@Composable
internal fun LyricsFix(song: SongLyrics, actions: LyricsActions, modifier: Modifier = Modifier) {
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (song.lyrics is Lyrics.Synced) {
            Row(
                Modifier.background(MyoonColors.SurfaceElevated, RoundedCornerShape(Radius.capsule)).padding(Space.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                StepButton(stringResource(R.string.lyrics_step_back), stringResource(R.string.a11y_lyrics_earlier)) { actions.shift(-STEP_MS) }
                Text(
                    shiftText(song.shiftMs),
                    // As wide with every number, so the buttons stay under the finger.
                    Modifier.weight(1f, fill = false).widthIn(min = 152.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MyoonType.BodyMd,
                    color = MyoonColors.TextPrimary,
                    textAlign = TextAlign.Center,
                )
                StepButton(stringResource(R.string.lyrics_step_on), stringResource(R.string.a11y_lyrics_later)) { actions.shift(STEP_MS) }
            }
        }
        PillButton(stringResource(R.string.lyrics_wrong), actions::openChoice, horizontalPadding = Space.lg)
    }
}

/** "0,3 detik lebih lambat". */
@Composable
private fun shiftText(ms: Long): String {
    val tenths = abs(ms) / STEP_MS
    val seconds = String.format(Locale.ROOT, "%d,%d", tenths / 10, tenths % 10)
    return when {
        ms > 0 -> stringResource(R.string.lyrics_later, seconds)
        ms < 0 -> stringResource(R.string.lyrics_earlier, seconds)
        else -> stringResource(R.string.lyrics_unmoved)
    }
}

/** One step per tap, and on and on while it is held. */
@Composable
private fun StepButton(text: String, description: String, onStep: () -> Unit) {
    val press = rememberPressSource()
    val step by rememberUpdatedState(onStep)
    var held by remember { mutableStateOf(false) }
    LaunchedEffect(press) {
        press.interactions.collectLatest { i ->
            if (i !is PressInteraction.Press) return@collectLatest
            held = false
            delay(HOLD_MS)
            held = true
            while (true) {
                step()
                delay(REPEAT_MS)
            }
        }
    }
    Box(
        Modifier
            .defaultMinSize(minWidth = 56.dp, minHeight = 48.dp)
            .pressScale(press)
            .clip(CircleShape)
            .background(MyoonColors.Active)
            // Letting go after holding is not a tap.
            .clickable(press, LocalIndication.current, role = Role.Button) { if (held) held = false else step() }
            .semantics { contentDescription = description }
            .padding(horizontal = Space.md),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, Modifier.clearAndSetSemantics {}, style = MyoonType.PlayerTime, color = MyoonColors.TextPrimary)
    }
}

/** "Bukan lirik ini?": other lyrics under this song's name, known by their first words. */
@Composable
internal fun LyricsChoiceSheet(open: LyricsChoice?, shown: Lyrics, songMs: Long, actions: LyricsActions) {
    MyoonSheet(open, actions::closeChoice) { choice ->
        SheetFrame(stringResource(R.string.lyrics_choose_title), actions::closeChoice) {
            when (choice) {
                LyricsChoice.Loading -> Column(verticalArrangement = Arrangement.spacedBy(Space.lg)) {
                    listOf(0.9f, 0.7f, 0.8f).forEach { SkeletonBlock(Modifier.fillMaxWidth(it).height(24.dp), RoundedCornerShape(Radius.sm)) }
                }
                LyricsChoice.Failed -> {
                    Text(stringResource(R.string.lyrics_failed_body), style = MyoonType.BodyMd, color = MyoonColors.TextSecondary)
                    PillButton(stringResource(R.string.action_retry), actions::openChoice)
                }
                is LyricsChoice.Ready -> {
                    // Nothing but what is shown already is nothing to choose from.
                    val others = choice.options.any { it.lyrics != shown }
                    Text(
                        if (others) stringResource(R.string.lyrics_choose_body, formatDuration(songMs)) else stringResource(R.string.lyrics_choose_none),
                        style = MyoonType.BodyMd,
                        color = MyoonColors.TextSecondary,
                    )
                    Column {
                        LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 420.dp)) {
                            items(choice.options) { OptionRow(it, it.lyrics == shown) { actions.choose(it) } }
                        }
                        // Always in sight, however long the list.
                        if (shown != Lyrics.None) SheetRow(Symbols.Block, stringResource(R.string.lyrics_choose_hide), { actions.choose(null) })
                    }
                }
            }
        }
    }
}

@Composable
private fun OptionRow(option: LyricsOption, chosen: Boolean, onClick: () -> Unit) {
    val record = option.record
    val about = when {
        option.fromFile -> stringResource(R.string.lyrics_from_file)
        record == null -> stringResource(R.string.lyrics_kept)
        // What decides comes first: a long name or large text cuts off the rest.
        else -> listOfNotNull(
            record.durationSec?.let { formatDuration((it * 1000).toLong()) },
            stringResource(R.string.lyrics_untimed).takeIf { option.lyrics is Lyrics.Plain },
            record.title.ifBlank { null },
            record.artist.ifBlank { null },
        ).joinToString(" · ")
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .pressSelectable(chosen, role = Role.RadioButton, pressedScale = PressScale.Wide, onClick = onClick)
            .padding(vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Column(Modifier.weight(1f)) {
            Text(option.opening, style = MyoonType.SongTitle, color = MyoonColors.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            OneLine(about, MyoonType.ArtistName, MyoonColors.TextSecondary)
        }
        if (chosen) Icon(Symbols.Check, null, tint = MyoonColors.TextPrimary, modifier = Modifier.size(IconSize.inline))
    }
}

internal const val STEP_MS = 100L

/** Held this long, a step repeats, twelve times a second. */
private const val HOLD_MS = 450L
private const val REPEAT_MS = 80L
