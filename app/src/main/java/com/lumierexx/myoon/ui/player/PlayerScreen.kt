// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.player

import com.lumierexx.myoon.core.playback.SoundPrint
import com.lumierexx.myoon.ui.components.screenOver
import com.lumierexx.myoon.ui.components.SeekMath
import com.lumierexx.myoon.ui.components.rememberReduceMotion
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.basicMarquee
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.Text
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
import com.lumierexx.myoon.ui.components.Artwork
import com.lumierexx.myoon.ui.components.IconButton48
import com.lumierexx.myoon.ui.components.LocalGlass
import com.lumierexx.myoon.ui.components.OneLine
import com.lumierexx.myoon.ui.components.DeviceSongProblem
import com.lumierexx.myoon.ui.components.PlaybackErrorCard
import com.lumierexx.myoon.ui.components.RowDivider
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.components.rememberCoverAccent
import com.lumierexx.myoon.ui.components.SeekBar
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

private enum class Sheet { None, Options, Timer }

/**
 * Pemutar: a tall cover melting into its own light, a large title, a thick seek bar and three
 * large controls. Everything else sits behind one button; lyrics and queue look in from below
 * as a card ([bottomCard]) that is pulled up. No dock here.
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
    /** Card at the bottom edge, at most [CARD_HEIGHT] above the navigation bar. */
    bottomCard: @Composable () -> Unit = {},
    /** Where the space for that card is, relative to Pemutar's full size. */
    onCardPlaced: (Rect) -> Unit = {},
    /** Another screen hides Pemutar completely: its background light rests. */
    covered: Boolean = false,
    /** Shape of the song's sound for the seek bar. */
    soundPrint: State<SoundPrint?>? = null,
    /** Bass sounding right now (0..1), for the background light. */
    beat: (() -> Float)? = null,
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
    BoxWithConstraints(modifier.fillMaxSize().background(MyoonColors.Surface).screenOver(stringResource(R.string.player_screen))) {
        val screenHeight = maxHeight
        val navBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val cardSpace = CARD_HEIGHT + navBar
        // As tall as it can be while the controls still fit between it and the card.
        val hero = minOf(screenHeight * 0.58f, screenHeight - cardSpace - CONTROLS_HEIGHT).coerceIn(240.dp, 640.dp)
        Box(Modifier.matchParentSize().then(if (liquidOn) Modifier.layerBackdrop(backgroundBackdrop) else Modifier)) {
            // Moving wash of the cover's colours behind everything, with a scrim for the controls.
            CoverGlow(current?.artworkUrl, playing = state.isPlaying && !covered, modifier = Modifier.matchParentSize(), beat = beat)
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(
                        0f to MyoonColors.Surface.copy(alpha = 0.20f),
                        0.5f to MyoonColors.Surface.copy(alpha = 0.42f),
                        1f to MyoonColors.Surface.copy(alpha = 0.62f),
                    ),
                ),
            )
        }
        CompositionLocalProvider(LocalGlass provides outerGlass.copy(liquid = if (liquidOn) backgroundBackdrop else null, lens = false)) {

        Column(
            Modifier
                .fillMaxSize()
                .then(if (pullDown != null) Modifier.nestedScroll(pullDown) else Modifier)
                // Ends at the card, so nothing that is scrolled to hides behind it.
                .padding(bottom = cardSpace)
                .verticalScroll(rememberScrollState()),
        ) {
            Box(Modifier.fillMaxWidth().height(hero).swipeCover(state, swipe, actions::skipTo)) {
                val heroHaze = rememberHazeState()
                Hero(hero, state, swipe, open, { motion?.coverStart }, heroHaze, if (liquidOn) heroBackdrop else null)
                // Cover-sampled tint: over the artwork, under the controls.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .wrapContentHeight(Alignment.Top, unbounded = true)
                        .requiredHeight(hero + 140.dp)
                        .then(reveal)
                        .background(Brush.verticalGradient(listOf(atmosphere.copy(alpha = 0.14f), MyoonColors.Surface.copy(alpha = 0f)))),
                )
                HeroOverlay(hero, state, liked, actions, heroHaze, if (liquidOn) heroBackdrop else null, reveal, onOptions = { sheet = Sheet.Options })
            }
            Column(
                reveal
                    .padding(horizontal = Space.page)
                    // Fills what is left above the card, so the controls sit in the middle of it.
                    .heightIn(min = (screenHeight - hero - cardSpace).coerceAtLeast(0.dp)),
                verticalArrangement = Arrangement.SpaceEvenly,
            ) {
                state.failure?.let { PlaybackErrorCard(it.reason, actions::retry, actions::dismissError, autoResume = it.autoResume, device = deviceProblem) }
                SeekBlock(state, position, soundPrint, actions)
                PrimaryControls(state, actions)
            }
        }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .onPlaced { onCardPlaced(it.boundsInParent()) }
                .then(reveal),
        ) { bottomCard() }
        }
    }

    if (sheet != Sheet.None) {
        MyoonSheet(onDismiss = { sheet = Sheet.None }) {
            when (sheet) {
                Sheet.Options -> SheetFrame(stringResource(R.string.action_song_options), onClose = { sheet = Sheet.None }) {
                    OptionsPanel(
                        state,
                        actions,
                        onTimer = { sheet = Sheet.Timer },
                        onShare = current?.takeIf { it.shareUrl != null }?.let { track -> { shareTrack(context, track) } },
                        onClose = { sheet = Sheet.None },
                    )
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

/** Tall artwork melting into the moving light (the blur source of the glass buttons). */
@Composable
private fun Hero(height: Dp, state: PlayerUiState, swipe: CoverSwipe, open: () -> Float, coverStart: () -> Rect?, heroHaze: HazeState, heroBackdrop: LayerBackdrop?) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(height)
            .then(if (heroBackdrop != null) Modifier.layerBackdrop(heroBackdrop) else Modifier)
            .hazeSource(heroHaze)
            // The cover fades out downwards into the moving light instead of into flat black.
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    // Eased stops: straight ones leave a visible edge on bright covers.
                    Brush.verticalGradient(
                        0.40f to Color.Black,
                        0.54f to Color.Black.copy(alpha = 0.93f),
                        0.68f to Color.Black.copy(alpha = 0.68f),
                        0.80f to Color.Black.copy(alpha = 0.36f),
                        0.91f to Color.Black.copy(alpha = 0.11f),
                        1f to Color.Transparent,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            },
    ) {
        Box(Modifier.fillMaxSize().growFromMini(open, coverStart)) { SwipeCovers(state, swipe) }
        Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = open() }.background(
                Brush.verticalGradient(
                    0f to MyoonColors.Surface.copy(alpha = 0.32f),
                    0.12f to MyoonColors.Surface.copy(alpha = 0.17f),
                    0.24f to MyoonColors.Surface.copy(alpha = 0.06f),
                    0.38f to MyoonColors.Surface.copy(alpha = 0f),
                    0.60f to MyoonColors.Surface.copy(alpha = 0.06f),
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

/** Glass close button on the cover; title, artist, heart and the options button where it melts away. */
@Composable
private fun HeroOverlay(height: Dp, state: PlayerUiState, liked: Boolean, actions: PlayerActions, heroHaze: HazeState, heroBackdrop: LayerBackdrop?, modifier: Modifier, onOptions: () -> Unit) {
    val current = state.current
    val glass = LocalGlass.current
    Box(Modifier.fillMaxWidth().height(height).then(modifier)) {
        CompositionLocalProvider(LocalGlass provides glass.copy(hazeState = heroHaze, liquid = heroBackdrop, lens = true)) {
            IconButton48(
                Symbols.KeyboardArrowDown,
                stringResource(R.string.action_close_player),
                actions::close,
                modifier = Modifier.statusBarsPadding().padding(start = Space.page, top = Space.md),
                iconSize = 26.dp,
                tint = MyoonColors.TextPrimary,
                background = Modifier.silverGlass(CircleShape),
            )
            Row(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = Space.page),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                Column(Modifier.weight(1f)) {
                    SongName(current?.title.orEmpty())
                    val artistTap = current != null && current.artist.isNotBlank() && !current.mediaId.startsWith("local:")
                    OneLine(
                        current?.subtitle.orEmpty(),
                        MyoonType.TitleLg,
                        MyoonColors.TextPrimary.copy(alpha = 0.8f),
                        if (artistTap) Modifier.pressClickable(pressedScale = PressScale.Wide, role = Role.Button, onClick = actions::openArtist) else Modifier,
                    )
                }
                if (current != null) {
                    IconButton48(
                        if (liked) Symbols.FavoriteFilled else Symbols.Favorite,
                        stringResource(if (liked) R.string.action_unlike_a11y else R.string.action_like_a11y, current.title),
                        actions::toggleLiked,
                        iconSize = 22.dp,
                        tint = MyoonColors.TextPrimary,
                        background = Modifier.silverGlass(CircleShape),
                        animateIcon = true,
                    )
                }
                IconButton48(
                    Symbols.MoreVert,
                    stringResource(R.string.action_song_options),
                    onOptions,
                    iconSize = 22.dp,
                    tint = MyoonColors.TextPrimary,
                    background = Modifier.silverGlass(CircleShape),
                )
            }
        }
    }
}

/** The title on one line; a long one passes by twice, then rests. Cut off where animations are turned off. */
@Composable
private fun SongName(title: String) {
    val still = rememberReduceMotion()
    Text(
        title,
        style = MyoonType.PlayerTitle,
        color = MyoonColors.TextPrimary,
        maxLines = 1,
        softWrap = still,
        overflow = if (still) TextOverflow.Ellipsis else TextOverflow.Clip,
        modifier = if (still) Modifier else Modifier
            // Letters fade out at the right edge instead of being cut.
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val edge = 20.dp.toPx()
                drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), size.width - edge, size.width), blendMode = BlendMode.DstIn)
            }
            .basicMarquee(iterations = 2, repeatDelayMillis = 2_500, initialDelayMillis = 2_500, velocity = 36.dp)
            .padding(end = 20.dp),
    )
}

@Composable
private fun SeekBlock(state: PlayerUiState, position: State<Long>, soundPrint: State<SoundPrint?>?, actions: PlayerActions) {
    val durationMs = state.durationMs
    // While the bar is dragged, the time under the finger.
    var scrub by remember { mutableStateOf<Float?>(null) }
    // The only reader of the 500 ms position tick, and of the print growing along with it.
    val positionMs = position.value
    val elapsed = formatDuration(scrub?.let { SeekMath.positionMs(it, durationMs) } ?: positionMs)
    val total = formatDuration(durationMs)
    Column {
        SeekBar(
            progress = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f,
            onSeek = actions::seekToFraction,
            description = stringResource(R.string.a11y_seek),
            valueText = stringResource(R.string.a11y_time_of, elapsed, total),
            print = soundPrint?.value,
            durationMs = durationMs,
            onScrub = { scrub = it },
        )
        // Brighter than other small text: it stands on the cover's light, not on black.
        val time = MyoonColors.TextPrimary.copy(alpha = 0.78f)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(elapsed, style = MyoonType.MetaSmTabular, color = time)
            ActiveOptions(state, Modifier.weight(1f))
            Text(total, style = MyoonType.MetaSmTabular, color = time)
        }
    }
}

/** What is switched on in the options panel, so shuffle, repeat or a timer never runs unseen. */
@Composable
private fun ActiveOptions(state: PlayerUiState, modifier: Modifier) {
    Row(modifier.height(18.dp), horizontalArrangement = Arrangement.spacedBy(Space.md, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        @Composable
        fun mark(icon: ImageVector, label: String) = Icon(icon, label, tint = MyoonColors.Primary, modifier = Modifier.size(14.dp))
        if (state.shuffle) mark(Symbols.Shuffle, stringResource(R.string.shuffle_on))
        when (state.repeatMode) {
            Player.REPEAT_MODE_ALL -> mark(Symbols.Repeat, stringResource(R.string.repeat_all))
            Player.REPEAT_MODE_ONE -> mark(Symbols.RepeatOne, stringResource(R.string.repeat_one))
            else -> Unit
        }
        state.sleepTimer?.let { mark(Symbols.Timer, stringResource(R.string.timer_active, it.label())) }
    }
}

/** Previous, play/pause, next: plain large shapes, no discs. */
@Composable
private fun PrimaryControls(state: PlayerUiState, actions: PlayerActions) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        IconButton48(Symbols.PreviousRound, stringResource(R.string.action_previous), actions::previous, haptic = true, iconSize = 44.dp, tint = MyoonColors.TextPrimary, size = 76.dp)
        IconButton48(
            if (state.showsPause) Symbols.PauseRound else Symbols.PlayRound,
            stringResource(if (state.showsPause) R.string.action_pause else R.string.action_play),
            actions::togglePlay,
            iconSize = 62.dp,
            tint = MyoonColors.TextPrimary,
            size = 88.dp,
            animateIcon = true,
        )
        IconButton48(Symbols.NextRound, stringResource(R.string.action_next), actions::next, haptic = true, iconSize = 44.dp, tint = MyoonColors.TextPrimary, size = 76.dp)
    }
}

/** "Opsi lainnya": shuffle, repeat, timer and output as round switches, then the rest as rows. */
@Composable
private fun OptionsPanel(state: PlayerUiState, actions: PlayerActions, onTimer: () -> Unit, onShare: (() -> Unit)?, onClose: () -> Unit) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth().padding(vertical = Space.sm)) {
        val tile = Modifier.weight(1f)
        OptionTile(
            Symbols.Shuffle, stringResource(R.string.option_shuffle), stringResource(if (state.shuffle) R.string.shuffle_on else R.string.shuffle_off),
            state.shuffle, tile, actions::toggleShuffle,
        )
        OptionTile(
            if (state.repeatMode == Player.REPEAT_MODE_ONE) Symbols.RepeatOne else Symbols.Repeat,
            stringResource(if (state.repeatMode == Player.REPEAT_MODE_ONE) R.string.option_repeat_one else R.string.option_repeat),
            stringResource(
                when (state.repeatMode) {
                    Player.REPEAT_MODE_ALL -> R.string.repeat_all
                    Player.REPEAT_MODE_ONE -> R.string.repeat_one
                    else -> R.string.repeat_off
                },
            ),
            state.repeatMode != Player.REPEAT_MODE_OFF, tile, actions::cycleRepeat,
        )
        val left = state.sleepTimer?.label()
        OptionTile(
            Symbols.Timer, left ?: stringResource(R.string.option_timer),
            if (left != null) stringResource(R.string.timer_active, left) else stringResource(R.string.timer_open),
            left != null, tile, onTimer,
        )
        // System output switcher (API 34+). Hidden where Android has none.
        if (Build.VERSION.SDK_INT >= 34) {
            OptionTile(Symbols.Devices, stringResource(R.string.option_devices), stringResource(R.string.output_devices), false, tile) {
                onClose()
                android.media.MediaRouter2.getInstance(context).showSystemOutputSwitcher()
            }
        }
    }
    Column {
        fun closing(action: () -> Unit) = { onClose(); action() }
        if (state.current != null) SheetRow(Symbols.PlaylistAdd, stringResource(R.string.action_add_to_playlist), closing(actions::addToPlaylist))
        SheetRow(Symbols.Equalizer, stringResource(R.string.eq_title), closing(actions::openEqualizer))
        if (onShare != null) SheetRow(Symbols.Share, stringResource(R.string.share), closing(onShare))
    }
}

@Composable
private fun OptionTile(icon: ImageVector, label: String, description: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    Column(
        modifier
            .pressClickable(role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                onClick()
            }
            .clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        val fill by animateColorAsState(if (on) MyoonColors.Primary else MyoonColors.SurfaceElevated, label = "optionFill")
        Box(Modifier.size(56.dp).background(fill, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (on) MyoonColors.OnPrimary else MyoonColors.TextPrimary, modifier = Modifier.size(24.dp))
        }
        Text(label, style = MyoonType.LabelMd, color = MyoonColors.TextSecondary, textAlign = TextAlign.Center, maxLines = 2)
    }
}

/** Height of the card looking in at the bottom, without the navigation bar. */
internal val CARD_HEIGHT = 104.dp

/** Room the seek bar and the three controls need. */
private val CONTROLS_HEIGHT = 200.dp

/** The queue, opened at the current song ("Antrean" next to the lyrics). */
@Composable
internal fun QueueList(state: PlayerUiState, actions: PlayerActions, modifier: Modifier = Modifier) = Column(modifier) {
    if (state.queue.isEmpty()) {
        Text(stringResource(R.string.queue_empty), style = MyoonType.BodyMd, color = MyoonColors.TextSecondary)
        return@Column
    }
    var naming by rememberSaveable { mutableStateOf(false) }
    SheetRow(Symbols.PlaylistAdd, stringResource(R.string.queue_save), { naming = true })
    if (naming) {
        val initial = stringResource(R.string.queue_save_default, java.text.SimpleDateFormat("d MMM", java.util.Locale.forLanguageTag("id")).format(java.util.Date()))
        PlaylistNameDialog(stringResource(R.string.queue_save), initial, onDismiss = { naming = false }, onSave = actions::saveQueue)
    }
    LazyColumn(Modifier.weight(1f), rememberLazyListState((state.currentIndex - 1).coerceAtLeast(0))) {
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
