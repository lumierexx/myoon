// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.discover

import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverFrameTest {
    private val w = 256
    private val h = 144
    private val noise = java.util.Random(7)
    private fun grey(v: Int) = v.coerceIn(0, 255) * 0x010101
    /** As a JPEG would have it: black is not quite black. */
    private fun black() = grey(noise.nextInt(7))
    private fun detect(width: Int = w, height: Int = h, at: (x: Int, y: Int) -> Int) =
        CoverFrame.detect(IntArray(width * height) { (0xFF shl 24) or at(it % width, it / width) }, width, height)

    @Test
    fun thinBarsAboveAndBelowAreFound() {
        val f = detect { _, y -> if (y < 5 || y >= h - 5) black() else 0xFAFAFA }
        assertEquals(6f / h, f.top, 0.001f)
        assertEquals(1 - 6f / h, f.bottom, 0.001f)
        assertEquals(0f, f.left, 0f)
        assertEquals(1f, f.right, 0f)
    }

    @Test
    fun barsAtTheSidesAndAroundAPhotoAreFound() {
        val side = detect { x, _ -> if (x < 56 || x >= w - 56) black() else 0x4080C0 }
        assertEquals(57f / w, side.left, 0.001f)
        // A picture with light and dark places: a tenth of its edge is as dark as the bar.
        val photo = detect { x, y -> if (y < 18 || y >= h - 18) black() else if (x % 40 < 3) 0x101010 else grey(60 + (x * 7 + y * 3) % 150) }
        assertEquals(19f / h, photo.top, 0.001f)
    }

    @Test
    fun artworkOnABlackBackgroundIsLeftAlone() {
        val whole = CoverFrame.WHOLE
        assertEquals("all black", whole, detect { _, _ -> black() })
        assertEquals("a logo", whole, detect { x, y -> if (x in 90..160 && y in 60..80) 0xE01010 else black() })
        assertEquals("a wide title", whole, detect { x, y -> if (x in 20..236 && y in 50..95 && (x / 6) % 3 != 0) 0xFFFFFF else black() })
        assertEquals("a round shape", whole, detect(200, 200) { x, y -> if (hypot(x - 100.0, y - 100.0) < 80) 0xD0A040 else black() })
        assertEquals("a picture with black all round", whole, detect(200, 200) { x, y -> if (x in 30..169 && y in 30..169) 0x60A060 else black() })
        assertEquals("fading into black", whole, detect { _, y -> grey(minOf(y, h - 1 - y) * 3) })
    }

    @Test
    fun oneBarOrABrightOneIsPartOfTheArtwork() {
        assertEquals(CoverFrame.WHOLE, detect { _, y -> if (y < 12) black() else 0xC0C0C0 })
        assertEquals(CoverFrame.WHOLE, detect { _, y -> if (y < 12 || y >= h - 12) 0xFFFFFF else 0x4080C0 })
        assertEquals("very uneven", CoverFrame.WHOLE, detect { _, y -> if (y < 4 || y >= h - 30) black() else 0xC0C0C0 })
    }

    /** A song's cover on a wide canvas: from x = 56 to 199 the square, beside it one colour. */
    @Test
    fun aSquareCoverOnAPlainCanvasIsFound() {
        fun square(width: Int = w, height: Int = h, at: (x: Int, y: Int) -> Int) =
            CoverFrame.squareIn(IntArray(width * height) { (0xFF shl 24) or at(it % width, it / width) }, width, height)
        fun teal() = 0x213C4D + noise.nextInt(4) * 0x010101
        fun photo(x: Int, y: Int) = if (y < 90) 0x86D3FD else grey(60 + (x * 7 + y * 3) % 150)

        val found = square { x, y -> if (x in 56..199) photo(x, y) else teal() }!!
        assertEquals(57f / w, found.left, 0.001f)
        assertEquals(1 - 57f / w, found.right, 0.001f)
        assertEquals(0f, found.top, 0f)
        assertEquals("the edge is blurred", found, square { x, y -> if (x in 54..201) photo(x, y) else teal() })

        assertEquals("a picture that fills the file", null, square { x, y -> photo(x, y) })
        assertEquals("sides of two colours", null, square { x, y -> if (x in 56..199) photo(x, y) else if (x < 56) teal() else 0x904020 })
        assertEquals("a blurred copy at the sides", null, square { x, y -> if (x in 56..199) photo(x, y) else grey(60 + y / 2) })
        assertEquals("writing on a plain background", null, square { x, y -> if (x in 70..186 && y in 60..80) 0x101010 else 0xF6F6F6 })
        assertEquals("a square file", null, square(200, 200) { x, y -> if (x in 30..169) photo(x, y) else teal() })
        assertEquals("next to nothing", null, square(3, 2) { _, _ -> 0 })
    }

    @Test
    fun theZoomMakesThePictureFillTheBox() {
        val f = CoverFrame(0f, 0.1f, 1f, 0.8f)
        // A 16:9 image in a tall box: it fills the height, so the bars are what has to go.
        val z = f.zoom(1280f, 720f, 1080f, 1200f)
        assertEquals(1 / 0.7f, z.scale, 0.001f)
        val shown = 1200f * z.scale
        val top = 600f - shown / 2 + z.dy + 0.1f * shown
        assertEquals("the picture's top is the box's top", 0f, top, 0.01f)
        assertEquals(1200f, top + 0.7f * shown, 0.01f)
        // In a very wide box they are cropped away already.
        assertEquals(1f, CoverFrame(0f, 0.1f, 1f, 0.9f).zoom(100f, 100f, 200f, 100f).scale, 0.001f)
        assertTrue(CoverFrame.WHOLE.zoom(1280f, 720f, 1080f, 1200f) == CoverFrame.Zoom(1f, 0f, 0f))
    }
}
