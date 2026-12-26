// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.lyrics

import com.lumierexx.myoon.core.playback.SoundPrint
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithContent
import com.lumierexx.myoon.ui.components.screenOver
import com.lumierexx.myoon.ui.components.CoverGlow
import com.lumierexx.myoon.ui.components.FilterChip
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import com.lumierexx.myoon.ui.components.formatDuration
import com.lumierexx.myoon.ui.components.SeekMath
import com.lumierexx.myoon.ui.components.SeekBar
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
import com.lumierexx.myoon.ui.components.RowDivider
import com.lumierexx.myoon.ui.components.SkeletonBlock
import com.lumierexx.myoon.ui.components.StatePanel
import com.lumierexx.myoon.ui.components.Symbols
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
    /** The queue, shown instead of the lyrics while [showQueue]. */
    queue: (@Composable (Modifier) -> Unit)? = null,
    showQueue: Boolean = false,
    onShowQueue: (Boolean) -> Unit = {},
    /** Pulls the screen back down, on the header. */
    pull: Modifier = Modifier,
    /** As in Pemutar: the shape of the seek bar and the bass for the light. */
    soundPrint: State<SoundPrint?>? = null,
    beat: (() -> Float)? = null,
) {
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
    val name = stringResource(if (showQueue) R.string.card_queue else R.string.card_lyrics)
    Box(modifier.fillMaxSize().background(MyoonColors.Surface).screenOver(name)) {
        // The same light as Pemutar, darker, so the card grows into it without a break.
        CoverGlow(current.artworkUrl, playing = isPlaying, modifier = Modifier.matchParentSize(), beat = beat)
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(listOf(MyoonColors.Surface.copy(alpha = 0.55f), MyoonColors.Surface.copy(alpha = 0.78f))),
            ),
        )
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = Space.page, vertical = Space.lg),
        ) {
            Column(pull) {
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
                if (queue != null) {
                    Row(Modifier.padding(top = Space.md), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        FilterChip(stringResource(R.string.card_lyrics), !showQueue) { onShowQueue(false) }
                        FilterChip(stringResource(R.string.card_queue), showQueue) { onShowQueue(true) }
                    }
                }
            }
            if (showQueue && queue != null) queue(Modifier.weight(1f).fillMaxWidth().padding(top = Space.sm))
            else Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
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
                            SyncedLines(l.lines, linePosition, MyoonType.LyricActive, Modifier.fillMaxWidth().fillMaxHeight().fadingEdges(), onSeek = ::seekTo)
                        }
                        is Lyrics.Plain -> PlainLyrics(l.text)
                        Lyrics.None -> StatePanel(Symbols.Lyrics, stringResource(R.string.lyrics_empty_title), stringResource(R.string.lyrics_empty_body))
                    }
                }
            }
            RowDivider()
            Column(Modifier.padding(top = Space.md), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                LyricsSeek(position, durationMs, soundPrint, onSeek = ::seekTo, onScrub = { f ->
                    if (f != null) scrubMs = SeekMath.positionMs(f, durationMs) else if (pendingSeek == null) scrubMs = null
                })
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Space.xl, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton48(Symbols.PreviousRound, stringResource(R.string.action_previous), actions::previous, haptic = true, iconSize = 32.dp, tint = MyoonColors.TextPrimary, size = 56.dp)
                    IconButton48(
                        if (isPlaying) Symbols.PauseRound else Symbols.PlayRound,
                        stringResource(if (isPlaying) R.string.action_pause else R.string.action_play),
                        actions::togglePlay,
                        iconSize = 44.dp,
                        tint = MyoonColors.TextPrimary,
                        size = 64.dp,
                        animateIcon = true,
                    )
                    IconButton48(Symbols.NextRound, stringResource(R.string.action_next), actions::next, haptic = true, iconSize = 32.dp, tint = MyoonColors.TextPrimary, size = 56.dp)
                }
            }
        }
    }
}

/** The Pemutar seek bar (48 dp touch band); only this scope reads the position tick. */
@Composable
private fun LyricsSeek(position: State<Long>, durationMs: Long, soundPrint: State<SoundPrint?>?, onSeek: (Long) -> Unit, onScrub: (Float?) -> Unit) {
    val positionMs = position.value
    SeekBar(
        progress = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f,
        onSeek = { onSeek(SeekMath.positionMs(it, durationMs)) },
        description = stringResource(R.string.a11y_seek),
        valueText = stringResource(R.string.a11y_time_of, formatDuration(positionMs), formatDuration(durationMs)),
        print = soundPrint?.value,
        durationMs = durationMs,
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
 * Synced lines, shared by Lirik and the card in Pemutar. The sung line is held at
 * [anchor] px from the top of the list (Lirik: a third down; the card shows only that line).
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
                    // Room for the sung line to grow into.
                    .fillMaxWidth(if (singleLine) 1f else 1f / ACTIVE_SCALE)
                    .then(if (singleLine) Modifier.height(rowHeight) else Modifier)
                    .then(
                        if (onSeek == null) Modifier else Modifier.pressClickable(role = Role.Button, pressedScale = PressScale.Wide) {
                            userHold = false
                            onSeek(line.timeMs)
                        },
                    )
                    .graphicsLayer {
                        val grow = if (singleLine) 1f else 1f + (ACTIVE_SCALE - 1f) * lit.value
                        scaleX = grow
                        scaleY = grow
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    },
            )
        }
    }
}

/** Lines fade out at the top and bottom edge instead of being cut. */
private fun Modifier.fadingEdges(edge: Dp = 32.dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val e = edge.toPx().coerceAtMost(size.height / 2)
        val band = Size(size.width, e)
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), 0f, e), size = band, blendMode = BlendMode.DstIn)
        val bottom = size.height - e
        drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), bottom, size.height), Offset(0f, bottom), band, blendMode = BlendMode.DstIn)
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
private const val ACTIVE_SCALE = 1.14f

/**
 * The card looking in at the bottom of Pemutar: the sung line (or what there is to say about
 * the lyrics) and the queue button. A tap or a pull opens Lirik; a second edge behind it
 * hints at the queue. It keeps its height whatever it shows.
 */
@Composable
fun LyricsPeek(state: LyricsUiState, position: State<Long>, height: Dp, onOpen: () -> Unit, onQueue: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(topStart = Radius.x2l, topEnd = Radius.x2l)
    Box(modifier.fillMaxWidth().padding(horizontal = PEEK_MARGIN)) {
        Box(
            Modifier.matchParentSize().padding(horizontal = Space.lg)
                .background(MyoonColors.TextPrimary.copy(alpha = 0.07f), shape),
        )
        Column(
            Modifier
                .padding(top = PEEK_EDGE)
                .fillMaxWidth()
                .silverGlass(shape)
                .pressClickable(pressedScale = PressScale.Wide, role = Role.Button, onClickLabel = stringResource(R.string.card_open), onClick = onOpen)
                .navigationBarsPadding()
                .height(height - PEEK_EDGE)
                .padding(start = Space.lg, end = Space.sm),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(top = Space.sm).size(32.dp, 4.dp).background(MyoonColors.TextPrimary.copy(alpha = 0.3f), CircleShape))
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Text(stringResource(R.string.card_lyrics), style = MyoonType.LabelMd, color = MyoonColors.TextSecondary)
                    PeekLine(state, position)
                }
                IconButton48(Symbols.QueueMusic, stringResource(R.string.queue_open), onQueue, iconSize = 24.dp, tint = MyoonColors.TextPrimary)
            }
        }
    }
}

private val PEEK_MARGIN = Space.md

/** How far the edge behind the card looks out above it. */
private val PEEK_EDGE = 7.dp

/** The card itself inside the [slot] it was given: what Lirik grows out of. */
internal fun Density.peekCard(slot: Rect): Rect =
    Rect(slot.left + PEEK_MARGIN.toPx(), slot.top + PEEK_EDGE.toPx(), slot.right - PEEK_MARGIN.toPx(), slot.bottom)

@Composable
private fun PeekLine(state: LyricsUiState, position: State<Long>) {
    val style = MyoonType.TitleLg
    val row = with(LocalDensity.current) { style.lineHeight.toDp() }
    val synced = ((state as? LyricsUiState.Ready)?.lyrics as? Lyrics.Synced)
    if (synced != null) {
        // Same lines as Lirik; a new song starts a fresh list (fades in).
        key((state as LyricsUiState.Ready).trackId) {
            SyncedLines(
                synced.lines, position, style, Modifier.fillMaxWidth().height(row),
                spacing = Space.sm, contentPadding = PaddingValues(0.dp), singleLine = true, anchor = { _, _ -> 0 },
            )
        }
        return
    }
    Box(Modifier.fillMaxWidth().height(row), contentAlignment = Alignment.CenterStart) {
        when (state) {
            is LyricsUiState.Loading, LyricsUiState.Idle -> SkeletonBlock(Modifier.fillMaxWidth(0.7f).height(16.dp), RoundedCornerShape(Radius.sm))
            is LyricsUiState.Failed -> OneLine(stringResource(R.string.lyrics_failed_title), style, MyoonColors.TextSecondary)
            is LyricsUiState.Ready -> when (val l = state.lyrics) {
                is Lyrics.Plain -> OneLine(remember(l) { l.text.lines().firstOrNull { it.isNotBlank() }.orEmpty() }, style, MyoonColors.TextPrimary)
                else -> OneLine(stringResource(R.string.lyrics_empty_title), style, MyoonColors.TextSecondary)
            }
        }
    }
}
