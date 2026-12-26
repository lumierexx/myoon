// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.provider.youtube

import java.io.IOException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException

/**
 * NewPipe Extractor's HTTP transport. Anonymous: it sends no cookies of its
 * own, and never any account cookie (search and streams work without login).
 */
internal class OkHttpDownloader(
    private val client: OkHttpClient,
    private val clock: () -> Long = System::currentTimeMillis,
) : Downloader() {

    private val skipNext = ThreadLocal<Boolean>()

    private class Refusal(val host: String, val at: Long, val captcha: Boolean)

    @Volatile private var refusal: Refusal? = null

    /** Whether YouTube's last answer was a refusal. */
    val refused: Boolean get() = refusal != null

    fun forgetRefusal() {
        refusal = null
    }

    private fun refuse(captcha: Boolean, url: String): Nothing =
        // YouTube wants a captcha: report it, never solve it.
        if (captcha) throw ReCaptchaException("YouTube asked for a captcha", url) else throw RefusedException()

    /**
     * Runs [block] without the watch page's "next" request (related videos and comments,
     * about 480 KB). The extractor always asks for it, but streams, length, uploader and
     * category come from the player response. Covers requests made on this thread only.
     */
    fun <T> withoutNext(block: () -> T): T {
        skipNext.set(true)
        try {
            return block()
        } finally {
            skipNext.remove()
        }
    }

    override fun execute(request: Request): Response {
        if (skipNext.get() == true && NEXT_PATH in request.url()) {
            return Response(200, "OK", mapOf("Content-Type" to listOf("application/json")), EMPTY_NEXT, request.url())
        }
        // After a refusal the extractor goes on with other pages there, and so do searches side by side: not sent.
        val host = request.url().toHttpUrlOrNull()?.host.orEmpty()
        refusal?.let { if (it.host == host && clock() - it.at in 0 until QUIET_MS) refuse(it.captcha, request.url()) }
        val body = request.dataToSend()?.toRequestBody()
        val builder = okhttp3.Request.Builder()
            .url(request.url())
            .method(request.httpMethod(), body)
            .header("User-Agent", USER_AGENT)
        request.headers().forEach { (name, values) ->
            builder.removeHeader(name)
            values.forEach { builder.addHeader(name, it) }
        }

        client.newCall(builder.build()).execute().use { response ->
            val captcha = response.code == 429 || response.request.url.encodedPath.startsWith("/sorry")
            refusal = if (captcha || response.code == 403) Refusal(host, clock(), captcha) else null
            refusal?.let { refuse(it.captcha, request.url()) }
            if (response.body.source().request(MAX_BYTES + 1)) throw IOException("Answer too large")
            val text = response.body.string()
            return Response(
                response.code,
                response.message,
                response.headers.toMultimap(),
                text,
                response.request.url.toString(),
            )
        }
    }

    internal companion object {
        /** An answer is held in memory. The largest real one, the player script, has 3 MB. */
        const val MAX_BYTES = 16L * 1024 * 1024

        /** Nothing is sent to a host for this long after it refused. */
        const val QUIET_MS = 2_000L
        private const val NEXT_PATH = "/youtubei/v1/next?"
        // The extractor rejects JSON answers shorter than 50 characters.
        private const val EMPTY_NEXT = """{"responseContext":{},"contents":{},"skipped":"related videos and comments"}"""

        // Generic desktop browser UA, as expected by YouTube's web endpoints.
        const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"
    }
}

