// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.data.backup.BackupRepository
import com.lumierexx.myoon.data.db.MyoonDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Older versions let more through from a backup file than a list can show, and then closed at every start. */
@RunWith(AndroidJUnit4::class)
class DamagedDatabaseTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val cover = "https://i.ytimg.com/vi/good/hqdefault.jpg"

    /** A liked song that was played and is in the playlist. */
    private fun SQLiteDatabase.song(id: String, title: String = "Judul", length: Long = 200_000, art: String = cover, plays: Int = 3) {
        put("tracks", "id" to id, "title" to title, "artist" to title, "album" to title, "durationMs" to length, "artworkUrl" to art)
        put("liked_tracks", "trackId" to id, "likedAt" to 5L)
        put("playlist_tracks", "playlistId" to 7L, "trackId" to id, "position" to rows("playlist_tracks"))
        put("play_history", "trackId" to id, "playCount" to plays, "playedAt" to 9L)
        put("saved_queue", "position" to rows("saved_queue"), "trackId" to id)
    }

    private fun SQLiteDatabase.rows(table: String) = rawQuery("SELECT COUNT(*) FROM $table", null).use { it.moveToFirst(); it.getInt(0) }

    private fun opened(version: Int, fill: SQLiteDatabase.() -> Unit, look: suspend (MyoonDatabase) -> Unit) {
        oldDatabase(version) {
            put("playlists", "id" to 7L, "name" to "Malam", "createdAt" to 6L)
            fill()
        }
        val db = MyoonDatabase.open(context)
        try {
            runBlocking { look(db) }
        } finally {
            db.close()
        }
    }

    @Test
    fun whatNoListCouldShowIsBroughtBackWithinTheLimits() = opened(4, fill = {
        song("good")
        song("long1", length = Long.MAX_VALUE, plays = Int.MAX_VALUE)
        song("long2", length = Long.MAX_VALUE)
        song("minus", length = -5)
        song("big", title = "T".repeat(3_000_000))
        song("I".repeat(3_000_000))
        song("x&list=1")
        song("elsewhere", art = "https://tracker.example/p.png")
        put("playlists", "id" to 8L, "name" to "N".repeat(3_000_000), "createdAt" to 6L)
    }) { db ->
        val library = LibraryRepository(db)
        val songs = listOf("good", "long1", "long2", "minus", "big", "elsewhere")
        val liked = library.likedTracks.first().associateBy { it.id.value }
        assertEquals(songs.toSet(), liked.keys)
        assertEquals(songs.toSet(), library.likedIds.first())
        assertEquals(songs, library.playlistTracks(7).first().map { it.id.value })
        assertEquals(songs, QueueStore(db).load()!!.tracks.map { it.id.value })
        assertEquals(mapOf("good" to 200_000L, "long1" to null, "minus" to null), liked.filterKeys { it in listOf("good", "long1", "minus") }.mapValues { it.value.durationMs })
        assertEquals(listOf(500, 500, 500), liked.getValue("big").let { listOf(it.title.length, it.artist.length, it.album!!.length) })
        assertEquals(listOf(cover, null), listOf("good", "elsewhere").map { liked.getValue(it).artworkUrl })
        val lists = library.playlists.first().associateBy { it.id }
        assertEquals(600_000L, lists.getValue(7).totalMs)
        assertEquals(200, lists.getValue(8).name.length)
        assertTrue(library.played().first().all { it.playCount in 1..1_000_000 })
        // It can be backed up and played on.
        assertEquals(6, BackupRepository(db).export().tracks.size)
        library.recordPlay(track("good"))
        assertEquals(4, db.backup().historyEntry("good")!!.playCount)
    }

    /** SQLite counts the letters of a text only up to a zero character, however much comes after it. */
    @Test
    fun lengthHiddenBehindAZeroIsFound() = opened(4, fill = {
        val rest = "\u0000" + "x".repeat(3_000_000)
        song("good")
        song("big", title = "T$rest")
        song("id$rest")
        song("id\u0000&list=1")
        song("cover", art = cover + rest)
        put("playlists", "id" to 8L, "name" to "N$rest", "createdAt" to 6L)
    }) { db ->
        val library = LibraryRepository(db)
        val songs = library.playlistTracks(7).first()
        assertEquals(listOf("good", "big", "cover"), songs.map { it.id.value })
        assertEquals(listOf("Judul", "T", "Judul"), songs.map { it.title })
        assertEquals(listOf(cover, cover, null), songs.map { it.artworkUrl })
        assertEquals(listOf("Malam", "N"), library.playlists.first().sortedBy { it.id }.map { it.name })
        assertEquals(3, BackupRepository(db).export().liked.size)
    }

    /** Plays dated after today filled the history, and every new play fell out of it at once. */
    @Test
    fun playsFromTheFutureMakeRoomAgain() = opened(4, fill = {
        repeat(500) {
            put("tracks", "id" to "f$it", "title" to "t", "artist" to "a")
            put("play_history", "trackId" to "f$it", "playCount" to 1, "playedAt" to Long.MAX_VALUE - it)
        }
        put("liked_tracks", "trackId" to "f1", "likedAt" to Long.MAX_VALUE)
        put("playlists", "id" to 8L, "name" to "Nanti", "createdAt" to Long.MAX_VALUE, "playedAt" to Long.MAX_VALUE)
    }) { db ->
        val library = LibraryRepository(db)
        Thread.sleep(5)
        library.recordPlay(track("new"))
        assertEquals("new", library.recentTracks(1).first().single().id.value)
        library.setLiked(track("new"), true)
        assertEquals(listOf("new", "f1"), library.likedTracks.first().map { it.id.value })
        library.markPlaylistPlayed(7)
        assertEquals(listOf(7L, 8L), library.playlists.first().map { it.id })
    }

    /** Also a sum of lengths that each fit. */
    @Test
    fun aTotalNeverOverflows() = opened(4, fill = { repeat(3) { song("s$it") } }) { db ->
        db.openHelper.writableDatabase.execSQL("UPDATE tracks SET durationMs = ${Long.MAX_VALUE / 2}")
        assertTrue(LibraryRepository(db).playlists.first().single().totalMs >= 0)
    }

    @Test
    fun anHonestCollectionIsNotTouched() = opened(4, fill = {
        song("good", title = "Membasuh")
        song("local:12", art = "content://media/external/audio/media/12", length = 2_000_000_000)
        put("tracks", "id" to "a-_9", "title" to "t", "artist" to "")
        put("liked_tracks", "trackId" to "a-_9", "likedAt" to 5L)
    }) { db ->
        val data = BackupRepository(db).export()
        assertEquals(listOf("a-_9", "good", "local:12"), data.tracks.map { it.id }.sorted())
        assertEquals(listOf(null, 200_000L, 2_000_000_000L), data.tracks.sortedBy { it.id }.map { it.durationMs })
        assertEquals(listOf(null, cover, "content://media/external/audio/media/12"), data.tracks.sortedBy { it.id }.map { it.artworkUrl })
        assertEquals(listOf(5L, 5L, 5L), data.liked.map { it.likedAt })
        assertEquals(listOf(3 to 9L, 3 to 9L), data.history.map { it.playCount to it.playedAt })
        assertEquals("Malam" to 6L, data.playlists.single().let { it.name to it.createdAt })
    }
}
