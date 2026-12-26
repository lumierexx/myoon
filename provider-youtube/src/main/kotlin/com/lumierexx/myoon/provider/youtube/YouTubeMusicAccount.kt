// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.provider.youtube

import com.grack.nanojson.JsonArray
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import com.grack.nanojson.JsonWriter
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.model.TrackKind
import com.lumierexx.myoon.core.provider.AccountCatalog
import com.lumierexx.myoon.core.provider.AccountException
import com.lumierexx.myoon.core.provider.AccountPlaylist
import com.lumierexx.myoon.core.provider.AccountProblem
import com.lumierexx.myoon.core.provider.AccountHome
import com.lumierexx.myoon.core.provider.AccountShelf
import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import kotlinx.coroutines.withContext
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper

/**
 * The signed-in YouTube Music account, through the same web API the music.youtube.com page
 * uses, with the session cookies the person created by signing in themselves.
 *
 * The cookies only ever go to `music.youtube.com`: requests are built for that host only,
 * redirects are not followed, and a network guard drops any other host carrying a cookie.
 * Nothing here logs; error messages never contain cookies.
 */
class YouTubeMusicAccount(
    client: OkHttpClient = OkHttpClient(),
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val clientVersion: () -> String = ::musicClientVersion,
    private val clock: () -> Long = System::currentTimeMillis,
) : AccountCatalog {

    private val http = client.newBuilder()
        .cookieJar(okhttp3.CookieJar.NO_COOKIES)
        .followRedirects(false)
        .followSslRedirects(false)
        .callTimeout(20, TimeUnit.SECONDS)
        .addNetworkInterceptor(HostGuard)
        .build()

    override suspend fun accountName(cookies: String): String? {
        val json = post(cookies, "account/account_menu", JsonObject())
        val header = findAll(json, "activeAccountHeaderRenderer").firstOrNull()
            ?: throw AccountException(AccountProblem.Expired, "No signed-in account")
        return text(header.getObject("accountName"))
    }

    override suspend fun accountPhoto(cookies: String): String? {
        val json = post(cookies, "account/account_menu", JsonObject())
        val header = findAll(json, "activeAccountHeaderRenderer").firstOrNull() ?: return null
        return thumbnail(header.getObject("accountPhoto"))
    }

    override suspend fun playlists(cookies: String): List<AccountPlaylist> {
        val json = browse(cookies, "FEmusic_liked_playlists")
        return parsePlaylists(json)
    }

    override suspend fun playlistTracks(cookies: String, id: String): List<Track> {
        val tracks = LinkedHashMap<String, Track>()
        var json = browse(cookies, "VL$id")
        repeat(MAX_PAGES) {
            parseTracks(json).forEach { tracks.putIfAbsent(it.id.value, it) }
            if (tracks.size >= MAX_TRACKS) return tracks.values.take(MAX_TRACKS)
            val token = continuation(json) ?: return tracks.values.toList()
            json = post(cookies, "browse", JsonObject().apply { put("continuation", token) })
        }
        return tracks.values.toList()
    }

    override suspend fun home(cookies: String): AccountHome =
        browse(cookies, "FEmusic_home").let { AccountHome(parseHome(it), parsePlaylists(it)) }

    override suspend fun setLiked(cookies: String, id: TrackId, liked: Boolean) {
        val body = JsonObject().apply { put("target", JsonObject().apply { put("videoId", id.value) }) }
        post(cookies, if (liked) "like/like" else "like/removelike", body)
    }

    private suspend fun browse(cookies: String, browseId: String): JsonObject =
        post(cookies, "browse", JsonObject().apply { put("browseId", browseId) })

    private suspend fun post(cookies: String, endpoint: String, body: JsonObject): JsonObject = withContext(io) {
        val sapisid = cookieValue(cookies, "SAPISID") ?: cookieValue(cookies, "__Secure-3PAPISID")
            ?: throw AccountException(AccountProblem.SignedOut, "No session")
        val version = runCatching { clientVersion() }.getOrElse {
            val refused = failureReason(it) in listOf(Reason.REFUSED, Reason.BOT_CHECK)
            throw AccountException(if (refused) AccountProblem.Refused else AccountProblem.Network, "Client version unavailable", it)
        }
        body.put("context", context(version))
        val request = Request.Builder()
            .url("https://$HOST/youtubei/v1/$endpoint?prettyPrint=false")
            .header("Cookie", cookies)
            .header("Authorization", sapisidHash(sapisid, clock() / 1000))
            .header("Origin", ORIGIN)
            .header("X-Origin", ORIGIN)
            .header("Referer", "$ORIGIN/")
            .header("X-Goog-AuthUser", "0")
            .header("X-YouTube-Client-Name", "67")
            .header("X-YouTube-Client-Version", version)
            .header("User-Agent", OkHttpDownloader.USER_AGENT)
            .post(JsonWriter.string(body).toRequestBody(JSON))
            .build()
        val response = try {
            http.newCall(request).await()
        } catch (e: IOException) {
            throw AccountException(AccountProblem.Network, "Request failed: ${e.javaClass.simpleName}", e)
        }
        response.use { r ->
            when (r.code) {
                in 200..299 -> Unit
                401 -> throw AccountException(AccountProblem.Expired, "HTTP 401")
                // 403 is also what a whole internet connection gets that asked for too much: the session stays.
                403, 429 -> throw AccountException(AccountProblem.Refused, "HTTP ${r.code}")
                in 300..399 -> throw AccountException(AccountProblem.Expired, "Redirected (HTTP ${r.code})")
                else -> throw AccountException(AccountProblem.Unknown, "HTTP ${r.code}")
            }
            try {
                if (r.body.source().request(OkHttpDownloader.MAX_BYTES + 1)) throw IOException("Answer too large")
                JsonParser.`object`().from(r.body.string())
            } catch (e: Throwable) {
                // Errors too: nested without end, an answer overflows the stack.
                throw AccountException(AccountProblem.Unknown, "Unreadable response", e)
            }
        }
    }

    /** Like execute(), but a cancelled caller (a closed sign-in page) stops the request. */
    private suspend fun Call.await(): okhttp3.Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = cont.resumeWithException(e)

            override fun onResponse(call: Call, response: okhttp3.Response) =
                cont.resume(response) { _, unused, _ -> unused.close() }
        })
    }

    /** Refuses any request that carries cookies or a SAPISID hash to a host other than music.youtube.com. */
    private object HostGuard : Interceptor {
        override fun intercept(chain: Interceptor.Chain): okhttp3.Response {
            val req = chain.request()
            if (req.url.host != HOST && (req.header("Cookie") != null || req.header("Authorization") != null)) {
                throw IOException("Session headers are only sent to $HOST")
            }
            return chain.proceed(req)
        }
    }

    companion object {
        const val HOST = "music.youtube.com"
        private const val ORIGIN = "https://$HOST"
        private const val MAX_PAGES = 10
        private val PLAYLIST_PARTS = listOf("musicPlaylistShelfRenderer", "musicPlaylistShelfContinuation", "appendContinuationItemsAction")
        private const val MAX_TRACKS = 1000
        private const val MAX_SHELVES = 3
        private val JSON = "application/json".toMediaType()

        private fun musicClientVersion(): String = YoutubeParsingHelper.getYoutubeMusicClientVersion()

        private fun context(version: String) = JsonObject().apply {
            put(
                "client",
                JsonObject().apply {
                    put("clientName", "WEB_REMIX")
                    put("clientVersion", version)
                    put("hl", "id")
                    put("gl", "ID")
                },
            )
            put("user", JsonObject())
        }

        /** The web page's `SAPISIDHASH <time>_<sha1(time sapisid origin)>` authorization. */
        fun sapisidHash(sapisid: String, epochSeconds: Long): String {
            val digest = MessageDigest.getInstance("SHA-1").digest("$epochSeconds $sapisid $ORIGIN".toByteArray())
            return "SAPISIDHASH ${epochSeconds}_" + digest.joinToString("") { "%02x".format(it) }
        }

        /** Value of cookie [name] in a `Cookie:` header string. */
        fun cookieValue(cookies: String, name: String): String? = cookies.split(';')
            .map { it.trim() }
            .firstOrNull { it.startsWith("$name=") }
            ?.substringAfter('=')
            ?.takeIf { it.isNotEmpty() }

        /** Whether [cookies] look like a signed-in session (what the sign-in page leaves behind). */
        fun isSession(cookies: String?): Boolean =
            cookies != null && (cookieValue(cookies, "SAPISID") ?: cookieValue(cookies, "__Secure-3PAPISID")) != null

        // ------------------------------------------------------------ parsing

        internal fun parsePlaylists(json: JsonObject): List<AccountPlaylist> =
            findAll(json, "musicTwoRowItemRenderer").mapNotNull { item ->
                val browseId = item.getObject("navigationEndpoint").getObject("browseEndpoint").getString("browseId")
                    ?: return@mapNotNull null
                if (!browseId.startsWith("VL")) return@mapNotNull null
                val id = browseId.removePrefix("VL")
                AccountPlaylist(
                    id = id,
                    name = text(item.getObject("title")) ?: return@mapNotNull null,
                    artworkUrl = thumbnail(item.getObject("thumbnailRenderer")),
                    subtitle = text(item.getObject("subtitle")),
                )
            }.distinctBy { it.id }

        internal fun parseTracks(json: JsonObject): List<Track> =
            findAll(json, "musicResponsiveListItemRenderer").mapNotNull(::listItemTrack).distinctBy { it.id }

        internal fun parseHome(json: JsonObject): List<AccountShelf> =
            findAll(json, "musicCarouselShelfRenderer").mapNotNull { shelf ->
                val title = text(shelf.getObject("header").getObject("musicCarouselShelfBasicHeaderRenderer").getObject("title"))
                    ?: return@mapNotNull null
                val tracks = shelf.getArray("contents").mapNotNull { c ->
                    val o = c as? JsonObject ?: return@mapNotNull null
                    o.getObject("musicResponsiveListItemRenderer").takeIf { it.isNotEmpty() }?.let(::listItemTrack)
                        ?: o.getObject("musicTwoRowItemRenderer").takeIf { it.isNotEmpty() }?.let(::twoRowTrack)
                }.distinctBy { it.id }
                AccountShelf(title, tracks).takeIf { tracks.size >= 3 }
            }.take(MAX_SHELVES)

        /**
         * Token of the next page of the playlist's own songs. Taken only from the song list
         * when the page has one: the suggestions below it have a token of their own.
         */
        internal fun continuation(page: JsonObject): String? {
            val json = PLAYLIST_PARTS.firstNotNullOfOrNull { findAll(page, it).firstOrNull() } ?: page
            findAll(json, "continuationCommand").firstNotNullOfOrNull { it.getString("token") }?.let { return it }
            return findAll(json, "nextContinuationData").firstNotNullOfOrNull { it.getString("continuation") }
        }

        private fun listItemTrack(item: JsonObject): Track? {
            val watch = findAll(item, "watchEndpoint").firstOrNull { it.getString("videoId") != null }
            val videoId = item.getObject("playlistItemData").getString("videoId") ?: watch?.getString("videoId") ?: return null
            val columns = item.getArray("flexColumns").mapNotNull {
                (it as? JsonObject)?.getObject("musicResponsiveListItemFlexColumnRenderer")?.getObject("text")
            }
            val title = columns.getOrNull(0)?.let(::text) ?: return null
            val artist = columns.getOrNull(1)?.let(::artistOf).orEmpty()
            val durationText = item.getArray("fixedColumns").firstNotNullOfOrNull {
                text((it as? JsonObject)?.getObject("musicResponsiveListItemFixedColumnRenderer")?.getObject("text"))
            }
            return Track(
                id = TrackId(videoId),
                title = title,
                artist = artist,
                durationMs = durationText?.let(::parseDuration),
                artworkUrl = thumbnail(item.getObject("thumbnail")),
                kind = kindOf(watch),
            )
        }

        private fun twoRowTrack(item: JsonObject): Track? {
            val watch = item.getObject("navigationEndpoint").getObject("watchEndpoint")
            val videoId = watch.getString("videoId") ?: return null
            return Track(
                id = TrackId(videoId),
                title = text(item.getObject("title")) ?: return null,
                artist = artistOf(item.getObject("subtitle")).orEmpty(),
                artworkUrl = thumbnail(item.getObject("thumbnailRenderer")),
                kind = kindOf(watch),
            )
        }

        /** Song (`ATV`) or music video (`OMV`); user uploads (`UGC`) are plain videos. */
        private fun kindOf(watch: JsonObject?): TrackKind? =
            when (watch?.getObject("watchEndpointMusicSupportedConfigs")?.getObject("watchEndpointMusicConfig")?.getString("musicVideoType")) {
                "MUSIC_VIDEO_TYPE_ATV" -> TrackKind.Song
                "MUSIC_VIDEO_TYPE_OMV" -> TrackKind.MusicVideo
                "MUSIC_VIDEO_TYPE_UGC" -> TrackKind.Video
                else -> null
            }

        /** Artist runs (links to artist pages), or the first run before " • ". */
        private fun artistOf(text: JsonObject?): String? {
            val runs = text?.getArray("runs") ?: return null
            val artists = runs.mapNotNull { r ->
                val run = r as? JsonObject ?: return@mapNotNull null
                val type = run.getObject("navigationEndpoint").getObject("browseEndpoint")
                    .getObject("browseEndpointContextSupportedConfigs").getObject("browseEndpointContextMusicConfig").getString("pageType")
                run.getString("text").takeIf { type == "MUSIC_PAGE_TYPE_ARTIST" }
            }
            if (artists.isNotEmpty()) return artists.joinToString(", ")
            return runs.firstNotNullOfOrNull { (it as? JsonObject)?.getString("text") }?.takeIf { it.isNotBlank() && it != " • " }
        }

        private fun text(o: JsonObject?): String? {
            if (o == null) return null
            o.getString("simpleText")?.let { return it }
            val runs = o.getArray("runs") ?: return null
            return runs.joinToString("") { (it as? JsonObject)?.getString("text").orEmpty() }.takeIf { it.isNotBlank() }
        }

        /** Largest image of the first `thumbnails` list. */
        private fun thumbnail(o: JsonObject?): String? =
            (findArrays(o ?: return null, "thumbnails").firstOrNull()?.lastOrNull() as? JsonObject)?.getString("url")

        /** "3:45" or "1:02:03" in ms. */
        internal fun parseDuration(text: String): Long? {
            val parts = text.trim().split(':').map { it.toLongOrNull() ?: return null }
            if (parts.isEmpty() || parts.size > 3) return null
            return parts.fold(0L) { acc, p -> acc * 60 + p } * 1000
        }

        /** Every object found under [key], depth first, in document order. */
        internal fun findAll(root: Any?, key: String): List<JsonObject> {
            val out = ArrayList<JsonObject>()
            fun walk(node: Any?) {
                when (node) {
                    is JsonObject -> node.forEach { (k, v) ->
                        if (k == key && v is JsonObject) out += v
                        walk(v)
                    }
                    is JsonArray -> node.forEach(::walk)
                }
            }
            walk(root)
            return out
        }

        private fun findArrays(root: Any?, key: String): List<JsonArray> {
            val out = ArrayList<JsonArray>()
            fun walk(node: Any?) {
                when (node) {
                    is JsonObject -> node.forEach { (k, v) ->
                        if (k == key && v is JsonArray) out += v
                        walk(v)
                    }
                    is JsonArray -> node.forEach(::walk)
                }
            }
            walk(root)
            return out
        }
    }
}
