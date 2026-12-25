// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.search

import com.lumierexx.myoon.ui.components.pressClickable
import com.lumierexx.myoon.ui.components.PressScale

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.core.search.SearchScope
import com.lumierexx.myoon.ui.components.FilterChip
import com.lumierexx.myoon.ui.components.glassControl
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.lumierexx.myoon.core.model.CatalogItem
import com.lumierexx.myoon.ui.browse.catalogItems
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import com.lumierexx.myoon.ui.components.AccountButton
import com.lumierexx.myoon.ui.components.BackgroundWaves
import com.lumierexx.myoon.ui.components.IconButton48
import com.lumierexx.myoon.ui.components.PageHeader
import com.lumierexx.myoon.ui.components.RowDivider
import com.lumierexx.myoon.ui.components.SectionHeading
import com.lumierexx.myoon.ui.components.SkeletonBlock
import com.lumierexx.myoon.ui.components.StatePanel
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.components.TrackRow
import com.lumierexx.myoon.ui.components.WaveSets
import com.lumierexx.myoon.ui.library.trackMenu
import com.lumierexx.myoon.ui.components.failureText
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Radius
import com.lumierexx.myoon.ui.theme.Space

/** Cari: graphite search field, then history, suggestions, results or a state panel. */
@Composable
fun SearchScreen(
    state: SearchUiState,
    currentTrackId: String?,
    onQueryChange: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onRetry: () -> Unit,
    onRemoveHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    onPlay: (List<Track>, Int) -> Unit,
    onAccount: () -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
    onScope: (SearchScope) -> Unit = {},
    onOpen: (CatalogItem) -> Unit = {},
    /** Opened by the "Cari lagu" shortcut: the keyboard comes up at once. */
    focusField: Boolean = false,
    onFieldFocused: () -> Unit = {},
) {
    val field = rememberTextFieldState(state.query)
    val focus = LocalFocusManager.current
    LaunchedEffect(field) { snapshotFlow { field.text.toString() }.collect(onQueryChange) }

    val fieldFocus = remember { FocusRequester() }
    LaunchedEffect(focusField) {
        if (!focusField) return@LaunchedEffect
        // The field must be on screen first.
        withFrameNanos { }
        runCatching { fieldFocus.requestFocus() }
        onFieldFocused()
    }

    val submit: (String) -> Unit = { text ->
        field.setTextAndPlaceCursorAtEnd(text)
        focus.clearFocus()
        onSubmit(text)
    }

    val listState = rememberLazyListState()
    Box(modifier.fillMaxSize()) {
        BackgroundWaves(WaveSets.Two220, areaHeight = 360.dp, svgHeight = 220.dp, opacity = 0.16f, modifier = Modifier.statusBarsPadding(), animate = !listState.isScrollInProgress)
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(bottom = bottomPadding),
        ) {
            item(key = "header") {
                PageHeader(stringResource(R.string.search_title)) { AccountButton(onAccount) }
            }
            item(key = "field") {
                SearchField(field, onSubmit = { submit(field.text.toString()) }, onVoice = submit, focus = fieldFocus)
                Spacer(Modifier.height(Space.lg))
            }
            // Chips once a search ran: Semua (songs and uploads), one kind of song, or pages.
            val c0 = state.content
            if (c0 !is SearchContent.History && c0 !is SearchContent.Suggestions) {
                item(key = "scopes") {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Space.page).padding(bottom = Space.md),
                        horizontalArrangement = Arrangement.spacedBy(Space.sm),
                    ) {
                        SearchScopes.forEach { (sc, label) -> FilterChip(stringResource(label), sc == state.scope) { onScope(sc) } }
                    }
                }
            }
            when (val c = state.content) {
                is SearchContent.History -> history(c.items, submit, onRemoveHistory, onClearHistory)
                is SearchContent.Suggestions -> suggestions(c.items, submit)
                SearchContent.Loading -> item(key = "loading") { LoadingSkeleton() }
                is SearchContent.Results -> results(c.tracks, currentTrackId, onPlay)
                is SearchContent.Items -> catalogItems(c.items, onOpen)
                SearchContent.Empty -> item(key = "empty") {
                    StatePanel(
                        Symbols.SearchOff,
                        stringResource(R.string.search_empty_title),
                        stringResource(R.string.search_empty_body),
                        Modifier.padding(horizontal = Space.page).liveRegionPolite(),
                    )
                }
                is SearchContent.Failed -> item(key = "failed") { FailurePanel(c.reason, onRetry) }
            }
        }
    }
}

private val SearchScopes = listOf(
    SearchScope.All to R.string.search_scope_all,
    SearchScope.Songs to R.string.search_scope_songs,
    SearchScope.Videos to R.string.search_scope_videos,
    SearchScope.Albums to R.string.search_scope_albums,
    SearchScope.Artists to R.string.search_scope_artists,
    SearchScope.Playlists to R.string.search_scope_playlists,
)

private fun Modifier.liveRegionPolite() = semantics { liveRegion = LiveRegionMode.Polite }

/** `searchbar-standard`: #121214, 1 dp outline (silver when focused), 48 dp: search · input · clear · mic. */
@Composable
private fun SearchField(field: TextFieldState, onSubmit: () -> Unit, onVoice: (String) -> Unit, focus: FocusRequester) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val border by animateColorAsState(if (focused) MyoonColors.Primary else MyoonColors.Outline, label = "searchBorder")
    val a11y = stringResource(R.string.search_a11y)
    Row(
        Modifier
            .padding(horizontal = Space.page)
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .glassControl(CircleShape, outline = border)
            .then(if (focused) Modifier.border(1.dp, border, CircleShape) else Modifier)
            .padding(horizontal = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        Icon(Symbols.Search, null, tint = MyoonColors.TextSecondary, modifier = Modifier.padding(start = Space.sm).size(20.dp))
        // The design's <input> keeps its own 12 dp inline padding.
        Box(Modifier.weight(1f).padding(horizontal = Space.md, vertical = Space.md), contentAlignment = Alignment.CenterStart) {
            if (field.text.isEmpty()) {
                Text(
                    stringResource(R.string.search_placeholder),
                    style = MyoonType.BodyMd,
                    color = MyoonColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                state = field,
                textStyle = MyoonType.BodyMd.copy(color = MyoonColors.TextPrimary),
                cursorBrush = SolidColor(MyoonColors.Primary),
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Search),
                onKeyboardAction = { onSubmit() },
                interactionSource = interaction,
                modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = a11y },
            )
        }
        if (field.text.isNotEmpty()) {
            IconButton48(Symbols.Close, stringResource(R.string.search_clear), { field.setTextAndPlaceCursorAtEnd("") })
        }
        VoiceSearchButton(onResult = onVoice)
    }
}

/** Mic: the system speech recognizer. Hidden when the device has none. */
@Composable
private fun VoiceSearchButton(onResult: (String) -> Unit) {
    val context = LocalContext.current
    val prompt = stringResource(R.string.search_voice_prompt)
    val intent = remember(prompt) {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
    }
    val available = remember { intent.resolveActivity(context.packageManager) != null }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(onResult)
        }
    }
    if (available) IconButton48(Symbols.Mic, stringResource(R.string.search_voice), { launcher.launch(intent) })
}

private fun LazyListScope.history(
    items: List<String>,
    onPick: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClearAll: () -> Unit,
) {
    if (items.isEmpty()) return
    item(key = "historyHeader") {
        Row(
            Modifier.padding(horizontal = Space.page).fillMaxWidth().padding(bottom = Space.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionHeading(stringResource(R.string.search_history_title), Modifier.weight(1f))
            Box(Modifier.heightIn(min = 48.dp).pressClickable(onClick = onClearAll), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.search_history_clear_all), style = MyoonType.LabelMd, color = MyoonColors.TextSecondary)
            }
        }
    }
    itemsIndexed(items, key = { _, q -> "h:$q" }) { i, q ->
        Column(Modifier.padding(horizontal = Space.page)) {
            if (i > 0) RowDivider()
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = Space.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier.weight(1f).heightIn(min = 48.dp).pressClickable(pressedScale = PressScale.Wide) { onPick(q) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.md),
                ) {
                    Icon(Symbols.History, null, tint = MyoonColors.TextSecondary, modifier = Modifier.size(20.dp))
                    Text(q, style = MyoonType.BodyMd, color = MyoonColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton48(Symbols.Close, stringResource(R.string.search_history_remove, q), { onRemove(q) }, iconSize = 18.dp)
            }
        }
    }
}

private fun LazyListScope.suggestions(items: List<String>, onPick: (String) -> Unit) {
    if (items.isEmpty()) return
    item(key = "suggestHeader") {
        SectionHeading(stringResource(R.string.search_suggestions_title), Modifier.padding(horizontal = Space.page).padding(bottom = Space.sm))
    }
    itemsIndexed(items, key = { _, q -> "s:$q" }) { i, q ->
        Column(Modifier.padding(horizontal = Space.page)) {
            if (i > 0) RowDivider()
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .pressClickable(pressedScale = PressScale.Wide) { onPick(q) }
                    .padding(vertical = Space.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                Icon(Symbols.Search, null, tint = MyoonColors.TextSecondary, modifier = Modifier.size(20.dp))
                Text(q, style = MyoonType.BodyMd, color = MyoonColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private fun LazyListScope.results(
    tracks: List<Track>,
    currentTrackId: String?,
    onPlay: (List<Track>, Int) -> Unit,
) {
    itemsIndexed(tracks, key = { _, t -> "r:${t.id.value}" }) { i, t ->
        Column(Modifier.padding(horizontal = Space.page)) {
            if (i > 0) RowDivider()
            TrackRow(
                track = t,
                onClick = { onPlay(tracks, i) },
                isCurrent = t.id.value == currentTrackId,
                menu = trackMenu(t),
            )
        }
    }
}

/** Loading skeleton: a 48 dp bar and two placeholder rows, pulsing. */
@Composable
private fun LoadingSkeleton() {
    val label = stringResource(R.string.search_loading)
    Column(
        Modifier.padding(horizontal = Space.page).semantics { contentDescription = label },
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        SkeletonBlock(Modifier.fillMaxWidth().height(48.dp), RoundedCornerShape(Radius.lg))
        repeat(2) { i ->
            Row(
                Modifier.padding(vertical = Space.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                SkeletonBlock(Modifier.size(48.dp), RoundedCornerShape(Radius.sm))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    SkeletonBlock(Modifier.fillMaxWidth(if (i == 0) 0.66f else 0.75f).height(16.dp), RoundedCornerShape(Radius.xs))
                    SkeletonBlock(Modifier.fillMaxWidth(if (i == 0) 0.5f else 0.33f).height(12.dp), RoundedCornerShape(Radius.xs))
                }
            }
        }
    }
}

@Composable
private fun FailurePanel(reason: Reason, onRetry: () -> Unit) {
    val text = failureText(reason, forSearch = true)
    StatePanel(
        icon = text.icon,
        title = stringResource(text.title),
        body = stringResource(text.body),
        iconTint = MyoonColors.Error,
        action = stringResource(R.string.action_retry) to onRetry,
        modifier = Modifier.padding(horizontal = Space.page).liveRegionPolite(),
    )
}
