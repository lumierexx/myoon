// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.library

import androidx.compose.foundation.LocalIndication
import com.lumierexx.myoon.ui.components.pressScale
import com.lumierexx.myoon.ui.components.rememberPressSource

import com.lumierexx.myoon.ui.components.pressClickable
import com.lumierexx.myoon.ui.components.pressToggleable
import com.lumierexx.myoon.ui.components.PressScale

import com.lumierexx.myoon.ui.components.TopTint
import com.lumierexx.myoon.ui.components.MenuTint
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.ui.account.AccountUi
import com.lumierexx.myoon.ui.components.BackgroundWaves
import com.lumierexx.myoon.ui.components.IconButton48
import com.lumierexx.myoon.ui.components.RowDivider
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.components.WaveSets
import com.lumierexx.myoon.ui.components.androidxHeading
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Radius
import com.lumierexx.myoon.ui.theme.Space

/**
 * Profil: what is stored on this device. No account, name or photo: Myōon
 * works without login (stage 7 adds the optional one).
 */
@Composable
fun ProfileScreen(
    state: LibraryUiState,
    lightMode: Boolean,
    onLightModeChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onOpenCollection: (CollectionFilter) -> Unit,
    onClearHistory: () -> Unit,
    onAbout: () -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
    onBackup: (Uri) -> Unit = {},
    onRestore: (Uri) -> Unit = {},
    account: AccountUi = AccountUi(),
    onSignIn: () -> Unit = {},
    onSignOut: () -> Unit = {},
    topTint: () -> Color = { MenuTint.Profile },
    crossfade: Boolean = true,
    onCrossfadeChange: (Boolean) -> Unit = {},
    crossfadeCollections: Boolean = false,
    onCrossfadeCollectionsChange: (Boolean) -> Unit = {},
    normalize: Boolean = true,
    onNormalizeChange: (Boolean) -> Unit = {},
    eqOn: Boolean = false,
    onEqualizer: () -> Unit = {},
) {
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    var warnSignIn by rememberSaveable { mutableStateOf(false) }
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }
    // Android's own file picker: the person chooses where the backup goes and which file to restore.
    val createFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(onBackup)
    }
    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(onRestore)
    }
    Box(modifier.fillMaxSize().background(MyoonColors.Surface)) {
        TopTint(topTint)
        BackgroundWaves(WaveSets.Two220, areaHeight = 320.dp, svgHeight = 220.dp, opacity = 0.16f, modifier = Modifier.statusBarsPadding())
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = bottomPadding),
        ) {
            // `px-page pt-lg pb-md`: back, centred "Profil", spacer.
            Row(
                Modifier.fillMaxWidth().padding(start = Space.page, end = Space.page, top = Space.lg, bottom = Space.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton48(Symbols.ArrowBack, stringResource(R.string.profile_back), onBack, iconSize = 24.dp)
                Text(
                    stringResource(R.string.profile_title),
                    style = MyoonType.LabelMd,
                    color = MyoonColors.TextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).androidxHeading(),
                )
                Spacer(Modifier.width(48.dp))
            }
            Column(Modifier.padding(horizontal = Space.page), verticalArrangement = Arrangement.spacedBy(Space.xl)) {
                Identity(account.name.takeIf { account.signedIn }, account.photoUrl.takeIf { account.signedIn })
                Stats(state, onOpenCollection)
                AccountCard(account, onSignIn = { warnSignIn = true }, onSignOut = { confirmSignOut = true })
                Settings(
                    state = state,
                    lightMode = lightMode,
                    onLightModeChange = onLightModeChange,
                    crossfade = crossfade,
                    onCrossfadeChange = onCrossfadeChange,
                    crossfadeCollections = crossfadeCollections,
                    onCrossfadeCollectionsChange = onCrossfadeCollectionsChange,
                    normalize = normalize,
                    onNormalizeChange = onNormalizeChange,
                    eqOn = eqOn,
                    onEqualizer = onEqualizer,
                    onLiked = { onOpenCollection(CollectionFilter.Liked) },
                    onClearHistory = { confirmClear = true },
                    onAbout = onAbout,
                    onBackup = { createFile.launch(backupFileName()) },
                    onRestore = { openFile.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                )
            }
        }
    }
    if (warnSignIn) {
        // Risk first (design rule): unofficial, the session can end, the account can be limited.
        MyoonDialog(stringResource(R.string.account_warning_title), { warnSignIn = false }, confirm = stringResource(R.string.account_warning_continue) to {
            warnSignIn = false
            onSignIn()
        }) {
            Text(stringResource(R.string.account_warning_body), style = MyoonType.BodyMd, color = MyoonColors.TextSecondary)
        }
    }
    if (confirmSignOut) {
        ConfirmDialog(
            title = stringResource(R.string.account_sign_out_title),
            body = stringResource(R.string.account_sign_out_body),
            confirm = stringResource(R.string.account_sign_out),
            onConfirm = onSignOut,
            onDismiss = { confirmSignOut = false },
        )
    }
    if (confirmClear) {
        ConfirmDialog(
            title = stringResource(R.string.history_clear_title),
            body = stringResource(R.string.history_clear_body),
            confirm = stringResource(R.string.action_delete),
            onConfirm = onClearHistory,
            onDismiss = { confirmClear = false },
        )
    }
}

/** 84 dp circle: the account's picture when signed in, else the person icon; the account name only when signed in. */
@Composable
private fun Identity(accountName: String?, photoUrl: String? = null) {
    Column(
        Modifier.fillMaxWidth().padding(top = Space.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Box(
            Modifier.size(84.dp).background(MyoonColors.SurfaceSecondary, CircleShape).border(1.dp, MyoonColors.Outline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Symbols.Person, null, tint = MyoonColors.TextSecondary, modifier = Modifier.size(36.dp))
            if (photoUrl != null) {
                coil3.compose.AsyncImage(
                    model = com.lumierexx.myoon.core.model.Covers.sized(photoUrl, 252),
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.matchParentSize().clip(CircleShape),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Text(accountName ?: stringResource(R.string.profile_name), style = MyoonType.SectionHeading, color = MyoonColors.TextPrimary, textAlign = TextAlign.Center)
            Text(stringResource(if (accountName != null) R.string.account_profile_subtitle else R.string.profile_subtitle), style = MyoonType.ArtistName, color = MyoonColors.TextSecondary, textAlign = TextAlign.Center)
        }
    }
}

/** Optional YouTube Music sign-in: one row, "Masuk" or "Keluar". */
@Composable
private fun AccountCard(account: AccountUi, onSignIn: () -> Unit, onSignOut: () -> Unit) {
    val shape = RoundedCornerShape(Radius.x2l)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MyoonColors.SurfaceSecondary, shape)
            .border(1.dp, MyoonColors.Outline, shape),
    ) {
        if (account.signedIn) {
            SettingRow(
                Symbols.Logout,
                stringResource(R.string.account_sign_out),
                stringResource(R.string.account_signed_in_as, account.name ?: stringResource(R.string.account_unnamed)),
                onSignOut,
            )
        } else {
            SettingRow(Symbols.Login, stringResource(R.string.account_sign_in), stringResource(R.string.account_sign_in_sub), onSignIn)
        }
    }
}

/** `grid-cols-3 gap-sm` counters; each opens Koleksi at that list. */
@Composable
private fun Stats(state: LibraryUiState, onOpen: (CollectionFilter) -> Unit) {
    val label = stringResource(R.string.profile_stats)
    Row(Modifier.semantics { contentDescription = label }, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        listOf(
            Triple(state.liked.size, R.string.profile_stat_liked, CollectionFilter.Liked),
            Triple(state.playlists.size, R.string.profile_stat_playlists, CollectionFilter.Playlists),
            Triple(state.historyCount, R.string.profile_stat_history, CollectionFilter.History),
        ).forEach { (n, text, filter) ->
            val shape = RoundedCornerShape(Radius.x2l)
            val press = rememberPressSource()
            Column(
                Modifier
                    .weight(1f)
                    .pressScale(press)
                    .clip(shape)
                    .background(MyoonColors.SurfaceSecondary, shape)
                    .border(1.dp, MyoonColors.Outline, shape)
                    .clickable(press, LocalIndication.current, role = Role.Button) { onOpen(filter) }
                    .padding(Space.md),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                Text(n.toString(), style = MyoonType.SectionHeading.copy(fontFeatureSettings = "tnum"), color = MyoonColors.TextPrimary)
                Text(stringResource(text), style = MyoonType.MetaSm, color = MyoonColors.TextSecondary)
            }
        }
    }
}

@Composable
private fun Settings(
    state: LibraryUiState,
    lightMode: Boolean,
    onLightModeChange: (Boolean) -> Unit,
    crossfade: Boolean,
    onCrossfadeChange: (Boolean) -> Unit,
    crossfadeCollections: Boolean,
    onCrossfadeCollectionsChange: (Boolean) -> Unit,
    normalize: Boolean,
    onNormalizeChange: (Boolean) -> Unit,
    eqOn: Boolean,
    onEqualizer: () -> Unit,
    onLiked: () -> Unit,
    onClearHistory: () -> Unit,
    onAbout: () -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
) {
    val shape = RoundedCornerShape(Radius.x2l)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MyoonColors.SurfaceSecondary, shape)
            .border(1.dp, MyoonColors.Outline, shape),
    ) {
        SettingRow(
            Symbols.FavoriteFilled,
            stringResource(R.string.liked_songs),
            stringResource(R.string.profile_liked_sub, songCount(state.liked.size)),
            onLiked,
            iconTint = MyoonColors.Primary,
        )
        RowDivider()
        SettingRow(
            Symbols.DeleteSweep,
            stringResource(R.string.profile_clear_history),
            stringResource(R.string.profile_history_sub, songCount(state.historyCount)),
            onClearHistory,
            enabled = state.historyCount > 0,
        )
        RowDivider()
        SettingRow(Symbols.Upload, stringResource(R.string.profile_backup), stringResource(R.string.profile_backup_sub), onBackup)
        RowDivider()
        SettingRow(Symbols.Download, stringResource(R.string.profile_restore), stringResource(R.string.profile_restore_sub), onRestore)
        RowDivider()
        ToggleRow(
            Symbols.GraphicEq,
            stringResource(R.string.profile_crossfade),
            stringResource(if (crossfade) R.string.profile_crossfade_on else R.string.profile_crossfade_off),
            crossfade,
            onCrossfadeChange,
        )
        if (crossfade) {
            RowDivider()
            ToggleRow(
                Symbols.QueueMusic,
                stringResource(R.string.profile_crossfade_collections),
                stringResource(if (crossfadeCollections) R.string.profile_crossfade_collections_on else R.string.profile_crossfade_collections_off),
                crossfadeCollections,
                onCrossfadeCollectionsChange,
            )
        }
        RowDivider()
        ToggleRow(
            Symbols.VolumeUp,
            stringResource(R.string.profile_normalize),
            stringResource(if (normalize) R.string.profile_normalize_on else R.string.profile_normalize_off),
            normalize,
            onNormalizeChange,
        )
        RowDivider()
        SettingRow(
            Symbols.Equalizer,
            stringResource(R.string.eq_title),
            stringResource(if (eqOn) R.string.eq_on else R.string.eq_off),
            onEqualizer,
        )
        RowDivider()
        ToggleRow(
            Symbols.Speed,
            stringResource(R.string.profile_light_mode),
            stringResource(if (lightMode) R.string.about_light_mode_on else R.string.about_light_mode_off),
            lightMode,
            onLightModeChange,
            a11y = stringResource(R.string.about_light_mode_a11y),
        )
        RowDivider()
        SettingRow(
            Symbols.Info,
            stringResource(R.string.about_title),
            stringResource(R.string.profile_about_sub, versionName()),
            onAbout,
        )
    }
}

/** Switch row of the settings card (64 dp, whole row toggles). */
@Composable
internal fun ToggleRow(icon: ImageVector, title: String, subtitle: String, on: Boolean, onChange: (Boolean) -> Unit, a11y: String? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .pressToggleable(pressedScale = PressScale.Wide, value = on, role = Role.Switch, onValueChange = onChange)
            .then(if (a11y != null) Modifier.semantics { contentDescription = a11y } else Modifier)
            .padding(horizontal = Space.lg, vertical = Space.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Icon(icon, null, tint = MyoonColors.TextSecondary, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MyoonType.SongTitle, color = MyoonColors.TextPrimary)
            Text(subtitle, style = MyoonType.ArtistName, color = MyoonColors.TextSecondary)
        }
        SwitchTrack(on)
    }
}

/** `px-lg py-md min-h-[60px]` row with a 22 dp icon and a chevron. */
/** "myoon-cadangan-2026-12-17.json" */
private fun backupFileName(): String =
    "myoon-cadangan-" + java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date()) + ".json"

@Composable
internal fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    iconTint: Color = MyoonColors.TextSecondary,
    enabled: Boolean = true,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .pressClickable(pressedScale = PressScale.Wide, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.lg, vertical = Space.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Icon(icon, null, tint = iconTint, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MyoonType.SongTitle, color = MyoonColors.TextPrimary)
            Text(subtitle, style = MyoonType.ArtistName, color = MyoonColors.TextSecondary)
        }
        Icon(Symbols.ChevronRight, null, tint = MyoonColors.TextSecondary, modifier = Modifier.size(20.dp))
    }
}
