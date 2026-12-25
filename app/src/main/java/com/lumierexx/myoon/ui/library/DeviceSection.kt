// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.library

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.lumierexx.myoon.R
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.data.device.DeviceMusic
import com.lumierexx.myoon.data.device.DeviceSong
import com.lumierexx.myoon.ui.components.FilterChip
import com.lumierexx.myoon.ui.components.RowDivider
import com.lumierexx.myoon.ui.components.StatePanel
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.components.TrackRow
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Space
import java.util.Locale

/** How "Di perangkat" is grouped; a grouping is offered only when the files carry that data. */
enum class DeviceGroup(val label: Int) {
    Songs(R.string.device_group_songs),
    Artist(R.string.device_group_artist),
    Album(R.string.device_group_album),
    Folder(R.string.device_group_folder),
}

/** Permission state of "Di perangkat" and the one way to ask (or to go to Settings). */
class DeviceAccess(val granted: Boolean, val canAsk: Boolean, val request: () -> Unit, val openSettings: () -> Unit)

private fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

/**
 * Asks for audio access only when "Di perangkat" is opened and it was never asked
 * before ([asked] is stored). Later the panel offers to ask again (while Android still
 * allows it) or to open the app's settings.
 */
@Composable
fun rememberDeviceAccess(asked: Boolean, onAsked: () -> Unit): DeviceAccess {
    val context = LocalContext.current
    val device = context.appGraph.deviceMusic
    var granted by remember { mutableStateOf(device.hasPermission()) }
    var tick by remember { mutableStateOf(0) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        tick++
        if (ok) device.refresh()
    }
    // Allowed (or taken back) in the system settings meanwhile.
    LifecycleResumeEffect(device) {
        val now = device.hasPermission()
        if (now && !granted) device.refresh()
        granted = now
        tick++
        onPauseOrDispose { }
    }
    val activity = context.activity()
    val canAsk = remember(tick, asked) {
        !asked || activity?.shouldShowRequestPermissionRationale(DeviceMusic.PERMISSION) == true
    }
    return DeviceAccess(
        granted = granted,
        canAsk = canAsk,
        request = {
            onAsked()
            launcher.launch(DeviceMusic.PERMISSION)
        },
        openSettings = {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        },
    )
}

/** Groups offered for these songs: songs always, the others when some file has the data. */
fun deviceGroups(songs: List<DeviceSong>): List<DeviceGroup> = buildList {
    add(DeviceGroup.Songs)
    if (songs.any { it.track.artist.isNotBlank() }) add(DeviceGroup.Artist)
    if (songs.any { !it.track.album.isNullOrBlank() }) add(DeviceGroup.Album)
    if (songs.mapNotNull { it.folder }.distinct().size > 1) add(DeviceGroup.Folder)
}

/** "Di perangkat": permission panel, or the songs (searchable, sorted, grouped). */
fun LazyListScope.deviceSection(
    access: DeviceAccess,
    songs: List<DeviceSong>?,
    group: DeviceGroup,
    onGroup: (DeviceGroup) -> Unit,
    query: String,
    byName: Boolean,
    currentTrackId: String?,
    actions: CollectionActions,
) {
    if (!access.granted) {
        item(key = "device-permission") {
            StatePanel(
                Symbols.LibraryMusic,
                stringResource(R.string.device_permission_title),
                stringResource(R.string.device_permission_body),
                Modifier.padding(horizontal = Space.page),
                action = if (access.canAsk) stringResource(R.string.device_permission_allow) to access.request
                else stringResource(R.string.device_permission_settings) to access.openSettings,
            )
        }
        return
    }
    if (songs == null) {
        item(key = "device-loading") {
            Text(
                stringResource(R.string.device_loading),
                style = MyoonType.ArtistName,
                color = MyoonColors.TextSecondary,
                modifier = Modifier.padding(horizontal = Space.page).padding(top = Space.xl),
            )
        }
        return
    }
    if (songs.isEmpty()) {
        item(key = "device-empty") {
            StatePanel(
                Symbols.LibraryMusic,
                stringResource(R.string.device_empty_title),
                stringResource(R.string.device_empty_body),
                Modifier.padding(horizontal = Space.page),
            )
        }
        return
    }
    val groups = deviceGroups(songs)
    if (groups.size > 1) {
        item(key = "device-groups") {
            Row(
                Modifier.padding(top = Space.md).horizontalScroll(rememberScrollState()).padding(horizontal = Space.page),
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                groups.forEach { g -> FilterChip(stringResource(g.label), g == group) { onGroup(g) } }
            }
        }
    }
    val q = query.trim()
    val shown = songs
        .filter { s ->
            q.isEmpty() || s.track.title.contains(q, true) || s.track.artist.contains(q, true) ||
                s.track.album?.contains(q, true) == true || s.folder?.contains(q, true) == true
        }
        .let { list -> if (byName) list.sortedBy { it.track.title.lowercase(Locale.ROOT) } else list }
    if (shown.isEmpty()) {
        item(key = "device-nomatch") {
            Text(
                stringResource(R.string.collection_no_match, q),
                style = MyoonType.BodyMd,
                color = MyoonColors.TextSecondary,
                modifier = Modifier.padding(horizontal = Space.page).padding(top = Space.xl),
            )
        }
        return
    }
    val active = if (group in groups) group else DeviceGroup.Songs
    val sections: List<Pair<String?, List<Track>>> = when (active) {
        DeviceGroup.Songs -> listOf(null to shown.map { it.track })
        DeviceGroup.Artist -> shown.groupBy { it.track.artist.ifBlank { "" } }.entries
            .sortedBy { it.key.lowercase(Locale.ROOT) }.map { it.key to it.value.map(DeviceSong::track) }
        DeviceGroup.Album -> shown.groupBy { it.track.album.orEmpty() }.entries
            .sortedBy { it.key.lowercase(Locale.ROOT) }.map { it.key to it.value.map(DeviceSong::track) }
        DeviceGroup.Folder -> shown.groupBy { it.folder.orEmpty() }.entries
            .sortedBy { it.key.lowercase(Locale.ROOT) }.map { it.key to it.value.map(DeviceSong::track) }
    }
    sections.forEachIndexed { n, (title, tracks) ->
        if (title != null) {
            item(key = "device-h:$n:$title") {
                Text(
                    title.ifBlank { stringResource(R.string.device_unknown) },
                    style = MyoonType.LabelMd,
                    color = MyoonColors.TextSecondary,
                    modifier = Modifier.padding(horizontal = Space.page).padding(top = Space.xl).semantics { heading() },
                )
            }
        }
        itemsIndexed(tracks, key = { _, t -> "device:$n:${t.id.value}" }) { i, t ->
            Column(Modifier.padding(horizontal = Space.page).padding(top = if (i == 0) Space.sm else 0.dp)) {
                if (i > 0) RowDivider()
                TrackRow(
                    track = t,
                    onClick = { actions.play(tracks, i) },
                    isCurrent = t.id.value == currentTrackId,
                    menu = trackMenu(t),
                    showDuration = true,
                )
            }
        }
    }
}
