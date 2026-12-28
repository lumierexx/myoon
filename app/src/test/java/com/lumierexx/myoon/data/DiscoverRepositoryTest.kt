// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.CatalogException
import com.lumierexx.myoon.core.provider.CatalogProvider
import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import com.lumierexx.myoon.data.db.MyoonDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class DiscoverRepositoryTest {
    private lateinit var db: MyoonDatabase
    private val clock = FakeClock()

    /** Answers from [answers] per seed; counts calls. */
    private class FakeCatalog(val answers: MutableMap<String, () -> List<Track>>) : CatalogProvider {
        var calls = 0
        override var refusing = false
        override fun forgetRefusal() {
            refusing = false
        }
        override suspend fun search(query: String) = emptyList<Track>()
        override suspend fun track(id: TrackId): Track? = null
        override suspend fun related(id: TrackId): List<Track> {
            calls++
            return answers.getValue(id.value).invoke()
        }
    }

    @Before
    fun open() {
        db = testDatabase()
    }

    @After
    fun close() = db.close()

    @Test
    fun freshCacheIsUsedAndStaleCacheIsRefetched() = runTest {
        val catalog = FakeCatalog(mutableMapOf("s" to { listOf(track("a"), track("b")) }))
        val repo = DiscoverRepository(db, catalog, now = { clock.now }, maxAgeMs = 60_000)
        assertEquals(listOf("a", "b"), repo.related(TrackId("s")).map { it.id.value })
        assertEquals(listOf("a", "b"), repo.related(TrackId("s")).map { it.id.value })
        assertEquals(1, catalog.calls)

        catalog.answers["s"] = { listOf(track("c")) }
        clock.tick(61_000)
        assertEquals(listOf("c"), repo.related(TrackId("s")).map { it.id.value })
        assertEquals(2, catalog.calls)
        assertEquals("Title c", repo.cached(TrackId("s")).single().title)
    }

    @Test
    fun failureKeepsCacheAndBotCheckStopsFurtherRequests() = runTest {
        val catalog = FakeCatalog(mutableMapOf("s" to { listOf(track("a")) }, "t" to { listOf(track("x")) }))
        val repo = DiscoverRepository(db, catalog, now = { clock.now }, maxAgeMs = 1)
        repo.related(TrackId("s"))
        clock.tick()

        catalog.answers["s"] = { throw CatalogException(Reason.NETWORK, "offline") }
        assertEquals(listOf("a"), repo.related(TrackId("s")).map { it.id.value })
        assertTrue(!repo.blocked)

        catalog.answers["s"] = { throw CatalogException(Reason.BOT_CHECK, "bot") }
        assertEquals(listOf("a"), repo.related(TrackId("s")).map { it.id.value })
        assertTrue(repo.blocked)
        val calls = catalog.calls
        assertEquals(emptyList<Track>(), repo.related(TrackId("t")))
        assertEquals(calls, catalog.calls)
    }

    /** HTTP 403: nothing is asked by itself until YouTube answers something else again. */
    @Test
    fun aRefusalKeepsTheCacheAndEndsWithTheNextAnswer() = runTest {
        val catalog = FakeCatalog(mutableMapOf("s" to { listOf(track("a")) }, "t" to { listOf(track("x")) }))
        val repo = DiscoverRepository(db, catalog, now = { clock.now }, maxAgeMs = 1)
        repo.related(TrackId("s"))
        clock.tick()

        catalog.answers["s"] = { catalog.refusing = true; throw CatalogException(Reason.REFUSED, "HTTP 403") }
        assertEquals(listOf("a"), repo.related(TrackId("s")).map { it.id.value })
        assertTrue(repo.refused && repo.blocked)
        val calls = catalog.calls
        assertEquals(emptyList<Track>(), repo.related(TrackId("t")))
        assertEquals(listOf("a"), repo.related(TrackId("s"), force = true).map { it.id.value })
        assertEquals(calls, catalog.calls)

        // A search or a song of the person's was answered.
        catalog.refusing = false
        assertEquals(listOf("x"), repo.related(TrackId("t")).map { it.id.value })
        assertTrue(!repo.blocked)
    }

    /** The person asking again changes nothing about a bot check. */
    @Test
    fun aBotCheckStaysUntilTheAppRestarts() = runTest {
        val catalog = FakeCatalog(mutableMapOf("s" to { throw CatalogException(Reason.BOT_CHECK, "bot") }))
        val repo = DiscoverRepository(db, catalog, now = { clock.now })
        repo.related(TrackId("s"))
        repo.askAgain()
        assertTrue(repo.blocked && !repo.refused)
        repo.related(TrackId("s"))
        assertEquals(1, catalog.calls)
    }

    @Test
    fun playedRowsCarryCountsNewestFirst() = runTest {
        val library = LibraryRepository(db) { clock.now }
        library.recordPlay(track("a"))
        clock.tick()
        library.recordPlay(track("b"))
        clock.tick()
        library.recordPlay(track("a"))
        val played = library.played().first()
        assertEquals(listOf("a" to 2, "b" to 1), played.map { it.track.id.value to it.playCount })
    }

    @Test
    fun version1DatabaseMigratesAndKeepsData() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = context.getDatabasePath("migrate-test.db").apply { parentFile?.mkdirs(); delete() }
        val schema = JSONObject(File(SCHEMAS, "1.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            val entities = schema.getJSONArray("entities")
            for (e in 0 until entities.length()) {
                val obj = entities.getJSONObject(e)
                val table = obj.getString("tableName")
                old.execSQL(obj.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = obj.optJSONArray("indices") ?: continue
                for (i in 0 until indices.length()) {
                    old.execSQL(indices.getJSONObject(i).getString("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (q in 0 until setup.length()) old.execSQL(setup.getString(q))
            old.execSQL("INSERT INTO tracks VALUES ('a', 'Title a', 'Artist a', NULL, 1000, NULL)")
            old.execSQL("INSERT INTO liked_tracks VALUES ('a', 5)")
            old.version = 1
        }
        val migrated = Room.databaseBuilder(context, MyoonDatabase::class.java, file.absolutePath).allowMainThreadQueries().build()
        try {
            assertEquals(listOf("a"), LibraryRepository(migrated).likedTracks.first().map { it.id.value })
            val repo = DiscoverRepository(migrated, FakeCatalog(mutableMapOf("a" to { listOf(track("r")) })), now = { clock.now })
            assertEquals(listOf("r"), repo.related(TrackId("a")).map { it.id.value })
        } finally {
            migrated.close()
            file.delete()
        }
    }

    private companion object {
        val SCHEMAS = File("schemas/com.lumierexx.myoon.data.db.MyoonDatabase")
    }
}
