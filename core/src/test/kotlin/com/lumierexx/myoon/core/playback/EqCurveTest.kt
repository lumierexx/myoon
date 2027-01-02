// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.playback

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EqCurveTest {
    private val rates = listOf(32_000, 44_100, 48_000, 96_000)
    private val presets = EqPreset.entries.filter { it != EqPreset.Custom }.map { EqSettings(enabled = true, preset = it) }

    /** Curves whose points are all the way up, all the way down or in the middle, some of them: harder than any random one. */
    private val extremes = (0 until 59_049 step 13).map { n ->
        EqSettings(true, EqPreset.Custom, generateSequence(n) { it / 3 }.take(10).map { (it % 3 - 1) * EqCurve.LIMIT_MB }.toList(), bass = n % 2 * 1000)
    }

    private fun custom(vararg db: Int, bass: Int = 0) = EqSettings(enabled = true, preset = EqPreset.Custom, custom = db.map { it * 100 }, bass = bass)

    private fun randomCurves(count: Int, bass: Boolean = false): List<EqSettings> {
        val random = Random(1)
        return List(count) {
            EqSettings(true, EqPreset.Custom, List(10) { random.nextInt(-1500, 1501) }, if (bass) random.nextInt(0, 1001) else 0)
        }
    }

    /** 20 Hz to 20 kHz in steps the plan itself does not look at. */
    private fun sweep(sampleRate: Int, steps: Int = 997) =
        (0..steps).map { 20f * 1000f.pow(it / steps.toFloat()) }.filter { it <= sampleRate / 2f }

    @Test
    fun tenPointsComeFromThePresetOrTheCustomCurve() {
        assertEquals(List(10) { 0 }, EqCurve.points(EqSettings()))
        val bass = EqCurve.points(EqSettings(preset = EqPreset.Bass))
        assertEquals(10, bass.size)
        assertEquals(600, bass[0])
        assertEquals(0, bass[9])
        assertEquals(listOf(1500, -1500, 20, 0, 0, 0, 0, 0, 0, 0), EqCurve.points(EqSettings(preset = EqPreset.Custom, custom = listOf(9000, -1501, 20))))
        assertEquals((1..10).toList(), EqCurve.points(EqSettings(preset = EqPreset.Custom, custom = (1..12).toList())))
    }

    @Test
    fun theBandsOfAPhoneBecomeTenPoints() {
        val centers = listOf(60f, 230f, 910f, 3_600f, 14_000f)
        val range = -1500..1500
        fun check(old: List<Int>, vararg db: Double) {
            val points = EqCurve.fromDeviceBands(old, centers, range)
            assertEquals(10, points.size)
            points.forEachIndexed { i, mb ->
                assertEquals("$points", db[i], mb / 100.0, 0.1001)
                assertEquals("$points", 0, mb % 10)
            }
        }
        check(listOf(600, 0, 0, 0, 0), 2.2, 6.0, 1.8, 0.4, 0.1, 0.0, 0.0, 0.0, 0.0, 0.0)
        check(listOf(-300, 0, 400, 200, -200), -1.1, -3.0, -0.8, 0.2, 1.6, 4.0, 1.8, 2.0, 0.0, -1.5)
        // Missing ones are 0, and there is nothing to do with more levels than bands.
        check(listOf(600), 2.2, 6.0, 1.8, 0.4, 0.1, 0.0, 0.0, 0.0, 0.0, 0.0)
        check(listOf(600, 0, 0, 0, 0, 900, 900), 2.2, 6.0, 1.8, 0.4, 0.1, 0.0, 0.0, 0.0, 0.0, 0.0)
        // No more than the phone did, and never past the screen.
        assertEquals(EqCurve.fromDeviceBands(listOf(600), centers, range), EqCurve.fromDeviceBands(listOf(3000), centers, -600..600))
        assertEquals(1500, EqCurve.fromDeviceBands(listOf(1500, 1500, 1500), listOf(50f, 62.5f, 80f), range)[1])
    }

    @Test
    fun whatAPhoneSaysAboutItsBandsCanBeNonsense() {
        val zeros = List(10) { 0 }
        assertEquals(zeros, EqCurve.fromDeviceBands(emptyList(), emptyList(), -1500..1500))
        assertEquals(zeros, EqCurve.fromDeviceBands(listOf(900, 900, 900, 900), listOf(0f, -60f, Float.NaN, 30_000f), -1500..1500))
        assertEquals(zeros, EqCurve.fromDeviceBands(listOf(900), listOf(1_000f), 1500..-1500))
        // Android hands the range over as shorts.
        val far = EqCurve.fromDeviceBands(listOf(Int.MAX_VALUE, Int.MIN_VALUE), listOf(60f, 4_000f), Short.MIN_VALUE..Short.MAX_VALUE)
        assertEquals(1500, far[1])
        assertEquals(-1500, far[7])
    }

    /** Both filters next to the analogue ones they are made from, written another way. */
    @Test
    fun theFiltersHaveTheShapeTheyShould() {
        fun db(num: Pair<Double, Double>, den: Pair<Double, Double>) =
            10 * log10((num.first * num.first + num.second * num.second) / (den.first * den.first + den.second * den.second))
        fun made(filter: Filter, gain: Double, angle: Double) =
            10 * log10(Filter.power(DoubleArray(Filter.SIZE).also { filter.write(gain, it, 0) }, angle))
        for (rate in rates) for (gain in listOf(-15.0, -3.0, 0.5, 9.0, 30.0)) for (hz in listOf(95.0, 1_000.0, 8_000.0)) {
            val a = 10.0.pow(gain / 40)
            for (f in sweep(rate, 50)) {
                val w = tan(PI * f / rate) / tan(PI * hz / rate)
                if (w > 1e6) continue
                val peak = db(1 - w * w to w * a / 0.9, 1 - w * w to w / (a * 0.9))
                assertEquals("$hz Hz $gain dB at $f", peak, made(Filter(hz, 0.9, rate), gain, 2 * PI * f / rate), 1e-3)
                val r = sqrt(a) / 0.7071 * w
                val shelf = 20 * log10(a) + db(a - w * w to r, 1 - a * w * w to r)
                assertEquals("shelf $hz Hz $gain dB at $f", shelf, made(Filter(hz, 0.7071, rate, shelf = true), gain, 2 * PI * f / rate), 1e-3)
            }
        }
    }

    @Test
    fun whatIsHeardAtEveryPointIsWhatThePointSays() {
        var worst = 0f
        for (rate in rates) for (s in presets + randomCurves(2000) + extremes.map { it.copy(bass = 0) }) {
            val plan = SoundPlan.of(s, rate)
            EqCurve.points(s).forEachIndexed { i, mb ->
                val hz = EqCurve.CENTERS_HZ[i]
                if (hz <= 0.45f * rate) worst = maxOf(worst, abs(plan.responseDb(hz) - mb / 100f))
            }
        }
        assertTrue("worst $worst dB", worst <= 0.1f)
    }

    @Test
    fun theBassIsAShelfWithoutABump() {
        val plan = SoundPlan.of(custom(bass = 1000), 48_000)
        assertEquals(9f, plan.responseDb(20f), 0.05f)
        assertEquals(4.5f, plan.responseDb(95f), 0.01f)
        assertEquals(0f, plan.responseDb(1_000f), 0.01f)
        for (f in sweep(48_000)) assertTrue("$f Hz", plan.responseDb(f) in -0.001f..9.001f)
        assertEquals(4.5f, SoundPlan.of(custom(bass = 500), 48_000).responseDb(20f), 0.05f)
        assertEquals(9f, SoundPlan.of(custom(bass = 5000), 48_000).responseDb(20f), 0.05f)
        assertEquals(0f, SoundPlan.of(custom(bass = -500), 48_000).responseDb(20f), 0f)
    }

    @Test
    fun thePreampLeavesRoomForTheHighestPlace() {
        var worst = -100f
        for (rate in rates) for (s in presets + randomCurves(2000, bass = true) + extremes) {
            val plan = SoundPlan.of(s, rate)
            val top = sweep(rate, 499).maxOf(plan::responseDb)
            assertTrue("$s: $top and ${plan.preampDb}", plan.preampDb <= 0f)
            worst = maxOf(worst, top + plan.preampDb)
            // No more than that either.
            if (plan.preampDb < 0f) assertEquals("$s at $rate", 0f, top + plan.preampDb, 0.15f)
        }
        assertTrue("worst $worst dB", worst <= 0.15f)
    }

    @Test
    fun aCurveOfOnlyLowPointsNeedsHardlyAnyRoom() {
        val random = Random(2)
        repeat(2000) {
            val plan = SoundPlan.of(custom(*IntArray(10) { random.nextInt(-15, 0) }), 48_000)
            assertTrue("${plan.preampDb}", plan.preampDb in -1f..0f)
        }
        assertEquals(0f, SoundPlan.of(custom(*IntArray(10) { -6 }), 48_000).preampDb, 0.5f)
    }

    @Test
    fun idleIsOnlyWhereNothingIsToBeDone() {
        assertTrue(SoundPlan.of(EqSettings(enabled = false, preset = EqPreset.Rock, bass = 700), 48_000).idle)
        assertTrue(SoundPlan.of(EqSettings(enabled = true), 48_000).idle)
        assertTrue(SoundPlan.of(custom(0, 0, 0, 0, 0, 0, 0, 0, 0, 0), 48_000).idle)
        assertTrue(SoundPlan.of(custom(), 48_000).idle)
        assertFalse(SoundPlan.of(EqSettings(enabled = true, bass = 1), 48_000).idle)
        assertFalse(SoundPlan.of(custom(0, 0, 0, 0, 0, 0, 0, 0, 0, -1), 48_000).idle)
        val off = SoundPlan.of(EqSettings(enabled = false, preset = EqPreset.Rock, bass = 700), 48_000)
        assertEquals(0f, off.preampDb, 0f)
        assertEquals(0f, off.responseDb(60f), 0f)
        assertEquals(44_100, SoundPlan.of(EqSettings(), 44_100).sampleRate)
    }

    @Test
    fun comparingKeepsTheLoudnessButNotTheCurve() {
        val rock = EqSettings(enabled = true, preset = EqPreset.Rock, bass = 300)
        val plan = SoundPlan.of(rock, 48_000)
        val compare = SoundPlan.of(rock, 48_000, compare = true)
        assertTrue(plan.preampDb < -4f)
        assertEquals(plan.preampDb, compare.preampDb, 0f)
        for (f in sweep(48_000, 50)) assertEquals(0f, compare.responseDb(f), 0f)
        assertFalse(compare.idle)
        // Nothing was turned down, so nothing is left to do.
        assertTrue(SoundPlan.of(custom(0, 0, 0, 0, -12), 48_000, compare = true).let { it.idle == (it.preampDb == 0f) })
        assertTrue(SoundPlan.of(rock.copy(enabled = false), 48_000, compare = true).idle)
    }

    /** A song of 8 kHz has no room for the upper bands. Whatever the rate says, nothing may break. */
    @Test
    fun strangeSampleRates() {
        for (rate in listOf(0, 100, 8_000, 11_025, 16_000, 22_050, 192_000, 384_000)) for (s in presets + randomCurves(50, bass = true)) {
            val plan = SoundPlan.of(s, rate)
            assertTrue("$rate", plan.preampDb.isFinite())
            for (f in listOf(0f, 20f, 1_000f, 20_000f, 100_000f)) assertTrue("$rate $f", plan.responseDb(f).isFinite())
            EqCurve.points(s).forEachIndexed { i, mb ->
                val hz = EqCurve.CENTERS_HZ[i]
                if (hz <= 0.45f * rate && s.bass == 0) assertEquals("$rate", mb / 100f, plan.responseDb(hz), 0.1f)
            }
        }
    }
}
