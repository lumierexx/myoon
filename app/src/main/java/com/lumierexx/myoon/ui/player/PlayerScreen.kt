// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.player

import com.lumierexx.myoon.ui.components.pressClickable
import com.lumierexx.myoon.ui.components.PressScale

import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.BlendMode
import com.lumierexx.myoon.ui.components.CoverGlow
import com.lumierexx.myoon.ui.components.LiquidGlass
import com.lumierexx.myoon.ui.components.rememberPageBackdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import kotlinx.coroutines.delay
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import com.lumierexx.myoon.R
import com.lumierexx.myoon.core.model.Covers
import com.lumierexx.myoon.ui.components.MenuItem
import com.lumierexx.myoon.ui.components.MyoonMenu
import com.lumierexx.myoon.ui.components.Artwork
import com.lumierexx.myoon.ui.components.IconButton48
import com.lumierexx.myoon.ui.components.LocalGlass
import com.lumierexx.myoon.ui.components.OneLine
import com.lumierexx.myoon.ui.components.DeviceSongProblem
import com.lumierexx.myoon.ui.components.PlaybackErrorCard
import com.lumierexx.myoon.ui.components.RowDivider
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.components.rememberCoverAccent
import com.lumierexx.myoon.ui.components.WavySeekBar
import com.lumierexx.myoon.ui.components.formatDuration
import com.lumierexx.myoon.ui.library.MyoonSheet
import com.lumierexx.myoon.ui.library.SheetFrame
import com.lumierexx.myoon.ui.library.SheetRow
import com.lumierexx.myoon.ui.components.silverGlass
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Radius
import com.lumierexx.myoon.ui.theme.Space
import com.lumierexx.myoon.ui.library.PlaylistNameDialog

/** Callbacks of the Pemutar screen. */
interface PlayerActions {
    fun close()
    fun togglePlay()
    fun next()
    fun previous()
    /** Goes to this place in the queue without starting a paused player. */
    fun skipTo(index: Int)
    fun seekToFraction(fraction: Float)
    fun toggleShuffle()
    fun cycleRepeat()
    fun playQueueItem(index: Int)
    fun removeQueueItem(index: Int)
    fun setSleepTimer(option: SleepTimerOption)
    fun retry()
    fun dismissError()
    fun toggleLiked()
    /** Opens the app-wide "Tambahkan ke Playlist" sheet for the current song. */
    fun addToPlaylist()
    /** "Simpan sebagai playlist": a new local playlist from the queue as it is now. */
    fun saveQueue(name: String)
    /** Artist page of the current song. */
    fun openArtist()
    fun openEqualizer()
}

private enum class Sheet { None, Queue, Timer }

/**
 * Pemutar: full-bleed artwork hero fading into obsidian, wavy seek bar,
 * primary controls and a utility row. No dock here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    state: PlayerUiState,
    position: State<Long>,
    liked: Boolean,
    actions: PlayerActions,
    modifier: Modifier = Modifier,
    /** Set when the current song is a file on the phone that cannot be opened. */
    deviceProblem: DeviceSongProblem? = null,
    /** Opening out of the mini player and being pulled back down; null: always fully open. */
    motion: PlayerMotion? = null,
    onRelease: (velocityY: Float) -> Unit = {},
    /** "Pratinjau lirik" card under the utility row; empty when the song has no lyrics. */
    lyricsCard: @Composable () -> Unit = {},
) {
    val current = state.current
    var sheet by rememberSaveable { mutableStateOf(Sheet.None) }
    val context = LocalContext.current
    // Atmosphere (tint and first wave) follows the cover; controls stay silver.
    val atmosphere = rememberCoverAccent(current?.artworkUrl)

    val open = { motion?.progress ?: 1f }
    // Controls appear once the cover has left its place in the mini player.
    val reveal = Modifier.graphicsLayer { alpha = ((open() - 0.3f) / 0.5f).coerceIn(0f, 1f) }
    val release by rememberUpdatedState(onRelease)
    val pullDown = remember(motion) { motion?.let { m -> PullDown(m) { release(it) } } }
    // A new song (or another place in the queue) starts with a centred cover.
    val swipe = remember(state.currentIndex, current?.mediaId) { CoverSwipe() }

    // Liquid glass: the lyrics card refracts the moving background, the round buttons the cover.
    val outerGlass = LocalGlass.current
    val liquidOn = LiquidGlass.available(outerGlass.lightMode) && outerGlass.liquid != null
    val backgroundBackdrop = rememberPageBackdrop()
    val heroBackdrop = rememberPageBackdrop()
    Box(modifier.fillMaxSize().background(MyoonColors.Surface)) {
        Box(Modifier.matchParentSize().then(if (liquidOn) Modifier.layerBackdrop(backgroundBackdrop) else Modifier)) {
            // Moving wash of the cover's colours behind everything, with a scrim for the controls.
            CoverGlow(current?.artworkUrl, playing = state.isPlaying, modifier = Modifier.matchParentSize())
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(
                        0f to MyoonColors.Surface.copy(alpha = 0.25f),
                        0.5f to MyoonColors.Surface.copy(alpha = 0.55f),
                        1f to MyoonColors.Surface.copy(alpha = 0.85f),
                    ),
                ),
            )
        }
        CompositionLocalProvider(LocalGlass provides outerGlass.copy(liquid = if (liquidOn) backgroundBackdrop else null, lens = false)) {

        Column(
            Modifier
                .fillMaxSize()
                .then(if (pullDown != null) Modifier.nestedScroll(pullDown) else Modifier)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding(),
        ) {
            Box(Modifier.fillMaxWidth().height(380.dp).swipeCover(state, swipe, actions::skipTo)) {
                val heroHaze = rememberHazeState()
                Hero(state, swipe, open, { motion?.coverStart }, heroHaze, if (liquidOn) heroBackdrop else null)
                // Cover-sampled tint, 520 dp: over the artwork, under the controls (HTML z-order).
                Box(
                    Modifier
                        .fillMaxWidth()
                        .wrapContentHeight(Alignment.Top, unbounded = true)
                        .requiredHeight(520.dp)
                        .then(reveal)
                        .background(Brush.verticalGradient(listOf(atmosphere.copy(alpha = 0.14f), MyoonColors.Surface.copy(alpha = 0f)))),
                )
                HeroOverlay(
                    state, liked, actions, heroHaze, if (liquidOn) heroBackdrop else null, reveal,
                    options = listOfNotNull(
                        MenuItem(stringResource(R.string.action_add_to_playlist), Symbols.PlaylistAdd) { actions.addToPlaylist() },
                        MenuItem(
                            stringResource(if (liked) R.string.action_unlike else R.string.action_like),
                            if (liked) Symbols.FavoriteFilled else Symbols.Favorite,
                        ) { actions.toggleLiked() },
                        current?.takeIf { it.shareUrl != null }?.let { track ->
                            MenuItem(stringResource(R.string.share), Symbols.Share) { shareTrack(context, track) }
                        },
                        MenuItem(stringResource(R.string.eq_title), Symbols.Equalizer) { actions.openEqualizer() },
                    ),
                )
            }
            Column(
                reveal.padding(horizontal = Space.page).padding(bottom = Space.xl),
                verticalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                state.failure?.let { PlaybackErrorCard(it.reason, actions::retry, actions::dismissError, autoResume = it.autoResume, device = deviceProblem) }
                SeekBlock(state.durationMs, position, actions)
                PrimaryControls(state, actions, onTimer = { sheet = Sheet.Timer })
                UtilityRow(
                    state = state,
                    actions = actions,
                    onShare = { current?.let { shareTrack(context, it) } },
                    onQueue = { sheet = Sheet.Queue },
                )
                lyricsCard()
            }
        }
        }
    }

    if (sheet != Sheet.None) {
        MyoonSheet(onDismiss = { sheet = Sheet.None }) {
            when (sheet) {
                Sheet.Queue -> SheetFrame(stringResource(R.string.queue), onClose = { sheet = Sheet.None }) {
                    QueueList(state, actions)
                }
                Sheet.Timer -> SheetFrame(stringResource(R.string.timer), onClose = { sheet = Sheet.None }) {
                    TimerList(state.sleepTimer) {
                        actions.setSleepTimer(it)
                        sheet = Sheet.None
                    }
                }
                Sheet.None -> Unit
            }
        }
    }
}

/** 380 dp artwork with the obsidian fade (the blur source of the glass buttons). */
@Composable
private fun Hero(state: PlayerUiState, swipe: CoverSwipe, open: () -> Float, coverStart: () -> Rect?, heroHaze: HazeState, heroBackdrop: LayerBackdrop?) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(380.dp)
            .then(if (heroBackdrop != null) Modifier.layerBackdrop(heroBackdrop) else Modifier)
            .hazeSource(heroHaze)
            // The cover fades out downwards into the moving light instead of into flat black.
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    Brush.verticalGradient(0f to Color.Black, 0.55f to Color.Black, 1f to Color.Transparent),
                    blendMode = BlendMode.DstIn,
                )
            },
    ) {
        Box(Modifier.fillMaxSize().growFromMini(open, coverStart)) { SwipeCovers(state, swipe) }
        Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = open() }.background(
                Brush.verticalGradient(
                    0f to MyoonColors.Surface.copy(alpha = 0.32f),
                    0.32f to MyoonColors.Surface.copy(alpha = 0f),
                    1f to MyoonColors.Surface.copy(alpha = 0.35f),
                ),
            ),
        )
    }
}

/** The current cover with its neighbours in play order waiting left and right of it. */
@Composable
private fun SwipeCovers(state: PlayerUiState, swipe: CoverSwipe) {
    // Two songs on repeat have the same neighbour on both sides.
    val places = listOf(-1 to state.previousIndex, 0 to state.currentIndex, 1 to state.nextIndex).filter { (side, i) -> side == 0 || i >= 0 }
    places.forEach { (side, index) ->
        val entry = state.queue.getOrNull(index)
        // Same key as neighbour and as current song: its picture is kept, not loaded again.
        key(index, places.count { it.second == index && it.first < side }) {
            Artwork(
                entry?.artworkUrl,
                Modifier.fillMaxSize().graphicsLayer {
                    translationX = swipe.offset + side * size.width
                    alpha = if (side == 0 || swipe.offset != 0f) 1f else 0f
                },
                RectangleShape,
                px = Covers.HERO_PX,
            )
        }
    }
}

/** Swiping the cover: left for the next song, right for the previous one. */
@Composable
private fun Modifier.swipeCover(state: PlayerUiState, swipe: CoverSwipe, onSkip: (Int) -> Unit): Modifier {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val fling = with(LocalDensity.current) { FLING.toPx() }
    var width by remember { mutableIntStateOf(0) }
    val now by rememberUpdatedState(state)
    val current by rememberUpdatedState(swipe)
    var settling by remember { mutableStateOf<Job?>(null) }
    val drag = rememberDraggableState { dx -> current.dragBy(dx, now.previousIndex >= 0, now.nextIndex >= 0) }
    return this
        .onSizeChanged { width = it.width }
        .draggable(
            drag,
            Orientation.Horizontal,
            onDragStarted = {
                settling?.cancel()
                current.start()
            },
            onDragStopped = { velocity ->
                val s = current
                val step = MotionMath.swipe(s.offset, width.toFloat(), velocity, fling, now.previousIndex >= 0, now.nextIndex >= 0)
                val target = if (step > 0) now.nextIndex else now.previousIndex
                settling = scope.launch {
                    if (step != 0) {
                        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                        s.animateTo(-step * width.toFloat(), velocity)
                        onSkip(target)
                        // The new song replaces [s] at once. Still here: the player did not follow.
                        delay(1_000)
                    }
                    s.animateTo(0f, if (step == 0) velocity else 0f)
                }
            },
        )
}

/** Speed that decides a swipe or a pull by itself, per second. */
internal val FLING = 600.dp

/** Floating glass top bar and the track info at the bottom of the hero. */
@Composable
private fun HeroOverlay(state: PlayerUiState, liked: Boolean, actions: PlayerActions, heroHaze: HazeState, heroBackdrop: LayerBackdrop?, reveal: Modifier, options: List<MenuItem>) {
    val current = state.current
    val glass = LocalGlass.current
    Box(Modifier.fillMaxWidth().height(380.dp).then(reveal)) {
        CompositionLocalProvider(LocalGlass provides glass.copy(hazeState = heroHaze, liquid = heroBackdrop, lens = true)) {
            Row(
                Modifier
                    .statusBarsPadding()
                    .fillMaxWidth()
                    .padding(horizontal = Space.page)
                    .padding(top = Space.lg),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton48(
                    Symbols.KeyboardArrowDown,
                    stringResource(R.string.action_close_player),
                    actions::close,
                    iconSize = 26.dp,
                    tint = MyoonColors.TextPrimary,
                    background = Modifier.silverGlass(CircleShape),
                )
                Text(
                    stringResource(R.string.player_now_playing),
                    style = MyoonType.MetaSm,
                    color = MyoonColors.TextPrimary.copy(alpha = 0.8f),
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
                // Song options: a glass menu that grows out of this button.
                var menuOpen by rememberSaveable { mutableStateOf(false) }
                Box {
                    IconButton48(
                        Symbols.MoreVert,
                        stringResource(R.string.action_song_options),
                        { menuOpen = true },
                        iconSize = 22.dp,
                        tint = MyoonColors.TextPrimary,
                        background = Modifier.silverGlass(CircleShape),
                    )
                    MyoonMenu(menuOpen, { menuOpen = false }, options)
                }
            }
        }
        // `absolute bottom-md px-page flex justify-between gap-md`: title block and the heart.
        Row(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = Space.page)
                .padding(bottom = Space.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                OneLine(current?.title.orEmpty(), MyoonType.SectionHeading, MyoonColors.TextPrimary)
                val artistTap = current != null && current.artist.isNotBlank() && !current.mediaId.startsWith("local:")
                OneLine(
                    current?.subtitle.orEmpty(),
                    MyoonType.BodyMd,
                    MyoonColors.TextSecondary,
                    if (artistTap) Modifier.pressClickable(pressedScale = PressScale.Wide, role = Role.Button, onClick = actions::openArtist) else Modifier,
                )
            }
            if (current != null) {
                val title = current.title
                IconButton48(
                    if (liked) Symbols.FavoriteFilled else Symbols.Favorite,
                    stringResource(if (liked) R.string.action_unlike_a11y else R.string.action_like_a11y, title),
                    actions::toggleLiked,
                    iconSize = 24.dp,
                    tint = if (liked) MyoonColors.Primary else MyoonColors.TextSecondary,
                    animateIcon = true,
                )
            }
        }
    }
}

@Composable
private fun SeekBlock(durationMs: Long, position: State<Long>, actions: PlayerActions) {
    // The only reader of the 500 ms position tick.
    val positionMs = position.value
    val elapsed = formatDuration(positionMs)
    val total = formatDuration(durationMs)
    Column {
        WavySeekBar(
            progress = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f,
            onSeek = actions::seekToFraction,
            description = stringResource(R.string.a11y_seek),
            valueText = stringResource(R.string.a11y_time_of, elapsed, total),
        )
        Row(Modifier.fillMaxWidth()) {
            Text(elapsed, style = MyoonType.MetaSmTabular, color = MyoonColors.TextSecondary, modifier = Modifier.weight(1f))
            Text(total, style = MyoonType.MetaSmTabular, color = MyoonColors.TextSecondary)
        }
    }
}

@Composable
private fun PrimaryControls(state: PlayerUiState, actions: PlayerActions, onTimer: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        val shuffleLabel = stringResource(if (state.shuffle) R.string.shuffle_on else R.string.shuffle_off)
        IconButton48(
            Symbols.Shuffle,
            shuffleLabel,
            actions::toggleShuffle,
            haptic = true,
            iconSize = 22.dp,
            tint = if (state.shuffle) MyoonColors.Primary else MyoonColors.TextSecondary,
        )
        IconButton48(Symbols.SkipPreviousFilled, stringResource(R.string.action_previous), actions::previous, haptic = true, iconSize = 32.dp, tint = MyoonColors.TextPrimary)
        IconButton48(
            if (state.showsPause) Symbols.PauseFilled else Symbols.PlayArrowFilled,
            stringResource(if (state.showsPause) R.string.action_pause else R.string.action_play),
            actions::togglePlay,
            iconSize = 32.dp,
            tint = MyoonColors.OnPrimary,
            size = 64.dp,
            background = Modifier.background(MyoonColors.Primary, CircleShape),
            animateIcon = true,
        )
        IconButton48(Symbols.SkipNextFilled, stringResource(R.string.action_next), actions::next, haptic = true, iconSize = 32.dp, tint = MyoonColors.TextPrimary)
        val timer = state.sleepTimer
        IconButton48(
            Symbols.Timer,
            if (timer != null) stringResource(R.string.timer_active, timer.label()) else stringResource(R.string.timer_open),
            onTimer,
            iconSize = 22.dp,
            tint = if (timer != null) MyoonColors.Primary else MyoonColors.TextSecondary,
        )
    }
}

@Composable
private fun UtilityRow(state: PlayerUiState, actions: PlayerActions, onShare: () -> Unit, onQueue: () -> Unit) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // System output switcher (API 34+). Hidden where Android has none.
        if (Build.VERSION.SDK_INT >= 34) {
            IconButton48(Symbols.Devices, stringResource(R.string.output_devices), {
                android.media.MediaRouter2.getInstance(context).showSystemOutputSwitcher()
            })
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            val repeatLabel = stringResource(
                when (state.repeatMode) {
                    Player.REPEAT_MODE_ALL -> R.string.repeat_all
                    Player.REPEAT_MODE_ONE -> R.string.repeat_one
                    else -> R.string.repeat_off
                },
            )
            IconButton48(
                if (state.repeatMode == Player.REPEAT_MODE_ONE) Symbols.RepeatOne else Symbols.Repeat,
                repeatLabel,
                actions::cycleRepeat,
                haptic = true,
                tint = if (state.repeatMode == Player.REPEAT_MODE_OFF) MyoonColors.TextSecondary else MyoonColors.Primary,
            )
            if (state.current != null) IconButton48(Symbols.PlaylistAdd, stringResource(R.string.action_add_to_playlist), actions::addToPlaylist)
            if (state.current?.shareUrl != null) IconButton48(Symbols.Share, stringResource(R.string.share), onShare)
            IconButton48(Symbols.QueueMusic, stringResource(R.string.queue_open), onQueue)
        }
    }
}

@Composable
private fun QueueList(state: PlayerUiState, actions: PlayerActions) {
    if (state.queue.isEmpty()) {
        Text(stringResource(R.string.queue_empty), style = MyoonType.BodyMd, color = MyoonColors.TextSecondary)
        return
    }
    var naming by rememberSaveable { mutableStateOf(false) }
    SheetRow(Symbols.PlaylistAdd, stringResource(R.string.queue_save), { naming = true })
    if (naming) {
        val initial = stringResource(R.string.queue_save_default, java.text.SimpleDateFormat("d MMM", java.util.Locale.forLanguageTag("id")).format(java.util.Date()))
        PlaylistNameDialog(stringResource(R.string.queue_save), initial, onDismiss = { naming = false }, onSave = actions::saveQueue)
    }
    LazyColumn(Modifier.heightIn(max = 480.dp)) {
        itemsIndexed(state.queue, key = { i, e -> "$i:${e.mediaId}" }) { i, entry ->
            if (i > 0) RowDivider()
            val isCurrent = i == state.currentIndex
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = Space.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                Row(
                    Modifier
                        .weight(1f)
                        .pressClickable(pressedScale = PressScale.Wide, role = Role.Button) { actions.playQueueItem(i) }
                        .semantics { if (isCurrent) stateDescription = "Sedang diputar" },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.md),
                ) {
                    Box(Modifier.size(48.dp)) {
                        Artwork(entry.artworkUrl, Modifier.fillMaxSize(), RoundedCornerShape(if (isCurrent) Radius.sm else Radius.default))
                        if (isCurrent) {
                            Box(
                                Modifier.fillMaxSize().background(MyoonColors.Surface.copy(alpha = 0.6f), RoundedCornerShape(Radius.sm)),
                                contentAlignment = Alignment.Center,
                            ) { Icon(Symbols.Equalizer, null, tint = MyoonColors.Primary, modifier = Modifier.size(20.dp)) }
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        OneLine(entry.title, MyoonType.SongTitle, if (isCurrent) MyoonColors.Primary else MyoonColors.TextPrimary)
                        OneLine(entry.artist, MyoonType.ArtistName, MyoonColors.TextSecondary)
                    }
                }
                IconButton48(Symbols.Close, stringResource(R.string.queue_remove, entry.title), { actions.removeQueueItem(i) }, iconSize = 18.dp)
            }
        }
    }
}

@Composable
private fun TimerList(active: SleepTimer?, onPick: (SleepTimerOption) -> Unit) {
    val options = buildList {
        listOf(15, 30, 45, 60).forEach { add(SleepTimerOption.Minutes(it)) }
        add(SleepTimerOption.EndOfTrack)
        if (active != null) add(SleepTimerOption.Off)
    }
    Column {
        options.forEachIndexed { i, option ->
            if (i > 0) RowDivider()
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .pressClickable(pressedScale = PressScale.Wide, role = Role.Button) { onPick(option) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    when (option) {
                        is SleepTimerOption.Minutes -> stringResource(R.string.timer_minutes, option.minutes)
                        SleepTimerOption.EndOfTrack -> stringResource(R.string.timer_end_of_track)
                        SleepTimerOption.Off -> stringResource(R.string.timer_off)
                    },
                    style = MyoonType.BodyMd,
                    color = MyoonColors.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                if (active?.option == option) Icon(Symbols.Check, null, tint = MyoonColors.Primary, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** Shares the public YouTube Music link of the track (the text only, no audio). */
private fun shareTrack(context: Context, entry: QueueEntry) {
    val url = entry.shareUrl ?: return
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "${entry.title} · ${entry.artist}\n$url")
    context.startActivity(Intent.createChooser(send, context.getString(R.string.share_chooser)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}


/** Remaining time ("12:04") of a minute timer, ticking each second; "akhir lagu" otherwise. */
@Composable
private fun SleepTimer.label(): String {
    val ends = endsAtElapsed ?: return stringResource(R.string.timer_end_of_track)
    val remaining by produceState(ends - SystemClock.elapsedRealtime(), ends) {
        while (true) {
            value = ends - SystemClock.elapsedRealtime()
            delay(1_000)
        }
    }
    return formatDuration(remaining.coerceAtLeast(0))
}
