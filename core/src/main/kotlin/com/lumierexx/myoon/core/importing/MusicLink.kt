// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.importing

import com.lumierexx.myoon.core.model.TrackId

/** What a YouTube Music (or YouTube) link opened with or shared to Myōon points at. */
sealed interface MusicLink {
    data class Song(val id: TrackId) : MusicLink
    data class Collection(val listId: String) : MusicLink {
        val isAlbum: Boolean get() = listId.startsWith("OLAK5uy_")
    }

    companion object {
        private val URL = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
        /** Punctuation of the sentence around a link. */
        private val AFTER_LINK = ".,;:!?)]}>\"'”’…".toCharArray()
        private val VIDEO_ID = Regex("^[A-Za-z0-9_-]{11}$")
        private val HOSTS = setOf("music.youtube.com", "www.youtube.com", "youtube.com", "m.youtube.com")

        /** The first link in [text] (shared text often has the title around it); null when it opens nothing here. */
        fun parse(text: String): MusicLink? = URL.findAll(text).firstNotNullOfOrNull { read(it.value.trimEnd(*AFTER_LINK)) }

        private fun read(url: String): MusicLink? {
            val rest = url.substringAfter("://").substringBefore('#')
            val host = rest.substringBefore('?').substringBefore('/').lowercase()
            val path = rest.substringBefore('?').substringAfter('/', "").trim('/')
            val video = when {
                host == "youtu.be" -> path
                host !in HOSTS -> return null
                path == "watch" -> rest.substringAfter('?', "").split('&').firstOrNull { it.startsWith("v=") }?.removePrefix("v=")
                path == "playlist" -> return (PlaylistLink.parse(url) as? LinkResult.Ok)?.let { Collection(it.listId) }
                else -> null
            }
            return video?.takeIf(VIDEO_ID::matches)?.let { Song(TrackId(it)) }
        }
    }
}
