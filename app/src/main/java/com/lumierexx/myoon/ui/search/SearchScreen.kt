// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.search

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.ui.components.MyoonIconButton
import com.lumierexx.myoon.ui.components.MyoonIcons
import com.lumierexx.myoon.ui.components.TrackRow
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType

/**
 * Cari. Stage 2B searches the test audio only. Mood tiles, search history
 * and voice search come with stage 3, when they can actually work.
 */
@Composable
fun SearchScreen(
    query: String,
    results: List<Track>,
    currentId: String?,
    contentPadding: PaddingValues,
    onPlay: (List<Track>, Int) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        item {
            Text(
                stringResource(R.string.search_title),
                style = MyoonType.ScreenTitle,
                color = MyoonColors.OnBackground,
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 20.dp),
            )
        }
        when {
            query.isBlank() -> item {
                Text(
                    stringResource(R.string.search_test_hint),
                    style = MyoonType.ListArtist,
                    color = MyoonColors.OnBackgroundMuted,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
            results.isEmpty() -> item {
                Text(
                    stringResource(R.string.search_no_results, query.trim()),
                    style = MyoonType.ListArtist,
                    color = MyoonColors.OnBackgroundMuted,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
            else -> itemsIndexed(results, key = { _, t -> t.id.value }) { index, track ->
                TrackRow(
                    title = track.title,
                    artist = track.artist,
                    active = track.id.value == currentId,
                    onClick = { onPlay(results, index) },
                )
            }
        }
    }
}

/** The search field that takes the place of the player row inside the dock. */
@Composable
fun DockSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    focusRequester: FocusRequester,
) {
    val focus = LocalFocusManager.current
    val fieldState = rememberTextFieldState(query)
    LaunchedEffect(fieldState) {
        snapshotFlow { fieldState.text.toString() }.collect { onQueryChange(it) }
    }
    val placeholder = stringResource(R.string.search_placeholder)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .border(1.dp, MyoonColors.Track, RoundedCornerShape(28.dp))
            .padding(start = 18.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(MyoonIcons.Search, contentDescription = null, tint = MyoonColors.OnBackgroundMuted, modifier = Modifier.size(22.dp))
        Box(
            Modifier
                .weight(1f)
                .padding(start = 14.dp, end = 8.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (fieldState.text.isEmpty()) {
                Text(placeholder, style = MyoonType.Body.copy(fontSize = MyoonType.DockTitle.fontSize * 1.2f), color = MyoonColors.OnBackgroundMuted, maxLines = 1)
            }
            BasicTextField(
                state = fieldState,
                lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = MyoonType.Body.copy(fontSize = MyoonType.DockTitle.fontSize * 1.2f, color = MyoonColors.OnBackground),
                cursorBrush = SolidColor(MyoonColors.Accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                onKeyboardAction = { focus.clearFocus() },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .semantics { contentDescription = placeholder },
            )
        }
        if (fieldState.text.isNotEmpty()) {
            MyoonIconButton(Icons.Rounded.Close, stringResource(R.string.search_clear), onClick = { fieldState.clearText() })
        }
    }
}
