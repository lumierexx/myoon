// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.nav

import com.lumierexx.myoon.ui.components.notDrawnWhile
import com.lumierexx.myoon.ui.components.shown
import androidx.compose.runtime.derivedStateOf
import com.lumierexx.myoon.ui.player.pullCard
import com.lumierexx.myoon.ui.player.PullDown
import com.lumierexx.myoon.ui.player.QueueList
import com.lumierexx.myoon.ui.components.animateAppLight
import com.lumierexx.myoon.ui.components.TopTint
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import com.lumierexx.myoon.ui.lyrics.expandFromCard
import com.lumierexx.myoon.ui.theme.Radius
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.lumierexx.myoon.appGraph
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.toSize
import com.lumierexx.myoon.R
import com.lumierexx.myoon.ui.components.DeviceSongProblem
import com.lumierexx.myoon.ui.library.rememberDeviceAccess
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import android.widget.Toast
import com.lumierexx.myoon.AppRequest
import com.lumierexx.myoon.core.importing.MusicLink
import com.lumierexx.myoon.core.model.CatalogArtist
import com.lumierexx.myoon.core.model.CatalogCollection
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.emptyFlow
import com.lumierexx.myoon.core.model.CatalogItem
import com.lumierexx.myoon.ui.browse.BrowseActions
import com.lumierexx.myoon.ui.browse.BrowsePage
import com.lumierexx.myoon.ui.browse.BrowseScreen
import com.lumierexx.myoon.ui.browse.BrowseViewModel
import com.lumierexx.myoon.ui.player.FLING
import com.lumierexx.myoon.ui.player.HAND_OVER
import com.lumierexx.myoon.ui.player.handOver
import com.lumierexx.myoon.ui.player.PlayerMotion
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import com.lumierexx.myoon.data.LocalPrefs
import com.lumierexx.myoon.data.PlayerLook
import com.lumierexx.myoon.ui.about.AboutScreen
import com.lumierexx.myoon.ui.account.RecapScreen
import com.lumierexx.myoon.ui.equalizer.EqualizerScreen
import com.lumierexx.myoon.ui.components.LocalOpenArtist
import com.lumierexx.myoon.ui.components.LocalTrackMissing
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.discover.Mixer
import com.lumierexx.myoon.ui.components.DockTab
import com.lumierexx.myoon.ui.components.FloatingDock
import com.lumierexx.myoon.ui.components.GlassEnvironment
import com.lumierexx.myoon.ui.components.LocalGlass
import com.lumierexx.myoon.ui.components.LocalConnection
import com.lumierexx.myoon.ui.components.LocalOnline
import com.lumierexx.myoon.ui.components.LiquidGlass
import com.lumierexx.myoon.ui.components.MenuHost
import com.lumierexx.myoon.ui.components.rememberPageBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.lumierexx.myoon.ui.components.LocalPageVisible
import com.lumierexx.myoon.ui.components.LocalPlaying
import com.lumierexx.myoon.ui.components.LocalProfileNews
import com.lumierexx.myoon.ui.components.openLink
import com.lumierexx.myoon.ui.components.prepareCover
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.lumierexx.myoon.ui.components.MiniPlayerState
import com.lumierexx.myoon.ui.components.PlaybackErrorCard
import com.lumierexx.myoon.ui.components.UndoCapsule
import com.lumierexx.myoon.ui.components.UndoOffer
import com.lumierexx.myoon.ui.home.HomeScreen
import com.lumierexx.myoon.ui.library.AddToPlaylistSheet
import com.lumierexx.myoon.ui.library.CollectionActions
import com.lumierexx.myoon.ui.library.CollectionFilter
import com.lumierexx.myoon.ui.library.CollectionScreen
import com.lumierexx.myoon.ui.library.LibraryEnvironment
import com.lumierexx.myoon.ui.library.DataNoticeDialog
import com.lumierexx.myoon.ui.library.LibraryViewModel
import com.lumierexx.myoon.ui.library.NotSuggestSheet
import com.lumierexx.myoon.ui.library.NotSuggestedScreen
import com.lumierexx.myoon.ui.library.SuggestionsViewModel
import com.lumierexx.myoon.core.discover.NotSuggested
import com.lumierexx.myoon.core.lyrics.LyricsOption
import com.lumierexx.myoon.ui.account.AccountViewModel
import com.lumierexx.myoon.ui.account.SignInScreen
import com.lumierexx.myoon.ui.library.LocalLibrary
import com.lumierexx.myoon.ui.library.ProfileScreen
import com.lumierexx.myoon.ui.library.TrackActions
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.ui.lyrics.LyricsActions
import com.lumierexx.myoon.ui.lyrics.LyricsScreen
import com.lumierexx.myoon.ui.lyrics.LyricsUiState
import com.lumierexx.myoon.ui.lyrics.LyricsViewModel
import com.lumierexx.myoon.ui.player.PlayerActions
import com.lumierexx.myoon.ui.player.PlayerScreen
import com.lumierexx.myoon.ui.player.PlayerViewModel
import com.lumierexx.myoon.ui.player.SleepTimerOption
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lumierexx.myoon.ui.autodj.AutoDjPlayback
import com.lumierexx.myoon.ui.autodj.AutoDjScreen
import com.lumierexx.myoon.ui.autodj.AutoDjViewModel
import com.lumierexx.myoon.ui.home.HomeViewModel
import com.lumierexx.myoon.ui.search.SearchScreen
import com.lumierexx.myoon.ui.search.SearchViewModel
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.Space
import dev.chrisbanes.haze.hazeSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import dev.chrisbanes.haze.rememberHazeState

/** App shell: Beranda, Cari and Koleksi under the floating dock; Pemutar, Profil and Tentang on top. */
@UnstableApi
@Composable
fun MyoonAppUi(vm: PlayerViewModel, search: SearchViewModel, library: LibraryViewModel, prefs: LocalPrefs, requests: Flow<AppRequest> = emptyFlow()) {
    val state by vm.state.collectAsStateWithLifecycle()
    // Read only by the seek bar (and Lanjutkan on tap), so the tick does not recompose the shell.
    val position = vm.position.collectAsStateWithLifecycle()
    // Handed on as they are, like the position: only the seek bar and the light read them.
    val soundPrint = vm.soundPrint.collectAsStateWithLifecycle()
    val beat = remember(vm) { { vm.beat() } }
    val now = remember(vm) { { vm.now() } }
    val wave = remember(vm) { { out: FloatArray -> vm.wave(out) } }
    val searchState by search.state.collectAsStateWithLifecycle()
    val home: HomeViewModel = viewModel()
    val homeFeed by home.feed.collectAsStateWithLifecycle()
    val autoDj: AutoDjViewModel = viewModel()
    val autoDjState by autoDj.state.collectAsStateWithLifecycle()
    val libraryState by library.state.collectAsStateWithLifecycle()
    val importing by library.importing.collectAsStateWithLifecycle()
    val lightMode by prefs.lightMode.collectAsStateWithLifecycle()
    val look by prefs.playerLook.collectAsStateWithLifecycle()
    val crossfade by prefs.crossfade.collectAsStateWithLifecycle()
    val crossfadeCollections by prefs.crossfadeCollections.collectAsStateWithLifecycle()
    val normalize by prefs.normalize.collectAsStateWithLifecycle()
    val dataSaver by prefs.dataSaver.collectAsStateWithLifecycle()
    val versionNewsOn by prefs.versionNews.collectAsStateWithLifecycle()
    val versionNews = LocalContext.current.appGraph.versionNews
    val newVersion by versionNews.newer.collectAsStateWithLifecycle()
    val newVersionUnseen by versionNews.unseen.collectAsStateWithLifecycle()
    val releasesPage = stringResource(R.string.source_url) + "/releases"
    val eq by prefs.eq.collectAsStateWithLifecycle()
    var eqOpen by rememberSaveable { mutableStateOf(false) }
    val deviceMusic = LocalContext.current.appGraph.deviceMusic
    val onlineSignal = LocalContext.current.appGraph.online
    val online = onlineSignal.count
    val deviceSongs by deviceMusic.songs.collectAsStateWithLifecycle()
    val deviceAsked by prefs.deviceAsked.collectAsStateWithLifecycle()
    // Already allowed: read the files once, so songs that are gone can be marked.
    LaunchedEffect(Unit) { deviceMusic.refresh() }
    val missingIds = remember(deviceSongs) {
        deviceSongs?.mapTo(HashSet()) { it.track.id.value }
    }
    var tab by rememberSaveable { mutableStateOf(DockTab.Home) }
    var playerOpen by rememberSaveable { mutableStateOf(false) }
    val motionScope = rememberCoroutineScope()
    val motion = remember { PlayerMotion(playerOpen, motionScope) }
    LaunchedEffect(playerOpen) { motion.show(playerOpen) }
    val haptics = LocalHapticFeedback.current
    val fling = with(LocalDensity.current) { FLING.toPx() }
    // The finger let go of the mini player or of Pemutar.
    fun releasePlayer(velocityY: Float) {
        val open = motion.settle(playerOpen, velocityY, fling)
        if (open != playerOpen) haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
        playerOpen = open
    }
    var profileOpen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(profileOpen, newVersion) { if (profileOpen) versionNews.markSeen() }
    var aboutOpen by rememberSaveable { mutableStateOf(false) }
    var recapOpen by rememberSaveable { mutableStateOf(false) }
    var signInOpen by rememberSaveable { mutableStateOf(false) }
    // The playing song lights the menus and Profil. Handed on unread: only the light follows the frames.
    val appLight = animateAppLight(tab, profileOpen, state.current != null, state.current?.artworkUrl)
    // The light behind Pemutar is ready before it opens.
    val appContext = LocalContext.current
    LaunchedEffect(state.current?.artworkUrl) { state.current?.artworkUrl?.let { prepareCover(appContext, it) } }
    val playing = remember { { state.isPlaying } }
    val accountVm: AccountViewModel = viewModel()
    // Artist, album and playlist pages, stacked over the menus and under the dock.
    val browseVm: BrowseViewModel = viewModel()
    val pages by browseVm.pages.collectAsStateWithLifecycle()
    fun openPage(item: CatalogItem) {
        browseVm.open(item)
        playerOpen = false
    }
    fun openArtist(name: String) = openPage(CatalogArtist(Mixer.primaryArtist(name), null))
    val browseActions = remember(vm, browseVm, library) {
        BrowseActions(
            play = { tracks, i, collection -> vm.playTracks(tracks, i, collection) },
            open = browseVm::open,
            save = library::saveAsPlaylist,
            retry = browseVm::retry,
            back = browseVm::back,
        )
    }
    val account by accountVm.ui.collectAsStateWithLifecycle()
    val recapShown = recapOpen && account.recap != null
    // Restored open: its songs were never asked for in this process.
    LaunchedEffect(recapShown) { if (recapShown && account.recapTracks == null) accountVm.loadRecap() }
    var lyricsOpen by rememberSaveable { mutableStateOf(false) }
    // Lirik (or the queue next to it) is pulled up out of the sung lines in Pemutar.
    var queueShown by rememberSaveable { mutableStateOf(false) }
    val lyricsMotion = remember { PlayerMotion(lyricsOpen, motionScope) }
    LaunchedEffect(lyricsOpen) { lyricsMotion.show(lyricsOpen) }
    fun releaseLyrics(velocityY: Float) {
        val open = lyricsMotion.settle(lyricsOpen, velocityY, fling)
        if (open != lyricsOpen) haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
        lyricsOpen = open
    }
    val onLyricsRelease by rememberUpdatedState(::releaseLyrics)
    val pullLyrics = remember(lyricsMotion) { PullDown(lyricsMotion) { onLyricsRelease(it) } }
    val lyricsCovers by remember { derivedStateOf { lyricsMotion.progress == 1f } }
    val lyricsVm: LyricsViewModel = viewModel()
    val lyricsState by lyricsVm.state.collectAsStateWithLifecycle()
    val lyricsChoice by lyricsVm.choice.collectAsStateWithLifecycle()
    var collectionFilter by rememberSaveable { mutableStateOf(CollectionFilter.All) }
    var openPlaylistId by rememberSaveable { mutableStateOf<Long?>(null) }
    // Song waiting for "Tambahkan ke Playlist" (rows, Pemutar).
    var addTarget by remember { mutableStateOf<Track?>(null) }
    val haze = rememberHazeState()
    val density = LocalDensity.current
    var dockPx by remember { mutableIntStateOf(0) }
    val dockScroll = remember(density) { DockScroll(with(density) { 48.dp.toPx() }) }
    val talkBack = rememberTouchExploration()
    val queueMoved by prefs.queueMoved.collectAsStateWithLifecycle()
    val suggestions: SuggestionsViewModel = viewModel()
    val notSuggested by suggestions.entries.collectAsStateWithLifecycle()
    val rules = remember(notSuggested) { NotSuggested(notSuggested) }
    var notSuggestedOpen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(profileOpen) { if (!profileOpen) notSuggestedOpen = false }
    // Song whose ⋮ menu said "Jangan sarankan lagi".
    var notSuggestTarget by remember { mutableStateOf<Track?>(null) }
    // "Urungkan", for the last thing removed from the queue, a playlist or the suggestions.
    val removedSongs by vm.removed.collectAsStateWithLifecycle()
    val removedTrack by library.removed.collectAsStateWithLifecycle()
    val suggestionChange by suggestions.change.collectAsStateWithLifecycle()
    val undo = when {
        suggestionChange != null -> UndoOffer(stringResource(if (suggestionChange?.stopped == true) R.string.undo_not_suggest else R.string.undo_suggest_again)) {
            suggestions.undo()
            // The songs Auto-DJ had lined up.
            vm.putBack()
        }
        removedSongs != null -> UndoOffer(stringResource(R.string.undo_queue), vm::putBack)
        removedTrack != null -> UndoOffer(stringResource(R.string.undo_playlist), library::putBack)
        else -> null
    }
    fun forgetUndo() {
        vm.forgetRemoved()
        library.forgetRemoved()
        suggestions.forgetChange()
    }
    // As long as the person set in Android, and long enough to be reached with TalkBack.
    val undoMs = LocalAccessibilityManager.current
        ?.calculateRecommendedTimeoutMillis(if (talkBack) UNDO_TALKBACK_MS else UNDO_MS, containsIcons = false, containsText = true, containsControls = true) ?: UNDO_MS
    LaunchedEffect(removedSongs, removedTrack, suggestionChange) {
        if (undo == null) return@LaunchedEffect
        delay(undoMs)
        forgetUndo()
    }

    val current = state.current
    LaunchedEffect(current == null) {
        if (current == null) {
            playerOpen = false
            lyricsOpen = false
        }
    }
    // A file on the phone that does not play: say why, and offer the permission right there.
    val access = rememberDeviceAccess(deviceAsked, prefs::setDeviceAsked)
    val localSong = current?.mediaId?.startsWith(TrackId.LOCAL_PREFIX) == true
    val deviceProblem = when {
        !localSong || state.failure == null -> null
        !access.granted && access.canAsk -> DeviceSongProblem.NoAccess(R.string.device_permission_allow, access.request)
        !access.granted -> DeviceSongProblem.NoAccess(R.string.device_permission_settings, access.openSettings)
        missingIds != null && current.mediaId !in missingIds -> DeviceSongProblem.Missing
        else -> null
    }
    val onAccess by rememberUpdatedState {
        onlineSignal.again()
        if (localSong && state.failure != null) vm.retry()
    }
    var hadAccess by remember { mutableStateOf(access.granted) }
    LaunchedEffect(access.granted) {
        // Just allowed: play the song that was waiting for it and load the covers.
        if (access.granted && !hadAccess) onAccess()
        hadAccess = access.granted
    }
    // Lyrics are asked for only while Pemutar or Lirik is open, one song at a time.
    val lyricsWanted = playerOpen || lyricsOpen
    val songLength = current?.durationMs ?: state.durationMs.takeIf { it > 0 }
    LaunchedEffect(current?.mediaId, songLength != null, lyricsWanted) {
        if (lyricsWanted) lyricsVm.follow(current?.toTrack()?.copy(durationMs = songLength))
    }
    LaunchedEffect(lyricsOpen) {
        vm.setFastPosition(lyricsOpen)
        if (!lyricsOpen) lyricsVm.closeChoice()
    }
    // Lirik lights up single words, and so does Panggung; Busur does not.
    val wordsShown = lyricsOpen || (playerOpen && look == PlayerLook.Stage)
    LaunchedEffect(wordsShown) { lyricsVm.showWords(wordsShown) }
    LaunchedEffect(lyricsState, lyricsWanted) {
        vm.lineStarts = (lyricsState as? LyricsUiState.Ready)?.takeIf { lyricsWanted }?.song?.starts.orEmpty()
    }

    val overlay = playerOpen || profileOpen || aboutOpen || lyricsOpen || signInOpen || recapShown || pages.isNotEmpty() || eqOpen
    // Another screen or list always starts with the full dock.
    LaunchedEffect(tab, openPlaylistId, collectionFilter, profileOpen, pages.size, recapShown) { dockScroll.expand() }
    BackHandler(enabled = signInOpen) { signInOpen = false }
    BackHandler(enabled = lyricsOpen) { lyricsOpen = false }
    BackHandler(enabled = playerOpen && !lyricsOpen) { playerOpen = false }
    BackHandler(enabled = aboutOpen && !playerOpen) { aboutOpen = false }
    BackHandler(enabled = eqOpen) { eqOpen = false }
    BackHandler(enabled = profileOpen && !aboutOpen && !playerOpen) { profileOpen = false }
    BackHandler(enabled = notSuggestedOpen && !aboutOpen && !playerOpen) { notSuggestedOpen = false }
    // Above Profil: Recap, then the pages opened from it or from anywhere else.
    BackHandler(enabled = recapShown && !playerOpen) { recapOpen = false }
    BackHandler(enabled = pages.isNotEmpty() && !playerOpen) { browseVm.back() }
    BackHandler(enabled = !overlay && tab == DockTab.Collection && openPlaylistId != null) { openPlaylistId = null }
    BackHandler(enabled = !overlay && tab != DockTab.Home && !(tab == DockTab.Collection && openPlaylistId != null)) { tab = DockTab.Home }

    fun openCollection(filter: CollectionFilter, playlist: Long? = null) {
        collectionFilter = filter
        openPlaylistId = playlist
        profileOpen = false
        tab = DockTab.Collection
    }

    // Opened by a shortcut, the widget or a link: go there from whatever was open.
    var focusSearch by remember { mutableStateOf(false) }
    val context = LocalContext.current
    LaunchedEffect(requests) {
        fun say(text: Int) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
        fun leaveTo(target: DockTab?) {
            signInOpen = false
            lyricsOpen = false
            eqOpen = false
            aboutOpen = false
            profileOpen = false
            recapOpen = false
            playerOpen = false
            browseVm.closeAll()
            addTarget = null
            if (target != null) tab = target
        }
        requests.collectLatest { request ->
            when (request) {
                AppRequest.Player -> if (vm.awaitSong { true } != null) {
                    leaveTo(null)
                    playerOpen = true
                }
                AppRequest.Resume -> if (vm.resumeLast()) {
                    leaveTo(null)
                    playerOpen = true
                } else {
                    say(R.string.shortcut_nothing)
                }
                AppRequest.Search -> {
                    leaveTo(DockTab.Search)
                    focusSearch = true
                }
                AppRequest.Liked -> {
                    leaveTo(null)
                    openCollection(CollectionFilter.Liked)
                }
                AppRequest.AutoDj -> leaveTo(DockTab.AutoDj)
                AppRequest.UnknownLink -> say(R.string.link_unknown)
                is AppRequest.Link -> when (val link = request.link) {
                    is MusicLink.Song -> {
                        say(R.string.link_opening)
                        leaveTo(null)
                        vm.playLinked(link.id)
                        // Unless something else was opened while it loaded.
                        if (!profileOpen && !signInOpen && browseVm.pages.value.isEmpty()) playerOpen = true
                    }
                    is MusicLink.Collection -> {
                        leaveTo(null)
                        openPage(CatalogCollection(link.listId, "", "", null, link.isAlbum))
                    }
                }
            }
        }
    }

    // Lists scroll under the dock: pad by the dock height plus 12 dp margin and a gap.
    val bottomPadding = with(density) { dockPx.toDp() } + 36.dp

    val lyricsActions = remember(vm, lyricsVm) {
        object : LyricsActions {
            override fun close() { lyricsOpen = false }
            override fun previous() = vm.previous()
            override fun togglePlay() = vm.togglePlay()
            override fun next() = vm.next()
            override fun seekTo(ms: Long) = vm.seekTo(ms)
            override fun retry() = lyricsVm.retry()
            override fun shift(ms: Long) = lyricsVm.shift(ms)
            override fun openChoice() = lyricsVm.openChoice()
            override fun choose(option: LyricsOption?) = lyricsVm.choose(option)
            override fun closeChoice() = lyricsVm.closeChoice()
        }
    }

    val actions = remember(vm) {
        object : PlayerActions {
            override fun close() { playerOpen = false }
            override fun togglePlay() = vm.togglePlay()
            override fun next() = vm.next()
            override fun skipTo(index: Int) = vm.skipTo(index)
            override fun previous() = vm.previous()
            override fun seekToFraction(fraction: Float) = vm.seekToFraction(fraction)
            override fun toggleShuffle() = vm.toggleShuffle()
            override fun cycleRepeat() = vm.cycleRepeat()
            override fun playQueueItem(index: Int) = vm.playQueueItem(index)
            override fun removeQueueItem(index: Int) {
                forgetUndo()
                vm.removeQueueItem(index)
            }
            override fun moveQueueItem(from: Int, to: Int) {
                vm.moveQueueItem(from, to)
                prefs.setQueueMoved()
            }
            override fun setSleepTimer(option: SleepTimerOption) = vm.setSleepTimer(option)
            override fun retry() = vm.retry()
            override fun dismissError() = vm.dismissError()
            override fun toggleLiked() {
                vm.state.value.current?.let { library.toggleLiked(it.toTrack()) }
            }
            override fun addToPlaylist() {
                addTarget = vm.state.value.current?.toTrack()
            }
            override fun saveQueue(name: String) = library.saveAsPlaylist(name, vm.state.value.queue.map { it.toTrack() })
            override fun openEqualizer() {
                eqOpen = true
            }
            override fun notSuggest() {
                notSuggestTarget = vm.state.value.current?.toTrack()
            }
            override fun openQueue() {
                queueShown = true
                lyricsOpen = true
            }
            override fun chooseLook(look: PlayerLook) = prefs.setPlayerLook(look)
            override fun openArtist() {
                vm.state.value.current?.shown?.artist?.takeIf { it.isNotBlank() }?.let { openArtist(it) }
            }
        }
    }
    val trackActions = remember(vm, library) {
        object : TrackActions {
            override fun playNext(track: Track) = vm.playNext(track)
            override fun enqueue(track: Track) = vm.enqueue(track)
            override fun toggleLiked(track: Track) = library.toggleLiked(track)
            override fun addToPlaylist(track: Track) {
                addTarget = track
            }
            override fun openArtist(name: String) = openArtist(name)
            override fun notSuggest(track: Track) {
                notSuggestTarget = track
            }
        }
    }
    val collectionActions = remember(vm, library) {
        object : CollectionActions {
            override fun play(tracks: List<Track>, index: Int, fromPlaylist: Long?, collection: Boolean) {
                vm.playTracks(tracks, index, collection)
                fromPlaylist?.let(library::markPlaylistPlayed)
            }
            override fun createPlaylist(name: String) = library.createPlaylist(name)
            override fun renamePlaylist(id: Long, name: String) = library.renamePlaylist(id, name)
            override fun deletePlaylist(id: Long) = library.deletePlaylist(id)
            override fun removeFromPlaylist(playlistId: Long, track: Track) {
                forgetUndo()
                library.removeFromPlaylist(playlistId, track)
            }
            override fun movePlaylistTrack(playlistId: Long, from: Int, to: Int) = library.movePlaylistTrack(playlistId, from, to)
            override fun playlistTracks(id: Long) = library.playlistTracks(id)
            override fun openProfile() {
                profileOpen = true
            }
            override fun importPlaylist(link: String, onDone: (com.lumierexx.myoon.data.ImportOutcome, String) -> Unit) =
                library.importPlaylist(link, onDone)

            override fun openSearch() {
                tab = DockTab.Search
            }
        }
    }

    val accountShelves = remember(account, rules) {
        if (account.signedIn) account.shelves.mapNotNull { shelf -> shelf.only { it !in rules } } else emptyList()
    }

    // Pemutar hides all of it: menus, pages and the glass dock need no drawing then.
    val hasSong = rememberUpdatedState(current != null)
    val underPlayer = remember { { hasSong.value && motion.fullyOpen } }

    // Liquid glass (dock and mini player): the menus and the pages over them, recorded for the dock to refract.
    val liquidOn = LiquidGlass.available(lightMode)
    val tabsBackdrop = rememberPageBackdrop()
    // Without a surface of its own: this layer is always there, and with no page open it must
    // stay see-through or the dock would refract plain black instead of the menus.
    val browseBackdrop = rememberLayerBackdrop()
    val pageBackdrop = rememberCombinedBackdrop(tabsBackdrop, browseBackdrop)
    val appBackdrop = rememberPageBackdrop()
    CompositionLocalProvider(
        LocalGlass provides GlassEnvironment(haze, lightMode, liquid = if (liquidOn) pageBackdrop else null, lens = true),
        LocalLibrary provides LibraryEnvironment(libraryState.likedIds, trackActions),
        LocalOnline provides online,
        LocalConnection provides onlineSignal.connection,
        LocalPlaying provides playing,
        LocalProfileNews provides newVersionUnseen,
        LocalOpenArtist provides { name: String -> openArtist(name) },
        LocalTrackMissing provides { id: String -> id.startsWith(TrackId.LOCAL_PREFIX) && missingIds != null && id !in missingIds },
    ) {
        // ⋮ menus open above everything and refract the whole app under them.
        MenuHost(if (liquidOn) appBackdrop else null, lightMode) {
        Box(Modifier.fillMaxSize().background(MyoonColors.Surface)) {
            Box(
                Modifier
                    .notDrawnWhile(underPlayer)
                    .fillMaxSize()
                    .then(if (liquidOn) Modifier.layerBackdrop(tabsBackdrop) else Modifier)
                    .hazeSource(haze)
                    .nestedScroll(dockScroll.connection),
            ) {
                TopTint({ appLight.value })
                // Hidden under Pemutar, Profil and other pages: the bars on the playing song stop.
                CompositionLocalProvider(LocalPageVisible provides !overlay) {
                    // Switching menus: the new screen fades in and slides a little from the side
                    // of its menu (left or right of the old one), the old one fades out.
                    AnimatedContent(
                        targetState = tab,
                        transitionSpec = {
                            val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                            (fadeIn(tween(220, delayMillis = 60)) + slideInHorizontally(tween(280)) { dir * it / 12 })
                                .togetherWith(fadeOut(tween(140)) + slideOutHorizontally(tween(280)) { -dir * it / 16 })
                        },
                        label = "tab",
                    ) { shownTab ->
                    when (shownTab) {
                        DockTab.Home -> HomeScreen(
                            library = libraryState,
                            feed = homeFeed,
                            testTracks = state.library,
                            currentTrackId = current?.mediaId,
                            currentPositionMs = { position.value },
                            onPlay = vm::playTracks,
                            onResume = { vm.resume(it.queue, it.index, it.positionMs) },
                            onOpenLiked = { openCollection(CollectionFilter.Liked) },
                            onOpenPlaylist = { openCollection(CollectionFilter.All, it) },
                            onAutoDj = { tab = DockTab.AutoDj },
                            onArtist = { name -> openArtist(name) },
                            onAccount = { profileOpen = true },
                            onSearch = { tab = DockTab.Search },
                            bottomPadding = bottomPadding,
                            accountShelves = accountShelves,
                            recap = account.recap.takeIf { account.signedIn },
                            onOpenRecap = {
                                recapOpen = true
                                accountVm.loadRecap()
                            },
                        )
                        DockTab.Search -> SearchScreen(
                            state = searchState,
                            currentTrackId = current?.mediaId,
                            onQueryChange = search::onQueryChange,
                            onSubmit = search::submit,
                            onRetry = search::retry,
                            onRemoveHistory = search::removeHistory,
                            onClearHistory = search::clearHistory,
                            onOpen = ::openPage,
                            focusField = focusSearch,
                            onFieldFocused = { focusSearch = false },
                            onScope = search::setScope,
                            onPlay = vm::playTracks,
                            onAccount = { profileOpen = true },
                            bottomPadding = bottomPadding,
                        )
                        DockTab.AutoDj -> AutoDjScreen(
                            state = autoDjState,
                            playback = AutoDjPlayback(
                                queue = state.queue.map { it.toTrack() },
                                currentIndex = state.currentIndex,
                                isPlaying = state.showsPause,
                            ),
                            onSelectSeed = autoDj::selectSeed,
                            onToggleMood = autoDj::toggleMood,
                            onStart = { fresh -> autoDj.startStation(fresh, vm::playStation) },
                            onTogglePlay = vm::togglePlay,
                            onPlayQueueItem = vm::playQueueItem,
                            onDismissProblem = autoDj::dismissProblem,
                            onAskAgain = autoDj::askAgain,
                            onAccount = { profileOpen = true },
                            onSearch = { tab = DockTab.Search },
                            bottomPadding = bottomPadding,
                        )
                        DockTab.Collection -> CollectionScreen(
                            state = libraryState,
                            filter = collectionFilter,
                            onFilter = { collectionFilter = it },
                            openPlaylistId = openPlaylistId,
                            onOpenPlaylist = { openPlaylistId = it },
                            currentTrackId = current?.mediaId,
                            actions = collectionActions,
                            importing = importing,
                            bottomPadding = bottomPadding,
                            account = account,
                            onAccountRefresh = accountVm::refresh,
                            onOpenAccountPlaylist = accountVm::openPlaylist,
                            deviceSongs = deviceSongs,
                            deviceAsked = deviceAsked,
                            onDeviceAsked = prefs::setDeviceAsked,
                        )
                    }
                    }
                }
            }

            // Profil, Recap and the artist, album and playlist pages; the dock stays above them.
            // The box itself never moves: a page that slides in cannot be recorded on its own,
            // the dock would go on refracting it where the slide began.
            Box(
                Modifier
                    .notDrawnWhile(underPlayer)
                    .fillMaxSize()
                    .then(if (liquidOn) Modifier.layerBackdrop(browseBackdrop) else Modifier)
                    .hazeSource(haze, zIndex = 1f)
                    .nestedScroll(dockScroll.connection),
            ) {
                // Not part of the page's own background: plain glass, not a lens of what lies under them.
                CompositionLocalProvider(
                    LocalGlass provides LocalGlass.current.copy(liquid = null, lens = false),
                    LocalPageVisible provides !playerOpen,
                ) {
                    AnimatedVisibility(
                        visible = profileOpen,
                        enter = slideInHorizontally(tween(220)) { it } + fadeIn(tween(220)),
                        exit = slideOutHorizontally(tween(200)) { it } + fadeOut(tween(200)),
                    ) {
                        ProfileScreen(
                            state = libraryState,
                            topTint = { appLight.value },
                            crossfade = crossfade,
                            onCrossfadeChange = prefs::setCrossfade,
                            crossfadeCollections = crossfadeCollections,
                            onCrossfadeCollectionsChange = prefs::setCrossfadeCollections,
                            normalize = normalize,
                            onNormalizeChange = prefs::setNormalize,
                            dataSaver = dataSaver,
                            onDataSaverChange = prefs::setDataSaver,
                            versionNews = versionNewsOn,
                            onVersionNewsChange = prefs::setVersionNews,
                            newVersion = newVersion?.toString(),
                            onNewVersion = { openLink(context, releasesPage) },
                            eqOn = eq.enabled,
                            onEqualizer = { eqOpen = true },
                            lightMode = lightMode,
                            onLightModeChange = prefs::setLightMode,
                            onBack = { profileOpen = false },
                            onOpenCollection = { openCollection(it) },
                            onClearHistory = library::clearHistory,
                            onAbout = { aboutOpen = true },
                            onBackup = library::backupTo,
                            onRestore = library::restoreFrom,
                            account = account,
                            onSignIn = { signInOpen = true },
                            onSignOut = accountVm::signOut,
                            notSuggested = notSuggested,
                            onNotSuggested = { notSuggestedOpen = true },
                            bottomPadding = bottomPadding,
                        )
                    }
                    AnimatedVisibility(
                        visible = notSuggestedOpen && profileOpen,
                        enter = slideInHorizontally(tween(220)) { it } + fadeIn(tween(220)),
                        exit = slideOutHorizontally(tween(200)) { it } + fadeOut(tween(200)),
                    ) {
                        NotSuggestedScreen(
                            notSuggested,
                            onAllow = {
                                forgetUndo()
                                suggestions.allow(it)
                            },
                            onBack = { notSuggestedOpen = false },
                            bottomPadding = bottomPadding,
                            topTint = { appLight.value },
                        )
                    }
                    AnimatedVisibility(
                        visible = recapShown,
                        enter = slideInHorizontally(tween(220)) { it } + fadeIn(tween(220)),
                        exit = slideOutHorizontally(tween(200)) { it } + fadeOut(tween(200)),
                    ) {
                        account.recap?.let { recap ->
                            RecapScreen(
                                playlist = recap,
                                load = account.recapTracks,
                                currentTrackId = current?.mediaId,
                                onPlay = { tracks, i -> collectionActions.play(tracks, i, collection = true) },
                                onClose = { recapOpen = false },
                                bottomPadding = bottomPadding,
                            )
                        }
                    }
                    BrowseStack(pages, current?.mediaId, browseActions, bottomPadding)
                }
            }

            Column(
                Modifier
                    .notDrawnWhile(underPlayer)
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp)
                    .widthIn(max = 369.dp)
                    .fillMaxWidth()
                    .onSizeChanged { dockPx = it.height },
                verticalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                state.failure?.let { PlaybackErrorCard(it.reason, vm::retry, vm::dismissError, autoResume = it.autoResume, device = deviceProblem) }
                UndoCapsule(undo.takeUnless { playerOpen }, Modifier.align(Alignment.CenterHorizontally))
                FloatingDock(
                    tabs = DockTab.entries,
                    // Over Profil no menu is active (design); a menu closes Profil.
                    selected = if (profileOpen) null else tab,
                    onSelect = {
                        // Tapping Koleksi again returns from a playlist to the overview.
                        if (it == DockTab.Collection && tab == DockTab.Collection && !profileOpen) openPlaylistId = null
                        profileOpen = false
                        recapOpen = false
                        browseVm.closeAll()
                        tab = it
                    },
                    miniPlayer = current?.let {
                        MiniPlayerState(it.shown.title, it.shown.artist, it.artworkUrl, state.isPlaying || state.isLoading, state.isBuffering, state.waitingForNetwork)
                    },
                    onTogglePlay = vm::togglePlay,
                    onNext = vm::next,
                    onOpenPlayer = { playerOpen = true },
                    miniProgress = { if (state.durationMs > 0) position.value.toFloat() / state.durationMs else 0f },
                    compact = dockScroll.compact && !talkBack && !profileOpen,
                    onExpand = dockScroll::expand,
                    // Pulling the mini player up opens Pemutar out of it.
                    miniModifier = Modifier
                        .onGloballyPositioned { motion.mini = Rect(it.positionInWindow(), it.size.toSize()) }
                        .draggable(
                            rememberDraggableState { motion.dragBy(it) },
                            Orientation.Vertical,
                            onDragStopped = { releasePlayer(it) },
                        )
                        .handOver(motion),
                    miniCoverModifier = Modifier.onGloballyPositioned { motion.cover = Rect(it.positionInWindow(), it.size.toSize()) },
                )
            }

            AnimatedVisibility(
                visible = signInOpen,
                enter = slideInVertically(tween(250)) { it },
                exit = slideOutVertically(tween(220)) { it },
            ) {
                SignInScreen(
                    prepare = accountVm::prepareLogin,
                    onLeft = accountVm::leaveLogin,
                    onCookies = accountVm::completeLogin,
                    onClose = { signInOpen = false },
                    onSignedIn = {
                        signInOpen = false
                        profileOpen = false
                        openCollection(CollectionFilter.Account)
                    },
                )
            }

            AnimatedVisibility(
                visible = aboutOpen,
                enter = slideInHorizontally(tween(220)) { it } + fadeIn(tween(220)),
                exit = slideOutHorizontally(tween(200)) { it } + fadeOut(tween(200)),
            ) {
                AboutScreen(onBack = { aboutOpen = false })
            }

            if ((playerOpen || motion.visible) && current != null) {
                PlayerScreen(
                    // Pemutar grows out of the mini player, its cover out of the round one.
                    modifier = Modifier.notDrawnWhile { lyricsCovers }.expandFromCard({ motion.progress }, { motion.mini }, 32.dp, fadeSpeed = HAND_OVER),
                    look = look,
                    motion = motion,
                    onRelease = ::releasePlayer,
                    deviceProblem = deviceProblem,
                    state = state,
                    position = position,
                    liked = current?.mediaId in libraryState.likedIds,
                    actions = actions,
                    onLyricsPlaced = { lyricsMotion.mini = it },
                    covered = lyricsCovers,
                    beat = beat,
                    wave = wave,
                    now = now,
                    // Lyrics still of the previous song count as loading.
                    lyrics = when (val l = lyricsState) {
                        is LyricsUiState.Ready -> if (l.trackId == current?.mediaId) l else LyricsUiState.Loading(current?.mediaId.orEmpty())
                        is LyricsUiState.Failed -> if (l.trackId == current?.mediaId) l else LyricsUiState.Loading(current?.mediaId.orEmpty())
                        else -> l
                    },
                    onLyrics = {
                        queueShown = false
                        lyricsOpen = true
                    },
                    lyricsCard = Modifier
                        .pullCard(
                            motion,
                            lyricsMotion,
                            onStart = { if (!lyricsOpen) queueShown = false },
                            onPlayerRelease = ::releasePlayer,
                            onLyricsRelease = ::releaseLyrics,
                        )
                        .handOver(lyricsMotion),
                )
            }

            if ((lyricsOpen || lyricsMotion.visible) && current != null) {
                // Not part of the recorded page: plain glass, not a lens of what lies under it.
                CompositionLocalProvider(LocalGlass provides LocalGlass.current.copy(hazeState = null, liquid = null, lens = false)) {
                    LyricsScreen(
                        modifier = Modifier
                            .expandFromCard({ lyricsMotion.progress }, { lyricsMotion.mini }, Radius.card, fadeSpeed = HAND_OVER)
                            // Lines or queue already at their top: pulling on moves the screen.
                            .nestedScroll(pullLyrics),
                        current = current,
                        lyrics = lyricsState,
                        position = position,
                        durationMs = state.durationMs,
                        isPlaying = state.showsPause,
                        actions = lyricsActions,
                        soundPrint = soundPrint,
                        beat = beat,
                        now = now,
                        queue = { QueueList(state, actions, it, hint = !queueMoved, undo = undo) },
                        showQueue = queueShown,
                        onShowQueue = { queueShown = it },
                        choice = lyricsChoice,
                        pull = Modifier.draggable(
                            rememberDraggableState { lyricsMotion.dragBy(it) },
                            Orientation.Vertical,
                            onDragStopped = { releaseLyrics(it) },
                        ),
                    )
                }
            }

            // Over Pemutar and Lirik. The open queue shows it itself.
            UndoCapsule(
                undo.takeIf { playerOpen && !(lyricsOpen && queueShown) },
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(Space.md),
            )

            AnimatedVisibility(
                visible = eqOpen,
                enter = slideInHorizontally(tween(220)) { it } + fadeIn(tween(220)),
                exit = slideOutHorizontally(tween(200)) { it } + fadeOut(tween(200)),
            ) {
                // Overlays are not part of the recorded page: plain glass, not a lens of what lies under them.
                CompositionLocalProvider(LocalGlass provides LocalGlass.current.copy(liquid = null, lens = false)) {
                    EqualizerScreen(
                        settings = eq,
                        onEnabled = prefs::setEqEnabled,
                        onPreset = prefs::setEqPreset,
                        onCustom = prefs::setEqCustom,
                        onBass = prefs::setEqBass,
                        onClose = { eqOpen = false },
                    )
                }
            }

            addTarget?.let { track ->
                AddToPlaylistSheet(
                    playlists = libraryState.playlists,
                    onPick = { playlist ->
                        library.addToPlaylist(playlist, track)
                        addTarget = null
                    },
                    onCreate = { name -> library.createPlaylist(name, thenAdd = track) },
                    onDismiss = { addTarget = null },
                )
            }
            notSuggestTarget?.let { track ->
                NotSuggestSheet(
                    track,
                    onPick = { entry ->
                        notSuggestTarget = null
                        forgetUndo()
                        // Auto-DJ asks for more songs when some of its own leave the queue: only once this is stored.
                        suggestions.stop(entry) { vm.leaveOut(NotSuggested(listOf(entry))) }
                    },
                    onDismiss = { notSuggestTarget = null },
                )
            }
            DataNoticeDialog(library)
        }
        }
    }
}

/** The topmost page; opening one slides it in from the right, going back slides it out. */
@Composable
private fun BrowseStack(pages: List<BrowsePage>, currentTrackId: String?, actions: BrowseActions, bottomPadding: androidx.compose.ui.unit.Dp) {
    val saved = rememberSaveableStateHolder()
    AnimatedContent(
        targetState = pages,
        contentKey = { it.lastOrNull()?.key },
        transitionSpec = {
            if (targetState.size > initialState.size) {
                (slideInHorizontally(tween(240)) { it } + fadeIn(tween(200))) togetherWith fadeOut(tween(240), targetAlpha = 0.6f)
            } else {
                (fadeIn(tween(200), initialAlpha = 0.6f) togetherWith (slideOutHorizontally(tween(220)) { it } + fadeOut(tween(220))))
                    .apply { targetContentZIndex = -1f - (12 - targetState.size) }
            }
        },
        label = "browse",
        modifier = Modifier.fillMaxSize(),
    ) { stack ->
        val page = stack.lastOrNull()
        // Its scroll position waits while another page lies on top.
        if (page != null) saved.SaveableStateProvider(page.key) { BrowseScreen(page, currentTrackId, actions, bottomPadding) }
    }
    val keys = pages.map { it.key }
    val known = remember { HashSet<String>() }
    LaunchedEffect(keys) {
        (known - keys.toSet()).forEach { saved.removeState(it); known.remove(it) }
        known += keys
    }
}

/** How long "Urungkan" is offered. */
private const val UNDO_MS = 6_000L
private const val UNDO_TALKBACK_MS = 20_000L
