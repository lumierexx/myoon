// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.ui.components.AccountButton
import com.lumierexx.myoon.ui.components.BackgroundWaves
import com.lumierexx.myoon.ui.components.PageHeader
import com.lumierexx.myoon.ui.components.RowDivider
import com.lumierexx.myoon.ui.components.SectionHeading
import com.lumierexx.myoon.ui.components.StatePanel
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.components.TrackRow
import com.lumierexx.myoon.ui.components.WaveSets
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Space
import java.time.LocalTime

/** Greeting by local time of day ("Selamat malam"). No account name: Myōon works without login. */
@Composable
fun greeting(now: LocalTime = LocalTime.now()): String = stringResource(
    when (now.hour) {
        in 4..10 -> R.string.greeting_morning
        in 11..14 -> R.string.greeting_afternoon
        in 15..17 -> R.string.greeting_evening
        else -> R.string.greeting_night
    },
)

/**
 * Beranda. Its shelves (recently played, liked, recommendations) need the
 * history of stage 4 and arrive in stage 5; until then it shows the header,
 * the debug-only test tones, or an empty state with one action.
 */
@Composable
fun HomeScreen(
    testTracks: List<Track>,
    currentTrackId: String?,
    onPlay: (List<Track>, Int) -> Unit,
    onEnqueue: (Track) -> Unit,
    onAccount: () -> Unit,
    onSearch: () -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize()) {
        BackgroundWaves(WaveSets.Three240, areaHeight = 380.dp, svgHeight = 240.dp, opacity = 0.18f, modifier = Modifier.statusBarsPadding())
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(bottom = bottomPadding),
        ) {
            item(key = "header") {
                // "Myōon" as Figtree text (page heading), greeting underneath.
                PageHeader(stringResource(R.string.app_name), subtitle = greeting()) { AccountButton(onAccount) }
            }
            if (testTracks.isEmpty()) {
                item(key = "empty") {
                    StatePanel(
                        icon = Symbols.MusicNote,
                        title = stringResource(R.string.home_empty_title),
                        body = stringResource(R.string.home_empty_body),
                        action = stringResource(R.string.home_empty_action) to onSearch,
                        modifier = Modifier.padding(horizontal = Space.page),
                    )
                }
            } else {
                item(key = "testHeader") {
                    Column(Modifier.padding(horizontal = Space.page).padding(top = Space.md, bottom = Space.sm)) {
                        SectionHeading(stringResource(R.string.section_test_audio))
                        Text(stringResource(R.string.test_audio_hint), style = MyoonType.ArtistName, color = MyoonColors.TextSecondary)
                    }
                }
                itemsIndexed(testTracks, key = { _, t -> t.id.value }) { i, t ->
                    Column(Modifier.padding(horizontal = Space.page)) {
                        if (i > 0) RowDivider()
                        TrackRow(
                            track = t,
                            onClick = { onPlay(testTracks, i) },
                            isCurrent = t.id.value == currentTrackId,
                            menu = listOf(stringResource(R.string.action_enqueue) to { onEnqueue(t) }),
                        )
                    }
                }
            }
        }
    }
}
