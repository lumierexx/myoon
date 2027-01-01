// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.playback

import kotlin.random.Random

/**
 * The order in which a shuffled queue plays. A song is known by its place in the list, as in the player, and
 * [NONE] is no song. Each change of the list gives a new order, in which the songs it does not concern keep theirs.
 */
class PlayOrder private constructor(
    /** The songs, first to last. */
    private val songs: IntArray,
    /** Songs taken out one by one, the latest last, for [putBack]. */
    private val gone: List<Gone>,
) {
    private class Gone(val song: Int, val turn: Int)

    /** When each song plays. */
    private val turns = IntArray(songs.size).also { for (turn in songs.indices) it[songs[turn]] = turn }

    val size: Int get() = songs.size
    val first: Int get() = songs.firstOrNull() ?: NONE
    val last: Int get() = songs.lastOrNull() ?: NONE

    fun after(song: Int): Int = songs.getOrElse(turns[song] + 1) { NONE }

    fun before(song: Int): Int = songs.getOrElse(turns[song] - 1) { NONE }

    /** [count] songs put into the list at [at]: at its end they play last, elsewhere like [addedNext]. */
    fun added(at: Int, count: Int): PlayOrder =
        if (at == size) PlayOrder(songs + IntArray(count) { at + it }, gone) else addedNext(at, count)

    /** [count] songs put into the list at [at], to play right after the one before them there. */
    fun addedNext(at: Int, count: Int): PlayOrder = inserted(at, count, if (at == 0) 0 else turns[at - 1] + 1, emptyList())

    /** The song last taken out is back at [at]: it plays when it would have. Any other one plays as [added]. */
    fun putBack(at: Int, count: Int = 1): PlayOrder {
        val back = gone.lastOrNull()?.takeIf { it.song == at && count == 1 } ?: return added(at, count)
        return inserted(at, 1, back.turn, gone.dropLast(1))
    }

    fun removed(from: Int, until: Int): PlayOrder {
        val count = until - from
        val left = songs.filter { it !in from until until }.map { if (it < from) it else it - count }
        return PlayOrder(left.toIntArray(), if (count == 1) gone + Gone(from, turns[from]) else emptyList())
    }

    /** Moved within the list, to begin at [to] once they are out of it. When they play stays the same. */
    fun moved(from: Int, until: Int, to: Int): PlayOrder {
        val count = until - from
        val moved = IntArray(size) { turn ->
            val song = songs[turn]
            if (song in from until until) return@IntArray to + song - from
            val without = if (song < from) song else song - count
            if (without < to) without else without + count
        }
        return PlayOrder(moved, emptyList())
    }

    /** [song] plays right after [current]. The others keep their order, also those in between. */
    fun withNext(song: Int, current: Int): PlayOrder {
        if (song == current || after(current) == song) return this
        val others = songs.filter { it != song }.toMutableList()
        others.add(others.indexOf(current) + 1, song)
        return PlayOrder(others.toIntArray(), emptyList())
    }

    private fun inserted(at: Int, count: Int, turn: Int, gone: List<Gone>): PlayOrder {
        val all = IntArray(size + count) {
            if (it in turn until turn + count) return@IntArray at + it - turn
            val song = songs[if (it < turn) it else it - count]
            if (song < at) song else song + count
        }
        return PlayOrder(all, gone)
    }

    companion object {
        const val NONE = -1

        /** A new order of [count] songs. [first] begins, so that all the others are still to come. */
        fun shuffled(count: Int, first: Int = NONE, random: Random = Random.Default): PlayOrder {
            val songs = IntArray(count) { it }.apply { shuffle(random) }
            val at = songs.indexOf(first)
            if (at > 0) {
                songs[at] = songs[0]
                songs[0] = first
            }
            return PlayOrder(songs, emptyList())
        }
    }
}
