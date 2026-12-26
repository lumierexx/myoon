// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.security

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.os.Binder
import android.os.Looper
import android.os.Parcel
import android.speech.RecognizerIntent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.MainActivity
import com.lumierexx.myoon.OutsideIntent
import com.lumierexx.myoon.playback.PlaybackService
import java.io.ObjectInputStream
import java.io.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Stands for any class of the app or its libraries that another app could name in what it sends. */
class Planted : Serializable {
    private fun readObject(stream: ObjectInputStream) {
        stream.defaultReadObject()
        built++
    }

    companion object {
        private const val serialVersionUID = 1L
        var built = 0
    }
}

/** This intent as it arrives from another app: still packed. [unknown]: its [Planted] is of a class Myōon does not have. */
fun Intent.fromAnotherApp(unknown: Boolean = false): Intent {
    val sent = Parcel.obtain()
    val arrived = Parcel.obtain()
    try {
        writeToParcel(sent, 0)
        // Text that keeps its length: the class name, as Parcel and as Java write it.
        var raw = sent.marshall()
        if (unknown) for (charset in listOf(Charsets.UTF_16LE, Charsets.UTF_8)) {
            raw = String(raw, Charsets.ISO_8859_1).replace(String("Planted".toByteArray(charset), Charsets.ISO_8859_1), String("Unknown".toByteArray(charset), Charsets.ISO_8859_1))
                .toByteArray(Charsets.ISO_8859_1)
        }
        arrived.unmarshall(raw, 0, raw.size)
        arrived.setDataPosition(0)
        return Intent.CREATOR.createFromParcel(arrived).apply { setExtrasClassLoader(Planted::class.java.classLoader) }
    } finally {
        sent.recycle()
        arrived.recycle()
    }
}

/** Another app may open Myōon with anything in the intent. */
@RunWith(AndroidJUnit4::class)
class ForeignStartTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Before
    fun reset() {
        Planted.built = 0
        // A player that never answers. Refusing would leave an error behind that the next test gets blamed for.
        shadowOf(context).setComponentNameAndServiceForBindService(ComponentName(context, PlaybackService::class.java), Binder().apply { attachInterface(null, "") })
    }

    private fun sent(unknown: Boolean = false) =
        Intent(Intent.ACTION_MAIN).setClass(context, MainActivity::class.java).putExtra("x", Planted()).fromAnotherApp(unknown)

    /** Shows the screen, without starting it: that would open connections. */
    private fun opened(first: Intent) =
        Robolectric.buildActivity(MainActivity::class.java, first).create().visible().also { shadowOf(Looper.getMainLooper()).idle() }

    /** Android 12 builds every object as soon as one entry is read; 13 and later only the one asked for. */
    @Test
    @Config(sdk = [26, 31, 36])
    fun nothingSentAlongIsBuilt() {
        val activity = opened(sent())
        assertEquals("at start", 0, Planted.built)
        activity.newIntent(sent())
        activity.get().finish()
        assertEquals("while open", 0, Planted.built)
        assertNull(activity.get().intent.extras)
    }

    /** Any app can send an object only it knows. */
    @Test
    @Config(sdk = [26, 31, 36])
    fun anUnknownObjectDoesNotCloseTheApp() {
        val activity = opened(sent(unknown = true))
        activity.newIntent(sent(unknown = true))
        assertEquals(false, activity.get().isFinishing)
    }

    @Test
    @Config(sdk = [26, 31, 36])
    fun spokenWordsAreTextOrNothing() {
        fun heard(list: ArrayList<*>) = OutsideIntent.spoken(
            Intent().putExtra(RecognizerIntent.EXTRA_RESULTS, list).putExtra("confidence", floatArrayOf(1f)).putExtra("x", Planted()).fromAnotherApp(),
        )
        heard(arrayListOf("evaluasi hindia"))
        assertEquals(0, Planted.built)
        assertNull(OutsideIntent.spoken(null))
        assertNull(OutsideIntent.spoken(Intent()))
        // No text at all: refused, or shown as it is, but never an error.
        heard(arrayListOf(7))
        val honest = Intent().putExtra(RecognizerIntent.EXTRA_RESULTS, arrayListOf("evaluasi hindia", "evaluasi")).putExtra("confidence", floatArrayOf(1f))
        assertEquals("evaluasi hindia", OutsideIntent.spoken(honest.fromAnotherApp()))
    }
}
