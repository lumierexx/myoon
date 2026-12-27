// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray

/**
 * The versions that [repository] ("owner/name") has out on GitHub, trial ones included. GitHub sees an internet
 * address asking for a public list; which version is installed is not sent.
 */
class GitHubReleases(private val client: OkHttpClient, repository: String, api: HttpUrl = "https://api.github.com/".toHttpUrl()) {
    private val request = Request.Builder()
        .url(api.newBuilder().addPathSegment("repos").addPathSegments(repository).addPathSegment("releases").addQueryParameter("per_page", "5").build())
        // GitHub answers nobody without a name.
        .header("User-Agent", "Myoon")
        .header("Accept", "application/vnd.github+json")
        .build()

    /** Their tags, such as "v1.1.0-beta". Whatever else the answer says is not read. */
    suspend fun tags(): List<String> = client.answer(request, MAX_BYTES) { body ->
        val list = JSONArray(body)
        (0 until list.length()).mapNotNull(list::optJSONObject).filterNot { it.optBoolean("draft") }.map { it.optString("tag_name") }
    }.orEmpty()

    private companion object {
        /** One release takes about 7 KB. */
        const val MAX_BYTES = 512L * 1024
    }
}
