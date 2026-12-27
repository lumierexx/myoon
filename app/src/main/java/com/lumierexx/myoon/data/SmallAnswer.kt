// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONException

/**
 * What [read] makes of a JSON answer, null on 404; [IOException] for everything else that goes wrong: another
 * status, more than [maxBytes], or text that is broken.
 */
internal suspend fun <T> OkHttpClient.answer(request: Request, maxBytes: Long, read: (String) -> T): T? = withContext(Dispatchers.IO) {
    val host = request.url.host
    newCall(request).execute().use { r ->
        when {
            r.code == 404 -> null
            !r.isSuccessful -> throw IOException("$host: HTTP ${r.code}")
            r.body.source().request(maxBytes + 1) -> throw IOException("$host: answer too large")
            else -> try {
                read(r.body.string())
            } catch (e: JSONException) {
                throw IOException("$host: answer unreadable", e)
            } catch (e: VirtualMachineError) {
                // Nested without end, or more than fits in memory.
                throw IOException("$host: answer unreadable", e)
            }
        }
    }
}
