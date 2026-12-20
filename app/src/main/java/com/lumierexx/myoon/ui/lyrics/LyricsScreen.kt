// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.lyrics

import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import com.lumierexx.myoon.ui.components.formatDuration
import com.lumierexx.myoon.ui.components.SeekMath
import com.lumierexx.myoon.ui.components.WavySeekBar
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.graphics.TransformOrigin
import com.lumierexx.myoon.ui.components.PressScale
import com.lumierexx.myoon.ui.components.pressClickable
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.core.lyrics.LrcParser
import com.lumierexx.myoon.core.lyrics.LyricLine
import com.lumierexx.myoon.core.lyrics.Lyrics
import com.lumierexx.myoon.ui.components.Artwork
import com.lumierexx.myoon.ui.components.IconButton48
import com.lumierexx.myoon.ui.components.OneLine
import com.lumierexx.myoon.ui.components.PillButton
import com.lumierexx.myoon.ui.components.PillStyle
import com.lumierexx.myoon.ui.components.RowDivider
import com.lumierexx.myoon.ui.components.SkeletonBlock
import com.lumierexx.myoon.ui.components.StatePanel
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.components.rememberCoverAccent
import com.lumierexx.myoon.ui.components.silverGlass
import com.lumierexx.myoon.ui.player.QueueEntry
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Radius
import com.lumierexx.myoon.ui.theme.Space

/** Controls the Lirik screen needs from the player. */
interface LyricsActions {
    fun close()
    fun previous()
    fun togglePlay()
    fun next()
    fun seekTo(ms: Long)
    fun retry()
}

/**
 * Lirik (design `06_lirik_lyrics`): compact track header, then synced, plain,
 * loading, empty or error lyrics as the data says, and compact controls. The
 * design's "Terjemahan" button is left out (no translations), and so are its
 * review tabs.
 */
@Composable
fun LyricsScreen(
    current: QueueEntry,
    lyrics: LyricsUiState,
    position: State<Long>,
    durationMs: Long,
    isPlaying: Boolean,
    actions: LyricsActions,
    modifier: Modifier = Modifier,
) {
    val accent = rememberCoverAccent(current.artworkUrl)
    // While the bar is dragged (or a seek is on its way), the lines follow that time.
    var scrubMs by remember { mutableStateOf<Long?>(null) }
    val linePosition = remember(position) { derivedStateOf { scrubMs ?: position.value } }
    var pendingSeek by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(pendingSeek) {
        val target = pendingSeek ?: return@LaunchedEffect
        withTimeoutOrNull(1_500) { snapshotFlow { position.value }.first { kotlin.math.abs(it - target) < 1_500 } }
        scrubMs = null
        pendingSeek = null
    }
    fun seekTo(ms: Long) {
        scrubMs = ms
        pendingSeek = ms
        actions.seekTo(ms)
    }
    Box(modifier.fillMaxSize().background(MyoonColors.Surface)) {
        Box(
            Modifier.fillMaxWidth().height(340.dp)
                .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.14f), Color.Transparent))),
        )
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = Space.page, vertical = Space.lg),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                IconButton48(Symbols.KeyboardArrowDown, stringResource(R.string.lyrics_back), actions::close, iconSize = 24.dp)
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Artwork(current.artworkUrl, Modifier.size(36.dp), RoundedCornerShape(Radius.sm))
                    Column {
                        OneLine(current.title, MyoonType.SongTitle, MyoonColors.TextPrimary)
                        OneLine(current.artist, MyoonType.ArtistName, MyoonColors.TextSecondary)
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                // Lyrics still belonging to the previous song (right after a skip) count as loading.
                val forThisSong = when (lyrics) {
                    is LyricsUiState.Ready -> lyrics.trackId == current.mediaId
                    is LyricsUiState.Failed -> lyrics.trackId == current.mediaId
                    else -> true
                }
                when (if (forThisSong) lyrics else LyricsUiState.Loading(current.mediaId)) {
                    is LyricsUiState.Loading, LyricsUiState.Idle -> LoadingLines(Modifier.padding(vertical = Space.xl))
                    is LyricsUiState.Failed -> StatePanel(
                        Symbols.Error,
                        stringResource(R.string.lyrics_failed_title),
                        stringResource(R.string.lyrics_failed_body),
                        iconTint = MyoonColors.Error,
                        action = stringResource(R.string.action_retry) to actions::retry,
                    )
                    is LyricsUiState.Ready -> when (val l = (lyrics as LyricsUiState.Ready).lyrics) {
                        // Keyed by song: a new song starts with a fresh list and scroll position.
                        is Lyrics.Synced -> key(current.mediaId) {
                            SyncedLines(l.lines, linePosition, MyoonType.LyricActive, Modifier.fillMaxWidth().fillMaxHeight(), onSeek = ::seekTo)
                        }
                        is Lyrics.Plain -> PlainLyrics(l.text)
                        Lyrics.None -> StatePanel(Symbols.Lyrics, stringResource(R.string.lyrics_empty_title), stringResource(R.string.lyrics_empty_body))
                    }
                }
            }
            RowDivider()
            Column(Modifier.padding(top = Space.md), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                LyricsSeek(position, durationMs, onSeek = ::seekTo, onScrub = { f ->
                    if (f != null) scrubMs = SeekMath.positionMs(f, durationMs) else if (pendingSeek == null) scrubMs = null
                })
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Space.xl, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton48(Symbols.SkipPreviousFilled, stringResource(R.string.action_previous), actions::previous, iconSize = 28.dp, tint = MyoonColors.TextPrimary)
                    IconButton48(
                        if (isPlaying) Symbols.PauseFilled else Symbols.PlayArrowFilled,
                        stringResource(if (isPlaying) R.string.action_pause else R.string.action_play),
                        actions::togglePlay,
                        iconSize = 28.dp,
                        tint = MyoonColors.OnPrimary,
                        size = 56.dp,
                        background = Modifier.background(MyoonColors.Primary, CircleShape),
                        animateIcon = true,
                    )
                    IconButton48(Symbols.SkipNextFilled, stringResource(R.string.action_next), actions::next, iconSize = 28.dp, tint = MyoonColors.TextPrimary)
                }
            }
        }
    }
}

/** The Pemutar seek bar (48 dp touch band); only this scope reads the position tick. */
@Composable
private fun LyricsSeek(position: State<Long>, durationMs: Long, onSeek: (Long) -> Unit, onScrub: (Float?) -> Unit) {
    val positionMs = position.value
    WavySeekBar(
        progress = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f,
        onSeek = { onSeek(SeekMath.positionMs(it, durationMs)) },
        description = stringResource(R.string.a11y_seek),
        valueText = stringResource(R.string.a11y_time_of, formatDuration(positionMs), formatDuration(durationMs)),
        onScrub = onScrub,
    )
}

@Composable
private fun LoadingLines(modifier: Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
        listOf(0.8f, 0.6f, 0.83f, 0.66f).forEach {
            SkeletonBlock(Modifier.fillMaxWidth(it).height(24.dp), RoundedCornerShape(Radius.sm))
        }
    }
}

/** "Lirik tidak tersinkronisasi" label and the text in section-heading size. */
@Composable
private fun PlainLyrics(text: String) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = Space.xl),
        verticalArrangement = Arrangement.spacedBy(Space.lg),
    ) {
        Text(stringResource(R.string.lyrics_unsynced), style = MyoonType.LabelMd, color = MyoonColors.TextSecondary)
        Text(text, style = MyoonType.SectionHeading.copy(lineHeight = MyoonType.SectionHeading.fontSize * 1.625f), color = MyoonColors.TextPrimary)
    }
}

/**
 * Synced lines, shared by Lirik and the "Pratinjau lirik" card. The sung line is held at
 * [anchor] px from the top of the list (Lirik: a third down; the card: the second slot).
 *
 * The list glides to each new line over [GLIDE_MS]. The sung line brightens (40 % to full)
 * and grows a little over [LINE_MS] while the one before fades back, all in the draw
 * phase: a line change recomposes only the two lines involved, and the position tick
 * reaches nothing else. A new song, or a jump too far to glide (a seek, a return after
 * scrolling away), fades out, moves and fades back in instead of sliding a long way.
 * While the listener scrolls (Lirik only), the list stops following and picks up again
 * [RESUME_MS] after it comes to rest.
 *
 * [singleLine] gives every line one fixed-height row, cut with an ellipsis, so the list
 * (and the card around it) keeps its height whatever the lines are.
 */
@Composable
internal fun SyncedLines(
    lines: List<LyricLine>,
    position: State<Long>,
    style: TextStyle,
    modifier: Modifier = Modifier,
    spacing: Dp = Space.xl,
    contentPadding: PaddingValues = PaddingValues(vertical = Space.xl),
    singleLine: Boolean = false,
    anchor: (viewportPx: Int, rowPx: Int) -> Int = { viewport, _ -> viewport / 3 },
    onSeek: ((Long) -> Unit)? = null,
) {
    val shown = remember(lines) { lines.filter { it.text.isNotBlank() } }
    val active by remember(shown) { derivedStateOf { LrcParser.activeIndex(shown, position.value) } }
    val listState = rememberLazyListState()
    var userHold by remember { mutableStateOf(false) }
    // Hidden until the first placement, so the list never shows at the top and then jumps.
    val veil = remember { Animatable(0f) }
    val density = LocalDensity.current
    val rowHeight = with(density) { style.lineHeight.toDp() }
    val rowPx = with(density) { (rowHeight + spacing).roundToPx() }
    LaunchedEffect(listState) {
        var resume: Job? = null
        listState.interactionSource.interactions.collect { i ->
            when (i) {
                is DragInteraction.Start -> {
                    resume?.cancel()
                    userHold = true
                }
                is DragInteraction.Stop, is DragInteraction.Cancel -> {
                    resume?.cancel()
                    resume = launch {
                        snapshotFlow { listState.isScrollInProgress }.first { !it }
                        delay(RESUME_MS)
                        userHold = false
                    }
                }
            }
        }
    }
    LaunchedEffect(shown) {
        snapshotFlow { listState.layoutInfo.viewportSize.height }.first { it > 0 }
        val at = { anchor(listState.layoutInfo.viewportSize.height, rowPx) }
        listState.bringTo(active.coerceAtLeast(0), at(), animate = false)
        veil.animateTo(1f, tween(FADE_IN_MS))
        snapshotFlow { active.coerceAtLeast(0) to userHold }.collectLatest { (target, hold) ->
            if (hold) return@collectLatest
            if (listState.glidable(target, at())) {
                listState.bringTo(target, at(), animate = true)
            } else {
                veil.animateTo(0f, tween(FADE_OUT_MS))
                listState.bringTo(target, at(), animate = false)
                veil.animateTo(1f, tween(FADE_IN_MS))
            }
        }
    }
    LazyColumn(
        state = listState,
        modifier = modifier.graphicsLayer { alpha = veil.value },
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(spacing),
        userScrollEnabled = onSeek != null,
    ) {
        itemsIndexed(shown, key = { i, l -> "$i:${l.timeMs}" }) { i, line ->
            val isActive by remember(i) { derivedStateOf { active == i } }
            val lit = animateFloatAsState(if (isActive) 1f else 0f, tween(LINE_MS), label = "lyricLit")
            BasicText(
                line.text,
                style = style,
                color = { MyoonColors.TextPrimary.copy(alpha = 0.4f + 0.6f * lit.value) },
                maxLines = if (singleLine) 1 else Int.MAX_VALUE,
                overflow = if (singleLine) TextOverflow.Ellipsis else TextOverflow.Clip,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (singleLine) Modifier.height(rowHeight) else Modifier)
                    .then(
                        if (onSeek == null) Modifier else Modifier.pressClickable(role = Role.Button, pressedScale = PressScale.Wide) {
                            userHold = false
                            onSeek(line.timeMs)
                        },
                    )
                    .graphicsLayer {
                        val grow = 1f + (ACTIVE_SCALE - 1f) * lit.value
                        scaleX = grow
                        scaleY = grow
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    },
            )
        }
    }
}

/** True when line [index] is on screen and less than a viewport away from [anchor]: close enough to glide. */
private fun LazyListState.glidable(index: Int, anchor: Int): Boolean {
    val item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return false
    return kotlin.math.abs(item.offset - anchor) < layoutInfo.viewportSize.height
}

/** Puts line [index] at [anchor] px from the top: gliding when asked, else at once. */
private suspend fun LazyListState.bringTo(index: Int, anchor: Int, animate: Boolean) {
    if (layoutInfo.visibleItemsInfo.none { it.index == index }) scrollToItem(index)
    val item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return
    val delta = (item.offset - anchor).toFloat()
    if (delta == 0f) return
    if (animate) animateScrollBy(delta, tween(GLIDE_MS, easing = FastOutSlowInEasing)) else scrollBy(delta)
}

private const val FADE_OUT_MS = 120
private const val FADE_IN_MS = 220
private const val LINE_MS = 380
private const val GLIDE_MS = 460
private const val RESUME_MS = 3_000L
private const val ACTIVE_SCALE = 1.03f
private const val PREVIEW_ROWS = 4

/**
 * "Pratinjau lirik" card in Pemutar, always shown: four lines around the sung one
 * (or the first four) with "Tampilkan lirik"; while loading, skeleton lines; without
 * lyrics, a short note; after a failure, the note and "Coba lagi".
 */
@Composable
fun LyricsPreviewCard(state: LyricsUiState, position: State<Long>, onOpen: () -> Unit, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().silverGlass(RoundedCornerShape(Radius.x2l)).padding(Space.lg),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Text(stringResource(R.string.lyrics_preview), style = MyoonType.TitleLg, color = MyoonColors.TextPrimary)
        when (state) {
            is LyricsUiState.Ready -> when (val lyrics = state.lyrics) {
                is Lyrics.Synced -> {
                    // Four fixed one-line rows, the sung line in the second: the card keeps its
                    // height. Same lines as Lirik; a new song starts a fresh list (fades in).
                    val style = MyoonType.SectionHeading
                    val rows = with(LocalDensity.current) { style.lineHeight.toDp() } * PREVIEW_ROWS + Space.sm * (PREVIEW_ROWS - 1)
                    key(state.trackId) {
                        SyncedLines(
                            lyrics.lines,
                            position,
                            style,
                            Modifier.fillMaxWidth().height(rows),
                            spacing = Space.sm,
                            contentPadding = PaddingValues(0.dp),
                            singleLine = true,
                            anchor = { _, row -> row },
                        )
                    }
                    PillButton(stringResource(R.string.lyrics_show), onOpen, style = PillStyle.Primary, horizontalPadding = Space.lg, minHeight = 44.dp)
                }
                is Lyrics.Plain -> {
                    PreviewLines(remember(lyrics) { lyrics.text.lines().filter { it.isNotBlank() }.take(PREVIEW_ROWS) })
                    PillButton(stringResource(R.string.lyrics_show), onOpen, style = PillStyle.Primary, horizontalPadding = Space.lg, minHeight = 44.dp)
                }
                Lyrics.None -> CardNote(Symbols.Lyrics, stringResource(R.string.lyrics_empty_title), stringResource(R.string.lyrics_empty_body))
            }
            is LyricsUiState.Failed -> {
                CardNote(Symbols.Error, stringResource(R.string.lyrics_failed_title), stringResource(R.string.lyrics_failed_body), MyoonColors.Error)
                PillButton(stringResource(R.string.action_retry), onRetry, style = PillStyle.Secondary, horizontalPadding = Space.lg, minHeight = 44.dp)
            }
            is LyricsUiState.Loading, LyricsUiState.Idle -> {
                // Same height as the lines and the button, so a song change does not move Pemutar.
                val row = with(LocalDensity.current) { MyoonType.SectionHeading.lineHeight.toDp() }
                Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    listOf(0.8f, 0.6f, 0.7f, 0.5f).forEach {
                        Box(Modifier.height(row), contentAlignment = Alignment.CenterStart) {
                            SkeletonBlock(Modifier.fillMaxWidth(it).height(20.dp), RoundedCornerShape(Radius.sm))
                        }
                    }
                }
                Box(Modifier.height(44.dp))
            }
        }
    }
}

@Composable
private fun PreviewLines(lines: List<String>) {
    // Unsynced lyrics: the first lines, one row each, like the synced card.
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        lines.forEach { l ->
            Text(l, style = MyoonType.SectionHeading, color = MyoonColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun CardNote(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, body: String, tint: Color = MyoonColors.TextSecondary) {
    Row(horizontalArrangement = Arrangement.spacedBy(Space.md), verticalAlignment = Alignment.Top) {
        androidx.compose.material3.Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp))
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Text(title, style = MyoonType.SongTitle, color = MyoonColors.TextPrimary)
            Text(body, style = MyoonType.BodyMd, color = MyoonColors.TextSecondary)
        }
    }
}
