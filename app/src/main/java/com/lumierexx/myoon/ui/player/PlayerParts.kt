// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.player

import com.lumierexx.myoon.ui.components.rememberCoverRim
import com.lumierexx.myoon.ui.components.NeonWave
import com.lumierexx.myoon.ui.components.shown
import com.lumierexx.myoon.ui.components.HeroArtwork
import android.os.Build
import android.os.SystemClock
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.stateDescription
import com.lumierexx.myoon.R
import com.lumierexx.myoon.ui.components.ArcTrack
import com.lumierexx.myoon.ui.components.DeviceSongProblem
import com.lumierexx.myoon.ui.components.IconButton48
import com.lumierexx.myoon.ui.components.LocalGlass
import com.lumierexx.myoon.ui.components.OneLine
import com.lumierexx.myoon.ui.components.PlaybackErrorCard
import com.lumierexx.myoon.ui.components.PressScale
import com.lumierexx.myoon.ui.components.SeekMath
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.components.androidxHeading
import com.lumierexx.myoon.ui.components.formatDuration
import com.lumierexx.myoon.ui.components.pressClickable
import com.lumierexx.myoon.ui.components.rememberNeon
import com.lumierexx.myoon.ui.components.rememberReduceMotion
import com.lumierexx.myoon.ui.theme.Motion
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Space
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Icon
import androidx.compose.ui.semantics.contentDescription
import com.lumierexx.myoon.ui.components.ArcSeekBar
import com.lumierexx.myoon.ui.components.neonLine
import com.lumierexx.myoon.ui.components.rays
import com.lumierexx.myoon.ui.lyrics.LyricsUiState

/**
 * Everything a look of Pemutar needs: the song and the player as they are, what can be done
 * with them, and the gestures in progress. Looks hold no state and no logic of their own.
 */
internal class PlayerUi(
    val state: PlayerUiState,
    val position: State<Long>,
    val liked: Boolean,
    val actions: PlayerActions,
    val deviceProblem: DeviceSongProblem?,
    /** The light that moves with the sound; null where nothing may move. */
    val wave: NeonWave?,
    val swipe: CoverSwipe,
    val scrub: Scrub,
    /** 0: still the mini player, 1: fully open. Read while drawing only. */
    val open: () -> Float,
    /** The mini player's cover, which Pemutar's cover grows out of. */
    val coverStart: () -> Rect?,
    val lyrics: LyricsUiState,
    /** Place in the song at this very moment, in ms, for the light in the words. */
    val now: () -> Long,
    /** False while the song is paused or another screen hides this one: nothing needs to move. */
    val moving: Boolean,
    /** Opens Lirik. */
    val onLyrics: () -> Unit,
    /** Belongs on the sung lines: pulled up they open Lirik, pulled down they close Pemutar. */
    val lyricsCard: Modifier,
    val onOptions: () -> Unit,
    val onTimer: () -> Unit,
) {
    /** Place in the song, 0..1; reads the position tick, so call it while drawing. */
    fun progress(): Float = if (state.durationMs > 0) (position.value.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f

    /** Appears once the cover has left the mini player, and steps back while the seek bar is dragged. */
    val controls: Modifier = Modifier.graphicsLayer {
        alpha = ((open() - 0.3f) / 0.5f).coerceIn(0f, 1f) * (1f - 0.86f * scrub.dim)
    }

    /** As [controls], for what stays bright during a drag. */
    val reveal: Modifier = Modifier.graphicsLayer { alpha = ((open() - 0.3f) / 0.5f).coerceIn(0f, 1f) }
}

/** The seek bar under a finger: where it points, and how far everything else has dimmed. */
@Stable
internal class Scrub(private val fade: State<Float>, private val finger: MutableState<Float?>) {
    /** The last place pointed at, kept while the large time fades out. */
    var last by mutableFloatStateOf(0f)
        private set
    val dim: Float get() = fade.value

    fun to(fraction: Float?) {
        if (fraction != null) last = fraction
        finger.value = fraction
    }
}

@Composable
internal fun rememberScrub(): Scrub {
    val finger = remember { mutableStateOf<Float?>(null) }
    val still = LocalGlass.current.lightMode || rememberReduceMotion()
    val fade = animateFloatAsState(if (finger.value != null) 1f else 0f, if (still) snap() else Motion.small(), label = "scrubDim")
    return remember { Scrub(fade, finger) }
}

/** The cover of the song and its neighbours, cut to [shape]. */
@Composable
internal fun PlayerCover(ui: PlayerUi, shape: Shape, modifier: Modifier = Modifier) {
    Box(modifier.clip(shape)) {
        Box(Modifier.fillMaxSize().growFromMini(ui.open, ui.coverStart)) { SwipeCovers(ui.state, ui.swipe) }
    }
}

/** What Pemutar's buttons stand on: a soft dark tint and nothing else, no rim and no shadow. */
private val SmokeOnCover = Modifier.background(MyoonColors.Surface.copy(alpha = 0.42f), CircleShape)
private val SmokeOnLight = Modifier.background(MyoonColors.Surface.copy(alpha = 0.30f), CircleShape)

/** Close on the left and the options on the right, over the cover; [heart]: the heart beside them. */
@Composable
internal fun PlayerTopButtons(ui: PlayerUi, modifier: Modifier = Modifier, heart: Boolean = false) {
    Row(modifier.fillMaxWidth().then(ui.controls).statusBarsPadding().padding(horizontal = Space.page, vertical = Space.xs), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        @Composable
        fun button(icon: ImageVector, label: Int, onClick: () -> Unit) =
            IconButton48(icon, stringResource(label), onClick, iconSize = 24.dp, tint = MyoonColors.TextPrimary, background = SmokeOnCover)
        button(Symbols.KeyboardArrowDown, R.string.action_close_player, ui.actions::close)
        Spacer(Modifier.weight(1f))
        if (heart) LikeButton(ui, iconSize = 24.dp, smoke = true)
        button(Symbols.MoreVert, R.string.action_song_options, ui.onOptions)
    }
}

/** Opens the artist's page, for songs that have one. */
@Composable
internal fun Modifier.opensArtist(ui: PlayerUi): Modifier {
    val song = ui.state.current
    if (song == null || song.artist.isBlank() || song.mediaId.startsWith("local:")) return this
    return pressClickable(pressedScale = PressScale.Wide, role = Role.Button, onClickLabel = stringResource(R.string.action_open_artist), onClick = ui.actions::openArtist)
}

/** Title and artist, one line each, with the heart beside them. */
@Composable
internal fun SongTitles(ui: PlayerUi, modifier: Modifier = Modifier) {
    val song = ui.state.current ?: return
    val name = song.shown
    Row(modifier.fillMaxWidth().then(ui.controls), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
        Column(Modifier.weight(1f)) {
            OneLine(name.title, MyoonType.PlayerTitle, MyoonColors.TextPrimary, Modifier.androidxHeading())
            // A full touch target; the space it needs is the space below the artist anyway.
            Box(
                Modifier
                    .defaultMinSize(48.dp, 48.dp)
                    .opensArtist(ui),
            ) {
                OneLine(listOfNotNull(name.artist.ifBlank { null }, song.album?.ifBlank { null }).joinToString(" · "), MyoonType.PlayerArtist, MyoonColors.TextPrimary.copy(alpha = 0.72f), Modifier.padding(top = 2.dp))
            }
        }
        LikeButton(ui, iconSize = 26.dp)
    }
}

@Composable
private fun LikeButton(ui: PlayerUi, iconSize: Dp, smoke: Boolean = false) {
    val name = ui.state.current?.shown ?: return
    IconButton48(
        if (ui.liked) Symbols.FavoriteFilled else Symbols.Favorite,
        stringResource(if (ui.liked) R.string.action_unlike_a11y else R.string.action_like_a11y, name.title),
        ui.actions::toggleLiked,
        iconSize = iconSize,
        tint = MyoonColors.TextPrimary,
        background = if (smoke) SmokeOnCover else Modifier,
        animateIcon = true,
    )
}

/** Sizes of [PlayerControls]: alone in the middle of the page, or beside the title. */
internal enum class ControlSize(val play: Dp, val playIcon: Dp, val side: Dp, val sideIcon: Dp, val gap: Dp) {
    Large(72.dp, 40.dp, 64.dp, 40.dp, 32.dp),
    Small(64.dp, 36.dp, 48.dp, 32.dp, Space.sm),
}

/** Previous, play/pause, next: the screen's one white button between two plain icons. */
@Composable
internal fun PlayerControls(ui: PlayerUi, modifier: Modifier = Modifier, size: ControlSize = ControlSize.Large) {
    val state = ui.state
    Row(
        modifier.then(ui.controls),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(size.gap, Alignment.CenterHorizontally),
    ) {
        IconButton48(Symbols.PreviousRound, stringResource(R.string.action_previous), ui.actions::previous, haptic = true, iconSize = size.sideIcon, tint = MyoonColors.TextPrimary, size = size.side)
        val loading = stringResource(R.string.loading_track)
        Box(Modifier.semantics { if (state.isLoading) stateDescription = loading }, contentAlignment = Alignment.Center) {
            IconButton48(
                if (state.showsPause) Symbols.PauseRound else Symbols.PlayRound,
                stringResource(if (state.showsPause) R.string.action_pause else R.string.action_play),
                ui.actions::togglePlay,
                iconSize = size.playIcon,
                tint = MyoonColors.OnPrimary,
                size = size.play,
                background = Modifier.background(MyoonColors.Primary, CircleShape),
                animateIcon = true,
            )
            LoadingRing(state.isLoading, Modifier.matchParentSize())
        }
        IconButton48(Symbols.NextRound, stringResource(R.string.action_next), ui.actions::next, haptic = true, iconSize = size.sideIcon, tint = MyoonColors.TextPrimary, size = size.side)
    }
}

/**
 * A thin arc going round the play button while the song has been loading for [LOADING_AFTER_MS];
 * shorter waits (most seeks) show nothing. It stands still in Mode ringan.
 */
@Composable
private fun LoadingRing(loading: Boolean, modifier: Modifier) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(loading) {
        if (loading) delay(LOADING_AFTER_MS)
        shown = loading
    }
    val fade by animateFloatAsState(if (shown) 1f else 0f, Motion.small(), label = "loadingFade")
    if (!shown && fade == 0f) return
    val still = LocalGlass.current.lightMode || rememberReduceMotion()
    val turn = remember { Animatable(0f) }
    LaunchedEffect(still) {
        if (!still) turn.animateTo(360f, infiniteRepeatable(tween(1_100, easing = LinearEasing)))
    }
    Spacer(
        modifier.graphicsLayer { rotationZ = turn.value }.drawBehind {
            val out = 5.dp.toPx()
            drawArc(
                MyoonColors.TextPrimary.copy(alpha = 0.75f * fade), -90f, 80f, useCenter = false,
                topLeft = Offset(-out, -out), size = Size(size.width + 2 * out, size.height + 2 * out),
                style = Stroke(2.dp.toPx(), cap = StrokeCap.Round),
            )
        },
    )
}

private const val LOADING_AFTER_MS = 500L

/** Shuffle, repeat, timer, output or queue. [label] is the short name, [description] also says how it is set. */
private class PlayerSwitch(val icon: ImageVector, val label: Int, val description: String, val on: Boolean, val toggles: Boolean = false, val onClick: () -> Unit)

/** What every look offers besides the controls. Output is left out where Android has no switcher for it. */
@Composable
private fun playerSwitches(ui: PlayerUi): List<PlayerSwitch> {
    val context = LocalContext.current
    val state = ui.state
    val left = state.sleepTimer?.label()
    return listOfNotNull(
        PlayerSwitch(Symbols.Shuffle, R.string.switch_shuffle, stringResource(if (state.shuffle) R.string.shuffle_on else R.string.shuffle_off), state.shuffle, toggles = true, ui.actions::toggleShuffle),
        PlayerSwitch(
            if (state.repeatMode == Player.REPEAT_MODE_ONE) Symbols.RepeatOne else Symbols.Repeat,
            R.string.switch_repeat,
            stringResource(
                when (state.repeatMode) {
                    Player.REPEAT_MODE_ALL -> R.string.repeat_all
                    Player.REPEAT_MODE_ONE -> R.string.repeat_one
                    else -> R.string.repeat_off
                },
            ),
            state.repeatMode != Player.REPEAT_MODE_OFF,
            toggles = true,
            ui.actions::cycleRepeat,
        ),
        PlayerSwitch(Symbols.Timer, R.string.switch_timer, if (left != null) stringResource(R.string.timer_active, left) else stringResource(R.string.timer_open), left != null, onClick = ui.onTimer),
        // System output switcher (API 34+).
        if (Build.VERSION.SDK_INT >= 34) {
            PlayerSwitch(Symbols.Devices, R.string.switch_output, stringResource(R.string.output_devices), false) {
                android.media.MediaRouter2.getInstance(context).showSystemOutputSwitcher()
            }
        } else {
            null
        },
        PlayerSwitch(Symbols.QueueMusic, R.string.switch_queue, stringResource(R.string.queue_open), false, onClick = ui.actions::openQueue),
    )
}

/** Capsule: shuffle, repeat, timer, output and queue. What is on is bright and has a dot. */
@Composable
internal fun PlayerCapsule(ui: PlayerUi, height: Dp, modifier: Modifier = Modifier) {
    Row(
        modifier.widthIn(max = 300.dp).fillMaxWidth().height(height).then(ui.controls).then(SmokeOnLight).padding(horizontal = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        playerSwitches(ui).forEach { switch ->
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                IconButton48(switch.icon, switch.description, switch.onClick, iconSize = 22.dp, tint = if (switch.on) MyoonColors.TextPrimary else MyoonColors.TextSecondary, haptic = switch.toggles)
                if (switch.on) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp).size(4.dp).background(MyoonColors.TextPrimary, CircleShape))
            }
        }
    }
}

/**
 * The same five as [PlayerCapsule], each with its name, for a look that keeps them under ⋮. What
 * is on has a white circle. Shuffle and repeat stay to be looked at; the others lead away, and
 * [onLeave] closes the panel first.
 */
@Composable
internal fun PlayerSwitches(ui: PlayerUi, onLeave: () -> Unit, modifier: Modifier = Modifier) {
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(Space.md)) {
        playerSwitches(ui).forEach { switch ->
            Column(
                Modifier
                    .widthIn(min = 56.dp)
                    .pressClickable(role = Role.Button) {
                        if (!switch.toggles) onLeave()
                        switch.onClick()
                    }
                    .semantics { contentDescription = switch.description }
                    // Names in very large letters keep apart, and go on in another row.
                    .padding(horizontal = Space.xs),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(Modifier.size(48.dp).background(if (switch.on) MyoonColors.Primary else MyoonColors.SurfaceElevated, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(switch.icon, null, tint = if (switch.on) MyoonColors.OnPrimary else MyoonColors.TextPrimary, modifier = Modifier.size(22.dp))
                }
                Text(stringResource(switch.label), style = MyoonType.LabelMd, color = MyoonColors.TextSecondary, modifier = Modifier.clearAndSetSemantics { })
            }
        }
    }
}

/** What went wrong with this song, if anything did. */
@Composable
internal fun PlayerError(ui: PlayerUi, modifier: Modifier = Modifier) {
    val failure = ui.state.failure ?: return
    PlaybackErrorCard(failure.reason, ui.actions::retry, ui.actions::dismissError, modifier.then(ui.controls), autoResume = failure.autoResume, device = ui.deviceProblem)
}

/** The seek bar in light, along [track]: a glowing line, or [rays] that come out from under the cover. */
@Composable
internal fun PlayerNeon(ui: PlayerUi, track: Density.(Size) -> ArcTrack, modifier: Modifier = Modifier, rays: Boolean = false) {
    val color = rememberNeon(ui.state.current?.artworkUrl)
    val rim = rememberCoverRim(ui.state.current?.artworkUrl)
    val texts = LocalResources.current
    val durationMs = ui.state.durationMs
    ArcSeekBar(
        track = track,
        progress = ui::progress,
        onSeek = ui.actions::seekToFraction,
        onScrub = ui.scrub::to,
        description = stringResource(R.string.a11y_seek),
        valueText = { texts.getString(R.string.a11y_time_of, formatDuration((ui.progress() * durationMs).toLong()), formatDuration(durationMs)) },
        modifier = modifier.then(ui.reveal),
    ) { arc, shown, swell ->
        if (rays) rays(arc, shown, swell, { color.value }, ui.wave) else neonLine(arc, shown, swell, { color.value }, ui.wave, rim)
    }
}

/** The time under the finger, large; there only while the seek bar is dragged. */
@Composable
internal fun ScrubTime(ui: PlayerUi, modifier: Modifier = Modifier) {
    val shown by remember(ui.scrub) { derivedStateOf { ui.scrub.dim > 0f } }
    if (!shown) return
    // Follows the text size of the phone, as long as an hour-long song still fits.
    val size = with(LocalDensity.current) { minOf(MyoonType.ScrubTime.fontSize.toDp(), 76.dp).toSp() }
    Text(
        formatDuration(SeekMath.positionMs(ui.scrub.last, ui.state.durationMs)),
        style = MyoonType.ScrubTime.copy(fontSize = size, lineHeight = size),
        color = MyoonColors.TextPrimary,
        maxLines = 1,
        // TalkBack hears the time from the seek bar itself.
        modifier = modifier.graphicsLayer { alpha = ui.scrub.dim }.semantics { hideFromAccessibility() },
    )
}

/** Time played and length of the song. The only text that follows the position tick. */
@Composable
internal fun ElapsedTime(ui: PlayerUi, modifier: Modifier = Modifier) = SmallTime(ui, modifier) { ui.position.value }

@Composable
internal fun TotalTime(ui: PlayerUi, modifier: Modifier = Modifier) = SmallTime(ui, modifier) { ui.state.durationMs }

@Composable
private fun SmallTime(ui: PlayerUi, modifier: Modifier, ms: () -> Long) = Text(
    formatDuration(ms()),
    style = MyoonType.PlayerTime,
    color = MyoonColors.TextPrimary.copy(alpha = 0.72f),
    maxLines = 1,
    modifier = modifier.then(ui.controls).clearAndSetSemantics { },
)

/** The current cover with its neighbours in play order waiting left and right of it. */
@Composable
private fun SwipeCovers(state: PlayerUiState, swipe: CoverSwipe) {
    // Two songs on repeat have the same neighbour on both sides.
    val places = listOf(-1 to state.previousIndex, 0 to state.currentIndex, 1 to state.nextIndex).filter { (side, i) -> side == 0 || i >= 0 }
    places.forEach { (side, index) ->
        val entry = state.queue.getOrNull(index)
        // Same key as neighbour and as current song: its picture is kept, not loaded again.
        key(index, places.count { it.second == index && it.first < side }) {
            HeroArtwork(
                entry?.artworkUrl,
                Modifier.fillMaxSize().graphicsLayer {
                    translationX = swipe.offset + side * size.width
                    alpha = if (side == 0 || swipe.offset != 0f) 1f else 0f
                },
            )
        }
    }
}

/** Swiping the cover: left for the next song, right for the previous one. */
@Composable
internal fun Modifier.swipeCover(state: PlayerUiState, swipe: CoverSwipe, onSkip: (Int) -> Unit): Modifier {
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

/** Remaining time ("12:04") of a minute timer, ticking each second; "akhir lagu" otherwise. */
@Composable
internal fun SleepTimer.label(): String {
    val ends = endsAtElapsed ?: return stringResource(R.string.timer_end_of_track)
    val remaining by produceState(ends - SystemClock.elapsedRealtime(), ends) {
        while (true) {
            value = ends - SystemClock.elapsedRealtime()
            delay(1_000)
        }
    }
    return formatDuration(remaining.coerceAtLeast(0))
}
