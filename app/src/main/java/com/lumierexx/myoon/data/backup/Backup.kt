// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data.backup

import android.util.JsonReader
import android.util.JsonToken
import com.lumierexx.myoon.data.db.Limits
import java.io.IOException
import java.io.InputStream
import org.json.JSONArray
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

/** "Jangan sarankan lagi": a song when it has an ID, otherwise all songs of [artist]. */
data class BackupNotSuggested(val trackId: String?, val title: String?, val artist: String, val addedAt: Long)

/** Likes, playlists, history and what is not to be suggested: what "Cadangkan data" writes and "Pulihkan data" merges. */
data class BackupData(
    val exportedAt: Long,
    val tracks: List<BackupTrack>,
    val liked: List<BackupLiked>,
    val playlists: List<BackupPlaylist>,
    val history: List<BackupPlay>,
    /** Not in files of older versions, which skip it when they read one. */
    val notSuggested: List<BackupNotSuggested> = emptyList(),
)

/** The file is not a Myōon backup, or it is damaged. Nothing has been changed. */
class BackupFormatException(message: String) : Exception(message)

/**
 * The backup file: JSON with a format tag and version. Reading checks the whole
 * file before anything is written: every field, every song a like, playlist or
 * play points to, the limits below, and [Limits] for what it holds: longer
 * texts are cut, since one oversized row makes its whole list unreadable.
 */
object BackupCodec {
    const val FORMAT = "myoon-backup"
    const val VERSION = 1
    /** Room for some 60,000 songs. */
    private const val MAX_BYTES = 20L * 1024 * 1024
    /** One text or number of the file. */
    private const val MAX_VALUE = 4L * 1024 * 1024
    private const val MAX_ITEMS = 100_000
    private const val MAX_PLAYLISTS = 5_000
    /** Songs in all playlists together. */
    private const val MAX_PLAYLIST_SONGS = 300_000
    private const val MAX_DEPTH = 16
    private val ID = Regex("[A-Za-z0-9:_-]{1,64}")
    private val COVER_HOSTS = listOf("ytimg.com", "ggpht.com", "googleusercontent.com")

    /**
     * Covers come from the catalog's image servers or the phone's own music. Anything else in a
     * file (it may come from someone else) is dropped, so opening a list never contacts it.
     */
    internal fun safeCover(url: String?): String? {
        if (url == null || url.length > Limits.URL) return null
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
        put("notSuggested", JSONArray(data.notSuggested.map { n ->
            JSONObject().apply {
                n.trackId?.let { put("trackId", it) }
                n.title?.let { put("title", it) }
                put("artist", n.artist)
                put("addedAt", n.addedAt)
            }
        }))
    }.toString()

    fun decode(text: String): BackupData = decode(text.byteInputStream())

    /**
     * Reads piece by piece and stops at the first thing that is too much, so a file made to be huge or
     * endlessly nested never fills the memory. A [BackupFormatException] never quotes the file.
     */
    fun decode(file: InputStream): BackupData {
        val source = Source(file)
        try {
            return Reading(source).backup()
        } catch (e: IOException) {
            // The storage failed, or the text is no JSON.
            source.failure?.let { throw it }
            throw BackupFormatException("damaged")
        } catch (e: RuntimeException) {
            throw BackupFormatException("damaged")
        } catch (e: OutOfMemoryError) {
            throw BackupFormatException("too large")
        }
    }

    /** Counts what is read of the file, and of one value since the last [next]. */
    private class Source(private val file: InputStream) : InputStream() {
        private var total = 0L
        private var value = 0L
        var failure: IOException? = null
            private set

        fun next() {
            value = 0
        }

        override fun read(): Int = ByteArray(1).let { if (read(it, 0, 1) < 0) -1 else it[0].toInt() and 0xff }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            val n = try {
                file.read(buffer, offset, length)
            } catch (e: IOException) {
                failure = e
                throw e
            }
            if (n > 0) {
                total += n
                value += n
                if (total > MAX_BYTES || value > MAX_VALUE) throw BackupFormatException("too large")
            }
            return n
        }
    }

    private class Reading(private val source: Source) {
        private val json = JsonReader(source.reader())
        private var playlistSongs = 0

        fun backup(): BackupData {
            var format: String? = null
            var version = 0
            var exportedAt = 0L
            var tracks: List<BackupTrack>? = null
            var liked: List<BackupLiked>? = null
            var playlists: List<BackupPlaylist>? = null
            var history: List<BackupPlay>? = null
            var notSuggested: List<BackupNotSuggested> = emptyList()
            fields { key ->
                when (key) {
                    "format" -> format = json.nextString()
                    "version" -> version = json.nextInt()
                    "exportedAt" -> exportedAt = json.nextLong()
                    "tracks" -> tracks = items(MAX_ITEMS) { track() }
                    "liked" -> liked = items(MAX_ITEMS) { like() }
                    "playlists" -> playlists = items(MAX_PLAYLISTS) { playlist() }
                    "history" -> history = items(MAX_ITEMS) { play() }
                    "notSuggested" -> notSuggested = items(MAX_ITEMS) { notSuggested() }
                    else -> skip()
                }
            }
            if (format != FORMAT) throw BackupFormatException("not a Myōon backup")
            if (version !in 1..VERSION) throw BackupFormatException("unsupported version")
            val data = BackupData(exportedAt, tracks!!, liked!!, playlists!!, history!!, notSuggested)
            val known = data.tracks.mapTo(HashSet()) { it.id }
            require(known.size == data.tracks.size)
            require(data.liked.all { it.trackId in known } && data.history.all { it.trackId in known })
            require(data.playlists.all { known.containsAll(it.trackIds) })
            return data
        }

        private fun track(): BackupTrack {
            var id = ""
            var title: String? = null
            var artist: String? = null
            var album: String? = null
            var durationMs: Long? = null
            var artworkUrl: String? = null
            fields { key ->
                when (key) {
                    "id" -> id = json.nextString()
                    "title" -> title = json.nextString().take(Limits.TEXT)
                    "artist" -> artist = json.nextString().take(Limits.TEXT)
                    "album" -> album = optional { nextString() }?.take(Limits.TEXT)
                    // An impossible length is an unknown one.
                    "durationMs" -> durationMs = optional { nextLong() }?.takeIf { it in 1..Limits.DURATION_MS }
                    "artworkUrl" -> artworkUrl = safeCover(optional { nextString() })
                    else -> skip()
                }
            }
            require(ID.matches(id))
            return BackupTrack(id, title!!, artist!!, album, durationMs, artworkUrl)
        }

        private fun like(): BackupLiked {
            var id: String? = null
            var at: Long? = null
            fields { key ->
                when (key) {
                    "trackId" -> id = json.nextString()
                    "likedAt" -> at = json.nextLong()
                    else -> skip()
                }
            }
            return BackupLiked(id!!, at!!)
        }

        private fun playlist(): BackupPlaylist {
            var name = ""
            var createdAt: Long? = null
            var playedAt: Long? = null
            var songs: Set<String>? = null
            fields { key ->
                when (key) {
                    "name" -> name = Limits.playlistName(json.nextString()).ifEmpty { "Playlist" }
                    "createdAt" -> createdAt = json.nextLong()
                    "playedAt" -> playedAt = optional { nextLong() }
                    "tracks" -> songs = items(MAX_PLAYLIST_SONGS - playlistSongs) { json.nextString() }.also { playlistSongs += it.size }.toSet()
                    else -> skip()
                }
            }
            require(name.isNotEmpty())
            return BackupPlaylist(name, createdAt!!, playedAt, songs!!.toList())
        }

        private fun play(): BackupPlay {
            var id: String? = null
            var at: Long? = null
            var count = 0
            fields { key ->
                when (key) {
                    "trackId" -> id = json.nextString()
                    "playedAt" -> at = json.nextLong()
                    "playCount" -> count = json.nextLong().coerceIn(0, Limits.PLAYS.toLong()).toInt()
                    else -> skip()
                }
            }
            require(count >= 1)
            return BackupPlay(id!!, at!!, count)
        }

        private fun notSuggested(): BackupNotSuggested {
            var id: String? = null
            var title: String? = null
            var artist: String? = null
            var at: Long? = null
            fields { key ->
                when (key) {
                    "trackId" -> id = json.nextString()
                    "title" -> title = json.nextString().take(Limits.TEXT)
                    "artist" -> artist = json.nextString().take(Limits.TEXT)
                    "addedAt" -> at = json.nextLong()
                    else -> skip()
                }
            }
            val song = id
            require(if (song == null) artist!!.isNotBlank() else ID.matches(song) && title != null)
            return BackupNotSuggested(song, title, artist!!, at!!)
        }

        private inline fun fields(read: (String) -> Unit) {
            json.beginObject()
            while (json.hasNext()) {
                source.next()
                read(json.nextName())
            }
            json.endObject()
        }

        private inline fun <T> items(max: Int, read: () -> T): List<T> {
            val out = ArrayList<T>()
            json.beginArray()
            while (json.hasNext()) {
                if (out.size == max) throw BackupFormatException("too many entries")
                source.next()
                out += read()
            }
            json.endArray()
            return out
        }

        private inline fun <T> optional(read: JsonReader.() -> T): T? =
            if (json.peek() == JsonToken.NULL) json.nextNull().let { null } else json.read()

        /** A field of a later version or of another kind of file. The reader remembers each open level, so only a few are allowed. */
        private fun skip(depth: Int = 0) {
            if (depth > MAX_DEPTH) throw BackupFormatException("nested too deeply")
            when (json.peek()) {
                JsonToken.BEGIN_OBJECT -> fields { skip(depth + 1) }
                JsonToken.BEGIN_ARRAY -> {
                    json.beginArray()
                    while (json.hasNext()) {
                        source.next()
                        skip(depth + 1)
                    }
                    json.endArray()
                }
                else -> json.skipValue()
            }
        }
    }
}
