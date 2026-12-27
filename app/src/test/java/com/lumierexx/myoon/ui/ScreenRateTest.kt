// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.view.MotionEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDisplayManager
import org.robolectric.shadows.ShadowLooper

/** When the display is asked for more pictures per second, and when it is not. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class ScreenRateTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun TestScope.movement() = Movement(backgroundScope) { testScheduler.currentTime }
    private fun Movement.scroll(by: Float) = onPostScroll(Offset(0f, by), Offset.Zero, NestedScrollSource.SideEffect)

    @Test
    fun theFastestUpTo120IsUsedAndTheChoiceOfThePhoneIsKept() {
        val phone = listOf(120.00001f, 90f, 60.000004f)
        assertEquals(ScreenRates(60.000004f, 120.00001f), screenRates(phone, null))
        assertEquals(ScreenRates(60.000004f, 120.00001f), screenRates(phone, 120f))
        assertEquals(ScreenRates(60.000004f, 90f), screenRates(phone, 90f))
        assertNull(screenRates(phone, 60f))
        assertNull(screenRates(listOf(60f), null))
        assertNull(screenRates(emptyList(), null))
        assertEquals(ScreenRates(60f, 120f), screenRates(listOf(60f, 120f, 144f), null))
    }

    @Test
    fun itGoesWithTheFingerAndEndsSoonAfter() = runTest {
        val movement = movement()
        assertFalse(movement.going.value)
        movement.onTouch(MotionEvent.ACTION_DOWN)
        assertTrue(movement.going.value)
        advanceTimeBy(20_000)
        assertTrue("held still", movement.going.value)
        movement.onTouch(MotionEvent.ACTION_UP)
        advanceTimeBy(680)
        assertTrue("the dock is on its way", movement.going.value)
        advanceTimeBy(40)
        assertFalse(movement.going.value)
    }

    @Test
    fun aListThatRollsOnCountsUntilItStops() = runTest {
        val movement = movement()
        movement.onTouch(MotionEvent.ACTION_DOWN)
        movement.onTouch(MotionEvent.ACTION_CANCEL)
        repeat(100) {
            advanceTimeBy(16)
            movement.scroll(-3f)
        }
        assertTrue(movement.going.value)
        // At its end a list is still asked to move, but does not.
        repeat(50) {
            advanceTimeBy(16)
            movement.scroll(0f)
        }
        assertFalse(movement.going.value)
    }

    @Test
    fun aSecondTouchWhileItEndsKeepsItGoing() = runTest {
        val movement = movement()
        movement.onTouch(MotionEvent.ACTION_DOWN)
        movement.onTouch(MotionEvent.ACTION_UP)
        advanceTimeBy(300)
        movement.onTouch(MotionEvent.ACTION_DOWN)
        advanceTimeBy(2_000)
        assertTrue(movement.going.value)
        movement.onTouch(MotionEvent.ACTION_UP)
        advanceTimeBy(720)
        assertFalse(movement.going.value)
    }

    @Test
    fun modeRinganAndBatterySaverStayAtRest() = runTest(UnconfinedTestDispatcher()) {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        @Suppress("DEPRECATION")
        val display = activity.windowManager.defaultDisplay
        val modes = listOf(60f, 120f).mapIndexed { i, hz ->
            ShadowDisplayManager.ModeBuilder.modeBuilder(i + 1).setWidth(display.mode.physicalWidth).setHeight(display.mode.physicalHeight).setRefreshRate(hz).build()
        }
        ShadowDisplayManager.setSupportedModes(display.displayId, *modes.toTypedArray())
        val going = MutableStateFlow(false)
        val light = MutableStateFlow(false)
        val saver = MutableStateFlow(false)
        backgroundScope.launch { activity.followMovement(going, light, saver) }
        fun asked() = runCurrent().let { activity.window.attributes.preferredRefreshRate }
        assertEquals(60f, asked())
        going.value = true
        assertEquals(120f, asked())
        light.value = true
        assertEquals(60f, asked())
        light.value = false
        assertEquals(120f, asked())
        saver.value = true
        assertEquals(60f, asked())
        going.value = false
        saver.value = false
        assertEquals(60f, asked())
    }

    @Test
    fun batterySaverIsFollowed() = runTest(UnconfinedTestDispatcher()) {
        val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val seen = mutableListOf<Boolean>()
        backgroundScope.launch { batterySaver(context).collect { seen += it } }
        fun tell(on: Boolean) {
            shadowOf(power).setIsPowerSaveMode(on)
            context.sendBroadcast(Intent(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
            ShadowLooper.idleMainLooper()
            runCurrent()
        }
        tell(true)
        tell(true)
        tell(false)
        assertEquals(listOf(false, true, false), seen)
    }
}
