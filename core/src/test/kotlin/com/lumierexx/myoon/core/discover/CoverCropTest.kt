// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.discover

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverCropTest {
    private val w = 256
    private val h = 144
    private val box = 0.9f

    /** Letters (thin upright strokes) over [text] on an even sky, with straight borders at [frame]. */
    private fun place(vararg text: IntRange, rows: IntRange = 50..80, frame: IntRange? = null, ink: Int = 0xFFFFFF): CoverCrop.Place {
        val pixels = IntArray(w * h) { i ->
            val x = i % w
            val written = i / w in rows && text.any { x in it } && x % 6 < 2
            (0xFF shl 24) or if (written) ink else if (frame != null && x !in frame) 0x203848 else 0x804060
        }
        return CoverCrop.of(pixels, w, h)!!.place(box)
    }

    private fun shown(p: CoverCrop.Place): IntRange {
        val half = box * h / p.scale / 2
        return (w * (0.5f + p.shift) - half).toInt()..(w * (0.5f + p.shift) + half).toInt()
    }

    @Test
    fun writingInTheMiddleStaysCentred() = assertEquals(CoverCrop.Place.CENTRE, place(80..176))

    @Test
    fun writingThatIsCutAtOneSideIsMovedIn() {
        for (text in listOf(40..140, 120..215)) {
            val p = place(text)
            assertTrue("$text $p", shown(p).first <= text.first && shown(p).last >= text.last)
        }
    }

    @Test
    fun wideWritingIsMadeALittleSmaller() {
        val p = place(60..196)
        assertTrue("$p", p.scale < 1f && shown(p).first <= 60 && shown(p).last >= 196)
    }

    @Test
    fun writingThatDoesNotFitAnywayStaysCentred() = assertEquals(CoverCrop.Place.CENTRE, place(10..246))

    @Test
    fun logosInTheCornerDoNotCount() = assertEquals(CoverCrop.Place.CENTRE, place(5..75, rows = 112..135))

    @Test
    fun whatLiesBesideASquareCoverIsNotUncovered() {
        val p = place(58..198, frame = 56..200)
        assertTrue("$p", shown(p).first >= 56 && shown(p).last <= 200)
    }

    @Test
    fun nothingToTellFromATinyOrPlainPicture() {
        assertNull(CoverCrop.of(IntArray(100), 10, 10))
        assertEquals(CoverCrop.Place.CENTRE, place())
    }

    @Test
    fun aBoxAsWideAsThePictureShowsAllOfIt() =
        assertEquals(CoverCrop.Place.CENTRE, CoverCrop.of(IntArray(w * h) { if (it % 7 < 2) -1 else 0 }, w, h)!!.place(1.8f))
}
