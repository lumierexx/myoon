// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.home

import com.lumierexx.myoon.data.musicOnly
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.core.discover.FavoriteArtist
import com.lumierexx.myoon.core.discover.Mixer
import com.lumierexx.myoon.core.discover.NotSuggested
import com.lumierexx.myoon.core.discover.Played
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** "Lanjutkan Mendengarkan": the song the last queue stopped in, with that queue. */
data class ContinueItem(val queue: List<Track>, val index: Int, val positionMs: Long) {
    val track: Track get() = queue[index]
}

/** Beranda sections from real data; a null or empty section is hidden. */
data class HomeFeed(
    val featuredArtist: FavoriteArtist? = null,
    val featured: Track? = null,
    val quickPicks: List<Track> = emptyList(),
    val artists: List<FavoriteArtist> = emptyList(),
    val continueItem: ContinueItem? = null,
    /** "Dengarkan Lagi": music played often, not among the latest plays. */
    val listenAgain: List<Track> = emptyList(),
)

@OptIn(FlowPreview::class)
class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = app.appGraph
    private val library = graph.library
    private val discover = graph.discover

    private val _feed = MutableStateFlow(HomeFeed())
    val feed: StateFlow<HomeFeed> = _feed.asStateFlow()

    private var refreshJob: Job? = null

    /** What the related songs were last fetched for, and on which connection; null after a refusal. */
    @Volatile private var refreshed: Pair<Set<TrackId>, Int>? = null

    init {
        viewModelScope.launch {
            // Recommendations are built from music only, without what is not to be suggested; all of it stays in Riwayat.
            combine(
                library.played(HISTORY_WINDOW), library.likedTracks, discover.changes,
                graph.musicCheck.notMusic.combine(graph.notSuggested.rules, ::Pair), graph.online.connection,
            ) { played, liked, _, (notMusic, unwanted), connection ->
                Listened(played.musicOnly(notMusic).filterNot { it.track in unwanted }, unwanted.leaveOut(liked), unwanted, connection)
            }
                .debounce(150)
                .collect { listened ->
                    _feed.value = withContext(Dispatchers.Default) { build(listened) }
                    refreshSeeds(listened.played, listened.liked, listened.connection)
                }
        }
    }

    /** What Beranda picks from. */
    private class Listened(val played: List<Played>, val liked: List<Track>, val unwanted: NotSuggested, val connection: Int)

    private suspend fun build(listened: Listened): HomeFeed {
        val (played, liked) = listened.played to listened.liked
        suspend fun related(id: TrackId) = listened.unwanted.leaveOut(discover.cached(id))
        val artists = Mixer.favoriteArtists(played, liked)
        val top = artists.firstOrNull()
        val seeds = Mixer.seeds(played, liked)
        val recentIds = played.take(RECENT_EXCLUDE).map { it.track.id }.toSet()
        val likedIds = liked.map { it.id }.toSet()
        val featured = top?.let { Mixer.featured(it, related(it.topTrack.id), exclude = recentIds) }
        val quick = Mixer.diversify(
            seeds.map { related(it.id) },
            exclude = recentIds + likedIds + listOfNotNull(featured?.id),
            maxPerArtist = 1,
            limit = QUICK_PICKS,
        )
        val saved = withContext(Dispatchers.IO) { runCatching { graph.queueStore.load() }.getOrNull() }
        val cont = saved?.let { q ->
            val t = q.tracks.getOrNull(q.index) ?: return@let null
            val duration = t.durationMs ?: return@let null
            val remaining = duration - q.positionMs
            if (q.positionMs >= MIN_PROGRESS_MS && remaining >= MIN_REMAINING_MS) ContinueItem(q.tracks, q.index, q.positionMs) else null
        }
        return HomeFeed(top, featured, quick, artists, cont, Mixer.listenAgain(played, skipRecent = SHELF_RECENT))
    }

    /**
     * Fetches related songs for new seeds, one after another, in the background. What is missing after a
     * refusal or without internet is fetched on the next connection; lists that are there are not asked for again.
     */
    private fun refreshSeeds(played: List<Played>, liked: List<Track>, connection: Int) {
        val seeds = (Mixer.seeds(played, liked) + listOfNotNull(Mixer.favoriteArtists(played, liked).firstOrNull()?.topTrack))
            .distinctBy { it.id }
        val wanted = seeds.map { it.id }.toSet() to connection
        if (wanted == refreshed || refreshJob?.isActive == true) return
        refreshed = wanted
        refreshJob = viewModelScope.launch(Dispatchers.IO) {
            // A seed found not to be music drops out of the feed (and its list is never used).
            graph.musicCheck.check(seeds)
            val notMusic = graph.musicCheck.notMusic.first()
            for (seed in seeds) {
                if (seed.id in notMusic) continue
                if (discover.blocked) break
                discover.related(seed.id)
            }
            if (discover.blocked) refreshed = null
            discover.trim()
        }
    }

    private companion object {
        const val HISTORY_WINDOW = 200
        /** Songs already shown in "Baru Diputar". */
        const val SHELF_RECENT = 10
        const val RECENT_EXCLUDE = 10
        const val QUICK_PICKS = 4
        const val MIN_PROGRESS_MS = 10_000L
        const val MIN_REMAINING_MS = 30_000L
    }
}
