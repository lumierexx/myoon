// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import androidx.media3.common.Player
import androidx.test.ext.junit.runners.AndroidJUnit4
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
}
