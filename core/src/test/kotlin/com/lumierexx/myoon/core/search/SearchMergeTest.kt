// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.search

import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.model.TrackKind
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchMergeTest {
    private fun t(id: String, title: String, artist: String, kind: TrackKind = TrackKind.MusicVideo, minutes: Long = 3) =
        Track(TrackId(id), title, artist, durationMs = minutes * 60_000, kind = kind)

    private fun ids(list: List<Track>) = list.map { it.id.value }

    @Test
    fun officialSongsStayOnTopThenUploadsThenTheRest() {
        val songs = (1..7).map { t("s$it", "Song $it", "Band", TrackKind.Song) }
        val uploads = listOf(t("u1", "Band Song Slowed", "diass rmx"))
        assertEquals(listOf("s1", "s2", "s3", "s4", "s5", "u1", "s6", "s7"), ids(SearchMerge.merge(songs, uploads, "band song")))
    }

    @Test
    fun songsThatDoNotMatchTheQueryGoBelowTheUploads() {
        val songs = listOf(
            t("cartel", "Cartel", "Whisnu Santika", TrackKind.Song),
            t("cita", "Jangan Tanya Kabarku", "Laras Senja", TrackKind.Song),
        )
        val uploads = listOf(t("diass", "DJ JANGAN TANYA KABARKU SLOWED SOUND (BOOTLEG)", "CONTOH RMX"))
        assertEquals(listOf("cita", "diass", "cartel"), ids(SearchMerge.merge(songs, uploads, "dj jangan tanya kabarku slowed sound")))
    }

    @Test
    fun keepsRemixesAndCoversButDropsShortsLiveAndNonMusic() {
        val uploads = listOf(
            t("remix", "Jangan Tanya Kabarku (Remix)", "dj"),
            t("cover", "Jangan Tanya Kabarku - Cover Akustik", "someone"),
            t("short", "jangan tanya #shorts", "x", TrackKind.Short, 0),
            t("live", "radio 24/7", "x", TrackKind.Live),
            t("vlog", "my day vlog", "x"),
            t("long", "1 hour mix", "x", minutes = 60),
        )
        assertEquals(listOf("remix", "cover"), ids(SearchMerge.merge(emptyList(), uploads, "jangan tanya")))
    }

    @Test
    fun anUploadOfAListedSongIsDropped() {
        val songs = listOf(t("s1", "Pelajaran", "Hindia", TrackKind.Song))
        val uploads = listOf(
            t("v1", "Pelajaran (Official Music Video)", "Hindia"),
            t("v2", "Hindia - Pelajaran [Lirik]", "Lyrics Channel"),
            t("s1", "Pelajaran", "Hindia"),
            t("v3", "Pelajaran (Slowed + Reverb)", "Hindia"),
        )
        assertEquals(listOf("s1", "v3"), ids(SearchMerge.merge(songs, uploads, "hindia pelajaran")))
    }

    @Test
    fun repeatsInsideOneSourceAreDropped() {
        val uploads = listOf(t("a", "Lagu", "x"), t("a", "Lagu", "x"), t("b", "Lagu (Official Video)", "x"))
        assertEquals(listOf("a"), ids(SearchMerge.merge(emptyList(), uploads, "jangan tanya")))
    }
}
