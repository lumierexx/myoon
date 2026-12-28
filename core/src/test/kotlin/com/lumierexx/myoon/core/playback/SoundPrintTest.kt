// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.playback

import kotlin.math.pow
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class SoundPrintTest {
    private fun power(db: Float) = 10f.pow(db / 10)

    /** Plays [fromMs]..[toMs] at [db], in 20 ms windows as the ear reports them. */
    private fun SoundPrint.Writer.play(fromMs: Long, toMs: Long, db: Float) {
        for (ms in fromMs until toMs step 20) add(ms * 1000, 20_000, power(db))
        close()
    }

    @Test
    fun keepsLoudnessPerHalfSecondAndSurvivesStorage() {
        val w = SoundPrint.Writer()
        w.play(0, 2_000, -30f)
        w.play(2_000, 4_000, -8f)
        val print = SoundPrint(w.snapshot().toBytes())
        assertEquals(8, print.steps)
        for (i in 0..3) assertEquals(-30f, print.db(i), 0.2f)
        for (i in 4..7) assertEquals(-8f, print.db(i), 0.2f)
        assertTrue("past the end", print.db(8).isNaN())
    }

    @Test
    fun partsThatWereNotPlayedStayUnknown() {
        val w = SoundPrint.Writer()
        w.play(0, 1_000, -10f)
        w.play(60_000, 61_000, -10f)
        // Only 100 ms of this step were heard: too little to say how loud it is.
        w.play(90_000, 90_100, -10f)
        val print = w.snapshot()
        assertEquals(4, print.known())
        assertTrue(print.db(50).isNaN())
        assertTrue(print.db(180).isNaN())
    }

    @Test
    fun silenceIsKnownAndDifferentFromUnknown() {
        val w = SoundPrint.Writer()
        w.play(0, 500, -120f)
        assertEquals(1, w.snapshot().known())
        assertEquals(-60f, w.snapshot().db(0), 0.01f)
    }

    @Test
    fun anEarlierPlayFillsTheGapsButNeverReplacesWhatIsHeardNow() {
        val before = SoundPrint.Writer().apply { play(0, 3_000, -20f) }.snapshot()
        val w = SoundPrint.Writer()
        w.play(1_000, 2_000, -6f)
        w.fillFrom(before)
        val print = w.snapshot()
        assertEquals(listOf(-20f, -20f, -6f, -6f, -20f, -20f), (0..5).map { Math.round(print.db(it)).toFloat() })
    }

    @Test
    fun hearingASongAgainIsNoNewsUnlessItReallyDiffers() {
        val w = SoundPrint.Writer()
        w.play(0, 3_000, -20f)
        val first = w.snapshot().toBytes()
        fun news(db: Float) = (0 until 3_020L step 20).count { w.add(it * 1000, 20_000, power(db)) }
        assertEquals("cut at slightly other places", 0, news(-20.6f))
        assertArrayEquals(first, w.snapshot().toBytes())
        assertEquals("another recording under the same ID", 6, news(-12f))
        assertEquals(-12f, w.snapshot().db(2), 0.2f)
    }

    @Test
    fun tellsWhenAStepIsFinishedAndIgnoresNonsenseTimes() {
        val w = SoundPrint.Writer()
        assertFalse(w.add(-20_000, 20_000, 1f))
        val finished = (0 until 1_020L step 20).count { w.add(it * 1000, 20_000, 0.1f) }
        assertEquals(2, finished)
        // Far beyond four hours: no memory is spent on it.
        w.play(200L * 3_600_000, 200L * 3_600_000 + 1_000, -10f)
        assertEquals(2, w.snapshot().steps)
    }
}

class SoundShapeTest {
    private fun print(vararg sections: Pair<Int, Float>): SoundPrint {
        val w = SoundPrint.Writer()
        var ms = 0L
        for ((seconds, db) in sections) {
            for (t in ms until ms + seconds * 1000L step 20) if (!db.isNaN()) w.add(t * 1000, 20_000, 10f.pow(db / 10))
            w.close()
            ms += seconds * 1000L
        }
        return w.snapshot()
    }

    private fun heights(print: SoundPrint, durationMs: Long, count: Int) = SoundShape.heights(print, durationMs, count).toList()

    /** Sections of a song (start second to dB) with the small ups and downs of a real one. */
    private fun song(seconds: Int, vararg parts: Pair<Int, Float>, upTo: Int = seconds): SoundPrint {
        val noise = java.util.Random(4)
        val w = SoundPrint.Writer()
        for (i in 0L until upTo * 2L) w.add(i * 500_000, 500_000, 10f.pow((parts.last { it.first <= i / 2 }.second + noise.nextGaussian().toFloat()) / 10))
        w.close()
        return w.snapshot()
    }

    private val pop = arrayOf(0 to -26f, 20 to -15f, 80 to -9f, 120 to -15f, 180 to -9f)
    private fun List<Float>.at(second: Int, of: Int = 220) = subList(size * second / of - 1, size * second / of + 2).average()

    @Test
    fun theChorusStandsOutFromVerseAndIntro() {
        val h = heights(song(220, *pop), 220_000, 80)
        assertTrue("intro ${h.at(10)}", h.at(10) < 0.1)
        assertTrue("verse ${h.at(50)} ${h.at(150)}", h.at(50) in 0.15..0.5 && h.at(150) in 0.15..0.5)
        assertTrue("chorus ${h.at(100)} ${h.at(200)}", h.at(100) > 0.6 && h.at(200) > 0.6)
        assertEquals("the loudest place fills the bar", 1f, h.max(), 0f)
    }

    @Test
    fun aQuietRecordingUsesTheWholeHeightToo() {
        val quiet = pop.map { (t, db) -> t to db - 17 }.toTypedArray()
        // Not exactly the same: levels are stored in small steps.
        heights(song(220, *pop), 220_000, 80).zip(heights(song(220, *quiet), 220_000, 80)).forEach { (a, b) -> assertEquals(a, b, 0.1f) }
    }

    @Test
    fun aSongSqueezedToOneLevelStillShowsItsBeats() {
        // Only a decibel of difference, as in much of today's music.
        val h = heights(song(200, 0 to -8f), 200_000, 80).sorted()
        assertTrue("softest tenth ${h[8]}, loudest tenth ${h[72]}", h[72] - h[8] > 0.35f)
        assertTrue("not cut up into lines: ${h[8]}", h[8] > 0.1f)
    }

    @Test
    fun tinyDifferencesDoNotBecomeHills() {
        val h = heights(print(30 to -8f, 30 to -8.3f, 30 to -8f), 90_000, 18)
        assertTrue("lowest ${h.min()}", h.min() > 0.75f)
        // Exactly the same all the way: a plain full band.
        assertTrue(heights(print(60 to -8f), 60_000, 20).all { it == 1f })
    }

    @Test
    fun onTheFirstPlayASoftIntroIsNotDrawnAsTheLoudestPart() {
        val h = heights(song(220, *pop, upTo = 18), 220_000, 80)
        assertTrue("intro ${h.at(10)}", h.at(10) < 0.2)
        assertTrue("the rest is unknown", h.drop(8).all(Float::isNaN))
    }

    @Test
    fun onTheFirstPlayTheShapeGlidesInsteadOfJumping() {
        // What was heard more than ten seconds ago moves only a little with every new half second.
        var before = heights(song(220, *pop, upTo = 20), 220_000, 80)
        var most = 0f
        for (s in 21..220) {
            val now = heights(song(220, *pop, upTo = s), 220_000, 80)
            for (i in 0 until (s - 10) * 80 / 220) most = maxOf(most, kotlin.math.abs(now[i] - before[i]))
            before = now
        }
        assertTrue("moved by $most of the height within a second", most < 0.35f)
    }

    @Test
    fun unusualLengthsWork() {
        assertTrue("length unknown", SoundShape.points(print(5 to -10f), 0, 10).all(Float::isNaN))
        assertFalse("more points than steps", SoundShape.points(print(3 to -10f), 3_000, 70).any(Float::isNaN))
        val gap = SoundShape.points(print(10 to -10f, 10 to Float.NaN, 10 to -10f), 30_000, 3)
        assertEquals(listOf(false, true, false), gap.map(Float::isNaN))
    }
}
