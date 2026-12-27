// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.lyrics

import com.lumierexx.myoon.ui.components.PageSwap
import com.lumierexx.myoon.ui.components.shown
import com.lumierexx.myoon.core.playback.SoundPrint
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithContent
import com.lumierexx.myoon.ui.components.screenOver
import com.lumierexx.myoon.ui.components.CoverGlow
import com.lumierexx.myoon.ui.components.FilterChip
import com.lumierexx.myoon.ui.theme.IconSize
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import com.lumierexx.myoon.ui.components.formatDuration
import com.lumierexx.myoon.ui.components.SeekMath
import com.lumierexx.myoon.ui.components.SeekBar
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.core.lyrics.LrcParser
import com.lumierexx.myoon.core.lyrics.LyricLine
import com.lumierexx.myoon.core.lyrics.SongLyrics
import com.lumierexx.myoon.core.lyrics.Lyrics
import com.lumierexx.myoon.core.lyrics.LyricsOption
import com.lumierexx.myoon.ui.components.ChangingArtwork
import com.lumierexx.myoon.ui.components.rememberSwap
import com.lumierexx.myoon.ui.components.IconButton48
import com.lumierexx.myoon.ui.components.OneLine
import com.lumierexx.myoon.ui.components.SkeletonBlock
import com.lumierexx.myoon.ui.components.StatePanel
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.player.QueueEntry
import com.lumierexx.myoon.ui.theme.Motion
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

    /** The lines come [ms] later than now, or earlier when negative. */
    fun shift(ms: Long)

    /** Shows other lyrics for this song; [choose] takes one, or none of them (null). */
    fun openChoice()
    fun choose(option: LyricsOption?)
    fun closeChoice()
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
    /** Other lyrics to choose from, while the listener does. */
    choice: LyricsChoice? = null,
    /** Pulls the screen back down, on the header. */
    pull: Modifier = Modifier,
    /** As in Pemutar: the shape of the seek bar and the bass for the light. */
    soundPrint: State<SoundPrint?>? = null,
    beat: (() -> Float)? = null,
    /** Where the song is at this very moment, for the light in the words. */
    now: () -> Long = { position.value },
) {
    // While the bar is dragged (or a seek is on its way), the lines follow that time.
    var scrubMs by remember { mutableStateOf<Long?>(null) }
    val barPosition = remember(position) { derivedStateOf { scrubMs ?: position.value } }
    // Lyrics still belonging to the previous song (right after a skip) count as loading.
    val song = (lyrics as? LyricsUiState.Ready)?.takeIf { it.trackId == current.mediaId }?.song
    val shiftMs = song?.shiftMs ?: 0
    val linePosition = lyricsTime(barPosition, shiftMs)
    var fixing by remember(current.mediaId) { mutableStateOf(false) }
    // On a phone lying on its side there is room beside the tabs, and hardly any above the seek bar.
    val beside = LocalConfiguration.current.screenHeightDp < LOW_DP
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
                Brush.verticalGradient(listOf(MyoonColors.Surface.copy(alpha = 0.35f), MyoonColors.Surface.copy(alpha = 0.55f))),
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
                    IconButton48(Symbols.KeyboardArrowDown, stringResource(R.string.lyrics_back), actions::close, iconSize = IconSize.button)
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        ChangingArtwork(current.artworkUrl, Modifier.size(36.dp), RoundedCornerShape(Radius.sm))
                        val name = rememberSwap(current.shown)
                        Column(name.modifier) {
                            OneLine(name.shown.title, MyoonType.SongTitle, MyoonColors.TextPrimary)
                            OneLine(name.shown.artist, MyoonType.ArtistName, MyoonColors.TextSecondary)
                        }
                    }
                }
                if (queue != null) {
                    Row(Modifier.padding(top = Space.md), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        FilterChip(stringResource(R.string.card_lyrics), !showQueue) { onShowQueue(false) }
                        FilterChip(stringResource(R.string.card_queue), showQueue) { onShowQueue(true) }
                        if (!showQueue && song != null && song.lyrics != Lyrics.None) {
                            if (fixing && beside) LyricsFix(song, actions, Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
                            IconButton48(
                                Symbols.Tune,
                                stringResource(if (fixing) R.string.a11y_lyrics_fix_close else R.string.a11y_lyrics_fix),
                                { fixing = !fixing },
                                iconSize = IconSize.button,
                                tint = if (fixing) MyoonColors.TextPrimary else MyoonColors.TextSecondary,
                            )
                        }
                    }
                }
            }
            PageSwap(showQueue && queue != null, Modifier.weight(1f).fillMaxWidth(), solid = false) { ofQueue ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                    when {
                        ofQueue && queue != null -> queue(Modifier.fillMaxSize().padding(top = Space.sm))
                        lyrics is LyricsUiState.Failed && lyrics.trackId == current.mediaId -> StatePanel(
                            Symbols.Error,
                            stringResource(R.string.lyrics_failed_title),
                            stringResource(R.string.lyrics_failed_body),
                            iconTint = MyoonColors.Error,
                            action = stringResource(R.string.action_retry) to actions::retry,
                        )
                        song == null -> LoadingLines(Modifier.padding(vertical = Space.xl))
                        else -> when (val l = song.lyrics) {
                            // Keyed by song: a new song starts with a fresh list and scroll position.
                            is Lyrics.Synced -> key(current.mediaId) {
                                SyncedLines(
                                    l.lines,
                                    linePosition,
                                    wordTime(linePosition, running = l.hasWords && isPlaying && scrubMs == null && !wordsStill()) { now() - shiftMs },
                                    source(song),
                                    Modifier.fillMaxWidth().fillMaxHeight().fadingEdges(),
                                    onSeek = { seekTo((it + shiftMs).coerceAtLeast(0)) },
                                )
                            }
                            is Lyrics.Plain -> PlainLyrics(l.text, source(song))
                            Lyrics.None -> StatePanel(
                                Symbols.Lyrics,
                                stringResource(R.string.lyrics_empty_title),
                                stringResource(R.string.lyrics_empty_body),
                                action = stringResource(R.string.lyrics_search) to actions::openChoice,
                            )
                        }
                    }
                }
            }
            AnimatedVisibility(
                fixing && !beside && !showQueue && song != null && song.lyrics != Lyrics.None,
                enter = fadeIn(Motion.small()) + expandVertically(Motion.small()),
                exit = fadeOut(Motion.small()) + shrinkVertically(Motion.small()),
            ) { if (song != null) LyricsFix(song, actions, Modifier.fillMaxWidth().padding(top = Space.md)) }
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
    if (choice != null) LyricsChoiceSheet(choice, song?.lyrics ?: Lyrics.None, durationMs, actions)
}

/** The Pemutar seek bar (48 dp touch band); only this scope reads the position tick. */
@Composable
private fun LyricsSeek(position: State<Long>, durationMs: Long, soundPrint: State<SoundPrint?>?, onSeek: (Long) -> Unit, onScrub: (Float?) -> Unit) {
    val positionMs = position.value
    SeekBar(
        progress = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f,
        onSeek = { if (durationMs > 0) onSeek(SeekMath.positionMs(it, durationMs)) },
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

/** Where the lyrics come from, after their last line. */
@Composable
private fun source(song: SongLyrics) = stringResource(if (song.fromFile) R.string.lyrics_from_file else R.string.lyrics_source)

/** "Lirik tidak tersinkronisasi" label and the text in section-heading size. */
@Composable
private fun PlainLyrics(text: String, source: String) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = Space.xl),
        verticalArrangement = Arrangement.spacedBy(Space.lg),
    ) {
        Text(stringResource(R.string.lyrics_unsynced), style = MyoonType.LabelMd, color = MyoonColors.TextSecondary)
        Text(text, style = MyoonType.SectionHeading.copy(lineHeight = MyoonType.SectionHeading.fontSize * 1.625f), color = MyoonColors.TextPrimary)
        Text(source, style = MyoonType.LabelMd, color = MyoonColors.TextSecondary)
    }
}

/**
 * Lirik's synced lines. The sung line is held a third down the list.
 *
 * The list glides to each new line in the time of a [Motion.screen]. The sung line brightens ([QUIET] to full)
 * and grows a little over [LINE_MS] while the one before fades back, all in the draw
 * phase: a line change recomposes only the two lines involved, and the position tick
 * reaches nothing else. A new song, or a jump too far to glide (a seek, a return after
 * scrolling away), fades out, moves and fades back in instead of sliding a long way.
 * While the listener scrolls, the list stops following and picks up again [RESUME_MS] after it
 * comes to rest.
 *
 * A line with times for its words waits a little brighter than the others while the light goes
 * through it, word by word at [wordPosition]. One without them lights up whole.
 */
@Composable
private fun SyncedLines(
    lines: List<LyricLine>,
    position: State<Long>,
    wordPosition: State<Long>,
    source: String,
    modifier: Modifier = Modifier,
    onSeek: (Long) -> Unit,
) {
    val shown = remember(lines) { lines.filter { it.text.isNotBlank() } }
    val active by remember(shown) { derivedStateOf { LrcParser.activeIndex(shown, position.value) } }
    val still = wordsStill()
    val listState = rememberLazyListState()
    var userHold by remember { mutableStateOf(false) }
    // Hidden until the first placement, so the list never shows at the top and then jumps.
    val veil = remember { Animatable(0f) }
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
        val at = { listState.layoutInfo.viewportSize.height / 3 }
        listState.bringTo(active.coerceAtLeast(0), at(), animate = false)
        veil.animateTo(1f, Motion.small())
        snapshotFlow { active.coerceAtLeast(0) to userHold }.collectLatest { (target, hold) ->
            if (hold) return@collectLatest
            if (listState.glidable(target, at())) {
                listState.bringTo(target, at(), animate = true)
            } else {
                veil.animateTo(0f, Motion.small())
                listState.bringTo(target, at(), animate = false)
                veil.animateTo(1f, Motion.small())
            }
        }
    }
    LazyColumn(
        state = listState,
        modifier = modifier.graphicsLayer { alpha = veil.value },
        contentPadding = PaddingValues(vertical = Space.xl),
        verticalArrangement = Arrangement.spacedBy(Space.xl),
    ) {
        itemsIndexed(shown, key = { i, l -> "$i:${l.timeMs}" }) { i, line ->
            val isActive by remember(i) { derivedStateOf { active == i } }
            val lit = animateFloatAsState(if (isActive) 1f else 0f, Motion.screen(), label = "lyricLit")
            val byWord = line.words.isNotEmpty()
            val light by remember(line, still) { derivedStateOf { WordLight.of(line, wordPosition.value, still) } }
            var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
            BasicText(
                line.text,
                style = MyoonType.LyricActive,
                color = { MyoonColors.TextPrimary.copy(alpha = QUIET + ((if (byWord) WAITING else 1f) - QUIET) * lit.value) },
                onTextLayout = { if (byWord) layout = it },
                modifier = Modifier
                    // Room for the sung line to grow into.
                    .fillMaxWidth(1f / ACTIVE_SCALE)
                    .pressClickable(role = Role.Button, pressedScale = PressScale.Wide) {
                        userHold = false
                        onSeek(line.timeMs)
                    }
                    .graphicsLayer {
                        val grow = 1f + (ACTIVE_SCALE - 1f) * lit.value
                        scaleX = grow
                        scaleY = grow
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    }
                    .drawWithContent {
                        drawContent()
                        // Asks where the light is only in the line being sung and the one it leaves.
                        if (byWord && lit.value > 0f) layout?.let { text -> light?.let { drawLit(text, line, it, MyoonColors.TextPrimary, lit.value) } }
                    },
            )
        }
        item { Text(source, style = MyoonType.LabelMd, color = MyoonColors.TextSecondary) }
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
    if (animate) animateScrollBy(delta, Motion.screen()) else scrollBy(delta)
}

private const val RESUME_MS = 3_000L
private const val ACTIVE_SCALE = 1.14f

/** Lower than this, the screen is one lying on its side. */
private const val LOW_DP = 480

/** Brightness of the lines that are not being sung. */
private const val QUIET = 0.4f

/** Brightness of the words in the sung line that are still to come. */
internal const val WAITING = 0.5f
