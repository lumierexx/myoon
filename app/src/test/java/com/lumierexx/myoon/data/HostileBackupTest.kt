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

    /** The next play keeps the newest 500 plays: the plays of a file must not leave the ones made on this phone no room. */
    @Test
    fun aFileFullOfFuturePlaysDoesNotEraseThePlaysOfThisPhone() = runBlocking {
        val clock = FakeClock(1_900_000_000_000)
        val db = testDatabase()
        val library = LibraryRepository(db, clock::now)
        for (i in 1..450) { library.recordPlay(track("own$i")); clock.tick() }
        for (dates in listOf(Long.MAX_VALUE, clock.now + 60_000, clock.now - 1)) {
            val songs = List(600) { BackupTrack("f$dates-$it".takeLast(40), "t", "a", null, null, null) }
            val data = BackupData(1, songs, emptyList(), emptyList(), songs.mapIndexed { i, t -> BackupPlay(t.id, dates - i, 9) })
            BackupRepository(db, clock::now).restore(BackupCodec.decode(BackupCodec.encode(data)))
            clock.tick()
            // Playing on, also something new.
            library.recordPlay(track("own1"))
            assertEquals(450, db.backup().allHistory().count { it.trackId.startsWith("own") })
        }
        library.recordPlay(track("new"))
        val shown = library.played(600).first()
        assertEquals(500, shown.size)
        assertEquals("the oldest one makes room, as always", 449, shown.count { it.track.id.value.startsWith("own") })
        assertEquals(listOf("new", "own1"), shown.take(2).map { it.track.id.value })
        assertEquals(true, shown.all { it.playedAt <= clock.now })
        db.close()
    }

    /** Dates after today would keep likes and playlists on top for ever. */
    @Test
    fun datesOfAFileEndToday() = runBlocking {
        val clock = FakeClock(1_900_000_000_000)
        val db = testDatabase()
        val data = BackupData(
            1, listOf(BackupTrack("a", "t", "a", null, null, null)), listOf(BackupLiked("a", Long.MAX_VALUE)),
            listOf(BackupPlaylist("P", Long.MAX_VALUE, clock.now + 1, listOf("a")), BackupPlaylist("Lama", 7, null, listOf("a"))),
            listOf(BackupPlay("a", Long.MIN_VALUE, 1)),
        )
        BackupRepository(db, clock::now).restore(BackupCodec.decode(BackupCodec.encode(data)))
        assertEquals(clock.now, db.backup().allLiked().single().likedAt)
        assertEquals(listOf(7L to null, clock.now to clock.now), db.backup().allPlaylists().map { it.createdAt to it.playedAt })
        assertEquals(0L, db.backup().historyEntry("a")!!.playedAt)
        db.close()
    }

    private fun list(entry: String) = """{"format":"myoon-backup","version":1,"tracks":[],"liked":[],"playlists":[],"history":[],"notSuggested":[$entry]}"""

    /** "Jangan sarankan lagi" from a file: cut to size, dated no later than today, and never the phone's own numbers. */
    @Test
    fun theListOfWhatIsNotSuggestedIsCheckedToo() = runBlocking {
        val clock = FakeClock(1_900_000_000_000)
        val db = testDatabase()
        val long = "N".repeat(1_000_000)
        val file = list("""{"artist":"$long","addedAt":${Long.MAX_VALUE}},{"trackId":"abc","title":"$long","artist":"$long","addedAt":-5,"more":[{}]},{"trackId":"local:1","title":"t","artist":"a","addedAt":1}""")
        assertEquals(2, BackupRepository(db, clock::now).restore(BackupCodec.decode(file)).notSuggested)
        val rows = db.notSuggested().list()
        assertEquals(listOf(0L, clock.now), rows.map { it.addedAt })
        assertEquals(listOf(500, 500), rows.map { it.artist.length })
        assertEquals(500, rows.first().title!!.length)
        for (bad in listOf(
            """{"addedAt":1}""", """{"artist":" ","addedAt":1}""", """{"artist":"a"}""", """{"trackId":"a b","title":"t","artist":"a","addedAt":1}""",
            """{"trackId":"","title":"t","artist":"a","addedAt":1}""", """{"trackId":"abc","artist":"a","addedAt":1}""", """{"artist":"a","addedAt":"x"}""", "7", "[]",
        )) assertThrows(bad, BackupFormatException::class.java) { BackupCodec.decode(list(bad)) }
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
