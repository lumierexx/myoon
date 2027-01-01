// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.playback

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A shuffled queue. The songs are named by letters here, the order by [queue]'s places in the list. */
class PlayOrderTest {
    private val queue = ('a'..'j').toMutableList()
    private var order = PlayOrder.shuffled(queue.size, first = 3, Random(7))

    /** What plays after [song], to the end. */
    private fun after(song: Char): String =
        generateSequence(order.after(queue.indexOf(song)).takeIf { it >= 0 }) { i -> order.after(i).takeIf { it >= 0 } }.map { queue[it] }.joinToString("")

    private val whole: String get() = if (order.size == 0) "" else queue[order.first] + after(queue[order.first])

    /** The same from the end, for "Sebelumnya". */
    private val backwards: String
        get() = generateSequence(order.last.takeIf { it >= 0 }) { i -> order.before(i).takeIf { it >= 0 } }.map { queue[it] }.joinToString("")

    private fun check() {
        assertEquals("every song once", queue.sorted().joinToString(""), whole.toList().sorted().joinToString(""))
        assertEquals(whole.reversed(), backwards)
        assertEquals(queue.size, order.size)
    }

    @Test
    fun theFirstSongIsFollowedByAllTheOthers() {
        val seen = HashSet<String>()
        for (seed in 1..50) for (first in 0..9) {
            order = PlayOrder.shuffled(10, first, Random(seed))
            check()
            assertEquals(first, order.first)
            seen += whole
        }
        assertTrue("shuffled each time: ${seen.size}", seen.size > 400)
    }

    @Test
    fun withoutAFirstSongAnyMayBeginAndNoSongsAreFine() {
        assertTrue((1..50).map { PlayOrder.shuffled(10, random = Random(it)).first }.toSet().size > 5)
        queue.clear()
        order = PlayOrder.shuffled(0)
        check()
        assertEquals(-1, order.first)
        assertEquals(-1, order.last)
        order = order.added(0, 2)
        queue += listOf('a', 'b')
        check()
    }

    @Test
    fun addedAtTheEndTheyPlayLast() {
        val before = whole
        order = order.added(10, 3)
        queue += listOf('x', 'y', 'z')
        check()
        assertEquals(before + "xyz", whole)
    }

    @Test
    fun addedAfterASongTheyFollowIt() {
        val at = 4
        val before = after('d')
        order = order.addedNext(at, 1)
        queue.add(at, 'x')
        check()
        assertEquals("x$before", after('d'))
        // The last one added comes first, as in a queue that is not shuffled.
        order = order.addedNext(at, 1)
        queue.add(at, 'y')
        check()
        assertEquals("yx$before", after('d'))
    }

    /** The song playing may be the last of the list, but not of the shuffled order. */
    @Test
    fun nextIsNextAtTheEndOfTheListToo() {
        order = PlayOrder.shuffled(10, first = 9, Random(7))
        val before = after('j')
        order = order.addedNext(10, 1)
        queue += 'x'
        check()
        assertEquals("x$before", after('j'))
    }

    @Test
    fun removingAndMovingLeaveTheOthersAsTheyWere() {
        var expected = whole
        for (song in listOf('e', 'a', 'j')) {
            val at = queue.indexOf(song)
            order = order.removed(at, at + 1, current = 3)
            queue.removeAt(at)
            expected = expected.replace("$song", "")
            check()
            assertEquals(expected, whole)
        }
        for ((from, to) in listOf(0 to 6, 5 to 1, 2 to 3, 6 to 0)) {
            order = order.moved(from, from + 1, to)
            queue.add(to, queue.removeAt(from))
            check()
            assertEquals("moved in the list only", expected, whole)
        }
        // Several at once.
        order = order.moved(1, 4, 3)
        val some = queue.subList(1, 4).toList()
        repeat(3) { queue.removeAt(1) }
        queue.addAll(3, some)
        assertEquals(expected, whole)
        order = order.removed(1, 3, current = 0)
        expected = expected.filter { it != queue[1] && it != queue[2] }
        repeat(2) { queue.removeAt(1) }
        check()
        assertEquals(expected, whole)
    }

    /** "Urungkan": out from the last place to the first, back in the other direction. */
    @Test
    fun whatIsPutBackPlaysWhenItWouldHave() {
        val before = whole
        val out = listOf(9, 7, 3, 0).map { at ->
            // The third one of them is playing.
            order = order.removed(at, at + 1, current = minOf(3, queue.lastIndex))
            at to queue.removeAt(at)
        }
        // Songs at the end change nothing about that.
        order = order.added(queue.size, 1)
        queue += 'x'
        for ((at, song) in out.asReversed()) {
            order = order.putBack(at, 1, current = order.first)
            queue.add(at, song)
            check()
        }
        assertEquals(before + "x", whole)
    }

    /** Whatever happened while it was out. A song that had its turn gets no other, unless the order is a new one. */
    @Test
    fun whatIsPutBackIsStillToComeIfItWas() {
        val meanwhile: Map<String, (playing: Int) -> Int> = mapOf(
            "nothing" to { it },
            "the next song" to { order.after(it).takeIf { next -> next >= 0 } ?: it },
            "another one chosen" to { playing -> order.last.also { order = order.withNext(it, playing) } },
            "the first one chosen" to { playing -> order.first.also { order = order.withNext(it, playing) } },
            "another one added as next to the last of the list" to { playing ->
                if (playing == queue.lastIndex) order = order.addedNext(queue.size, 1).also { queue += 'x' }
                playing
            },
            "a new order" to { playing -> playing.also { order = PlayOrder.shuffled(queue.size, playing, Random(8)) } },
        )
        for ((how, happens) in meanwhile) for (turn in 0..9) for (at in 0..9) {
            queue.clear()
            queue += 'a'..'j'
            order = PlayOrder.shuffled(10, first = 3, Random(7))
            var playing = queue[whole.map(queue::indexOf)[turn]]
            val song = queue[at]
            if (song == playing) continue
            val toCome = song in after(playing)
            order = order.removed(at, at + 1, queue.indexOf(playing))
            queue.removeAt(at)
            playing = queue[happens(queue.indexOf(playing))]
            order = order.putBack(at, 1, queue.indexOf(playing))
            queue.add(at, song)
            check()
            assertEquals("$how: $song, playing $playing, in $whole", toCome || how == "a new order", song in after(playing))
        }
    }

    @Test
    fun aSongThatWasNotRemovedIsAddedAfterTheOneBeforeIt() {
        val before = after('d')
        order = order.putBack(4, 1, current = 3)
        queue.add(4, 'x')
        check()
        assertEquals("x$before", after('d'))
    }

    /** What is jumped over is still to come. */
    @Test
    fun aSongJumpedToIsNextAndTheOthersStay() {
        for (playing in 0..9) for (chosen in (0..9) - playing) {
            order = PlayOrder.shuffled(10, first = 3, Random(7))
            val rest = after(queue[playing]).filter { it != queue[chosen] }
            order = order.withNext(chosen, playing)
            check()
            assertEquals(queue[chosen] + rest, after(queue[playing]))
        }
    }

    @Test
    fun aJumpToTheNextSongChangesNothing() {
        val next = order.after(3)
        assertTrue(order.withNext(next, 3) === order)
    }
}
