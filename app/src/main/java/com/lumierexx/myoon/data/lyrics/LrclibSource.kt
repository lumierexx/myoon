// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data.lyrics

import com.lumierexx.myoon.core.lyrics.LyricsCandidate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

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
        val body = fetch(url) ?: return null
        return parseRecord(JSONObject(body))
    }

    override suspend fun search(title: String, artist: String): List<LyricsCandidate> {
        val url = base.newBuilder().addPathSegment("search")
            .addQueryParameter("track_name", title)
            .addQueryParameter("artist_name", artist)
            .build()
        val body = fetch(url) ?: return emptyList()
        return parseList(body)
    }

    /** The body, null on 404; [IOException] for everything else that went wrong. */
    private suspend fun fetch(url: HttpUrl): String? = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("User-Agent", userAgent).build()
        client.newCall(request).execute().use { r ->
            when {
                r.code == 404 -> null
                !r.isSuccessful -> throw IOException("LRCLIB HTTP ${r.code}")
                else -> r.body.string()
            }
        }
    }

    companion object {
        fun parseRecord(o: JSONObject) = LyricsCandidate(
            title = o.optString("trackName"),
            artist = o.optString("artistName"),
            durationSec = o.optDouble("duration").takeUnless { it.isNaN() },
            instrumental = o.optBoolean("instrumental", false),
            plain = o.optStringOrNull("plainLyrics"),
            synced = o.optStringOrNull("syncedLyrics"),
        )

        fun parseList(body: String): List<LyricsCandidate> {
            val a = JSONArray(body)
            return (0 until a.length()).map { parseRecord(a.getJSONObject(it)) }
        }

        private fun JSONObject.optStringOrNull(key: String): String? =
            if (isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }
    }
}
