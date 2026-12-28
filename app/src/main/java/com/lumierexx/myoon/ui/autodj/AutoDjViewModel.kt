// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.autodj

import com.lumierexx.myoon.core.model.TrackId
import kotlinx.coroutines.Dispatchers
import com.lumierexx.myoon.data.musicOnly
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.core.discover.Mixer
import com.lumierexx.myoon.core.discover.Mood
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.data.AutoDjState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the Auto-DJ screen shows. */
data class AutoDjUiState(
    val loaded: Boolean = false,
    /** Base-song choices from history and likes ("Pilih Dasar Lagu"). */
    val seeds: List<Track> = emptyList(),
    val selectedSeed: Track? = null,
    val mood: Mood? = null,
    val station: AutoDjState = AutoDjState(),
)

class AutoDjViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = app.appGraph
    private val autoDj = graph.autoDj

    private val chosenSeed = MutableStateFlow<Track?>(null)
    private val chosenMood = MutableStateFlow<Mood?>(null)
    private var moodTouched = false

    private var checkedSeeds: Set<TrackId> = emptySet()

    private val unwanted = graph.notSuggested.rules

    val state: StateFlow<AutoDjUiState> = combine(
        // Non-music history (old Auto-DJ vlogs and the like) is never offered as a base, nor what is not to be suggested.
        combine(graph.library.played(200), graph.musicCheck.notMusic, unwanted) { played, notMusic, unwanted ->
            played.musicOnly(notMusic).filterNot { it.track in unwanted }
        },
        graph.library.likedTracks.combine(unwanted) { liked, unwanted -> unwanted.leaveOut(liked) },
        chosenSeed.combine(unwanted) { seed, unwanted -> seed?.takeIf { it !in unwanted } },
        chosenMood,
        autoDj.state,
    ) { played, liked, seed, mood, station ->
        val seeds = (Mixer.seeds(played, liked, limit = 3) + Mixer.favoriteArtists(played, liked).map { it.topTrack })
            .distinctBy { it.id }
            .take(MAX_SEEDS)
        checkSeeds(seeds)
        val session = station.session
        // The running station's base comes first, so its chip shows as chosen.
        val shown = if (session != null) (listOf(session.base) + seeds).distinctBy { it.id }.take(MAX_SEEDS) else seeds
        AutoDjUiState(
            loaded = true,
            seeds = shown,
            selectedSeed = seed ?: session?.base ?: shown.firstOrNull(),
            mood = if (moodTouched) mood else session?.mood ?: mood,
            station = station,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AutoDjUiState())

    /** Asks once per set of chips whether they are music; a "no" removes the chip via [MusicCheck.notMusic]. */
    private fun checkSeeds(seeds: List<Track>) {
        val ids = seeds.mapTo(HashSet()) { it.id }
        if (ids == checkedSeeds) return
        checkedSeeds = ids
        viewModelScope.launch(Dispatchers.IO) { graph.musicCheck.check(seeds) }
    }

    fun selectSeed(track: Track) {
        chosenSeed.value = track
    }

    /** Mood chips toggle: tapping the chosen one clears it. */
    fun toggleMood(mood: Mood) {
        moodTouched = true
        chosenMood.value = if (state.value.mood == mood) null else mood
    }

    /**
     * Builds a station from the chosen base and mood and plays it. With [fresh] ("Ganti")
     * songs of the running station are left out, so the new queue really is new.
     */
    fun startStation(fresh: Boolean, play: (List<Track>) -> Unit) {
        val s = state.value
        val seed = s.selectedSeed ?: return
        if (s.station.building) return
        val avoid = if (fresh) s.station.session?.queued.orEmpty() else emptyList()
        viewModelScope.launch {
            val queue = autoDj.build(seed, s.mood, avoid) ?: return@launch
            play(queue)
            autoDj.start(seed, s.mood, queue)
        }
    }

    fun dismissProblem() = autoDj.dismissProblem()

    fun askAgain() = autoDj.askAgain()

    private companion object {
        const val MAX_SEEDS = 6
    }
}
