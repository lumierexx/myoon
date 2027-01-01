// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import android.util.Log
import com.lumierexx.myoon.core.discover.AutoDj
import com.lumierexx.myoon.core.discover.AutoPickFilter
import com.lumierexx.myoon.core.discover.Mixer
import com.lumierexx.myoon.core.discover.Mood
import com.lumierexx.myoon.core.discover.NotSuggested
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A running Auto-DJ station: its base song, mood and every song it has queued. */
data class AutoDjSession(
    val base: Track,
    val mood: Mood?,
    val queued: List<Track>,
    /** Tells stations apart, also two from the same base song. */
    val id: Long = 0,
) {
    val seen: Set<TrackId> get() = queued.mapTo(HashSet()) { it.id }
}

/** Why a station could not be built or extended. */
enum class AutoDjProblem { NoRelated, Blocked, Refused }

data class AutoDjState(
    val session: AutoDjSession? = null,
    val building: Boolean = false,
    val problem: AutoDjProblem? = null,
)

/**
 * Auto-DJ for the whole process: the screen builds a station, the playback
 * service asks for more songs before the queue runs out (so it keeps going with
 * the screen off), and any manual "play" ends the station.
 */
class AutoDjController(
    private val discover: DiscoverRepository,
    /** What the person said "Jangan sarankan lagi" to. A base song they choose themselves still plays. */
    private val notSuggested: suspend () -> NotSuggested = { NotSuggested() },
    /** More music when too few related songs pass the filter: the base artist's songs, then liked songs. */
    private val fallback: suspend (base: Track) -> List<List<Track>> = { emptyList() },
    /** Songs in the base's title style by its artist ("CONTOH RMX slowed dj"); empty for a plain song. */
    private val styleSearch: suspend (base: Track) -> List<Track> = { emptyList() },
) {
    private val _state = MutableStateFlow(AutoDjState())
    val state: StateFlow<AutoDjState> = _state.asStateFlow()
    private val refilling = Mutex()

    private val ids = java.util.concurrent.atomic.AtomicLong()

    /** Counts what was chosen to play, also outside Auto-DJ. A build is wanted as long as it is the last choice. */
    private val choices = java.util.concurrent.atomic.AtomicLong()

    /** The running station, or null. */
    val sessionId: Long? get() = _state.value.session?.id

    val isActive: Boolean get() = _state.value.session != null

    private val _asked = MutableStateFlow(0)

    /** Changes when the person asks for more songs of the running station; the player looks for them then. */
    val asked: StateFlow<Int> = _asked.asStateFlow()

    /** "Coba lagi" for the running station, after a refusal. */
    fun askAgain() {
        discover.askAgain()
        dismissProblem()
        _asked.update { it + 1 }
    }

    /** What may be picked next to [base]: music, and nothing that is not to be suggested. */
    private suspend fun allowed(base: Track): (List<Track>) -> List<Track> {
        val unwanted = notSuggested()
        return { unwanted.leaveOut(AutoPickFilter.keep(it, base)) }
    }

    private fun problem(): AutoDjProblem = when {
        discover.refused -> AutoDjProblem.Refused
        discover.blocked -> AutoDjProblem.Blocked
        else -> AutoDjProblem.NoRelated
    }

    /**
     * The opening queue of a station: [base] then a batch of related songs. [avoid]
     * leaves out songs of the previous station ("Ganti"). Null when nothing fits, or after
     * [letGo]: then nothing more is asked for it.
     */
    suspend fun build(base: Track, mood: Mood?, avoidTracks: List<Track> = emptyList()): List<Track>? {
        val avoid: Set<TrackId> = avoidTracks.mapTo(HashSet()) { it.id }
        // Another upload of a song from the previous station counts as the same song.
        val avoidSongs: Set<String> = (avoidTracks + base).mapTo(HashSet(), Mixer::songKey)
        val build = choices.incrementAndGet()
        fun dropped() = !isLastChoice(build)
        _state.update { it.copy(building = true, problem = null) }
        discover.askAgain()
        try {
            val allowed = allowed(base)
            var related = allowed(discover.related(base.id))
            var picks = AutoDj.pick(listOf(related), mood, avoid + base.id, listOf(base.artist), seenSongs = avoidSongs, base = base)
            if (dropped()) return null
            if (picks.size < AutoDj.BATCH / 2 && avoid.isNotEmpty()) {
                // "Ganti" used up the cached list: ask for a fresh one once.
                related = allowed(discover.related(base.id, force = true))
                picks = AutoDj.pick(listOf(related), mood, avoid + base.id, listOf(base.artist), seenSongs = avoidSongs, base = base)
            }
            // Too few songs that belong with the base (its artist or title style): search for
            // more of that style by the base artist; unrelated songs then go to the back.
            if (picks.count { AutoDj.relevance(base, it) > 0 } < AutoDj.BATCH / 2) {
                if (dropped()) return null
                val styled = runCatching { styleSearch(base) }.getOrDefault(emptyList()).let(allowed)
                if (styled.isNotEmpty()) {
                    picks = AutoDj.pick(listOf(styled, related), mood, avoid + base.id, listOf(base.artist), seenSongs = avoidSongs, base = base)
                    Log.i(TAG, "style search +${styled.size} candidates")
                }
            }
            if (picks.isNotEmpty() && picks.size < AutoDj.BATCH) {
                // A short list: widen with the related songs of the first picks.
                val more = picks.take(2).map {
                    if (dropped()) return null
                    allowed(discover.related(it.id))
                }
                val extra = AutoDj.pick(
                    more, mood, avoid + base.id + picks.map { it.id }, listOf(base.artist) + picks.map(Mixer::artistOf),
                    AutoDj.BATCH - picks.size, seenSongs = avoidSongs + picks.map(Mixer::songKey), base = base,
                )
                picks = picks + extra
            }
            if (dropped()) return null
            picks = picks + fill(base, mood, avoid + base.id, listOf(base.artist), picks, avoidSongs)
            if (dropped()) return null
            if (picks.isEmpty()) {
                _state.update { it.copy(problem = problem()) }
                return null
            }
            return listOf(base) + picks
        } finally {
            if (!dropped()) _state.update { it.copy(building = false) }
        }
    }

    /** Something else was chosen to play: a station still being built is no longer wanted. Returns its number for [isLastChoice]. */
    fun letGo(): Long {
        val choice = choices.incrementAndGet()
        _state.update { it.copy(building = false) }
        return choice
    }

    /** Whether nothing was chosen since, nor a station started. */
    fun isLastChoice(choice: Long): Boolean = choices.get() == choice

    /** Marks [queue] (from [build]) as the running station. */
    fun start(base: Track, mood: Mood?, queue: List<Track>) {
        Log.i(TAG, "station start mood=$mood size=${queue.size}")
        _state.value = AutoDjState(session = AutoDjSession(base, mood, queue, ids.incrementAndGet()))
    }

    /** A manual play replaced the queue: the station ends (its songs stay in the queue), also one still being built. */
    fun stop() {
        letGo()
        if (_state.value.session != null) Log.i(TAG, "station stop")
        _state.update { it.copy(session = null, problem = null) }
    }

    /** Clears a shown problem. */
    fun dismissProblem() = _state.update { it.copy(problem = null) }

    /**
     * More songs for the running station, or empty. [queueArtists] are the artists of
     * the songs now in the queue, newest last, so a refill does not pile one up.
     */
    suspend fun refill(queueArtists: List<String>): List<Track> = refilling.withLock {
        val session = _state.value.session ?: return emptyList()
        val allowed = allowed(session.base)
        // Songs like one that is no longer wanted are not looked for either.
        val lists = AutoDj.refillSeeds(notSuggested().leaveOut(session.queued), session.base).map { allowed(discover.related(it.id)) }
        val songs = session.queued.mapTo(HashSet(), Mixer::songKey)
        var picks = AutoDj.pick(lists, session.mood, session.seen, queueArtists, seenSongs = songs, base = session.base)
        picks = picks + fill(session.base, session.mood, session.seen, queueArtists, picks, songs)
        // Said while YouTube was answering.
        picks = notSuggested().leaveOut(picks)
        Log.i(TAG, "refill +${picks.size}")
        // An earlier refusal is over once YouTube answers again.
        val problem = if (picks.isEmpty() && discover.blocked) problem() else null
        // The station may have been stopped or replaced meanwhile.
        val now = _state.value.session?.takeIf { it.id == session.id } ?: return emptyList()
        _state.update { it.copy(session = now.copy(queued = now.queued + picks), problem = problem) }
        picks
    }

    /**
     * Tops [picks] up to a batch from [fallback] when too few related songs passed the
     * filter. The same filter applies: it is never loosened to fill a batch.
     */
    private suspend fun fill(
        base: Track,
        mood: Mood?,
        seen: Set<TrackId>,
        artists: List<String>,
        picks: List<Track>,
        seenSongs: Set<String>,
    ): List<Track> {
        if (picks.size >= AutoDj.BATCH) return emptyList()
        val lists = runCatching { fallback(base) }.getOrDefault(emptyList()).map(allowed(base))
        if (lists.all { it.isEmpty() }) return emptyList()
        val extra = AutoDj.pick(
            lists, mood, seen + picks.map { it.id }, artists + picks.map(Mixer::artistOf),
            AutoDj.BATCH - picks.size, seenSongs = seenSongs + picks.map(Mixer::songKey), base = base,
        )
        if (extra.isNotEmpty()) Log.i(TAG, "fill +${extra.size} from artist/liked")
        return extra
    }

    private companion object {
        const val TAG = "MyoonAutoDj"
    }
}
