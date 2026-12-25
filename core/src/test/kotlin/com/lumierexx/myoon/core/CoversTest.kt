// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core

import com.lumierexx.myoon.core.model.Covers
import org.junit.Assert.assertEquals
import org.junit.Test

class CoversTest {
    @Test
    fun googleCoversAreAskedLargerOthersUntouched() {
        assertEquals("https://lh3.googleusercontent.com/abc=w544-h544-l90-rj", Covers.sized("https://lh3.googleusercontent.com/abc=w60-h60-l90-rj"))
        assertEquals("https://yt3.ggpht.com/x=w544-h544-l90-rj", Covers.sized("https://yt3.ggpht.com/x=s88-c-k-c0x00ffffff-no-rj"))
        assertEquals("https://i.ytimg.com/vi/a/hq720.jpg", Covers.sized("https://i.ytimg.com/vi/a/hq720.jpg"))
        assertEquals("content://media/external/audio/media/5", Covers.sized("content://media/external/audio/media/5"))
    }

    @Test
    fun candidatesGoFromTheBestToOneThatExists() {
        val v = "https://i.ytimg.com/vi/kJQP7kiw5Fk/"
        assertEquals(listOf(v + "hqdefault.jpg?sqp=x", v + "mqdefault.jpg"), Covers.candidates(v + "hqdefault.jpg?sqp=x"))
        assertEquals(listOf(v + "hq720.jpg", v + "hqdefault.jpg?sqp=x", v + "mqdefault.jpg"), Covers.candidates(v + "hqdefault.jpg?sqp=x", Covers.HERO_PX))
        // Black bars: never the plain 4:3 file.
        assertEquals(listOf(v + "mqdefault.jpg"), Covers.candidates(v + "hqdefault.jpg"))
        val lh3 = "https://lh3.googleusercontent.com/abc=w60-h60-l90-rj"
        assertEquals(listOf("https://lh3.googleusercontent.com/abc=w1080-h1080-l90-rj", lh3), Covers.candidates(lh3, Covers.HERO_PX))
        assertEquals(listOf("content://media/external/audio/media/5"), Covers.candidates("content://media/external/audio/media/5"))
        assertEquals(emptyList<String>(), Covers.candidates(null))
    }
}
