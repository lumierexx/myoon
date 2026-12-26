// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.playback

import java.util.concurrent.atomic.AtomicReferenceArray

/**
 * Hands what the audio thread measured to a thread that has time to draw and store it. One
 * thread adds, one takes; neither waits, and adding allocates nothing. When it is full, what
 * comes next is lost: a gap in the drawing is better than a gap in the music.
 */
class StepQueue(private val size: Int = 512) {
    private val songs = AtomicReferenceArray<String>(size)
    private val steps = IntArray(size)
    private val levels = ByteArray(size)

    /** Entries ever added and taken. Written last, so the other side sees the entry first. */
    @Volatile private var added = 0L
    @Volatile private var taken = 0L

    val halfFull: Boolean get() = added - taken >= size / 2

    fun step(song: String, step: Int, level: Byte): Boolean = add(song, step, level)
    fun started(song: String): Boolean = add(song, STARTED, 0)
    fun stopped(song: String): Boolean = add(song, STOPPED, 0)

    private fun add(song: String, step: Int, level: Byte): Boolean {
        val n = added
        if (n - taken >= size) return false
        val i = (n % size).toInt()
        songs.lazySet(i, song)
        steps[i] = step
        levels[i] = level
        added = n + 1
        return true
    }

    interface Reader {
        fun onStarted(id: String)
        fun onStep(id: String, step: Int, level: Byte)
        fun onStopped(id: String)
    }

    /** Takes everything there is, oldest first. */
    fun drain(to: Reader) {
        while (taken < added) {
            val i = (taken % size).toInt()
            val song = songs.get(i)
            val step = steps[i]
            val level = levels[i]
            taken = taken + 1
            when (step) {
                STARTED -> to.onStarted(song)
                STOPPED -> to.onStopped(song)
                else -> to.onStep(song, step, level)
            }
        }
    }

    private companion object {
        const val STARTED = -1
        const val STOPPED = -2
    }
}
