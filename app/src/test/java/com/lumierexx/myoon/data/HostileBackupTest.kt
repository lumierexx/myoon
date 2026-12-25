// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import com.lumierexx.myoon.data.backup.BackupCodec
import com.lumierexx.myoon.data.backup.BackupData
import com.lumierexx.myoon.data.backup.BackupFormatException
import com.lumierexx.myoon.data.backup.BackupLiked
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
