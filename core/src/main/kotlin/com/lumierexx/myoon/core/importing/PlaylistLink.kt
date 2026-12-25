// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.importing

import com.lumierexx.myoon.core.model.Track

/** A playlist read from a link: its name, the songs that can be played, and how many were left out. */
data class RemotePlaylist(
    val name: String,
    val tracks: List<Track>,
    val skipped: Int,
    /** Its maker or the album's artist; empty when unknown. */
    val owner: String = "",
    val artworkUrl: String? = null,
)

/** Why a pasted text cannot be imported before anything is fetched. */
enum class LinkProblem {
    /** Not a playlist link at all. */
    NotAPlaylist,

    /** The account's own lists (liked songs, watch later): they need login. */
    NeedsLogin,

    /** Automatic mixes change every time; not a playlist to keep. */
    Mix,
}

sealed interface LinkResult {
    data class Ok(val listId: String) : LinkResult
    data class Rejected(val problem: LinkProblem) : LinkResult
}

/**
 * Reads a YouTube Music or YouTube playlist link (or a bare list ID) and returns
 * the list ID. Public and unlisted playlists work without login; private ones
 * fail later at fetching, which the caller reports.
 */
object PlaylistLink {
    private val ID = Regex("""^[A-Za-z0-9_-]{10,80}$""")
    private val HOSTS = setOf("music.youtube.com", "www.youtube.com", "youtube.com", "m.youtube.com", "youtu.be", "www.youtu.be")
    private val ACCOUNT_LISTS = setOf("LL", "WL", "LM")

    fun parse(text: String): LinkResult {
        val raw = text.trim()
        if (raw.isEmpty()) return LinkResult.Rejected(LinkProblem.NotAPlaylist)
        val id = if (raw.contains("/") || raw.contains("?") || raw.contains(".")) listParam(raw) else raw
        if (id == null) return LinkResult.Rejected(LinkProblem.NotAPlaylist)
        val clean = id.removePrefix("VL").takeIf { id.startsWith("VLPL") || id.startsWith("VLOLAK") } ?: id
        return when {
            clean in ACCOUNT_LISTS -> LinkResult.Rejected(LinkProblem.NeedsLogin)
            clean.startsWith("RD") -> LinkResult.Rejected(LinkProblem.Mix)
            ID.matches(clean) -> LinkResult.Ok(clean)
            else -> LinkResult.Rejected(LinkProblem.NotAPlaylist)
        }
    }

    /** The `list` parameter of a link on a YouTube host, or null. */
    private fun listParam(link: String): String? {
        val withScheme = if (link.startsWith("http://") || link.startsWith("https://")) link else "https://$link"
        val afterScheme = withScheme.substringAfter("://")
        val host = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#').lowercase()
        if (host !in HOSTS) return null
        val query = afterScheme.substringAfter('?', "").substringBefore('#')
        return query.split('&')
            .map { it.substringBefore('=') to it.substringAfter('=', "") }
            .firstOrNull { it.first == "list" }
            ?.second
            // A broken escape ("%zz") is no list ID.
            ?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrNull() }
            ?.takeIf { it.isNotEmpty() }
    }
}
