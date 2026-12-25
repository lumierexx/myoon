// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.browse

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.core.importing.RemotePlaylist
import com.lumierexx.myoon.core.model.CatalogArtist
import com.lumierexx.myoon.core.model.CatalogCollection
import com.lumierexx.myoon.core.model.CatalogItem
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackKind
import com.lumierexx.myoon.core.provider.CatalogException
import com.lumierexx.myoon.core.provider.CatalogProvider
import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import com.lumierexx.myoon.core.search.SearchScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Songs of an artist, album or playlist page. */
sealed interface PageSongs {
    data object Loading : PageSongs
    data class Ready(val tracks: List<Track>) : PageSongs
    data object Empty : PageSongs
    data class Failed(val reason: Reason) : PageSongs
}

data class BrowsePage(
    val item: CatalogItem,
    val songs: PageSongs = PageSongs.Loading,
    /** Artist pages: albums and singles, once they arrived. */
    val albums: List<CatalogCollection> = emptyList(),
) {
    val key: String get() = keyOf(item)

    companion object {
        fun keyOf(item: CatalogItem) = when (item) {
            is CatalogArtist -> "artist:${item.name.lowercase()}"
            is CatalogCollection -> "list:${item.id}"
        }
    }
}

/**
 * The open artist, album and playlist pages, the last one on top. Without login. The pages
 * (not their songs) are kept with the saved state, so they come back after Android ended
 * the process.
 */
class BrowseViewModel(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    private val catalog: CatalogProvider = app.appGraph.catalog
    private val _pages = MutableStateFlow(saved.get<ArrayList<ArrayList<String?>>>(KEY).orEmpty().mapNotNull(::decode).map { BrowsePage(it) })
    val pages: StateFlow<List<BrowsePage>> = _pages.asStateFlow()

    /** Pages closed in this session, for opening them again at once. */
    private val recent = object : LinkedHashMap<String, BrowsePage>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, BrowsePage>) = size > 12
    }

    init {
        _pages.value.forEach(::load)
    }

    fun open(item: CatalogItem) {
        val key = BrowsePage.keyOf(item)
        if (_pages.value.lastOrNull()?.key == key) return
        val page = _pages.value.firstOrNull { it.key == key } ?: recent[key] ?: BrowsePage(item)
        // An open page moves to the top instead of being stacked twice.
        _pages.update { list -> (list.filterNot { it.key == key } + page).takeLast(MAX_PAGES) }
        save()
        if (page.songs !is PageSongs.Ready) load(page)
    }

    fun back() {
        _pages.update { it.dropLast(1) }
        save()
    }

    fun closeAll() {
        _pages.value = emptyList()
        save()
    }

    fun retry(page: BrowsePage) = load(page)

    private fun load(page: BrowsePage) {
        change(page.key) { it.copy(songs = PageSongs.Loading) }
        viewModelScope.launch {
            val songs = try {
                val tracks = when (val item = page.item) {
                    is CatalogArtist -> catalog.artistSongs(item.name)
                    is CatalogCollection -> {
                        val remote = catalog.playlist(item.id)
                        val named = item.completedBy(remote)
                        // The square album cover is only in the search results.
                        val square = if (named != item && named.isAlbum) {
                            extra { catalog.browse("${named.name} ${named.owner}", SearchScope.Albums) }
                                ?.firstOrNull { it is CatalogCollection && it.id == item.id }?.artworkUrl
                        } else {
                            null
                        }
                        val full = if (square != null) named.copy(artworkUrl = square) else named
                        if (full != item) change(page.key) { it.copy(item = full) }
                        remote.tracks.map { if (full.isAlbum) it.onAlbum(full) else it }
                    }
                }
                if (tracks.isEmpty()) PageSongs.Empty else PageSongs.Ready(tracks)
            } catch (e: CancellationException) {
                throw e
            } catch (e: CatalogException) {
                PageSongs.Failed(e.reason)
            } catch (e: Exception) {
                PageSongs.Failed(Reason.UNKNOWN)
            }
            change(page.key) { it.copy(songs = songs) }
        }
        val artist = page.item as? CatalogArtist ?: return
        // Extras: the page is complete without them, so a failure stays quiet.
        viewModelScope.launch {
            extra { catalog.artistAlbums(artist.name) }?.let { albums -> change(page.key) { it.copy(albums = albums) } }
        }
        if (artist.artworkUrl == null) viewModelScope.launch {
            extra { catalog.artistPhoto(artist.name) }?.let { url -> change(page.key) { it.copy(item = artist.copy(artworkUrl = url)) } }
        }
    }

    private suspend fun <T> extra(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private fun change(key: String, edit: (BrowsePage) -> BrowsePage) {
        _pages.update { list -> list.map { if (it.key == key) edit(it) else it } }
        _pages.value.firstOrNull { it.key == key }?.takeIf { it.songs is PageSongs.Ready }?.let { recent[key] = it }
    }

    private fun save() {
        saved[KEY] = _pages.value.mapTo(ArrayList()) { encode(it.item) }
    }

    companion object {
        private const val KEY = "pages"
        private const val MAX_PAGES = 12

        /** Opened from a link only the ID is known: name, maker and cover come with the songs. */
        internal fun CatalogCollection.completedBy(remote: RemotePlaylist): CatalogCollection = if (name.isNotBlank()) this else copy(
            name = remote.name,
            owner = owner.ifBlank { remote.owner.ifBlank { if (isAlbum) remote.tracks.firstOrNull()?.artist.orEmpty() else "" } },
            // An album page's own cover link expires, and its songs keep the cover in the library.
            artworkUrl = artworkUrl ?: remote.artworkUrl.takeUnless { isAlbum } ?: remote.tracks.firstOrNull()?.artworkUrl,
        )

        /** Album songs carry the album's square cover instead of a video thumbnail, and its name. */
        internal fun Track.onAlbum(album: CatalogCollection) = copy(
            album = album.name,
            artist = artist.ifBlank { album.owner },
            artworkUrl = album.artworkUrl ?: artworkUrl,
            kind = TrackKind.Song,
        )

        internal fun encode(item: CatalogItem): ArrayList<String?> = when (item) {
            is CatalogArtist -> arrayListOf(item.name, item.artworkUrl)
            is CatalogCollection -> arrayListOf(item.name, item.artworkUrl, item.id, item.owner, item.isAlbum.toString())
        }

        internal fun decode(v: List<String?>): CatalogItem? {
            val name = v.getOrNull(0) ?: return null
            if (v.size < 5) return CatalogArtist(name, v.getOrNull(1))
            return CatalogCollection(v[2] ?: return null, name, v[3].orEmpty(), v[1], v[4].toBoolean())
        }
    }
}
