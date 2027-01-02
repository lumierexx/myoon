// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.playback.EqCurve
import com.lumierexx.myoon.core.playback.EqPreset
import com.lumierexx.myoon.core.playback.EqSettings
import com.lumierexx.myoon.data.db.MyoonDatabase
import com.lumierexx.myoon.data.db.SettingEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Search history and "Mode ringan" in Room, including the move from stage-3 SharedPreferences. */
@RunWith(AndroidJUnit4::class)
class LocalPrefsTest {
    private lateinit var db: MyoonDatabase
    private lateinit var scope: CoroutineScope
    private lateinit var legacy: SharedPreferences
    private val clock = FakeClock()

    @Before
    fun setUp() {
        db = testDatabase()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        legacy = ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences(LocalPrefs.LEGACY_FILE, Context.MODE_PRIVATE)
        legacy.edit().clear().commit()
    }

    @After
    fun tearDown() {
        // Wait for in-flight writes, or they hit the closed database during the next test.
        runBlocking { scope.coroutineContext[Job]!!.cancelAndJoin() }
        db.close()
    }

    private fun prefs(withLegacy: Boolean = true) = LocalPrefs(db, scope, if (withLegacy) legacy else null) { clock.now }

    private fun <T> StateFlow<T>.await(expected: T): T = runBlocking {
        withTimeout(5_000) { first { it == expected } }
    }

    @Test
    fun legacyDeviceLevelsBecomeAStoredCurveOnce() = runBlocking {
        val bands = DeviceEqBands(listOf(48f, 180f, 700f, 2_900f, 11_000f), -1200..1200)
        val old = listOf(300, 600, -350, 0, -200)
        db.prefs().putSetting(SettingEntity("eq_custom", old.joinToString(",")))
        db.prefs().putSetting(SettingEntity("eq_preset", "rock"))
        val expected = EqCurve.fromDeviceBands(old, bands.centersHz, bands.range)
        val p = LocalPrefs(db, scope, readEqBands = { bands })
        p.eq.await(EqSettings(preset = EqPreset.Rock, custom = expected))
        assertEquals(old.joinToString(","), db.prefs().settingNow("eq_custom"))
        LocalPrefs(db, scope, readEqBands = { error("an existing curve does not probe the device") })
            .eq.await(EqSettings(preset = EqPreset.Rock, custom = expected))
        p.setEqCustom(listOf(2_000, -3_000))
        p.eq.await(EqSettings(preset = EqPreset.Custom, custom = listOf(1500, -1500) + List(8) { 0 }))
        assertEquals(old.joinToString(","), db.prefs().settingNow("eq_custom"))
    }

    @Test
    fun fallbackIsOnlyForTheKnownFiveBandLayout(): Unit = runBlocking {
        db.prefs().putSetting(SettingEntity("eq_custom", "600,0,-400,0,200"))
        val expected = EqCurve.fromDeviceBands(
            listOf(600, 0, -400, 0, 200), listOf(60f, 230f, 910f, 3_600f, 14_000f), -1500..1500,
        )
        LocalPrefs(db, scope).eq.await(EqSettings(custom = expected))
        db.prefs().putSetting(SettingEntity("eq_curve", "1750,broken,-1700"))
        LocalPrefs(db, scope).eq.await(EqSettings(custom = listOf(1500, 0, -1500) + List(7) { 0 }))
    }

    /** Exactly the format stage 3 wrote: newest first, newline separated. */
    private fun writeStage3(history: List<String>, lightMode: Boolean) {
        legacy.edit()
            .putString("search_history", history.joinToString("\n"))
            .putBoolean("light_mode", lightMode)
            .commit()
    }

    @Test
    fun theLookOfPemutarIsBusurUntilChosenAndIsKept() {
        val p = prefs(withLegacy = false)
        assertEquals(PlayerLook.Arc, p.playerLook.value)
        p.setPlayerLook(PlayerLook.Stage)
        p.playerLook.await(PlayerLook.Stage)
        // Mode ringan stops its movement, the choice stays.
        p.setLightMode(true)
        p.lightMode.await(true)
        prefs(withLegacy = false).playerLook.await(PlayerLook.Stage)
        // From a version that knew more of them.
        runBlocking { db.prefs().putSetting(SettingEntity("player_look", "orbit")) }
        p.playerLook.await(PlayerLook.Arc)
    }

    /** What 1.2.0-beta stored when this look was chosen. Its name on the screen has changed since; the choice stays. */
    @Test
    fun aLookChosenInAnEarlierVersionIsKept() {
        runBlocking { db.prefs().putSetting(SettingEntity("player_look", "stage")) }
        val p = prefs(withLegacy = false)
        p.playerLook.await(PlayerLook.Stage)
        p.setPlayerLook(PlayerLook.Arc)
        p.playerLook.await(PlayerLook.Arc)
        p.setPlayerLook(PlayerLook.Stage)
        p.playerLook.await(PlayerLook.Stage)
        assertEquals("1.2.0-beta still reads it", "stage", runBlocking { db.prefs().settingNow("player_look") })
    }

    @Test
    fun crossfadeDefaultsOnForQueuesOffForPlaylistsAndIsKept() {
        val p = prefs(withLegacy = false)
        assertEquals(true, p.crossfade.value)
        assertEquals(false, p.crossfadeCollections.value)
        assertEquals(false, p.queueFromCollection.value)
        p.setCrossfade(false)
        p.setCrossfadeCollections(true)
        p.setQueueFromCollection(true)
        p.crossfade.await(false)
        p.crossfadeCollections.await(true)
        p.queueFromCollection.await(true)
        // A new start reads the stored choices.
        val again = prefs(withLegacy = false)
        again.crossfade.await(false)
        again.crossfadeCollections.await(true)
        again.queueFromCollection.await(true)
    }

    @Test
    fun dataSaverIsOffUntilTurnedOnAndIsKept() {
        val p = prefs(withLegacy = false)
        assertEquals(false, p.dataSaver.value)
        p.setDataSaver(true)
        p.dataSaver.await(true)
        prefs(withLegacy = false).dataSaver.await(true)
        p.setDataSaver(false)
        p.dataSaver.await(false)
    }

    @Test
    fun stage3ValuesAreMovedAndThenRemoved() {
        writeStage3(listOf("tulus", "hindia", "raisa dua minggu"), lightMode = true)
        val p = prefs()
        p.searchHistory.await(listOf("tulus", "hindia", "raisa dua minggu"))
        p.lightMode.await(true)
        runBlocking { withTimeout(5_000) { while (legacy.contains("search_history")) kotlinx.coroutines.delay(20) } }
        assertFalse(legacy.contains("light_mode"))
    }

    @Test
    fun lightModeIsShownFromTheOldFileBeforeTheDatabaseAnswers() {
        writeStage3(emptyList(), lightMode = true)
        // Initial value comes straight from SharedPreferences: no glass flicker on first start.
        assertEquals(true, prefs().lightMode.value)
    }

    @Test
    fun migrationTwiceDoesNotDuplicateOrReorder() = runBlocking {
        writeStage3(listOf("a", "b"), lightMode = false)
        val p = prefs(withLegacy = false)
        // Simulate a process death after the copy but before the old file was cleared.
        LocalPrefs(db, scope, legacy) { clock.now }.migrateLegacy()
        writeStage3(listOf("a", "b"), lightMode = false)
        LocalPrefs(db, scope, legacy) { clock.now }.migrateLegacy()
        p.searchHistory.await(listOf("a", "b"))
        Unit
    }

    @Test
    fun searchMadeAfterInterruptedMigrationStaysNewest() = runBlocking {
        writeStage3(listOf("a", "b"), lightMode = false)
        val p = prefs(withLegacy = false)
        LocalPrefs(db, scope, legacy) { clock.now }.migrateLegacy()
        clock.tick()
        p.addSearch("b")
        p.searchHistory.await(listOf("b", "a"))
        writeStage3(listOf("a", "b"), lightMode = false)
        LocalPrefs(db, scope, legacy) { clock.now }.migrateLegacy()
        assertEquals(listOf("b", "a"), p.searchHistory.await(listOf("b", "a")))
    }

    @Test
    fun historyIsNewestFirstCaseInsensitiveAndCapped() {
        val p = prefs()
        p.addSearch("hindia")
        clock.tick()
        p.addSearch("  tulus ")
        clock.tick()
        p.addSearch("HINDIA")
        p.searchHistory.await(listOf("HINDIA", "tulus"))
        repeat(30) {
            clock.tick()
            p.addSearch("q$it")
        }
        val capped = runBlocking { withTimeout(5_000) { p.searchHistory.first { it.firstOrNull() == "q29" && it.size == LocalPrefs.MAX_HISTORY } } }
        assertEquals("q10", capped.last())
    }

    @Test
    fun removeClearAndLightModePersist() {
        val p = prefs()
        p.addSearch("a")
        clock.tick()
        p.addSearch("b")
        p.searchHistory.await(listOf("b", "a"))
        p.removeSearch("A")
        p.searchHistory.await(listOf("b"))
        p.clearSearches()
        p.searchHistory.await(emptyList())
        p.setLightMode(true)
        p.lightMode.await(true)
        // A new instance (app restart) reads the same values.
        prefs(withLegacy = false).lightMode.await(true)
    }
}
