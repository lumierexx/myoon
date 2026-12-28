// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.core.discover.Mixer
import com.lumierexx.myoon.core.discover.Unwanted
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.ui.components.BackHeader
import com.lumierexx.myoon.ui.components.IconButton48
import com.lumierexx.myoon.ui.components.OneLine
import com.lumierexx.myoon.ui.components.StatePanel
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.components.TopTint
import com.lumierexx.myoon.ui.components.screenOver
import com.lumierexx.myoon.ui.components.shown
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Space

/** "Jangan sarankan lagi": this song, or everything by its artist. Open while there is a [track]. */
@Composable
fun NotSuggestSheet(track: Track?, onPick: (Unwanted) -> Unit, onDismiss: () -> Unit) {
    MyoonSheet(track, onDismiss) { shown ->
        val name = shown.shown
        val artist = Mixer.primaryArtist(name.artist)
        SheetFrame(stringResource(R.string.not_suggest), onDismiss) {
            Text(stringResource(R.string.not_suggest_body), style = MyoonType.BodyMd, color = MyoonColors.TextSecondary)
            Column {
                SheetRow(Symbols.MusicNote, stringResource(R.string.not_suggest_song, name.title), { onPick(Unwanted.Song(shown)) })
                if (artist.isNotBlank()) {
                    SheetRow(Symbols.Person, stringResource(R.string.not_suggest_artist, artist), { onPick(Unwanted.Artist(artist)) })
                }
            }
        }
    }
}

/** Profil → "Tidak disarankan": every song and artist on the list, each with a way off it. */
@Composable
fun NotSuggestedScreen(entries: List<Unwanted>, onAllow: (Unwanted) -> Unit, onBack: () -> Unit, bottomPadding: Dp, modifier: Modifier = Modifier, topTint: () -> Color) {
    Box(modifier.fillMaxSize().background(MyoonColors.Surface).screenOver(stringResource(R.string.not_suggested_title))) {
        TopTint(topTint)
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = bottomPadding)) {
            item { BackHeader(stringResource(R.string.not_suggested_title), onBack) }
            if (entries.isEmpty()) {
                item {
                    StatePanel(
                        Symbols.Check,
                        stringResource(R.string.not_suggested_empty_title),
                        stringResource(R.string.not_suggested_empty_body),
                        Modifier.padding(horizontal = Space.page),
                    )
                }
                return@LazyColumn
            }
            item {
                Text(
                    stringResource(R.string.not_suggested_body),
                    style = MyoonType.BodyMd,
                    color = MyoonColors.TextSecondary,
                    modifier = Modifier.padding(horizontal = Space.page).padding(bottom = Space.md),
                )
            }
            items(entries) { entry ->
                when (entry) {
                    is Unwanted.Song -> Entry(entry.track.shown.title, stringResource(R.string.not_suggested_song, entry.track.shown.artist)) { onAllow(entry) }
                    is Unwanted.Artist -> Entry(entry.name, stringResource(R.string.not_suggested_artist)) { onAllow(entry) }
                }
            }
        }
    }
}

@Composable
private fun Entry(name: String, about: String, onAllow: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = Space.page, end = Space.page - Space.md).padding(vertical = Space.sm),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(Space.md),
) {
    Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
        OneLine(name, MyoonType.SongTitle, MyoonColors.TextPrimary)
        OneLine(about, MyoonType.ArtistName, MyoonColors.TextSecondary)
    }
    IconButton48(Symbols.Close, stringResource(R.string.a11y_suggest_again, name), onAllow)
}

/** "2 lagu · 1 artis". */
@Composable
internal fun notSuggestedCount(entries: List<Unwanted>): String {
    val songs = entries.count { it is Unwanted.Song }
    val artists = entries.size - songs
    return listOfNotNull(
        songs.takeIf { it > 0 }?.let { songCount(it) },
        artists.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.artist_count, it, it) },
    ).joinToString(" · ")
}
