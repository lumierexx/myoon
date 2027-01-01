// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import androidx.media3.common.Player
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.data.db.MyoonDatabase
import com.lumierexx.myoon.data.db.SettingEntity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QueueStoreTest {
    private lateinit var db: MyoonDatabase
    private lateinit var store: QueueStore

    @Before
    fun open() {
        db = testDatabase()
        store = QueueStore(db)
    }

    @After
    fun close() = db.close()

    @Test
    fun nothingSavedLoadsNull() = runTest {
        assertNull(store.load())
    }

    @Test
    fun savedQueueComesBackInOrderWithPosition() = runTest {
        val tracks = listOf(track("a"), track("b"), track("a"), track("c"))
        store.save(tracks, index = 2, positionMs = 61_500)
        val loaded = store.load()!!
        assertEquals(listOf("a", "b", "a", "c"), loaded.tracks.map { it.id.value })
        assertEquals(2, loaded.index)
        assertEquals(61_500, loaded.positionMs)
        assertEquals("Title c", loaded.tracks.last().title)
    }

    @Test
    fun positionUpdatesWithoutRewritingTheQueue() = runTest {
        store.save(listOf(track("a"), track("b")), 0, 0)
        store.savePosition(1, 12_000)
        val loaded = store.load()!!
        assertEquals(1, loaded.index)
        assertEquals(12_000, loaded.positionMs)
        assertEquals(2, loaded.tracks.size)
    }

    @Test
    fun newQueueReplacesOldAndIndexIsClamped() = runTest {
        store.save(listOf(track("a"), track("b"), track("c")), 2, 5_000)
        store.save(listOf(track("x")), 0, 0)
        store.savePosition(7, -3)
        val loaded = store.load()!!
        assertEquals(listOf("x"), loaded.tracks.map { it.id.value })
        assertEquals(0, loaded.index)
        assertEquals(0, loaded.positionMs)
    }

    @Test
    fun emptyQueueClearsTheSavedOne() = runTest {
        store.save(listOf(track("a")), 0, 0)
        store.save(emptyList(), 0, 0)
        assertNull(store.load())
    }

    @Test
    fun shuffleAndRepeatAreKeptApartFromTheQueue() = runTest {
        assertEquals("nothing stored, as by an older version", PlayModes(), store.modes())
        store.saveShuffle(true)
        store.saveRepeat(Player.REPEAT_MODE_ALL)
        store.save(listOf(track("a")), 0, 0)
        store.save(emptyList(), 0, 0)
        assertEquals(PlayModes(shuffle = true, Player.REPEAT_MODE_ALL), store.modes())
        // Something the player would not take.
        for (odd in listOf("7", "-1", "x", "")) {
            db.prefs().putSetting(SettingEntity("queue.repeat", odd))
            assertEquals(PlayModes(shuffle = true), store.modes())
        }
    }

    /** 1.2.1 stored the end of the last song as the place to go on from, and nothing else about it. */
    @Test
    fun theEndOfTheLastSongIsAnEndedQueue() = runTest {
        val tracks = listOf(track("a"), track("b"))
        suspend fun at(index: Int, positionMs: Long, songs: List<Track> = tracks): Pair<Long, Boolean> {
            store.save(songs, index, positionMs)
            db.openHelper.writableDatabase.execSQL("DELETE FROM settings WHERE `key` = 'queue.ended'")
            return store.load()!!.let { it.positionMs to it.ended }
        }
        assertEquals(0L to true, at(1, 200_000))
        assertEquals(0L to true, at(1, 199_000))
        assertEquals(0L to true, at(1, 201_500))
        assertEquals("not over yet", 198_999L to false, at(1, 198_999))
        assertEquals("another song follows", 200_000L to false, at(0, 200_000))
        assertEquals("of unknown length", 200_000L to false, at(1, 200_000, listOf(track("a", durationMs = null), track("b", durationMs = null))))
        assertEquals("very short", 400L to false, at(0, 400, listOf(track("a", durationMs = 900))))
    }

    /** Paused there. Shuffled or repeated, another song comes after it. */
    @Test
    fun theLastMomentOfTheLastSongIsNotItsEnd() = runTest {
        store.save(listOf(track("a"), track("b")), 1, 199_500)
        assertEquals(199_500L to false, store.load()!!.run { positionMs to ended })
        store.savePosition(1, 200_000)
        assertEquals(200_000L to false, store.load()!!.run { positionMs to ended })
    }

    @Test
    fun anEndedQueueIsStoredAsOne() = runTest {
        store.save(listOf(track("a"), track("b")), 0, 200_000, ended = true)
        assertEquals("the last of a shuffled queue may be any song", SavedQueue(listOf(track("a"), track("b")), 0, 0, ended = true), store.load())
        store.savePosition(1, 200_000, ended = true)
        assertEquals(1 to true, store.load()!!.run { index to ended })
        store.savePosition(1, 5_000)
        assertEquals(5_000L to false, store.load()!!.run { positionMs to ended })
    }
}
