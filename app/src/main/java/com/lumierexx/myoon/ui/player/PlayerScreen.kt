// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.player

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.lumierexx.myoon.R
import com.lumierexx.myoon.ui.components.CoverGlow
import com.lumierexx.myoon.ui.components.DeviceSongProblem
import com.lumierexx.myoon.ui.components.LiquidGlass
import com.lumierexx.myoon.ui.components.LocalGlass
import com.lumierexx.myoon.ui.components.PressScale
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.components.pressClickable
import com.lumierexx.myoon.ui.components.rememberPageBackdrop
import com.lumierexx.myoon.ui.components.screenOver
import com.lumierexx.myoon.ui.library.MyoonSheet
import com.lumierexx.myoon.ui.library.SheetFrame
import com.lumierexx.myoon.ui.library.SheetRow
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import dev.chrisbanes.haze.rememberHazeState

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
    /** The queue, next to the lyrics. */
    fun openQueue()
}

private enum class Sheet { None, Options, Timer }

/**
 * Pemutar: gathers the data and actions ([PlayerUi]), the background light and the sheets, and
 * leaves the arrangement to a look ([ArcPlayer]). A look only places the shared parts of
 * PlayerParts.kt, so all of them can do the same things. No dock here.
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
    /** The sung lines; pulled up they open Lirik. */
    lyrics: @Composable (large: Boolean) -> Unit = {},
    /** Where those lines are, relative to Pemutar's full size. */
    onLyricsPlaced: (Rect) -> Unit = {},
    /** Another screen hides Pemutar completely: its background light rests. */
    covered: Boolean = false,
    /** Bass sounding right now (0..1), for the background light. */
    beat: (() -> Float)? = null,
) {
    val current = state.current
    var sheet by rememberSaveable { mutableStateOf(Sheet.None) }
    val context = LocalContext.current
    val release by rememberUpdatedState(onRelease)
    val pullDown = remember(motion) { motion?.let { m -> PullDown(m) { release(it) } } }
    // A new song (or another place in the queue) starts with a centred cover.
    val swipe = remember(state.currentIndex, current?.mediaId) { CoverSwipe() }
    val scrub = rememberScrub()

    // Liquid glass: the capsule refracts the moving background, the round buttons the cover.
    val outerGlass = LocalGlass.current
    val liquidOn = LiquidGlass.available(outerGlass.lightMode) && outerGlass.liquid != null
    val backgroundBackdrop = rememberPageBackdrop()
    val coverBackdrop = rememberPageBackdrop()
    val ui = PlayerUi(
        state = state,
        position = position,
        liked = liked,
        actions = actions,
        deviceProblem = deviceProblem,
        swipe = swipe,
        scrub = scrub,
        open = { motion?.progress ?: 1f },
        coverStart = { motion?.coverStart },
        coverHaze = rememberHazeState(),
        coverBackdrop = if (liquidOn) coverBackdrop else null,
        onOptions = { sheet = Sheet.Options },
        onTimer = { sheet = Sheet.Timer },
    )
    var whole by remember { mutableStateOf<LayoutCoordinates?>(null) }
    BoxWithConstraints(
        modifier.fillMaxSize().background(MyoonColors.Surface).screenOver(stringResource(R.string.player_screen)).onPlaced { whole = it },
    ) {
        Box(Modifier.matchParentSize().then(if (liquidOn) Modifier.layerBackdrop(backgroundBackdrop) else Modifier)) {
            // Moving wash of the cover's colours behind everything, darker towards the controls.
            CoverGlow(current?.artworkUrl, playing = state.isPlaying && !covered, modifier = Modifier.matchParentSize(), beat = beat)
            Box(Modifier.matchParentSize().background(PlayerScrim))
        }
        // Pemutar covers the menus: blurring them would show their ghost through the capsule.
        CompositionLocalProvider(
            LocalGlass provides outerGlass.copy(hazeState = null, liquid = if (liquidOn) backgroundBackdrop else null, lens = false),
        ) {
            ArcPlayer(
                ui,
                screen = DpSize(maxWidth, maxHeight),
                modifier = if (pullDown != null) Modifier.nestedScroll(pullDown) else Modifier,
            ) { large ->
                Box(
                    Modifier.onGloballyPositioned { lines ->
                        whole?.takeIf { it.isAttached }?.let { onLyricsPlaced(it.localBoundingBoxOf(lines, clipBounds = false)) }
                    },
                ) { lyrics(large) }
            }
        }
    }

    if (sheet != Sheet.None) {
        MyoonSheet(onDismiss = { sheet = Sheet.None }) {
            when (sheet) {
                Sheet.Options -> SheetFrame(stringResource(R.string.action_song_options), onClose = { sheet = Sheet.None }) {
                    Column {
                        fun closing(action: () -> Unit) = { sheet = Sheet.None; action() }
                        if (current != null) SheetRow(Symbols.PlaylistAdd, stringResource(R.string.action_add_to_playlist), closing(actions::addToPlaylist))
                        SheetRow(Symbols.Equalizer, stringResource(R.string.eq_title), closing(actions::openEqualizer))
                        if (current?.shareUrl != null) SheetRow(Symbols.Share, stringResource(R.string.share), closing { shareTrack(context, current) })
                    }
                }
                Sheet.Timer -> SheetFrame(state.sleepTimer?.let { stringResource(R.string.timer_active, it.label()) } ?: stringResource(R.string.timer), onClose = { sheet = Sheet.None }) {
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

/**
 * Over the cover's light: lyrics, artist and icons keep at least 4.5 : 1 on it, even on a
 * plain white cover while the bass is at its loudest.
 */
private val PlayerScrim = Brush.verticalGradient(
    0f to MyoonColors.Surface.copy(alpha = 0.64f),
    0.50f to MyoonColors.Surface.copy(alpha = 0.745f),
    1f to MyoonColors.Surface.copy(alpha = 0.90f),
)

@Composable
private fun TimerList(active: SleepTimer?, onPick: (SleepTimerOption) -> Unit) {
    val options = buildList {
        listOf(15, 30, 45, 60).forEach { add(SleepTimerOption.Minutes(it)) }
        add(SleepTimerOption.EndOfTrack)
        if (active != null) add(SleepTimerOption.Off)
    }
    Column {
        options.forEachIndexed { i, option ->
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
