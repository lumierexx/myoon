// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.provider.youtube

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketAddress
import java.net.SocketTimeoutException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import javax.net.SocketFactory
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.downloader.Request

/**
 * A router forgets a connection nobody has used for a while and tells neither side. What is asked on it
 * is never answered, while a new connection works at once.
 */
class SilentConnectionTest {
    private val server = Http2Server()
    private val clients = mutableListOf<OkHttpClient>()

    @After
    fun stop() {
        clients.forEach { it.connectionPool.evictAll() }
        server.close()
    }

    private fun client(change: OkHttpClient.Builder.() -> Unit = {}): OkHttpClient =
        YouTubeMusicProvider.defaultClient().newBuilder().protocols(listOf(Protocol.H2_PRIOR_KNOWLEDGE)).apply(change).build().also { clients += it }

    private fun OkHttpDownloader.ask(): String =
        execute(Request.newBuilder().get("http://127.0.0.1:${server.port}/").build()).responseBody()

    @Test
    fun aQuestionIsNotLeftOnAConnectionThatWentSilent() {
        val downloader = OkHttpDownloader(client(), patienceMs = 500)
        assertEquals("answer", downloader.ask())
        assertEquals("answer", downloader.ask())
        assertEquals("a working connection is used again", 1, server.connections.get())

        server.forgetConnections()
        val t = System.nanoTime()
        assertEquals("answer", downloader.ask())
        val ms = (System.nanoTime() - t) / 1_000_000
        assertTrue("answered after $ms ms", ms < 5_000)
        assertEquals(2, server.connections.get())
    }

    /** Then the next question needs no new connection either. */
    @Test
    fun aConnectionThatSaysItIsThereIsNotForgotten() {
        server.forgetsAfterMs = 1_000
        val downloader = OkHttpDownloader(client { signOfLife(everyMs = 200) }, patienceMs = 500)
        assertEquals("answer", downloader.ask())
        Thread.sleep(2_500)
        assertEquals("answer", downloader.ask())
        assertEquals(1, server.connections.get())
    }

    /** In the background Android puts Myōon to sleep, and its signs of life with it. */
    @Test
    fun comingBackAfterAWhileStartsWithNewConnections() {
        val opened = AtomicInteger()
        val http = client {
            addInterceptor { chain ->
                if (chain.request().url.encodedPath != "/generate_204") return@addInterceptor chain.proceed(chain.request())
                opened.incrementAndGet()
                Response.Builder().request(chain.request()).protocol(Protocol.HTTP_2).code(204).message("").build()
            }
        }
        var now = 1_000_000L
        val provider = YouTubeMusicProvider(http, clock = { now })
        fun comeBackAfter(ms: Long) = runBlocking {
            now += ms
            provider.warmUp()
        }

        comeBackAfter(0)
        assertEquals(2, opened.get())
        assertEquals("answer", OkHttpDownloader(http).ask())
        comeBackAfter(30_000)
        assertEquals("still good", 1, http.connectionPool.connectionCount())
        assertEquals(2, opened.get())
        comeBackAfter(30_000)
        assertEquals("maybe forgotten", 0, http.connectionPool.connectionCount())
        assertEquals(4, opened.get())
    }

    /** Without internet a second try would only wait as long again. */
    @Test
    fun whoeverCannotBeReachedIsAskedOnce() {
        val tries = AtomicInteger()
        val nobody = object : SocketFactory() {
            override fun createSocket() = object : Socket() {
                override fun connect(endpoint: SocketAddress?, timeout: Int) {
                    tries.incrementAndGet()
                    throw SocketTimeoutException("connect timed out")
                }
            }

            override fun createSocket(host: String?, port: Int) = createSocket()
            override fun createSocket(host: String?, port: Int, from: InetAddress?, fromPort: Int) = createSocket()
            override fun createSocket(host: InetAddress?, port: Int) = createSocket()
            override fun createSocket(host: InetAddress?, port: Int, from: InetAddress?, fromPort: Int) = createSocket()
        }
        assertThrows(SocketTimeoutException::class.java) { OkHttpDownloader(client { socketFactory(nobody) }).ask() }
        assertEquals(1, tries.get())
    }
}

/** Just enough HTTP/2 to answer every question with "answer", until its connections are forgotten. */
private class Http2Server : AutoCloseable {
    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val open = CopyOnWriteArrayList<Connection>()
    val port: Int get() = socket.localPort

    /** Like a router: how long a connection may stay without a word. */
    @Volatile var forgetsAfterMs = Long.MAX_VALUE
    val connections = AtomicInteger()

    init {
        thread(isDaemon = true) {
            try {
                while (true) Connection(socket.accept()) { forgetsAfterMs }.also { open += it; connections.incrementAndGet() }.start()
            } catch (_: IOException) {
            }
        }
    }

    /** From now on nothing said on the connections of so far is heard, and nobody is told. */
    fun forgetConnections() = open.forEach { it.forgotten = true }

    override fun close() {
        socket.close()
        open.forEach { it.socket.close() }
    }

    private class Connection(val socket: Socket, private val forgetsAfterMs: () -> Long) {
        @Volatile var forgotten = false
        private var heardAt = System.nanoTime()
        private val input = DataInputStream(socket.getInputStream().buffered())
        private val output = DataOutputStream(socket.getOutputStream().buffered())

        fun start() = thread(isDaemon = true) {
            try {
                input.skipFully(PREFACE)
                frame(SETTINGS, 0, 0)
                while (true) {
                    val length = input.readUnsignedByte() shl 16 or input.readUnsignedShort()
                    val type = input.readUnsignedByte()
                    val flags = input.readUnsignedByte()
                    val stream = input.readInt()
                    val body = ByteArray(length).also(input::readFully)
                    if ((System.nanoTime() - heardAt) / 1_000_000 > forgetsAfterMs()) forgotten = true
                    if (forgotten) continue
                    heardAt = System.nanoTime()
                    when {
                        type == HEADERS -> {
                            // ":status: 200" is number 8 of HPACK's own table.
                            frame(HEADERS, END_HEADERS, stream, byteArrayOf(0x88.toByte()))
                            frame(DATA, END_STREAM, stream, "answer".toByteArray())
                        }
                        type == PING && flags and ACK == 0 -> frame(PING, ACK, 0, body)
                        type == SETTINGS && flags and ACK == 0 -> frame(SETTINGS, ACK, 0)
                    }
                }
            } catch (_: EOFException) {
            } catch (_: IOException) {
            }
        }

        private fun DataInputStream.skipFully(count: Int) = readFully(ByteArray(count))

        private fun frame(type: Int, flags: Int, stream: Int, body: ByteArray = ByteArray(0)) {
            output.writeByte(body.size shr 16)
            output.writeShort(body.size and 0xffff)
            output.writeByte(type)
            output.writeByte(flags)
            output.writeInt(stream)
            output.write(body)
            output.flush()
        }
    }

    private companion object {
        /** "PRI * HTTP/2.0 …" */
        const val PREFACE = 24
        const val DATA = 0
        const val HEADERS = 1
        const val SETTINGS = 4
        const val PING = 6
        const val ACK = 1
        const val END_STREAM = 1
        const val END_HEADERS = 4
    }
}
