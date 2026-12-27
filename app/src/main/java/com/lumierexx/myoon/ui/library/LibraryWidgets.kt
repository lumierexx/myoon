// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.library

import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.RectangleShape
import com.lumierexx.myoon.ui.components.Leaving
import com.lumierexx.myoon.ui.components.shown
import androidx.compose.foundation.LocalIndication
import com.lumierexx.myoon.ui.components.pressScale
import com.lumierexx.myoon.ui.components.rememberPressSource

import com.lumierexx.myoon.ui.components.pressClickable
import com.lumierexx.myoon.ui.components.PressScale

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lumierexx.myoon.R
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.data.Playlist
import com.lumierexx.myoon.ui.components.Artwork
import com.lumierexx.myoon.ui.components.IconButton48
import com.lumierexx.myoon.core.discover.Mixer
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.theme.IconSize
import com.lumierexx.myoon.ui.theme.Motion
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Radius
import com.lumierexx.myoon.ui.theme.Space

/** Song actions available everywhere a song is listed. */
interface TrackActions {
    fun playNext(track: Track)
    fun enqueue(track: Track)
    fun toggleLiked(track: Track)
    /** Opens the "Tambahkan ke Playlist" sheet for [track]. */
    fun addToPlaylist(track: Track)
    /** Opens the artist page of [name]. */
    fun openArtist(name: String) {}
    /** "Jangan sarankan lagi": asks whether it is about [track] or its artist. */
    fun notSuggest(track: Track) {}
}

/** Liked state and song actions, provided once by the app shell. */
class LibraryEnvironment(val likedIds: Set<String>, val actions: TrackActions)

val LocalLibrary = staticCompositionLocalOf<LibraryEnvironment?> { null }

/** The ⋮ menu of a song row: only actions that work. [extra] goes last (e.g. playlist editing). */
@Composable
fun trackMenu(track: Track, extra: List<Pair<String, () -> Unit>> = emptyList()): List<Pair<String, () -> Unit>> {
    val env = LocalLibrary.current ?: return extra
    val liked = track.id.value in env.likedIds
    return listOf(
        stringResource(R.string.action_play_next) to { env.actions.playNext(track) },
        stringResource(R.string.action_enqueue) to { env.actions.enqueue(track) },
        stringResource(if (liked) R.string.action_unlike else R.string.action_like) to { env.actions.toggleLiked(track) },
        stringResource(R.string.action_add_to_playlist) to { env.actions.addToPlaylist(track) },
    ) + listOfNotNull(
        // Local files have no catalog artist page.
        (stringResource(R.string.action_open_artist) to { env.actions.openArtist(Mixer.primaryArtist(track.shown.artist)) })
            .takeIf { track.artist.isNotBlank() && !track.id.value.startsWith("local:") },
        stringResource(R.string.not_suggest) to { env.actions.notSuggest(track) },
    ) + extra
}

@Composable
fun songCount(n: Int): String = pluralStringResource(R.plurals.song_count, n, n)

/** "1 jam 32 mnt" / "4 mnt". */
@Composable
fun totalDuration(ms: Long): String {
    val minutes = ms / 60_000
    return if (minutes >= 60) {
        stringResource(R.string.duration_hours_minutes, minutes / 60, minutes % 60)
    } else {
        stringResource(R.string.duration_minutes, minutes)
    }
}

/** Playlist cover: 2×2 mosaic of its first songs, one cover, or the graphite tile. */
@Composable
fun PlaylistCover(artworks: List<String>, modifier: Modifier, shape: Shape) {
    if (artworks.size < 4) {
        Artwork(artworks.firstOrNull(), modifier, shape)
        return
    }
    Box(modifier.background(MyoonColors.SurfaceElevated, shape)) {
        Column(Modifier.fillMaxSize().clip(shape)) {
            for (r in 0..1) {
                Row(Modifier.weight(1f)) {
                    for (c in 0..1) Artwork(artworks[r * 2 + c], Modifier.weight(1f).fillMaxSize(), RectangleShape)
                }
            }
        }
    }
}

/** What a sheet showed last, for the moment it takes to slide away. */
private class LastSheet<T>(var what: T?, var content: @Composable (T) -> Unit)

/**
 * Solid graphite bottom sheet (`rounded-t-2xl p-xl`), never glass. Open while there is something to
 * show; when [what] becomes null it slides away with what it showed last and takes no more taps.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T : Any> MyoonSheet(what: T?, onDismiss: () -> Unit, content: @Composable (T) -> Unit) {
    val sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    val last = remember { LastSheet(what, content) }
    if (what != null) {
        last.what = what
        last.content = content
    }
    val open by rememberUpdatedState(what != null)
    var there by remember { mutableStateOf(what != null) }
    LaunchedEffect(what != null) {
        if (what != null) {
            // Asked for again while it was leaving. A new one comes up by itself.
            if (there) sheetState.show()
            there = true
        } else if (there) {
            try {
                sheetState.hide()
            } finally {
                if (!open) there = false
            }
        }
    }
    val shown = last.what
    if (shown == null || (what == null && !there)) return
    ModalBottomSheet(
        onDismissRequest = { if (what != null) onDismiss() },
        sheetState = sheetState,
        containerColor = MyoonColors.SurfaceSecondary,
        scrimColor = MyoonColors.Surface.copy(alpha = 0.80f),
        shape = RoundedCornerShape(topStart = Radius.card, topEnd = Radius.card),
        dragHandle = null,
    ) { Box(if (what != null) Modifier else Leaving) { last.content(shown) } }
}

/** Sheet body: handle, title, close button, content (`p-xl gap-md`). */
@Composable
fun SheetFrame(title: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(Space.xl)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Box(Modifier.align(Alignment.CenterHorizontally).size(36.dp, 4.dp).background(MyoonColors.SurfaceElevated, CircleShape))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MyoonType.SectionHeading, color = MyoonColors.TextPrimary, modifier = Modifier.weight(1f))
            IconButton48(Symbols.Close, stringResource(R.string.close_sheet), onClose, iconSize = IconSize.button)
        }
        content()
    }
}

/** One sheet row as in the design: 20 dp icon, body text, `py-md min-h-[48px]`. */
@Composable
fun SheetRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit, tint: androidx.compose.ui.graphics.Color = MyoonColors.TextSecondary) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .pressClickable(pressedScale = PressScale.Wide, role = Role.Button, onClick = onClick)
            .padding(vertical = Space.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(IconSize.inline))
        Text(label, style = MyoonType.BodyMd, color = MyoonColors.TextPrimary)
    }
}

/** "Tambahkan ke Playlist": local playlists with their size, then "Buat playlist baru". */
@Composable
fun AddToPlaylistSheet(
    track: Track?,
    playlists: List<Playlist>,
    onPick: (Playlist, Track) -> Unit,
    onCreate: (String, Track) -> Unit,
    onDismiss: () -> Unit,
) {
    var creating by rememberSaveable(track == null) { mutableStateOf(false) }
    if (creating && track != null) {
        PlaylistNameDialog(
            title = stringResource(R.string.playlist_create_title),
            initial = "",
            onDismiss = onDismiss,
            onSave = { onCreate(it, track) },
        )
    }
    MyoonSheet(track.takeIf { !creating }, onDismiss) { shown ->
        SheetFrame(stringResource(R.string.add_to_playlist_title), onDismiss) {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                itemsIndexed(playlists, key = { _, p -> p.id }) { i, p ->
                    SheetRow(Symbols.PlaylistAdd, stringResource(R.string.add_to_playlist_row, p.name, p.trackCount), { onPick(p, shown) })
                }
                item(key = "new") {
                    SheetRow(Symbols.Add, stringResource(R.string.playlist_new), { creating = true })
                }
            }
        }
    }
}

/** "Buat Playlist Baru" / rename: solid graphite dialog with a name field, Batal and Simpan. */
@Composable
fun PlaylistNameDialog(title: String, initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val field = rememberTextFieldState(initial)
    val name = field.text.toString()
    val save = {
        if (name.isNotBlank()) {
            onSave(name.trim())
            onDismiss()
        }
    }
    MyoonDialog(title, onDismiss, confirm = stringResource(R.string.action_save) to save, confirmEnabled = name.isNotBlank()) {
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { focus.requestFocus() }
        val a11y = stringResource(R.string.playlist_name_a11y)
        val shape = RoundedCornerShape(Radius.cover)
        BasicTextField(
            state = field,
            inputTransformation = InputTransformation.maxLength(MAX_NAME),
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = MyoonType.BodyMd.copy(color = MyoonColors.TextPrimary),
            cursorBrush = SolidColor(MyoonColors.Primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            onKeyboardAction = { save() },
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focus)
                .semantics { contentDescription = a11y },
            decorator = { inner ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .background(MyoonColors.SurfaceElevated, shape)
                        .padding(horizontal = Space.md),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (name.isEmpty()) Text(stringResource(R.string.playlist_name_hint), style = MyoonType.BodyMd, color = MyoonColors.TextSecondary)
                    inner()
                }
            },
        )
    }
}

/**
 * "Impor dari link": paste a YouTube Music playlist link. While importing the field and
 * button are locked; a problem is shown under the field and the dialog stays open.
 */
@Composable
fun ImportLinkDialog(working: Boolean, error: String?, onDismiss: () -> Unit, onImport: (String) -> Unit) {
    val field = rememberTextFieldState("")
    val link = field.text.toString()
    val go = { if (link.isNotBlank() && !working) onImport(link.trim()) }
    MyoonDialog(
        stringResource(R.string.import_title),
        onDismiss,
        confirm = stringResource(if (working) R.string.import_working else R.string.import_action) to go,
        confirmEnabled = link.isNotBlank() && !working,
    ) {
        Text(stringResource(R.string.import_body), style = MyoonType.BodyMd, color = MyoonColors.TextSecondary)
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { focus.requestFocus() }
        val a11y = stringResource(R.string.import_field_a11y)
        val shape = RoundedCornerShape(Radius.cover)
        BasicTextField(
            state = field,
            enabled = !working,
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = MyoonType.BodyMd.copy(color = MyoonColors.TextPrimary),
            cursorBrush = SolidColor(MyoonColors.Primary),
            keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri, imeAction = ImeAction.Go),
            onKeyboardAction = { go() },
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focus)
                .semantics { contentDescription = a11y },
            decorator = { inner ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .background(MyoonColors.SurfaceElevated, shape)
                        .padding(horizontal = Space.md),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (link.isEmpty()) Text(stringResource(R.string.import_hint), style = MyoonType.BodyMd, color = MyoonColors.TextSecondary)
                    inner()
                }
            },
        )
        if (error != null) {
            Text(error, style = MyoonType.BodyMd, color = MyoonColors.Error, modifier = Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite })
        }
    }
}

/** Confirmation before something is deleted. */
@Composable
fun ConfirmDialog(title: String, body: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    MyoonDialog(title, onDismiss, confirm = confirm to {
        onConfirm()
        onDismiss()
    }) {
        Text(body, style = MyoonType.BodyMd, color = MyoonColors.TextSecondary)
    }
}

/** The result of "Cadangkan data" or "Pulihkan data", over whatever page is open by then. */
@Composable
fun DataNoticeDialog(library: LibraryViewModel) {
    val notice = library.dataNotice.collectAsStateWithLifecycle().value ?: return
    MyoonDialog(notice.title, library::closeDataNotice, confirm = stringResource(R.string.action_close) to library::closeDataNotice, cancel = false) {
        Text(notice.body, style = MyoonType.BodyMd, color = MyoonColors.TextSecondary)
    }
}

/** Flat card dialog on an 80 % obsidian scrim. */
@Composable
internal fun MyoonDialog(
    title: String,
    onDismiss: () -> Unit,
    confirm: Pair<String, () -> Unit>,
    confirmEnabled: Boolean = true,
    /** False when there is nothing to call off, only something to read. */
    cancel: Boolean = true,
    content: @Composable () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        val shape = RoundedCornerShape(Radius.card)
        Column(
            Modifier
                .widthIn(max = 353.dp)
                .fillMaxWidth()
                .background(MyoonColors.SurfaceSecondary, shape)
                .padding(Space.xl),
            verticalArrangement = Arrangement.spacedBy(Space.lg),
        ) {
            Text(title, style = MyoonType.SectionHeading, color = MyoonColors.TextPrimary)
            // Scrolls when it does not fit (landscape, large text); the buttons stay visible.
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Space.lg),
            ) { content() }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.End)) {
                if (cancel) DialogButton(stringResource(R.string.action_cancel), onDismiss, primary = false)
                DialogButton(confirm.first, confirm.second, primary = true, enabled = confirmEnabled)
            }
        }
    }
}

@Composable
private fun DialogButton(text: String, onClick: () -> Unit, primary: Boolean, enabled: Boolean = true) {
    val press = rememberPressSource()
    Box(
        Modifier
            .pressScale(press)
            .heightIn(min = 48.dp)
            .background(if (primary) MyoonColors.Primary.copy(alpha = if (enabled) 1f else 0.4f) else androidx.compose.ui.graphics.Color.Transparent, CircleShape)
            .clip(CircleShape)
            .clickable(press, LocalIndication.current, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (primary) Space.xl else Space.lg),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MyoonType.LabelMd, color = if (primary) MyoonColors.OnPrimary else MyoonColors.TextSecondary)
    }
}

/** 48 × 28 switch track with a 20 dp knob (Mode ringan). */
@Composable
fun SwitchTrack(on: Boolean) {
    val track by animateColorAsState(if (on) MyoonColors.Primary else MyoonColors.SurfaceElevated, Motion.small(), label = "track")
    val knob by animateColorAsState(if (on) MyoonColors.OnPrimary else MyoonColors.Primary, Motion.small(), label = "knob")
    val shift by animateDpAsState(if (on) 20.dp else 0.dp, Motion.small(), label = "shift")
    Box(
        Modifier
            .size(48.dp, 28.dp)
            .background(track, CircleShape)
            .padding(Space.xs),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.offset(x = shift).size(20.dp).background(knob, CircleShape))
    }
}

/** Current app version name, for Profil and Tentang. */
@Composable
fun versionName(): String {
    val context = LocalContext.current
    return remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
}

private const val MAX_NAME = 80
