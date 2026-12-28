// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.discover

import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoverTest {
    private fun t(id: String, artist: String = "A$id") = Track(TrackId(id), "Song $id", artist, durationMs = 200_000)

    @Test
    fun primaryArtistDropsFeaturedArtists() {
        assertEquals("Tulus", Mixer.primaryArtist("Tulus, Diva Hani"))
        assertEquals("Nujabes", Mixer.primaryArtist("Nujabes feat. Cise Starr"))
        assertEquals("Hindia", Mixer.primaryArtist("Hindia & Rara Sekar"))
        assertEquals("Maxwell", Mixer.primaryArtist("Maxwell"))
    }

    @Test
    fun favoriteArtistsWeighPlaysAndLikes() {
        val history = listOf(
            Played(t("1", "Tulus"), playCount = 2, playedAt = 10),
            Played(t("2", "Tulus, Diva Hani"), playCount = 1, playedAt = 30),
            Played(t("3", "Hindia"), playCount = 4, playedAt = 20),
        )
        val liked = listOf(t("4", "Nadin Amizah"))
        val artists = Mixer.favoriteArtists(history, liked)
        assertEquals(listOf("Hindia", "Tulus", "Nadin Amizah"), artists.map { it.name })
        assertEquals(TrackId("1"), artists[1].topTrack.id)
    }

    @Test
    fun seedsAreLatestMostPlayedAndLatestLikeWithoutDuplicates() {
        val history = listOf(
            Played(t("1"), playCount = 9, playedAt = 10),
            Played(t("2"), playCount = 1, playedAt = 50),
        )
        assertEquals(listOf("2", "1", "7"), Mixer.seeds(history, listOf(t("7"), t("8"))).map { it.id.value })
        assertEquals(listOf("2", "1"), Mixer.seeds(history, emptyList()).map { it.id.value })
    }

    @Test
    fun diversifyInterleavesSkipsSeenAndCapsArtists() {
        val a = listOf(t("a1", "X"), t("a2", "X"), t("a3", "X"), t("a4", "Y"))
        val b = listOf(t("a1", "X"), t("b1", "Z"), t("b2", "Z"))
        val picks = Mixer.diversify(listOf(a, b), exclude = setOf(TrackId("b2")), maxPerArtist = 2, limit = 10)
        assertEquals(listOf("a1", "b1", "a2", "a4"), picks.map { it.id.value })
    }

    @Test
    fun diversifyHonoursArtistsAlreadyQueued() {
        val picks = Mixer.diversify(listOf(listOf(t("1", "X"), t("2", "Y"))), artistCounts = mapOf("x" to 2), limit = 5)
        assertEquals(listOf("2"), picks.map { it.id.value })
    }

    @Test
    fun featuredIsBySomeoneElse() {
        val artist = FavoriteArtist("Tulus", 5, t("1", "Tulus"))
        val related = listOf(t("2", "Tulus"), t("3", "Hindia"))
        assertEquals(TrackId("3"), Mixer.featured(artist, related)?.id)
        assertNull(Mixer.featured(artist, listOf(t("2", "Tulus"))))
    }

    private fun solid(argb: Int, n: Int = 1024) = IntArray(n) { argb }

    @Test
    fun accentOfAWarmCoverIsAMutedWarmTone() {
        val accent = CoverAccent.fromPixels(solid(0xFFE07020.toInt()))!!
        val (h, s, l) = CoverAccent.toHsl(accent)
        assertTrue("hue $h", h in 15.0..40.0)
        assertTrue("sat $s", s in 0.25..0.56)
        assertTrue("light $l", l in 0.55..0.61)
    }

    @Test
    fun greyOrBlackAndWhiteCoversStaySilver() {
        assertNull(CoverAccent.fromPixels(solid(0xFF808080.toInt())))
        assertNull(CoverAccent.fromPixels(IntArray(1024) { if (it % 2 == 0) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }))
        assertNull(CoverAccent.fromPixels(IntArray(0)))
    }

    @Test
    fun dominantHueWinsOverASmallSplash() {
        val pixels = IntArray(1000) { if (it < 800) 0xFF2E6FB0.toInt() else 0xFFD03030.toInt() }
        val (h, _, _) = CoverAccent.toHsl(CoverAccent.fromPixels(pixels)!!)
        assertTrue("hue $h", h in 195.0..225.0)
    }

    @Test
    fun hslRoundTrip() {
        val c = CoverAccent.fromHsl(28.0, 0.59, 0.59)
        val (h, s, l) = CoverAccent.toHsl(c)
        assertTrue("$h $s $l", abs(h - 28) < 2 && abs(s - 0.59) < 0.02 && abs(l - 0.59) < 0.01)
    }

    private fun abs(d: Double) = kotlin.math.abs(d)

    @Test
    fun featuredArtistsAfterANumberAreLeftOutButFeetStay() {
        assertEquals("Bagian 2", Mixer.songTitle("Bagian 2 feat. Rara Sekar"))
        assertEquals("Bagian 2", Mixer.songTitle("Bagian 2 ft. Rara Sekar"))
        assertEquals("Lagu", Mixer.songTitle("Lagu ft Rara Sekar"))
        assertEquals("6 ft Under", Mixer.songTitle("6 ft Under"))
    }
}
