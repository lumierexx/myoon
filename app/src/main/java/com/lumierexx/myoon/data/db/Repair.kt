// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data.db

import android.util.Log
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.lumierexx.myoon.data.backup.BackupCodec

/** What a song, playlist or play may hold. More makes lists unreadable or sums overflow. */
object Limits {
    const val TEXT = 500
    const val PLAYLIST_NAME = 200
    const val URL = 2_000
    /** 31 days; the longest videos there are take 25. */
    const val DURATION_MS = 2_678_400_000L
    const val PLAYS = 1_000_000

    fun playlistName(text: String): String = text.trim().take(PLAYLIST_NAME).trim()

    /** The latest time a like or a play can have. A clock before 2026-12-26, when this was written, is not set yet. */
    fun latest(now: Long): Long = maxOf(now, 1_798_243_200_000)
}

/**
 * Up to 1.1.0 a damaged or hostile backup file could leave rows beyond [Limits], and Myōon then closed at
 * every start. Such rows are cut down once per database; songs with an impossible ID, which never played,
 * are removed. Everything else stays as it is.
 */
internal object Repair : RoomDatabase.Callback() {
    private const val DONE = "repaired"

    override fun onOpen(db: SupportSQLiteDatabase) {
        try {
            db.beginTransaction()
            try {
                if (db.query("SELECT 1 FROM settings WHERE `key` = '$DONE'").use { it.moveToFirst() }) return
                repair(db)
                db.execSQL("INSERT INTO settings (`key`, value) VALUES ('$DONE', '1')")
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        } catch (e: RuntimeException) {
            // Storage full, for example: tried again at the next start.
            Log.w("MyoonDatabase", "repair failed: ${e.javaClass.simpleName}")
        }
    }

    private fun repair(db: SupportSQLiteDatabase) {
        // In bytes: length() and substr() of a text end at a zero character, but what comes after it is still in the row.
        fun size(column: String) = "length(CAST($column AS BLOB))"
        fun oddId(column: String) = "${size(column)} > 64 OR ${size(column)} <> length($column) OR $column GLOB '*[^A-Za-z0-9:_-]*'"
        for (table in listOf("liked_tracks", "playlist_tracks", "play_history", "saved_queue")) db.execSQL("DELETE FROM $table WHERE ${oddId("trackId")}")
        db.execSQL("DELETE FROM tracks WHERE ${oddId("id")}")
        for (column in listOf("title", "artist", "album")) db.execSQL("UPDATE tracks SET $column = substr($column, 1, ${Limits.TEXT}) WHERE ${size(column)} > ${Limits.TEXT}")
        db.execSQL("UPDATE playlists SET name = trim(substr(name, 1, ${Limits.PLAYLIST_NAME})) WHERE ${size("name")} > ${Limits.PLAYLIST_NAME}")
        db.execSQL("UPDATE tracks SET durationMs = NULL WHERE durationMs NOT BETWEEN 1 AND ${Limits.DURATION_MS}")
        db.execSQL("UPDATE play_history SET playCount = max(1, min(playCount, ${Limits.PLAYS})) WHERE playCount NOT BETWEEN 1 AND ${Limits.PLAYS}")
        // Dates after today stay on top for ever, and what is new falls out of the history.
        val latest = Limits.latest(System.currentTimeMillis())
        for ((table, column) in listOf("liked_tracks" to "likedAt", "playlists" to "createdAt", "playlists" to "playedAt", "play_history" to "playedAt")) {
            db.execSQL("UPDATE $table SET $column = $latest WHERE $column > $latest")
        }
        // Covers from other servers, which would learn when a list is opened.
        db.execSQL("UPDATE tracks SET artworkUrl = NULL WHERE ${size("artworkUrl")} > ${Limits.URL}")
        val elsewhere = ArrayList<String>()
        db.query("SELECT id, artworkUrl FROM tracks WHERE artworkUrl IS NOT NULL").use {
            while (it.moveToNext()) if (BackupCodec.safeCover(it.getString(1)) == null) elsewhere += it.getString(0)
        }
        for (id in elsewhere) db.execSQL("UPDATE tracks SET artworkUrl = NULL WHERE id = ?", arrayOf<Any>(id))
    }
}
