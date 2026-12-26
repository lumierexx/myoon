// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import com.lumierexx.myoon.data.backup.BackupCodec
import com.lumierexx.myoon.data.backup.BackupData
import com.lumierexx.myoon.data.backup.BackupFormatException
import com.lumierexx.myoon.data.backup.BackupLiked
import com.lumierexx.myoon.data.backup.BackupPlay
import com.lumierexx.myoon.data.backup.BackupPlaylist
import com.lumierexx.myoon.data.backup.BackupRepository
import com.lumierexx.myoon.data.backup.BackupTrack
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A backup file may come from someone else: it must not break lists or make the app contact other servers. */
@RunWith(RobolectricTestRunner::class)
class HostileBackupTest {
    private fun file(id: String, title: String, cover: String?) = BackupCodec.encode(
        BackupData(1, listOf(BackupTrack(id, title, "a", null, null, cover)), listOf(BackupLiked(id, 1)), emptyList(), emptyList()),
    )

    @Test
    fun hugeTitleIsCutAndTheListStaysReadable() = runBlocking {
        val db = testDatabase()
        BackupRepository(db).restore(BackupCodec.decode(file("abcdefghijk", "T".repeat(3_000_000), "http://tracker.example/p.png")))
        val song = LibraryRepository(db).likedTracks.first().single()
        assertEquals(500, song.title.length)
        assertNull(song.artworkUrl)
        db.close()
    }

    private fun file(lengths: List<Long>, plays: String) = BackupCodec.encode(
        lengths.mapIndexed { i, ms -> BackupTrack("song$i", "t", "a", null, ms, null) }.let { songs ->
            BackupData(1, songs, emptyList(), listOf(BackupPlaylist("P", 1, null, songs.map { it.id })), listOf(BackupPlay("song0", 1, 4321)))
        },
    ).replace("4321", plays)

    /** Two songs as long as a number can be: their sum is no number any more, and the collection would never open again. */
    @Test
    fun impossibleLengthsLeaveTheCollectionReadable() = runBlocking {
        val db = testDatabase()
        BackupRepository(db).restore(BackupCodec.decode(file(listOf(Long.MAX_VALUE, Long.MAX_VALUE, 200_000), "1")))
        val library = LibraryRepository(db)
        assertEquals(200_000L, library.playlists.first().single().totalMs)
        assertEquals(listOf(null, null, 200_000L), library.playlistTracks(1).first().map { it.durationMs })
        db.close()
    }

    @Test
    fun otherImpossibleNumbersAreBroughtIntoRange() {
        val data = BackupCodec.decode(file(listOf(-1, 200_000), "${Long.MAX_VALUE}"))
        assertEquals(listOf(null, 200_000L), data.tracks.map { it.durationMs })
        assertEquals(1_000_000, data.history.single().playCount)
        for (none in listOf("0", "-7", "1e400", "\"x\"", "null", "[1]")) {
            assertThrows(none, BackupFormatException::class.java) { BackupCodec.decode(file(listOf(1), none)) }
        }
    }

    @Test
    fun onlyCatalogAndDeviceCoversAreKept() {
        val good = listOf("https://i.ytimg.com/vi/abc/hqdefault.jpg", "https://lh3.googleusercontent.com/x=w544-h544-l90-rj", "content://media/external/audio/media/5")
        val bad = listOf("http://i.ytimg.com/a.jpg", "https://ytimg.com.evil.net/a.jpg", "https://evil.net/ytimg.com", "file:///data/x", "content://other/1", "https://i.ytimg.com@evil.net/a")
        assertEquals(good, (good + bad).filter { BackupCodec.safeCover(it) != null })
    }

    @Test
    fun strangeSongIdsAreRefused() {
        assertThrows(BackupFormatException::class.java) { BackupCodec.decode(file("x&list=1", "t", null)) }
    }
}
