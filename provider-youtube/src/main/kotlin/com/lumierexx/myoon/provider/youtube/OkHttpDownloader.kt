// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.provider.youtube

import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.asContextElement
import okhttp3.Call
import okhttp3.ConnectionPool
import okhttp3.EventListener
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
    patienceMs: Long = PATIENCE_MS,
) : Downloader() {

    /** For the first try: on a kept connection if there is one, and not for long when nothing comes back. */
    private val first = client.newBuilder()
        .readTimeout(patienceMs, TimeUnit.MILLISECONDS)
        .eventListener(object : EventListener() {
            override fun requestHeadersStart(call: Call) {
                call.request().tag(AtomicBoolean::class.java)?.set(true)
            }
        })
        .build()

    /** For the second try: keeps no connection, so it opens a new one. */
    private val again = client.newBuilder().connectionPool(ConnectionPool(0, 1, TimeUnit.MILLISECONDS)).build()

    private val skipNext = ThreadLocal<Boolean>()

    /** During one question: the hosts that refused, and whether they want a captcha. */
    private val refusedBy = ThreadLocal<MutableMap<String, Boolean>>()

    /** When YouTube last answered, if that was a refusal. */
    @Volatile private var refusedAt: Long? = null

    /** Whether YouTube's last answer was a refusal, no longer ago than [REFUSED_MS]. */
    val refused: Boolean get() = refusedAt?.let { clock() - it in 0 until REFUSED_MS } ?: false

    fun forgetRefusal() {
        refusedAt = null
    }

    /**
     * What is asked in this context, on any thread, belongs to one question. The extractor goes on with other
     * pages of a host that refused, and so do searches side by side: those are not sent. The next question is.
     */
    fun oneQuestion(): CoroutineContext = refusedBy.asContextElement(ConcurrentHashMap())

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
        val host = request.url().toHttpUrlOrNull()?.host.orEmpty()
        val refusals = refusedBy.get()
        refusals?.get(host)?.let { captcha -> refuse(captcha, request.url()) }
        val body = request.dataToSend()?.toRequestBody()
        val sent = AtomicBoolean()
        val builder = okhttp3.Request.Builder()
            .url(request.url())
            .tag(AtomicBoolean::class.java, sent)
            .method(request.httpMethod(), body)
            .header("User-Agent", USER_AGENT)
        request.headers().forEach { (name, values) ->
            builder.removeHeader(name)
            values.forEach { builder.addHeader(name, it) }
        }

        val call = builder.build()
        return try {
            answer(first, call, request, refusals)
        } catch (e: SocketTimeoutException) {
            // Not even connected: a second try would only wait as long again.
            if (!sent.get()) throw e
            // A router forgets a connection nobody used for a while and tells neither side. The other kept
            // ones are as old, so none of them is asked.
            client.connectionPool.evictAll()
            answer(again, call, request, refusals)
        }
    }

    private fun answer(client: OkHttpClient, call: okhttp3.Request, request: Request, refusals: MutableMap<String, Boolean>?): Response {
        val host = call.url.host
        client.newCall(call).execute().use { response ->
            val captcha = response.code == 429 || response.request.url.encodedPath.startsWith("/sorry")
            if (captcha || response.code == 403) {
                refusedAt = clock()
                refusals?.put(host, captcha)
                refuse(captcha, request.url())
            }
            refusedAt = null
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

        /** A refusal says little about what YouTube answers this long after it. */
        const val REFUSED_MS = 10 * 60_000L

        /** A song needs two answers and had both within 0.6 to 2.3 seconds when measured. */
        const val PATIENCE_MS = 5_000L
        private const val NEXT_PATH = "/youtubei/v1/next?"
        // The extractor rejects JSON answers shorter than 50 characters.
        private const val EMPTY_NEXT = """{"responseContext":{},"contents":{},"skipped":"related videos and comments"}"""

        // Generic desktop browser UA, as expected by YouTube's web endpoints.
        const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"
    }
}

