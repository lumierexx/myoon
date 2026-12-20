// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.discover

import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoDjTest {
    private fun t(id: String, artist: String = "A$id", title: String = "Song $id", ms: Long = 200_000) =
        Track(TrackId(id), title, artist, durationMs = ms)

    @Test
    fun moodReordersButKeepsOrderAmongEquals() {
        val list = listOf(t("1", title = "Lagu (Remix)", ms = 180_000), t("2", title = "Lagu (Acoustic)", ms = 260_000), t("3"), t("4"))
        assertEquals(listOf("2", "3", "4", "1"), MoodRanker.rank(list, Mood.Night).map { it.id.value })
        assertEquals(listOf("1", "3", "4", "2"), MoodRanker.rank(list, Mood.Energetic).map { it.id.value })
        assertEquals(list, MoodRanker.rank(list, null))
    }

    @Test
    fun pickSkipsSeenSongsAndArtistsInTheWindow() {
        val related = listOf(t("1", "X"), t("2", "Y"), t("3", "Y"), t("4", "Z"), t("5", "W"), t("6", "V"))
        val picks = AutoDj.pick(listOf(related), null, seen = setOf(TrackId("4")), recentArtists = listOf("X"), limit = 4)
        assertEquals(listOf("2", "5", "6"), picks.map { it.id.value })
    }

    @Test
    fun pickRelaxesToTwoPerArtistWhenThereIsLittleElse() {
        val related = listOf(t("1", "X"), t("2", "X"), t("3", "X"), t("4", "Y"))
        val picks = AutoDj.pick(listOf(related), null, seen = emptySet(), recentArtists = emptyList(), limit = 6)
        assertEquals(listOf("1", "4", "2"), picks.map { it.id.value })
    }

    @Test
    fun pickNeverRepeatsAcrossLists() {
        val a = listOf(t("1", "X"), t("2", "Y"))
        val b = listOf(t("1", "X"), t("3", "Z"))
        val picks = AutoDj.pick(listOf(a, b), Mood.Chill, seen = emptySet(), recentArtists = emptyList())
        assertEquals(picks.map { it.id }.distinct(), picks.map { it.id })
        assertEquals(setOf("1", "2", "3"), picks.map { it.id.value }.toSet())
    }

    @Test
    fun refillWhenFewerThanThreeLeft() {
        assertFalse(AutoDj.needsRefill(itemCount = 10, currentIndex = 2))
        assertFalse(AutoDj.needsRefill(itemCount = 10, currentIndex = 6))
        assertTrue(AutoDj.needsRefill(itemCount = 10, currentIndex = 7))
        assertFalse(AutoDj.needsRefill(itemCount = 0, currentIndex = -1))
    }

    @Test
    fun refillSeedsAreLatestThenBase() {
        val base = t("b")
        assertEquals(listOf("3", "2", "b"), AutoDj.refillSeeds(listOf(base, t("1"), t("2"), t("3")), base).map { it.id.value })
        assertEquals(listOf("b"), AutoDj.refillSeeds(listOf(base), base).map { it.id.value })
    }
}

class SongKeyTest {
    private fun t(id: String, title: String, artist: String) = Track(TrackId(id), title, artist, durationMs = 200_000)

    @Test
    fun sameSongFromAnotherUploadHasTheSameKeyAndArtist() {
        val label = t("1", "Hindia - Membasuh ft. Rara Sekar (Official Music Video)", "Sun Eater")
        val topic = t("2", "Membasuh (feat. Rara Sekar)", "Hindia")
        assertEquals(Mixer.songKey(topic), Mixer.songKey(label))
        assertEquals("hindia", Mixer.artistOf(label))
        assertEquals("hindia", Mixer.artistOf(topic))
        assertTrue(Mixer.songKey(t("3", "Secukupnya", "Hindia")) != Mixer.songKey(topic))
    }

    @Test
    fun pickDropsAnotherUploadOfAQueuedSong() {
        val related = listOf(t("1", "Hindia - Membasuh (Official Music Video)", "Sun Eater"), t("4", "Runtuh", "Feby Putri"))
        val picks = AutoDj.pick(listOf(related), null, emptySet(), emptyList(), seenSongs = setOf(Mixer.songKey(t("2", "Membasuh", "Hindia"))))
        assertEquals(listOf("4"), picks.map { it.id.value })
    }

    @Test
    fun styledBaseKeepsItsArtistAndStyleFirstAndPopLast() {
        val base = Track(TrackId("b"), "DJ Jangan Ganggu Pacarku Slowed", "DIASS RMX", durationMs = 200_000)
        val related = listOf(
            t("1", "Lagu Pop Hits", "Penyanyi Pop"),
            t("2", "DJ Kau Rumahku Slowed", "Lain RMX"),
            t("3", "DJ Tiara Remix", "DIASS RMX"),
            t("4", "DJ Sial Slowed", "DIASS RMX"),
            t("5", "DJ Mangu Slowed Reverb", "DIASS RMX"),
            t("6", "Balada Akustik", "Band"),
        )
        val picks = AutoDj.pick(listOf(related), null, setOf(base.id), listOf(base.artist), limit = 6, base = base)
        // DIASS RMX first, but never three in a row (the base counts): the other DJ slowed song steps in.
        assertEquals(listOf("3", "2", "4", "5"), picks.take(4).map { it.id.value })
        assertEquals(listOf("1", "6"), picks.takeLast(2).map { it.id.value }.sorted())
        val artists = (listOf(base) + picks).map(Mixer::artistOf)
        assertTrue(artists.windowed(3).none { it.distinct().size == 1 })
    }

    @Test
    fun titleStylesAreCanonical() {
        assertEquals(setOf("slowed", "dj"), TitleStyle.of("DJ Sial (Slowed + Reverb)"))
        assertEquals(setOf("remix"), TitleStyle.of("Tiara", "DIASS RMX"))
        assertEquals(emptySet<String>(), TitleStyle.of("Djakarta Pagi"))
    }
}
