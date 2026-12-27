// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.library

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import com.lumierexx.myoon.ui.components.screenOver
import com.lumierexx.myoon.ui.theme.IconSize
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
    onAbout: () -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
    /** The page with what is needed rarely. */
    onAdvanced: () -> Unit = {},
    account: AccountUi = AccountUi(),
    onSignIn: () -> Unit = {},
    onSignOut: () -> Unit = {},
    topTint: () -> Color = { MenuTint.Profile },
    crossfade: Boolean = true,
    onCrossfadeChange: (Boolean) -> Unit = {},
    normalize: Boolean = true,
    onNormalizeChange: (Boolean) -> Unit = {},
    dataSaver: Boolean = false,
    onDataSaverChange: (Boolean) -> Unit = {},
    eqOn: Boolean = false,
    onEqualizer: () -> Unit = {},
    newVersion: String? = null,
    onNewVersion: () -> Unit = {},
) {
    var warnSignIn by rememberSaveable { mutableStateOf(false) }
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }
    SettingsPage(stringResource(R.string.profile_title), onBack, bottomPadding, topTint, modifier) {
        if (newVersion != null) {
            Column(Modifier.fillMaxWidth().card()) {
                SettingRow(Symbols.NewReleases, stringResource(R.string.version_new, newVersion), stringResource(R.string.version_new_sub), onNewVersion)
            }
        }
        Stats(state, onOpenCollection)
        AccountCard(account, onSignIn = { warnSignIn = true }, onSignOut = { confirmSignOut = true })
        // How it sounds, how much it takes, and the rest: one card each.
        Column(Modifier.fillMaxWidth().card()) {
            ToggleRow(Symbols.GraphicEq, stringResource(R.string.profile_crossfade), stringResource(R.string.profile_crossfade_sub), crossfade, onCrossfadeChange)
            ToggleRow(Symbols.VolumeUp, stringResource(R.string.profile_normalize), stringResource(R.string.profile_normalize_sub), normalize, onNormalizeChange)
            SettingRow(Symbols.Equalizer, stringResource(R.string.eq_title), stringResource(if (eqOn) R.string.eq_on else R.string.eq_off), onEqualizer)
        }
        Column(Modifier.fillMaxWidth().card()) {
            ToggleRow(Symbols.DataSaver, stringResource(R.string.profile_data_saver), stringResource(R.string.profile_data_saver_sub), dataSaver, onDataSaverChange)
            ToggleRow(Symbols.Speed, stringResource(R.string.profile_light_mode), stringResource(R.string.profile_light_mode_sub), lightMode, onLightModeChange)
        }
        Column(Modifier.fillMaxWidth().card()) {
            SettingRow(Symbols.Tune, stringResource(R.string.profile_advanced), stringResource(R.string.profile_advanced_sub), onAdvanced)
            SettingRow(Symbols.Info, stringResource(R.string.about_title), stringResource(R.string.profile_about_sub, versionName()), onAbout)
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
}

/** Profil and its second page: title, back, and cards of settings under each other. */
@Composable
internal fun SettingsPage(
    title: String,
    onBack: () -> Unit,
    bottomPadding: Dp,
    topTint: () -> Color,
    modifier: Modifier = Modifier,
    cards: @Composable ColumnScope.() -> Unit,
) = Box(modifier.fillMaxSize().background(MyoonColors.Surface).screenOver(title)) {
    TopTint(topTint)
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(bottom = bottomPadding),
    ) {
        BackHeader(title, onBack)
        Column(Modifier.padding(horizontal = Space.page), verticalArrangement = Arrangement.spacedBy(Space.md), content = cards)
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
        Icon(Symbols.Person, null, tint = MyoonColors.TextSecondary, modifier = Modifier.size(IconSize.button))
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

/** A setting that is on or off; the whole row toggles. */
@Composable
internal fun ToggleRow(icon: ImageVector, title: String, subtitle: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = ROW)
            .pressToggleable(pressedScale = PressScale.Wide, value = on, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = Space.lg, vertical = Space.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Icon(icon, null, tint = MyoonColors.TextSecondary, modifier = Modifier.size(IconSize.button))
        Column(Modifier.weight(1f)) {
            Text(title, style = MyoonType.SongTitle, color = MyoonColors.TextPrimary)
            Text(subtitle, style = MyoonType.ArtistName, color = MyoonColors.TextSecondary)
        }
        SwitchTrack(on)
    }
}

/** One tappable settings row: icon, title and what it does. */
@Composable
internal fun SettingRow(icon: ImageVector, title: String, subtitle: String?, onClick: () -> Unit, enabled: Boolean = true) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = ROW)
            .alpha(if (enabled) 1f else 0.5f)
            .pressClickable(pressedScale = PressScale.Wide, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.lg, vertical = Space.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Icon(icon, null, tint = MyoonColors.TextSecondary, modifier = Modifier.size(IconSize.button))
        Column(Modifier.weight(1f)) {
            Text(title, style = MyoonType.SongTitle, color = MyoonColors.TextPrimary)
            if (subtitle != null) Text(subtitle, style = MyoonType.ArtistName, color = MyoonColors.TextSecondary)
        }
    }
}

private val ROW = 60.dp
