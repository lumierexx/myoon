// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import android.content.ContentValues
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.discover.Unwanted
import com.lumierexx.myoon.data.db.LyricsChoiceEntity
import com.lumierexx.myoon.data.db.MyoonDatabase
import com.lumierexx.myoon.data.db.SoundPrintEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** An update must keep liked songs, playlists and history: a database of the last version, opened by this one. */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    /** 1.0 left version 3, 1.1 version 4. */
    @Test
    fun updatingKeepsEverythingFromAnyVersion() {
        for (version in 1..6) updatingKeepsEverything(version)
    }

    private fun updatingKeepsEverything(version: Int) = runBlocking {
        oldDatabase(version) {
            put("tracks", "id" to "yt:1", "title" to "Merawat", "artist" to "Hindia", "durationMs" to 200_000L)
            put("liked_tracks", "trackId" to "yt:1", "likedAt" to 5L)
            put("playlists", "id" to 7L, "name" to "Malam", "createdAt" to 6L)
            put("playlist_tracks", "playlistId" to 7L, "trackId" to "yt:1", "position" to 0)
            put("play_history", "trackId" to "yt:1", "playCount" to 3, "playedAt" to 9L)
            put("settings", "key" to "light_mode", "value" to "true")
            if (version >= 3) put("lyrics", "trackId" to "yt:1", "kind" to "synced", "body" to "[00:01.000]Satu", "fetchedAt" to 2L)
            if (version >= 5) insertOrThrow("sound_prints", null, ContentValues().apply { put("trackId", "yt:1"); put("levels", byteArrayOf(4, 5)); put("updatedAt", 1L) })
            if (version >= 6) put("not_suggested", "kind" to "artist", "key" to "tulus", "artist" to "Tulus", "addedAt" to 3L)
        }
        val db = MyoonDatabase.open(context)
        try {
            val library = LibraryRepository(db)
            assertEquals("from $version", listOf("Merawat"), library.likedTracks.first().map { it.title })
            assertEquals(listOf("Malam" to 1), library.playlists.first().map { it.name to it.trackCount })
            assertEquals(3, library.played().first().single().playCount)
            assertEquals("true", db.prefs().settingNow("light_mode"))
            assertEquals(if (version >= 5) 2 else null, db.soundPrints().get("yt:1")?.levels?.size)
            assertEquals(if (version >= 3) "[00:01.000]Satu" else null, db.lyrics().get("yt:1")?.body)
            // The new tables are there, empty, and work.
            val left = NotSuggestedRepository(db.notSuggested())
            val before = if (version >= 6) listOf(Unwanted.Artist("Tulus")) else emptyList()
            assertEquals(before, left.entries.first())
            left.add(Unwanted.Artist("Hindia"))
            assertEquals(listOf(Unwanted.Artist("Hindia")) + before, left.entries.first())
            assertEquals(null, db.lyrics().choice("yt:1"))
            db.lyrics().putChoice(LyricsChoiceEntity("yt:1", "synced", "[00:01.000]Satu", -100, 4))
            assertEquals(-100L, db.lyrics().choice("yt:1")!!.shiftMs)
            db.soundPrints().put(SoundPrintEntity("yt:1", byteArrayOf(1, 2, 3), 1))
            assertEquals(3, db.soundPrints().get("yt:1")!!.levels.size)
        } finally {
            db.close()
        }
    }
}
