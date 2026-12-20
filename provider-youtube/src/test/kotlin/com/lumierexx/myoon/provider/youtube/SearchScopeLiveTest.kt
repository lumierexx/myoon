// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.provider.youtube

import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackKind
import com.lumierexx.myoon.core.search.SearchMerge
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory

/**
 * Hits the real service with three searches (songs, music videos, regular videos) and
 * prints what each finds. Runs only with MYOON_NETWORK_TESTS=1 and MYOON_SEARCH_QUERY set.
 */
class SearchScopeLiveTest {
    @Test
    fun compareScopes() {
        assumeTrue(System.getenv("MYOON_NETWORK_TESTS") == "1")
        val query = System.getenv("MYOON_SEARCH_QUERY") ?: return
        val provider = YouTubeMusicProvider()
        val songs = provider.fetch(query, YoutubeSearchQueryHandlerFactory.MUSIC_SONGS) { TrackKind.Song }
        val videos = provider.fetch(query, YoutubeSearchQueryHandlerFactory.MUSIC_VIDEOS) { TrackKind.MusicVideo }
        val uploads = provider.fetch(query, YoutubeSearchQueryHandlerFactory.VIDEOS) { TrackKind.MusicVideo }
        fun show(name: String, list: List<Track>) {
            println("== $name (${list.size})")
            list.take(12).forEach { println("  ${it.id} | ${it.title} | ${it.artist} | ${it.durationMs?.div(1000)}s") }
        }
        show("songs", songs)
        show("music videos", videos)
        show("youtube videos", uploads)
        show("semua (merged)", SearchMerge.merge(songs, uploads, query))
    }
}
