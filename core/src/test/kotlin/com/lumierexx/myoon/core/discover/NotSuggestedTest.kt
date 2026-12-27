// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.discover

import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.AccountShelf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotSuggestedTest {
    private fun song(title: String, artist: String, id: String = "$artist/$title") = Track(TrackId(id), title, artist)

    private fun without(vararg entries: Unwanted) = NotSuggested(entries.toList())

    @Test
    fun aSongIsMeantUnderEveryUpload() {
        val rule = without(Unwanted.Song(song("Merawat (feat. Rara Sekar)", "Hindia", id = "a")))
        assertTrue(song("Merawat (feat. Rara Sekar)", "Hindia", id = "a") in rule)
        assertTrue("named otherwise", song("Something else", "Someone else", id = "a") in rule)
        assertTrue("the video", song("Hindia - Merawat ft. Rara Sekar (Official Music Video)", "Hindia", id = "b") in rule)
        assertTrue("by the label", song("Hindia - Merawat", "Sun Eater", id = "c") in rule)
        assertTrue("on the artist's other channel", song("Merawat", "HindiaVEVO", id = "d") in rule)
        assertTrue("with a guest named first", song("Merawat", "Rara Sekar, Hindia", id = "e") in rule)
    }

    @Test
    fun nothingElseGoesWithASong() {
        val rule = without(Unwanted.Song(song("Merawat", "Hindia")))
        assertFalse("another song", song("Pelajaran", "Hindia") in rule)
        assertFalse("another artist's song of that name", song("Merawat", "Someone") in rule)
        assertFalse("a name that only begins so", song("Merawat Luka", "Hindia") in rule)
    }

    @Test
    fun anArtistGoesWithAllTheirSongs() {
        val rule = without(Unwanted.Artist("Tulus"))
        assertTrue(song("Kelinci", "Tulus") in rule)
        assertTrue(song("Kelinci", "TULUS") in rule)
        assertTrue(song("Kelinci", "TulusVEVO") in rule)
        assertTrue(song("Kelinci", "Tulus - Topic") in rule)
        assertTrue("by a label", song("Tulus - Kelinci (Official Lyric Video)", "Some Label") in rule)
        assertTrue("first of two", song("Duet", "Tulus, Raisa") in rule)
        assertTrue("second of two", song("Duet", "Raisa & Tulus") in rule)
        assertTrue("a guest", song("Duet", "Raisa feat. Tulus") in rule)
        assertFalse("a longer name", song("Lagu", "Tulus Band") in rule)
        assertFalse("only a word of the title", song("Tulus", "Raisa") in rule)
    }

    @Test
    fun namesWithoutLettersAreNamesToo() {
        val rule = without(Unwanted.Artist("!!!"))
        assertTrue(song("Me and Giuliani", "!!!") in rule)
        assertFalse(song("Song", "???") in rule)
        assertFalse("no name at all", song("Song", "") in rule)
        assertFalse(song("Song", "") in without(Unwanted.Artist("")))
        assertTrue(song("노래", "아이유") in without(Unwanted.Artist("아이유")))
    }

    @Test
    fun severalAtOnceAndNone() {
        val songs = listOf(song("Kelinci", "Tulus"), song("Pelajaran", "Hindia"), song("Merawat", "Hindia"))
        assertEquals(songs, without().leaveOut(songs))
        val rule = without(Unwanted.Artist("Tulus"), Unwanted.Song(song("Merawat", "Hindia")))
        assertEquals(listOf("Pelajaran"), rule.leaveOut(songs).map { it.title })
    }

    /** One or two songs are no row of recommendations. */
    @Test
    fun aRowOfTheAccountNeedsThreeSongs() {
        val row = AccountShelf("Untukmu", listOf(song("Kelinci", "Tulus"), song("Pelajaran", "Hindia"), song("Merawat", "Hindia"), song("Usai", "Tiara")))
        val rule = without(Unwanted.Artist("Tulus"))
        assertEquals(listOf("Pelajaran", "Merawat", "Usai"), row.only { it !in rule }!!.tracks.map { it.title })
        assertNull(row.only { it !in without(Unwanted.Artist("Hindia")) })
    }
}
