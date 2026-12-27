// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.playback

import android.content.Context
import java.io.Closeable
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** Gives out a song from this computer, in the place of YouTube's servers. */
class SongServer(context: Context) : Closeable {
    private val tone = context.assets.open("test-audio/uji-1.ogg").use { it.readBytes() }
    private val socket = ServerSocket(0, 8, InetAddress.getLoopbackAddress())

    /** What it answers; the song only with 200. */
    @Volatile var status = 200
    val opened = AtomicInteger()
    /** The names asked for, in order. */
    val names = CopyOnWriteArrayList<String>()
    /** Called once, halfway through the next song. Its connection breaks then. */
    @Volatile var breaksOff: (() -> Unit)? = null

    init {
        thread(isDaemon = true) {
            while (true) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                client.use {
                    val request = it.getInputStream().bufferedReader()
                    names += request.readLine().orEmpty().substringAfter('/').substringBefore(' ')
                    while (!request.readLine().isNullOrEmpty()) Unit
                    opened.incrementAndGet()
                    val body = if (status == 200) tone else ByteArray(0)
                    val out = it.getOutputStream()
                    runCatching {
                        out.write("HTTP/1.1 $status x\r\nContent-Type: audio/ogg\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                        val broken = breaksOff
                        breaksOff = null
                        out.write(body, 0, if (broken == null) body.size else body.size / 2)
                        out.flush()
                        if (broken != null) {
                            broken()
                            // Reset, not ended: the player must see that something is missing.
                            it.setSoLinger(true, 0)
                        }
                    }
                }
            }
        }
    }

    fun address(name: Any) = "http://127.0.0.1:${socket.localPort}/$name"

    override fun close() = socket.close()
}
