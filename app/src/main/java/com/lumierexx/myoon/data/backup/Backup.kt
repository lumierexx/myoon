// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data.backup

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** A song as stored in a backup: enough to show and play it again. */
data class BackupTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String?,
    val durationMs: Long?,
    val artworkUrl: String?,
)

data class BackupLiked(val trackId: String, val likedAt: Long)

data class BackupPlaylist(val name: String, val createdAt: Long, val playedAt: Long?, val trackIds: List<String>)

data class BackupPlay(val trackId: String, val playedAt: Long, val playCount: Int)

/** Likes, playlists and history: what "Cadangkan data" writes and "Pulihkan data" merges. */
data class BackupData(
    val exportedAt: Long,
    val tracks: List<BackupTrack>,
    val liked: List<BackupLiked>,
    val playlists: List<BackupPlaylist>,
    val history: List<BackupPlay>,
)

/** The file is not a Myōon backup, or it is damaged. Nothing has been changed. */
class BackupFormatException(message: String) : Exception(message)

/**
 * The backup file: JSON with a format tag and version. Reading checks the whole
 * file before anything is written: every field, every song a like, playlist or
 * play points to, and the limits below.
 */
object BackupCodec {
    const val FORMAT = "myoon-backup"
    const val VERSION = 1
    const val MAX_BYTES = 20L * 1024 * 1024
    private const val MAX_ITEMS = 100_000
    /** Longer texts are cut: one oversized row would make its whole list unreadable. */
    private const val MAX_TEXT = 500
    private val ID = Regex("[A-Za-z0-9:_-]{1,64}")
    private val COVER_HOSTS = listOf("ytimg.com", "ggpht.com", "googleusercontent.com")

    /**
     * Covers come from the catalog's image servers or the phone's own music. Anything else in a
     * file (it may come from someone else) is dropped, so opening a list never contacts it.
     */
    internal fun safeCover(url: String?): String? {
        if (url == null || url.length > 2_000) return null
        val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return null
        val host = uri.host?.lowercase() ?: return null
        val ok = when (uri.scheme) {
            "https" -> COVER_HOSTS.any { host == it || host.endsWith(".$it") }
            "content" -> host == "media"
            else -> false
        }
        return url.takeIf { ok }
    }

    fun encode(data: BackupData): String = JSONObject().apply {
        put("format", FORMAT)
        put("version", VERSION)
        put("exportedAt", data.exportedAt)
        put("tracks", JSONArray(data.tracks.map { t ->
            JSONObject().apply {
                put("id", t.id)
                put("title", t.title)
                put("artist", t.artist)
                t.album?.let { put("album", it) }
                t.durationMs?.let { put("durationMs", it) }
                t.artworkUrl?.let { put("artworkUrl", it) }
            }
        }))
        put("liked", JSONArray(data.liked.map { JSONObject().put("trackId", it.trackId).put("likedAt", it.likedAt) }))
        put("playlists", JSONArray(data.playlists.map { p ->
            JSONObject().apply {
                put("name", p.name)
                put("createdAt", p.createdAt)
                p.playedAt?.let { put("playedAt", it) }
                put("tracks", JSONArray(p.trackIds))
            }
        }))
        put("history", JSONArray(data.history.map {
            JSONObject().put("trackId", it.trackId).put("playedAt", it.playedAt).put("playCount", it.playCount)
        }))
    }.toString()

    fun decode(text: String): BackupData {
        val root = try {
            JSONObject(text)
        } catch (e: JSONException) {
            throw BackupFormatException("not JSON")
        }
        if (root.optString("format") != FORMAT) throw BackupFormatException("not a Myōon backup")
        val version = root.optInt("version", -1)
        if (version !in 1..VERSION) throw BackupFormatException("unsupported version $version")
        try {
            val tracks = root.list("tracks") { o ->
                BackupTrack(
                    id = o.text("id").also { require(ID.matches(it)) { "bad song id" } },
                    title = o.text("title").take(MAX_TEXT),
                    artist = o.getString("artist").take(MAX_TEXT),
                    album = o.optText("album")?.take(MAX_TEXT),
                    durationMs = if (o.has("durationMs")) o.getLong("durationMs").also { require(it >= 0) } else null,
                    artworkUrl = safeCover(o.optText("artworkUrl")),
                )
            }
            val known = tracks.mapTo(HashSet()) { it.id }
            require(known.size == tracks.size) { "duplicate songs" }
            fun ref(id: String): String {
                require(id in known) { "unknown song" }
                return id
            }
            val liked = root.list("liked") { o -> BackupLiked(ref(o.text("trackId")), o.getLong("likedAt")) }
            val playlists = root.list("playlists") { o ->
                val ids = o.getJSONArray("tracks")
                BackupPlaylist(
                    name = o.text("name").trim().also { require(it.isNotEmpty() && it.length <= 200) },
                    createdAt = o.getLong("createdAt"),
                    playedAt = if (o.has("playedAt") && !o.isNull("playedAt")) o.getLong("playedAt") else null,
                    trackIds = (0 until ids.length()).map { ref(ids.getString(it)) }.distinct(),
                )
            }
            val history = root.list("history") { o ->
                BackupPlay(ref(o.text("trackId")), o.getLong("playedAt"), o.getInt("playCount").also { require(it >= 1) })
            }
            return BackupData(root.optLong("exportedAt", 0), tracks, liked, playlists, history)
        } catch (e: JSONException) {
            throw BackupFormatException("damaged: ${e.message}")
        } catch (e: IllegalArgumentException) {
            throw BackupFormatException("damaged: ${e.message}")
        }
    }

    private fun <T> JSONObject.list(key: String, item: (JSONObject) -> T): List<T> {
        val a = getJSONArray(key)
        require(a.length() <= MAX_ITEMS) { "too many $key" }
        return (0 until a.length()).map { item(a.getJSONObject(it)) }
    }

    private fun JSONObject.text(key: String): String = getString(key).also { require(it.isNotBlank()) { "empty $key" } }

    private fun JSONObject.optText(key: String): String? = if (has(key) && !isNull(key)) getString(key) else null
}
