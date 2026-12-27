// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data.lyrics

import com.lumierexx.myoon.core.lyrics.LyricsCandidate
import com.lumierexx.myoon.data.answer
import com.lumierexx.myoon.data.db.Limits
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/**
 * LRCLIB (lrclib.net): free lyrics without an account or key. Only song names and
 * length are sent, with a plain app user agent; nothing about the listener.
 */
class LrclibSource(
    private val client: OkHttpClient,
    private val userAgent: String,
    private val base: HttpUrl = "https://lrclib.net/api/".toHttpUrl(),
) : LyricsSource {

    override suspend fun get(title: String, artist: String, durationSec: Long?): LyricsCandidate? {
        val url = base.newBuilder().addPathSegment("get")
            .addQueryParameter("track_name", title)
            .addQueryParameter("artist_name", artist)
            .apply { durationSec?.let { addQueryParameter("duration", it.toString()) } }
            .build()
        return fetch(url) { parseRecord(JSONObject(it)) }
    }

    override suspend fun search(title: String, artist: String): List<LyricsCandidate> {
        val url = base.newBuilder().addPathSegment("search")
            .addQueryParameter("track_name", title)
            .apply { if (artist.isNotBlank()) addQueryParameter("artist_name", artist) }
            .build()
        return fetch(url, ::parseList).orEmpty()
    }

    private suspend fun <T> fetch(url: HttpUrl, read: (String) -> T): T? =
        client.answer(Request.Builder().url(url).header("User-Agent", userAgent).build(), MAX_BYTES, read)

    companion object {
        /** Real answers reach 2 MB: 20 records, each with its lyrics in three forms. */
        private const val MAX_BYTES = 8L * 1024 * 1024

        /** Anyone can add lyrics there. Real ones reach 10,000 characters; what is much longer is something else. */
        private const val MAX_LYRICS = 100_000

        fun parseRecord(o: JSONObject) = LyricsCandidate(
            title = o.optString("trackName").take(Limits.TEXT),
            artist = o.optString("artistName").take(Limits.TEXT),
            durationSec = o.optDouble("duration").takeUnless { it.isNaN() },
            instrumental = o.optBoolean("instrumental", false),
            plain = o.optStringOrNull("plainLyrics"),
            synced = o.optStringOrNull("syncedLyrics"),
            words = if (o.optBoolean("hasWordSync", false)) o.optStringOrNull("lyricsfile") else null,
        )

        fun parseList(body: String): List<LyricsCandidate> {
            val a = JSONArray(body)
            return (0 until a.length()).map { parseRecord(a.getJSONObject(it)) }
        }

        private fun JSONObject.optStringOrNull(key: String): String? =
            if (isNull(key)) null else optString(key).takeIf { it.length in 1..MAX_LYRICS }
    }
}
