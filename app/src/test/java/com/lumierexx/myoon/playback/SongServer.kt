// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import android.content.Context
import java.io.Closeable
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** Gives out a song from this computer, in the place of YouTube's servers. */
class SongServer(context: Context) : Closeable {
    private val tone = context.assets.open("test-audio/uji-1.ogg").use { it.readBytes() }
    private val socket = ServerSocket(0, 8, InetAddress.getLoopbackAddress())

    /** What it answers; the song only with 200. */
    @Volatile var status = 200
    val opened = AtomicInteger()

    init {
        thread(isDaemon = true) {
            while (true) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                client.use {
                    val request = it.getInputStream().bufferedReader()
                    while (!request.readLine().isNullOrEmpty()) Unit
                    opened.incrementAndGet()
                    val body = if (status == 200) tone else ByteArray(0)
                    val out = it.getOutputStream()
                    runCatching {
                        out.write("HTTP/1.1 $status x\r\nContent-Type: audio/ogg\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                        out.write(body)
                        out.flush()
                    }
                }
            }
        }
    }

    fun address(name: Any) = "http://127.0.0.1:${socket.localPort}/$name"

    override fun close() = socket.close()
}
