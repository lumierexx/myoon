// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.data.db.MyoonDatabase
import com.lumierexx.myoon.data.db.SoundPrintEntity
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** An update must keep liked songs, playlists and history: a database of the last version, opened by this one. */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun createVersion(version: Int): SQLiteDatabase {
        val schema = JSONObject(File("schemas/${MyoonDatabase::class.java.name}/$version.json").readText()).getJSONObject("database")
        val file = context.getDatabasePath(MyoonDatabase.NAME).apply { parentFile!!.mkdirs(); delete() }
        val db = SQLiteDatabase.openOrCreateDatabase(file, null)
        val entities = schema.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val e = entities.getJSONObject(i)
            fun run(sql: String) = db.execSQL(sql.replace("\${TABLE_NAME}", e.getString("tableName")))
            run(e.getString("createSql"))
            e.optJSONArray("indices")?.let { for (j in 0 until it.length()) run(it.getJSONObject(j).getString("createSql")) }
        }
        val setup = schema.getJSONArray("setupQueries")
        for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
        db.version = version
        return db
    }

    private fun SQLiteDatabase.put(table: String, vararg values: Pair<String, Any>) {
        val row = ContentValues()
        for ((k, v) in values) if (v is Long) row.put(k, v) else if (v is Int) row.put(k, v) else row.put(k, v as String)
        insertOrThrow(table, null, row)
    }

    @Test
    fun updatingFromVersion4KeepsEverything() = runBlocking {
        createVersion(4).use { old ->
            old.put("tracks", "id" to "yt:1", "title" to "Merawat", "artist" to "Hindia", "durationMs" to 200_000L)
            old.put("liked_tracks", "trackId" to "yt:1", "likedAt" to 5L)
            old.put("playlists", "id" to 7L, "name" to "Malam", "createdAt" to 6L)
            old.put("playlist_tracks", "playlistId" to 7L, "trackId" to "yt:1", "position" to 0)
            old.put("play_history", "trackId" to "yt:1", "playCount" to 3, "playedAt" to 9L)
        }
        val db = MyoonDatabase.open(context)
        try {
            val library = LibraryRepository(db)
            assertEquals(listOf("Merawat"), library.likedTracks.first().map { it.title })
            assertEquals(listOf("Malam" to 1), library.playlists.first().map { it.name to it.trackCount })
            assertEquals(3, library.played().first().single().playCount)
            // The new table is there, empty, and works.
            assertNull(db.soundPrints().get("yt:1"))
            db.soundPrints().put(SoundPrintEntity("yt:1", byteArrayOf(1, 2, 3), 1))
            assertEquals(3, db.soundPrints().get("yt:1")!!.levels.size)
        } finally {
            db.close()
        }
    }
}
