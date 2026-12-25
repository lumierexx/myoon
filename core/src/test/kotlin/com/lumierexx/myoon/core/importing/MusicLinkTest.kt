// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.importing

import com.lumierexx.myoon.core.model.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicLinkTest {
    private val song = MusicLink.Song(TrackId("dQw4w9WgXcQ"))

    @Test
    fun songsFromEveryShapeOfLink() {
        listOf(
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ&si=abc",
            "https://music.youtube.com/watch?list=RDAMVMdQw4w9WgXcQ&v=dQw4w9WgXcQ",
            "Dengarkan lagu ini: https://youtu.be/dQw4w9WgXcQ?si=x di YouTube Music",
            "Dengar ini (https://youtu.be/dQw4w9WgXcQ).",
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ, bagus",
            "https://WWW.youtube.com/watch?v=dQw4w9WgXcQ#t=10",
        ).forEach { assertEquals(it, song, MusicLink.parse(it)) }
    }

    @Test
    fun albumsAndPlaylists() {
        val album = MusicLink.parse("https://music.youtube.com/playlist?list=OLAK5uy_abcdefghijk&si=z") as MusicLink.Collection
        assertEquals("OLAK5uy_abcdefghijk", album.listId)
        assertTrue(album.isAlbum)
        assertEquals(MusicLink.Collection("PLabcdefghijkl"), MusicLink.parse("https://www.youtube.com/playlist?list=PLabcdefghijkl"))
    }

    @Test
    fun everythingElseOpensNothing() {
        listOf(
            "", "halo", "https://example.com/watch?v=dQw4w9WgXcQ", "https://music.youtube.com.example.com/watch?v=dQw4w9WgXcQ",
            "https://music.youtube.com/watch?v=../../etc", "https://music.youtube.com/playlist?list=LM", "https://music.youtube.com/playlist?list=%zz",
            "https://music.youtube.com/channel/UCabc",
        ).forEach { assertNull(it, MusicLink.parse(it)) }
    }
}
