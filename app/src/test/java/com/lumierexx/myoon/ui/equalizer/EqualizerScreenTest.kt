// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.equalizer

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.core.playback.EqPreset
import com.lumierexx.myoon.core.playback.EqSettings
import com.lumierexx.myoon.ui.components.GlassEnvironment
import com.lumierexx.myoon.ui.components.LocalGlass
import com.lumierexx.myoon.ui.player.StageScene
import com.lumierexx.myoon.ui.theme.MyoonTheme
import java.io.File
import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h852dp-xhdpi")
class EqualizerScreenTest {
    @get:Rule val rule = createComposeRule()
    private var settings by mutableStateOf(EqSettings(enabled = true))
    private var visible by mutableStateOf(true)
    private val previews = mutableListOf<EqSettings?>()
    private val commits = mutableListOf<List<Int>>()
    private val compare = mutableListOf<Boolean>()
    private val graph get() = rule.onNodeWithTag("equalizer-curve")

    @Before
    fun meetABufferOnThisThread() = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).copyPixelsToBuffer(ByteBuffer.allocate(4))

    private fun open(font: Float = 1f, lightMode: Boolean = false, playing: Boolean = false) {
        val cover = StageScene.drawn(Color.rgb(150, 35, 110), Color.rgb(60, 30, 160))
        rule.setContent {
            val density = Density(LocalDensity.current.density, font)
            CompositionLocalProvider(LocalDensity provides density, LocalGlass provides GlassEnvironment(null, lightMode)) {
                MyoonTheme {
                    EqualizerScreen(
                        settings = settings,
                        onEnabled = { settings = settings.copy(enabled = it) },
                        onPreset = { settings = settings.copy(enabled = true, preset = it) },
                        onCustom = { commits += it; settings = settings.copy(preset = EqPreset.Custom, custom = it) },
                        onRestore = { settings = it },
                        onBass = { settings = settings.copy(bass = it) },
                        onClose = { visible = false },
                        onPreview = previews::add,
                        onCompare = compare::add,
                        artworkUrl = cover,
                        playing = playing,
                        wave = { levels -> levels.fill(0.58f); levels[0] = 0.88f },
                        visible = visible,
                    )
                }
            }
        }
    }

    private fun shot(name: String) {
        val directory = System.getenv("MYOON_EQ_SHOTS") ?: return
        File(directory).mkdirs()
        File(directory, "$name.png").outputStream().use {
            rule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun verticalDragOwnsOneBandAndSavesOnlyWhenLifted() {
        open()
        val before = graph.fetchSemanticsNode().boundsInRoot
        val d = rule.density.density
        graph.performTouchInput {
            down(centerLeft + Offset(width * 0.25f, 0f))
            moveBy(Offset(0f, -22 * d))
            repeat(3) { move() }
            moveBy(Offset(0f, -36 * d))
        }
        assertTrue(commits.isEmpty())
        assertEquals(before, graph.fetchSemanticsNode().boundsInRoot)
        shot("geser")
        graph.performTouchInput { up() }
        assertEquals(listOf(0, 0, 500, 0, 0, 0, 0, 0, 0, 0), commits.single())
    }

    @Test
    fun cancellationAndHorizontalDragDoNotWriteTheSettings() {
        open()
        graph.performTouchInput {
            down(center)
            moveBy(Offset(40f, 0f))
            moveBy(Offset(0f, -60f))
            up()
            down(center)
            moveBy(Offset(0f, -40f))
            moveBy(Offset(0f, -60f))
            cancel()
        }
        assertTrue(commits.isEmpty())
        assertEquals(null, previews.last())
    }

    @Test
    fun accessibleStepAndUndoRestoreThePreviousCustomCurve() {
        val previous = EqSettings(enabled = true, preset = EqPreset.Bass, custom = List(10) { 100 })
        settings = previous
        open()
        rule.onNodeWithContentDescription("125 Hz").performSemanticsAction(SemanticsActions.SetProgress) { it(4.5f) }
        assertEquals(450, commits.single()[2])
        rule.onNodeWithText("Urungkan").performClick()
        assertEquals(previous, settings)
    }

    @Test
    fun anOffEqualizerCanBeEnabledWithAPreset() {
        settings = EqSettings()
        open()
        shot("mati")
        rule.onNodeWithText("Bass", substring = false).performClick()
        assertTrue(settings.enabled)
        assertEquals(EqPreset.Bass, settings.preset)
    }

    @Test
    fun holdingAndClosingAlwaysReleaseTheComparison() {
        open()
        val original = rule.onNodeWithText("Tahan: suara asli")
        original.performTouchInput { down(center) }
        assertEquals(true, compare.last())
        original.performTouchInput { up() }
        assertEquals(false, compare.last())
        original.performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertEquals(true, compare.last())
        rule.runOnIdle { visible = false }
        rule.waitForIdle()
        assertFalse(compare.last())
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun selectedPresetIsVisibleOnANarrowScreen() {
        settings = EqSettings(enabled = true, preset = EqPreset.Custom)
        open()
        rule.onNodeWithText("Kustom").assertIsDisplayed()
        shot("320")
    }

    @Test
    @Config(qualifiers = "w852dp-h393dp-land-xhdpi")
    fun landscapeShowsTheGraphAndTheControls() {
        open()
        graph.assertIsDisplayed()
        rule.onNodeWithText("Normal").assertIsDisplayed()
        shot("mendatar")
    }

    @Test
    fun largeTextShowsTheGraph() {
        open(font = 2f)
        graph.assertIsDisplayed()
        shot("huruf-2")
    }

    @Test
    fun lightModeShowsTheStaticLine() {
        open(lightMode = true, playing = true)
        graph.assertIsDisplayed()
        shot("ringan")
    }

    @Test
    fun soundLightCanBeRenderedWithTheCover() {
        open(playing = true)
        graph.assertIsDisplayed()
        if (System.getenv("MYOON_EQ_SHOTS") != null) {
            rule.mainClock.autoAdvance = false
            repeat(25) {
                Thread.sleep(40)
                rule.mainClock.advanceTimeBy(80)
            }
            shot("biasa")
        }
    }
}
