// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.player

import com.lumierexx.myoon.ui.theme.IconSize
import com.lumierexx.myoon.ui.theme.Motion
import com.lumierexx.myoon.ui.components.Leaving
import androidx.compose.runtime.key
import androidx.compose.runtime.derivedStateOf
import androidx.compose.animation.core.animateFloatAsState
import com.lumierexx.myoon.ui.components.rememberNeonWave
import com.lumierexx.myoon.ui.components.shown
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.data.PlayerLook
import com.lumierexx.myoon.ui.components.CoverGlow
import com.lumierexx.myoon.ui.components.prepareCover
import com.lumierexx.myoon.ui.components.DeviceSongProblem
import com.lumierexx.myoon.ui.components.PressScale
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.components.pressClickable
import com.lumierexx.myoon.ui.components.screenOver
import com.lumierexx.myoon.ui.library.MyoonSheet
import com.lumierexx.myoon.ui.library.SheetFrame
import com.lumierexx.myoon.ui.library.SheetRow
import com.lumierexx.myoon.ui.lyrics.LyricsUiState
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Space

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
    fun moveQueueItem(from: Int, to: Int)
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
    /** "Jangan sarankan lagi": asks whether it is about this song or its artist. */
    fun notSuggest()
    /** The queue, next to the lyrics. */
    fun openQueue()
    /** Changes how Pemutar is arranged, now and from now on. */
    fun chooseLook(look: PlayerLook)
}

private enum class Sheet { None, Options, Timer }

/**
 * Pemutar: gathers the data and actions ([PlayerUi]), the background light and the sheets, and
 * leaves the arrangement to a [PlayerLook] ([ArcPlayer] or [StagePlayer]). A look only places the shared parts of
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
    look: PlayerLook = PlayerLook.Arc,
    /** Set when the current song is a file on the phone that cannot be opened. */
    deviceProblem: DeviceSongProblem? = null,
    /** Opening out of the mini player and being pulled back down; null: always fully open. */
    motion: PlayerMotion? = null,
    onRelease: (velocityY: Float) -> Unit = {},
    lyrics: LyricsUiState = LyricsUiState.Idle,
    /** Opens Lirik. */
    onLyrics: () -> Unit = {},
    /** For the sung lines: pulled up they open Lirik. */
    lyricsCard: Modifier = Modifier,
    /** Place in the song at this very moment, asked for every frame while words light up. */
    now: () -> Long = { position.value },
    /** Where those lines are, relative to Pemutar's full size. */
    onLyricsPlaced: (Rect) -> Unit = {},
    /** Another screen hides Pemutar completely: its background light rests. */
    covered: Boolean = false,
    /** Bass sounding right now (0..1), for the background light. */
    beat: (() -> Float)? = null,
    /** Sound bands right now, for the wave along the seek bar; null: a plain line. */
    wave: ((FloatArray) -> Unit)? = null,
) {
    val current = state.current
    var sheet by rememberSaveable { mutableStateOf(Sheet.None) }
    val context = LocalContext.current
    val release by rememberUpdatedState(onRelease)
    val pullDown = remember(motion) { motion?.let { m -> PullDown(m) { release(it) } } }
    val (covers, places) = rememberCoverStrip(state)
    // Whichever song comes next, its colours are there when its cover is.
    val besides = listOf(state.nextIndex, state.previousIndex).mapNotNull { state.queue.getOrNull(it)?.artworkUrl }
    LaunchedEffect(besides) { besides.forEach { prepareCover(context, it) } }
    val scrub = rememberScrub()

    var whole by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val placed by rememberUpdatedState(onLyricsPlaced)
    val neon = rememberNeonWave(state.isPlaying && !covered, wave)
    fun ui(shows: PlayerLook, here: () -> Float) = PlayerUi(
        wave = neon,
        state = state,
        position = position,
        liked = liked,
        actions = actions,
        deviceProblem = deviceProblem,
        covers = covers,
        places = places,
        scrub = scrub,
        open = { motion?.progress ?: 1f },
        coverStart = { motion?.coverStart },
        lyrics = lyrics,
        now = now,
        moving = state.isPlaying && !covered,
        onLyrics = onLyrics,
        lyricsCard = if (shows != look) Modifier else Modifier
            .onGloballyPositioned { lines -> whole?.takeIf { it.isAttached }?.let { placed(it.localBoundingBoxOf(lines, clipBounds = false)) } }
            .then(lyricsCard),
        onOptions = { sheet = Sheet.Options },
        onTimer = { sheet = Sheet.Timer },
        here = here,
    )
    // From Busur (0) to Panggung (1), or on the way.
    val stage = animateFloatAsState(if (look == PlayerLook.Stage) 1f else 0f, Motion.screen(), label = "look")
    val seen by remember { derivedStateOf { PlayerLook.entries.filter { if (it == PlayerLook.Stage) stage.value > 0f else stage.value < 1f } } }
    BoxWithConstraints(
        modifier.fillMaxSize().background(MyoonColors.Surface).screenOver(stringResource(R.string.player_screen)).onPlaced { whole = it },
    ) {
        // The cover's colours behind everything, dark enough for text by themselves.
        CoverGlow(current?.artworkUrl, playing = state.isPlaying && !covered, modifier = Modifier.matchParentSize(), beat = beat)
        val screen = DpSize(maxWidth, maxHeight)
        val pulled = if (pullDown != null) Modifier.nestedScroll(pullDown) else Modifier
        // Busur lies below, and its cover stays until Panggung's lies over it: never a gap between them.
        for (shown in seen) key(shown) {
            val touch = if (shown == look) pulled else Leaving
            when (shown) {
                PlayerLook.Arc -> ArcPlayer(ui(shown) { 1f - stage.value }, screen, touch)
                PlayerLook.Stage -> StagePlayer(ui(shown) { stage.value }, screen, touch)
            }
        }
    }

    if (sheet != Sheet.None) {
        MyoonSheet(onDismiss = { sheet = Sheet.None }) {
            when (sheet) {
                Sheet.Options -> SheetFrame(stringResource(R.string.look_title), onClose = { sheet = Sheet.None }) {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        // Leaves at once, so the other look is seen right away.
                        LookPicker(look, current?.artworkUrl, Modifier.padding(bottom = Space.lg)) {
                            sheet = Sheet.None
                            if (it != look) actions.chooseLook(it)
                        }
                        if (look == PlayerLook.Stage) PlayerSwitches(ui(look) { 1f }, onLeave = { sheet = Sheet.None }, modifier = Modifier.padding(bottom = Space.md))
                        fun closing(action: () -> Unit) = { sheet = Sheet.None; action() }
                        if (current != null) SheetRow(Symbols.PlaylistAdd, stringResource(R.string.action_add_to_playlist), closing(actions::addToPlaylist))
                        SheetRow(Symbols.Equalizer, stringResource(R.string.eq_title), closing(actions::openEqualizer))
                        if (current?.shareUrl != null) SheetRow(Symbols.Share, stringResource(R.string.share), closing { shareTrack(context, current) })
                        if (current != null) SheetRow(Symbols.Block, stringResource(R.string.not_suggest), closing(actions::notSuggest))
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
                if (active?.option == option) Icon(Symbols.Check, null, tint = MyoonColors.Primary, modifier = Modifier.size(IconSize.inline))
            }
        }
    }
}

/** Shares the public YouTube Music link of the track (the text only, no audio). */
private fun shareTrack(context: Context, entry: QueueEntry) {
    val url = entry.shareUrl ?: return
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "${entry.shown.title} · ${entry.shown.artist}\n$url")
    context.startActivity(Intent.createChooser(send, context.getString(R.string.share_chooser)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
