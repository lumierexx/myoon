// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur

enum class DockTab(val label: Int, val icon: ImageVector) {
    Home(R.string.tab_home, MyoonIcons.Home),
    Search(R.string.tab_search, MyoonIcons.Search),
    // Auto-DJ is added in stage 8; no menu entry until it works.
    Collection(R.string.tab_collection, MyoonIcons.Collection),
}

data class DockNowPlaying(
    val title: String,
    val artist: String,
    val isPlaying: Boolean,
    val progress: Float,
    val progressText: String,
)

private val DockShape = RoundedCornerShape(24.dp)

/**
 * The single glass panel that combines the mini player and the menu.
 * - [nowPlaying] null hides the player row and the wave.
 * - [searchField] replaces the player row and the wave (Search screen).
 */
@Composable
fun Dock(
    hazeState: HazeState,
    selected: DockTab,
    onSelect: (DockTab) -> Unit,
    nowPlaying: DockNowPlaying?,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onOpenPlayer: () -> Unit,
    modifier: Modifier = Modifier,
    searchField: (@Composable () -> Unit)? = null,
) {
    val glass = HazeBlurStyle {
        // Blur needs RenderEffect (API 31+). Below that: solid #262629.
        blurEnabled(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
        blurRadius(24.dp)
        noiseFactor(0f)
        backgroundColor(MyoonColors.Background)
        colorEffects(listOf(HazeColorEffect.tint(MyoonColors.GlassTranslucent)))
        fallbackColorEffect(HazeColorEffect.tint(MyoonColors.Glass))
    }
    Column(
        modifier
            .fillMaxWidth()
            .clip(DockShape)
            .hazeBlur(input = HazeInput.Sources(hazeState), style = glass)
            .border(1.dp, MyoonColors.Outline, DockShape)
            .padding(horizontal = 10.dp)
            .padding(top = 10.dp, bottom = 10.dp),
    ) {
        if (searchField != null) {
            searchField()
        } else {
            AnimatedVisibility(
                visible = nowPlaying != null,
                enter = fadeIn(tween(200)) + expandVertically(tween(200)),
                exit = fadeOut(tween(150)) + shrinkVertically(tween(150)),
            ) {
                if (nowPlaying != null) {
                    NowPlayingRow(nowPlaying, onTogglePlay, onNext, onOpenPlayer)
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            DockTab.entries.forEach { tab ->
                DockItem(tab, selected == tab, Modifier.weight(1f)) { onSelect(tab) }
            }
        }
    }
}

@Composable
private fun NowPlayingRow(
    np: DockNowPlaying,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onOpenPlayer: () -> Unit,
) {
    val openLabel = stringResource(R.string.action_open_player)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClickLabel = openLabel, role = Role.Button, onClick = onOpenPlayer)
                    .semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(Modifier.size(48.dp))
                Column(Modifier.padding(start = 12.dp, end = 8.dp)) {
                    Text(np.title, style = MyoonType.DockTitle, color = MyoonColors.OnBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(np.artist, style = MyoonType.Small, color = MyoonColors.OnBackgroundMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            PlayButton(np.isPlaying, onTogglePlay, size = 48.dp)
            Spacer(Modifier.width(4.dp))
            MyoonIconButton(Icons.Rounded.SkipNext, stringResource(R.string.action_next), onNext, iconSize = 28.dp)
        }
        WaveProgress(
            progress = np.progress,
            description = stringResource(R.string.a11y_song_progress),
            valueText = np.progressText,
            modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 10.dp, bottom = 4.dp),
        )
    }
}

@Composable
private fun DockItem(tab: DockTab, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val label = stringResource(tab.label)
    Column(
        modifier
            .heightIn(min = 60.dp)
            .clip(RoundedCornerShape(12.dp))
            .selectable(selected = active, role = Role.Tab, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        val color = if (active) MyoonColors.OnBackground else MyoonColors.OnBackgroundMuted
        Icon(tab.icon, contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
        Text(
            label,
            style = if (active) MyoonType.MenuLabelActive else MyoonType.MenuLabel,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}
