// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.discover

import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.model.TrackKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtistsTest {
    private fun t(id: String, title: String, artist: String, kind: TrackKind? = TrackKind.Song) = Track(TrackId(id), title, artist, kind = kind)

    @Test
    fun compilationChannelsAreNotArtists() {
        assertFalse(Artists.isArtistName("Vibe Music"))
        assertFalse(Artists.isArtistName("Lirik Lagu TV"))
        assertFalse(Artists.isArtistName("Sony Records"))
        assertTrue(Artists.isArtistName("Tulus"))
        assertTrue(Artists.isArtistName("CONTOH RMX"))
    }

    @Test
    fun favoriteArtistsSkipUploaders() {
        val history = listOf(
            Played(t("a", "Lagu A", "Vibe Music", TrackKind.Video), 9, 3),
            Played(t("b", "Lagu B", "Tulus"), 2, 2),
        )
        assertEquals(listOf("Tulus"), Mixer.favoriteArtists(history, emptyList()).map { it.name })
    }

    @Test
    fun artistSongsKeepOnlyThatArtistSongsFirstOnce() {
        val results = listOf(
            t("1", "Pelan-Pelan di Jalan (Official Video)", "Tulus", TrackKind.MusicVideo),
            t("2", "Pelan-Pelan di Jalan", "Tulus"),
            t("3", "Sepatu", "Bukan Tulus Band"),
            t("4", "Interaksi", "Tulus"),
            t("5", "Duet", "Raisa & Tulus"),
        )
        assertEquals(listOf("2", "4", "5"), Artists.songsOf("Tulus", results).map { it.id.value })
    }
}
