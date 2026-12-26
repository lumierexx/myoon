// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon

import android.content.Intent
import android.os.Parcelable
import android.speech.RecognizerIntent
import android.view.KeyEvent

/**
 * Reads the few things Myōon wants from an intent another app made. Looking at one entry can
 * rebuild every object packed beside it (always, before Android 13), of any class that is found.
 * So only Android's own parcelable types are found here, and whatever goes wrong counts as "nothing sent".
 */
internal object OutsideIntent {
    private const val MAX_TEXT = 4_000
    private val PLAY_KEYS = listOf(KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK)

    private object AndroidTypes : ClassLoader(Intent::class.java.classLoader) {
        override fun loadClass(name: String, resolve: Boolean): Class<*> = super.loadClass(name, resolve).also {
            if (!Parcelable::class.java.isAssignableFrom(it)) throw ClassNotFoundException(name)
        }
    }

    /** [intent] with its action, link and shared text only; the rest is left behind unread. */
    fun cleaned(intent: Intent): Intent = Intent(intent.action, intent.data).setComponent(intent.component).setFlags(intent.flags).apply {
        if (action == Intent.ACTION_SEND) {
            read(intent) { getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.take(MAX_TEXT) }?.let { putExtra(Intent.EXTRA_TEXT, it) }
        }
    }

    /** What a speech recognizer understood. */
    fun spoken(result: Intent?): String? = result?.let { data ->
        read(data) { (getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS) as List<*>?)?.firstOrNull()?.toString()?.take(MAX_TEXT) }
    }

    /** Whether a service was started by "play" on a headset. */
    fun isPlay(start: Intent): Boolean = start.action == Intent.ACTION_MEDIA_BUTTON && read(start) {
        @Suppress("DEPRECATION")
        getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT)?.takeIf { it.action == KeyEvent.ACTION_DOWN }?.keyCode
    } in PLAY_KEYS

    private fun <T> read(intent: Intent, block: Intent.() -> T?): T? = runCatching {
        intent.setExtrasClassLoader(AndroidTypes)
        intent.block()
    }.getOrNull()
}
