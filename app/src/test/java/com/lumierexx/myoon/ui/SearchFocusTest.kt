// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui

import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.ui.search.SearchContent
import com.lumierexx.myoon.ui.search.SearchScreen
import com.lumierexx.myoon.ui.search.SearchUiState
import com.lumierexx.myoon.ui.theme.MyoonTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SearchFocusTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun theShortcutPutsTheCursorInTheField() {
        // The background waves never stop moving.
        rule.mainClock.autoAdvance = false
        var done = false
        rule.setContent {
            MyoonTheme {
                SearchScreen(
                    state = SearchUiState(content = SearchContent.History(emptyList())), currentTrackId = null, onQueryChange = {}, onSubmit = {},
                    onRetry = {}, onRemoveHistory = {}, onClearHistory = {}, onPlay = { _, _ -> }, onAccount = {},
                    bottomPadding = 0.dp, focusField = true, onFieldFocused = { done = true },
                )
            }
        }
        rule.mainClock.advanceTimeBy(500)
        rule.onNode(hasSetTextAction()).assertIsFocused()
        assertTrue(done)
    }
}
