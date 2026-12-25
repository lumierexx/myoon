// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.model

/** Something of the catalog that is opened instead of played. */
sealed interface CatalogItem {
    val name: String
    val artworkUrl: String?
}

/** An album or single, or somebody's playlist; [id] is its list ID. */
data class CatalogCollection(
    val id: String,
    override val name: String,
    /** The album's artist or the playlist's maker; empty when unknown. */
    val owner: String,
    override val artworkUrl: String?,
    val isAlbum: Boolean,
) : CatalogItem

data class CatalogArtist(override val name: String, override val artworkUrl: String?) : CatalogItem
