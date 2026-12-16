// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.ui.components.DockTab
import com.lumierexx.myoon.ui.components.FloatingDock
import com.lumierexx.myoon.ui.components.MiniPlayerState
import com.lumierexx.myoon.ui.components.WavySeekBar
import com.lumierexx.myoon.ui.theme.MyoonTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Semantics TalkBack reads, plus layout at the largest font scale (2.0). */
@RunWith(AndroidJUnit4::class)
class AccessibilityTest {
    @get:Rule val rule = createComposeRule()

    private val mini = MiniPlayerState("Nada Uji Tiga (panjang)", "Myōon Lab", artworkUrl = null, isPlaying = true, isBuffering = false)

    private fun setDock(fontScale: Float = 1f, selected: DockTab = DockTab.Home, onSelect: (DockTab) -> Unit = {}) {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                MyoonTheme {
                    Box {
                        FloatingDock(
                            tabs = DockTab.entries,
                            selected = selected,
                            onSelect = onSelect,
                            miniPlayer = mini,
                            onTogglePlay = {},
                            onNext = {},
                            onOpenPlayer = {},
                        )
                    }
                }
            }
        }
    }

    @Test
    fun dockTabsAreSelectableTabsWithLabels() {
        var picked: DockTab? = null
        setDock(onSelect = { picked = it })
        rule.onNodeWithText("Beranda").assertIsSelected()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
        rule.onNodeWithText("Cari").assertIsNotSelected().performClick()
        assertEquals(DockTab.Search, picked)
        // Koleksi (stage 4) and Auto-DJ (stage 8) are not shown until they work.
        assertEquals(0, rule.onAllNodesWithText("Koleksi").fetchSemanticsNodes().size)
        assertEquals(0, rule.onAllNodesWithText("Auto-DJ").fetchSemanticsNodes().size)
    }

    @Test
    fun dockControlsHaveLabelsAnd48dpTargets() {
        setDock()
        rule.onNodeWithContentDescription("Jeda lagu").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        rule.onNodeWithContentDescription("Lagu berikutnya").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        rule.onNodeWithText("Beranda").assertHeightIsAtLeast(48.dp)
        rule.onNodeWithText("Sedang diputar").assertIsDisplayed()
    }

    @Test
    fun dockStillShowsEverythingAtFontScale2() {
        setDock(fontScale = 2f)
        listOf("Beranda", "Cari").forEach { rule.onNodeWithText(it).assertIsDisplayed() }
        rule.onNodeWithContentDescription("Jeda lagu").assertIsDisplayed()
        rule.onNodeWithContentDescription("Lagu berikutnya").assertIsDisplayed()
    }

    @Test
    fun playerSeekBarIsAdjustableWithValueAndTouchTarget() {
        var progress by mutableFloatStateOf(0.1f)
        var seeks by mutableIntStateOf(0)
        rule.setContent {
            MyoonTheme {
                WavySeekBar(
                    progress = progress,
                    onSeek = {
                        progress = it
                        seeks++
                    },
                    description = "Posisi pemutaran",
                    valueText = "${(progress * 100).toInt()} persen",
                )
            }
        }
        val node = rule.onNodeWithContentDescription("Posisi pemutaran")
        node.assertHeightIsAtLeast(48.dp)
            .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "10 persen"))
        node.performSemanticsAction(SemanticsActions.SetProgress) { check(it(0.5f)) }
        rule.waitForIdle()
        assertEquals(1, seeks)
        node.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "50 persen"))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo(0.5f, 0f..1f)))
    }
}
