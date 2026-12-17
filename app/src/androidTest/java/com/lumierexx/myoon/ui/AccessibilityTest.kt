// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.test.hasText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.width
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Semantics TalkBack reads, plus layout at the largest font scale (2.0). */
@RunWith(AndroidJUnit4::class)
class AccessibilityTest {
    @get:Rule val rule = createComposeRule()

    private val mini = MiniPlayerState("Nada Uji Tiga (panjang)", "Myōon Lab", artworkUrl = null, isPlaying = true, isBuffering = false)

    private fun setDock(
        fontScale: Float = 1f,
        selected: DockTab = DockTab.Home,
        width: Dp? = null,
        onSelect: (DockTab) -> Unit = {},
    ) {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                MyoonTheme {
                    Box(if (width != null) Modifier.width(width) else Modifier) {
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
        rule.onNodeWithText("Koleksi").assertIsNotSelected()
        // Auto-DJ (stage 6) is not shown until it works.
        assertEquals(0, rule.onAllNodesWithText("Auto-DJ").fetchSemanticsNodes().size)
    }

    /**
     * The design dock is `grid-cols-4` at most 369 dp wide: each item gets (369 - 2 * 4) / 4 dp.
     * Three items in three quarters of that width get the same cell, so this checks that the
     * labels still fit when Auto-DJ joins as the fourth menu, at a large font scale.
     */
    @Test
    fun dockItemsShareWidthAndLabelsFitAFourColumnCell() {
        val cell = (369.dp - 8.dp) / 4
        setDock(fontScale = 1.3f, width = cell * 3 + 8.dp)
        val widths = listOf("Beranda", "Cari", "Koleksi").map { label ->
            val tab = rule.onNode(hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            val layouts = mutableListOf<TextLayoutResult>()
            rule.onNodeWithText(label).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertFalse("$label is cut off", layouts.single().hasVisualOverflow)
            tab.fetchSemanticsNode().size.width
        }
        assertTrue("dock items differ in width: $widths", widths.max() - widths.min() <= 1)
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
