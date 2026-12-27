// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.discover.Unwanted
import com.lumierexx.myoon.data.backup.BackupCodec
import com.lumierexx.myoon.data.backup.BackupFormatException
import com.lumierexx.myoon.data.backup.BackupRepository
import com.lumierexx.myoon.data.db.LikedEntity
import com.lumierexx.myoon.data.db.MyoonDatabase
import com.lumierexx.myoon.data.db.PlayHistoryEntity
import com.lumierexx.myoon.data.db.PlaylistEntity
import com.lumierexx.myoon.data.db.PlaylistTrackEntity
import com.lumierexx.myoon.data.db.toEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupTest {
    private lateinit var source: MyoonDatabase
    private lateinit var target: MyoonDatabase

    @Before
    fun open() {
        source = testDatabase()
        target = testDatabase()
    }

    @After
    fun close() {
        source.close()
        target.close()
    }

    private suspend fun fill(db: MyoonDatabase) {
        val lib = db.library()
        lib.upsertTracks(listOf("a", "b", "c").map { track(it).toEntity() })
        lib.insertLiked(LikedEntity("a", 10))
        val id = lib.insertPlaylist(PlaylistEntity(name = "Pagi", createdAt = 5))
        lib.insertPlaylistTrack(PlaylistTrackEntity(id, "b", 0))
        lib.insertPlaylistTrack(PlaylistTrackEntity(id, "a", 1))
        lib.insertPlay(PlayHistoryEntity("c", playedAt = 100, playCount = 3))
    }

    @Test
    fun roundTripRestoresLikesPlaylistsAndHistory() = runTest {
        fill(source)
        val file = BackupCodec.encode(BackupRepository(source).export())
        val result = BackupRepository(target).restore(BackupCodec.decode(file))

        assertEquals(1, result.liked)
        assertEquals(1, result.playlistsNew)
        assertEquals(2, result.playlistSongs)
        assertEquals(1, result.history)
        val dao = target.backup()
        assertEquals(listOf("a"), dao.allLiked().map { it.trackId })
        assertEquals(listOf("b", "a"), dao.allPlaylistTracks().map { it.trackId })
        assertEquals(3, dao.historyEntry("c")!!.playCount)
        assertEquals("Title c", target.library().track("c")!!.title)
    }

    /** "Jangan sarankan lagi" goes along; what is on the list already stays as it is. */
    @Test
    fun whatIsNotSuggestedGoesAlong() = runTest {
        val song = Unwanted.Song(Track(TrackId("dQw4w9WgXcQ"), "Kelinci", "Tulus"))
        val clock = FakeClock()
        with(NotSuggestedRepository(source.notSuggested(), { clock.now })) {
            add(song)
            clock.now++
            add(Unwanted.Artist("Hindia"))
            clock.now++
            add(Unwanted.Song(Track(TrackId("local:7"), "Rekaman", "Aku")))
        }
        val file = BackupCodec.encode(BackupRepository(source).export())
        assertFalse("music files of the phone are not named in it", "Rekaman" in file || "local:" in file)
        val there = NotSuggestedRepository(target.notSuggested())
        there.add(Unwanted.Artist("hindia"))
        assertEquals("one was there", 1, BackupRepository(target).restore(BackupCodec.decode(file)).notSuggested)
        assertEquals("a file on the other phone is not one on this phone", setOf(Unwanted.Artist("hindia"), song), there.entries.first().toSet())
        assertEquals(0, BackupRepository(target).restore(BackupCodec.decode(file)).notSuggested)
    }

    /** Files from before 1.2 say nothing about it. */
    @Test
    fun anOlderFileIsStillRead() = runTest {
        fill(source)
        val old = JSONObject(BackupCodec.encode(BackupRepository(source).export())).apply { remove("notSuggested") }.toString()
        val result = BackupRepository(target).restore(BackupCodec.decode(old))
        assertEquals(1 to 0, result.liked to result.notSuggested)
    }

    @Test
    fun restoreMergesAndTwiceAddsNothing() = runTest {
        fill(source)
        val data = BackupCodec.decode(BackupCodec.encode(BackupRepository(source).export()))
        // Target already has its own "Pagi" with song c, a newer play of c and another like.
        val lib = target.library()
        lib.upsertTracks(listOf(track("c").toEntity(), track("d").toEntity()))
        val pagi = lib.insertPlaylist(PlaylistEntity(name = "Pagi", createdAt = 1))
        lib.insertPlaylistTrack(PlaylistTrackEntity(pagi, "c", 0))
        lib.insertPlay(PlayHistoryEntity("c", playedAt = 500, playCount = 1))
        lib.insertLiked(LikedEntity("d", 20))

        val repo = BackupRepository(target)
        val first = repo.restore(data)
        assertEquals(0, first.playlistsNew)
        assertEquals(1, first.playlistsMerged)
        val dao = target.backup()
        assertEquals(listOf("c", "b", "a"), dao.allPlaylistTracks().filter { it.playlistId == pagi }.map { it.trackId })
        assertEquals(setOf("a", "d"), dao.allLiked().map { it.trackId }.toSet())
        val c = dao.historyEntry("c")!!
        assertEquals(500, c.playedAt)
        assertEquals(3, c.playCount)

        val second = repo.restore(data)
        assertEquals(0, second.liked + second.playlistsNew + second.playlistSongs + second.history)
        assertEquals(1, dao.allPlaylists().size)
        assertEquals(3, dao.allPlaylistTracks().size)
    }

    /** The catalog has a few songs without a name; one of them must not cost the whole backup. */
    @Test
    fun aSongWithoutANameComesBackToo() = runTest {
        fill(source)
        source.library().upsertTracks(listOf(track("a").copy(title = " ").toEntity()))
        BackupRepository(target).restore(BackupCodec.decode(BackupCodec.encode(BackupRepository(source).export())))
        assertEquals(listOf(" ", "Title b", "Title c"), target.backup().referencedTracks().sortedBy { it.id }.map { it.title })
    }

    /** Albums saved as a playlist have longer names than a person would type. */
    @Test
    fun aPlaylistWithALongNameComesBackToo() = runTest {
        val name = "Konser ".repeat(40)
        val short = name.take(200).trim()
        // As 1.1.0 saved it, and as it is saved now.
        source.library().insertPlaylist(PlaylistEntity(name = name, createdAt = 5))
        LibraryRepository(source).createPlaylistWith("Album $name", listOf(track("a")))
        repeat(2) { BackupRepository(target).restore(BackupCodec.decode(BackupCodec.encode(BackupRepository(source).export()))) }
        assertEquals(listOf(short, "Album $name".take(200).trim()), target.backup().allPlaylists().map { it.name })
    }

    @Test
    fun damagedFilesAreRejectedBeforeAnyChange() = runTest {
        fill(source)
        val good = BackupCodec.encode(BackupRepository(source).export())
        val bad = listOf(
            "",
            "bukan json",
            good.substring(0, good.length / 2),
            """{"format":"lain","version":1}""",
            good.replace("\"version\":1", "\"version\":9"),
            // A like pointing at a song the file does not contain.
            good.replace("\"trackId\":\"a\",\"likedAt\"", "\"trackId\":\"zz\",\"likedAt\""),
            good.replace("\"playCount\":3", "\"playCount\":\"tiga\""),
        )
        bad.forEach { text ->
            try {
                BackupCodec.decode(text)
                fail("accepted: ${text.take(40)}")
            } catch (_: BackupFormatException) {
            }
        }
        // Nothing reached the database.
        assertTrue(target.backup().allLiked().isEmpty())
        assertTrue(target.backup().referencedTracks().isEmpty())
    }

    @Test
    fun deviceSongsFollowTheFileNotItsNumber() = runTest {
        fun local(n: Int, title: String) = Track(TrackId("local:$n"), title, "Artis", durationMs = 200_000)
        val lib = source.library()
        lib.upsertTracks(listOf(local(1, "Satu").toEntity(), local(2, "Dua").toEntity(), track("a").toEntity()))
        listOf("local:1", "local:2", "a").forEach { lib.insertLiked(LikedEntity(it, 10)) }
        val data = BackupCodec.decode(BackupCodec.encode(BackupRepository(source).export()))
        val repo = BackupRepository(target)

        // Not readable: nothing is guessed, the catalog song still comes back.
        assertEquals(2, repo.restore(data, null).deviceSkipped)
        assertEquals(listOf("a"), target.backup().allLiked().map { it.trackId })

        // On this phone "Satu" has another number, and its old number is another song.
        val r = repo.restore(data, listOf(local(1, "Lain"), local(9, "Satu")))
        assertEquals(1, r.deviceSkipped)
        assertEquals(setOf("a", "local:9"), target.backup().allLiked().map { it.trackId }.toSet())
    }
}
