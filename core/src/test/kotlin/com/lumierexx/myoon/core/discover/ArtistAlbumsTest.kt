// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.discover

import com.lumierexx.myoon.core.model.CatalogCollection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtistAlbumsTest {
    private fun album(id: String, name: String, owner: String) = CatalogCollection(id, name, owner, null, isAlbum = true)

    @Test
    fun onlyAlbumsCreditedToTheArtistEachTitleOnce() {
        val found = listOf(
            album("1", "NATSUME", "indigo la End"),
            album("2", "Seadanya", "Hindia"),
            album("3", "Lagipula", "Hindia & Rara Sekar"),
            album("4", "seadanya", "Hindia"),
            album("5", "Lain", "Hindiana"),
        )
        assertEquals(listOf("2", "3"), Artists.albumsOf("Hindia", found).map { it.id })
        assertEquals(listOf("6"), Artists.albumsOf("Belle and Sebastian", listOf(album("6", "Tigermilk", "Belle and Sebastian"))).map { it.id })
        assertTrue(Artists.albumsOf("", found).isEmpty())
    }

    @Test
    fun namesAreComparedWithoutCaseAndSigns() {
        assertTrue(Artists.sameName(".Feast", "Feast"))
        assertFalse(Artists.sameName("", "-"))
    }
}
