// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.library

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.LocalIndication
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.ui.account.AccountUi
import com.lumierexx.myoon.core.discover.Unwanted
import com.lumierexx.myoon.ui.components.BackHeader
import com.lumierexx.myoon.ui.components.MenuTint
import com.lumierexx.myoon.ui.components.PressScale
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.components.TopTint
import com.lumierexx.myoon.ui.components.card
import com.lumierexx.myoon.ui.components.pressClickable
import com.lumierexx.myoon.ui.components.pressScale
import com.lumierexx.myoon.ui.components.pressToggleable
import com.lumierexx.myoon.ui.components.rememberPressSource
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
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
    dataSaver: Boolean = false,
    onDataSaverChange: (Boolean) -> Unit = {},
    eqOn: Boolean = false,
    onEqualizer: () -> Unit = {},
    versionNews: Boolean = true,
    onVersionNewsChange: (Boolean) -> Unit = {},
    newVersion: String? = null,
    onNewVersion: () -> Unit = {},
    notSuggested: List<Unwanted> = emptyList(),
    onNotSuggested: () -> Unit = {},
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
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = bottomPadding),
        ) {
            BackHeader(stringResource(R.string.profile_title), onBack)
            Column(Modifier.padding(horizontal = Space.page), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                if (newVersion != null) {
                    Column(Modifier.fillMaxWidth().card()) {
                        SettingRow(Symbols.NewReleases, stringResource(R.string.version_new, newVersion), stringResource(R.string.version_new_sub), onNewVersion)
                    }
                }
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
                    dataSaver = dataSaver,
                    onDataSaverChange = onDataSaverChange,
                    eqOn = eqOn,
                    onEqualizer = onEqualizer,
                    versionNews = versionNews,
                    onVersionNewsChange = onVersionNewsChange,
                    notSuggested = notSuggested,
                    onNotSuggested = onNotSuggested,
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

/** Optional YouTube Music sign-in: one row, "Masuk"; signed in, who it is and "Keluar". */
@Composable
private fun AccountCard(account: AccountUi, onSignIn: () -> Unit, onSignOut: () -> Unit) {
    Column(Modifier.fillMaxWidth().card()) {
        if (account.signedIn) {
            Row(
                Modifier.fillMaxWidth().padding(start = Space.lg, end = Space.lg, top = Space.lg, bottom = Space.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                AccountPhoto(account.photoUrl)
                Column(Modifier.weight(1f)) {
                    Text(account.name ?: stringResource(R.string.account_unnamed), style = MyoonType.SongTitle, color = MyoonColors.TextPrimary)
                    Text(stringResource(R.string.account_profile_subtitle), style = MyoonType.ArtistName, color = MyoonColors.TextSecondary)
                }
            }
            SettingRow(Symbols.Logout, stringResource(R.string.account_sign_out), null, onSignOut)
        } else {
            SettingRow(Symbols.Login, stringResource(R.string.account_sign_in), stringResource(R.string.account_sign_in_sub), onSignIn)
        }
    }
}

/** The account's picture, over the person icon while it loads or when there is none. */
@Composable
private fun AccountPhoto(url: String?) {
    Box(Modifier.size(48.dp).background(MyoonColors.SurfaceElevated, CircleShape), contentAlignment = Alignment.Center) {
        Icon(Symbols.Person, null, tint = MyoonColors.TextSecondary, modifier = Modifier.size(22.dp))
        if (url != null) {
            coil3.compose.AsyncImage(
                model = com.lumierexx.myoon.core.model.Covers.sized(url, 144),
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.matchParentSize().clip(CircleShape),
            )
        }
    }
}

/** Three counters; each opens Koleksi at that list. */
@Composable
private fun Stats(state: LibraryUiState, onOpen: (CollectionFilter) -> Unit) {
    val label = stringResource(R.string.profile_stats)
    Row(Modifier.semantics { contentDescription = label }, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
        listOf(
            Triple(state.liked.size, R.string.profile_stat_liked, CollectionFilter.Liked),
            Triple(state.playlists.size, R.string.profile_stat_playlists, CollectionFilter.Playlists),
            Triple(state.historyCount, R.string.profile_stat_history, CollectionFilter.History),
        ).forEach { (n, text, filter) ->
            val press = rememberPressSource()
            Column(
                Modifier
                    .weight(1f)
                    .pressScale(press)
                    .card()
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
    dataSaver: Boolean,
    onDataSaverChange: (Boolean) -> Unit,
    eqOn: Boolean,
    onEqualizer: () -> Unit,
    versionNews: Boolean,
    onVersionNewsChange: (Boolean) -> Unit,
    notSuggested: List<Unwanted>,
    onNotSuggested: () -> Unit,
    onClearHistory: () -> Unit,
    onAbout: () -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
) {
    // How it sounds, what is kept, and the app itself: one card each.
    Column(Modifier.fillMaxWidth().card()) {
        ToggleRow(
            Symbols.GraphicEq,
            stringResource(R.string.profile_crossfade),
            stringResource(if (crossfade) R.string.profile_crossfade_on else R.string.profile_crossfade_off),
            crossfade,
            onCrossfadeChange,
        )
        if (crossfade) {
            ToggleRow(
                Symbols.QueueMusic,
                stringResource(R.string.profile_crossfade_collections),
                stringResource(if (crossfadeCollections) R.string.profile_crossfade_collections_on else R.string.profile_crossfade_collections_off),
                crossfadeCollections,
                onCrossfadeCollectionsChange,
            )
        }
        ToggleRow(
            Symbols.VolumeUp,
            stringResource(R.string.profile_normalize),
            stringResource(if (normalize) R.string.profile_normalize_on else R.string.profile_normalize_off),
            normalize,
            onNormalizeChange,
        )
        ToggleRow(
            Symbols.DataSaver,
            stringResource(R.string.profile_data_saver),
            stringResource(if (dataSaver) R.string.profile_data_saver_on else R.string.profile_data_saver_off),
            dataSaver,
            onDataSaverChange,
        )
        SettingRow(
            Symbols.Equalizer,
            stringResource(R.string.eq_title),
            stringResource(if (eqOn) R.string.eq_on else R.string.eq_off),
            onEqualizer,
        )
    }
    Column(Modifier.fillMaxWidth().card()) {
        if (notSuggested.isNotEmpty()) SettingRow(Symbols.Block, stringResource(R.string.not_suggested_title), notSuggestedCount(notSuggested), onNotSuggested)
        SettingRow(Symbols.Upload, stringResource(R.string.profile_backup), stringResource(R.string.profile_backup_sub), onBackup)
        SettingRow(Symbols.Download, stringResource(R.string.profile_restore), stringResource(R.string.profile_restore_sub), onRestore)
        SettingRow(
            Symbols.DeleteSweep,
            stringResource(R.string.profile_clear_history),
            stringResource(R.string.profile_history_sub, songCount(state.historyCount)),
            onClearHistory,
            enabled = state.historyCount > 0,
        )
    }
    Column(Modifier.fillMaxWidth().card()) {
        ToggleRow(
            Symbols.Speed,
            stringResource(R.string.profile_light_mode),
            stringResource(if (lightMode) R.string.about_light_mode_on else R.string.about_light_mode_off),
            lightMode,
            onLightModeChange,
            a11y = stringResource(R.string.about_light_mode_a11y),
        )
        ToggleRow(
            Symbols.NewReleases,
            stringResource(R.string.profile_version_news),
            stringResource(if (versionNews) R.string.profile_version_news_on else R.string.profile_version_news_off),
            versionNews,
            onVersionNewsChange,
        )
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

/** "myoon-cadangan-2026-12-17.json" */
private fun backupFileName(): String =
    "myoon-cadangan-" + java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date()) + ".json"

/** One tappable settings row: icon, title and what it does. */
@Composable
internal fun SettingRow(icon: ImageVector, title: String, subtitle: String?, onClick: () -> Unit, enabled: Boolean = true) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .alpha(if (enabled) 1f else 0.5f)
            .pressClickable(pressedScale = PressScale.Wide, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.lg, vertical = Space.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Icon(icon, null, tint = MyoonColors.TextSecondary, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MyoonType.SongTitle, color = MyoonColors.TextPrimary)
            if (subtitle != null) Text(subtitle, style = MyoonType.ArtistName, color = MyoonColors.TextSecondary)
        }
    }
}
