// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon

import android.util.Log
import androidx.media3.common.util.Log as MediaLog
import androidx.media3.common.util.UnstableApi

/**
 * An error for the phone's log, which bug reports of any app carry along: what kind it is and what caused it,
 * without their messages. Those name songs, files and addresses.
 */
fun Throwable.kind(): String = generateSequence(this) { it.cause }.take(6).joinToString(" < ") { it.javaClass.simpleName }

/** The same for what Media3 writes. */
@UnstableApi
internal object QuietMediaLog : MediaLog.Logger {
    override fun d(tag: String, message: String, throwable: Throwable?) { Log.d(tag, line(message, throwable)) }
    override fun i(tag: String, message: String, throwable: Throwable?) { Log.i(tag, line(message, throwable)) }
    override fun w(tag: String, message: String, throwable: Throwable?) { Log.w(tag, line(message, throwable)) }
    override fun e(tag: String, message: String, throwable: Throwable?) { Log.e(tag, line(message, throwable)) }

    private fun line(message: String, throwable: Throwable?) = if (throwable == null) message else "$message: ${throwable.kind()}"
}
