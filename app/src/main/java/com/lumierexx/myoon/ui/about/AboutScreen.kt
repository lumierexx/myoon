// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.about

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.PackageInfoCompat
import com.lumierexx.myoon.R
import com.lumierexx.myoon.ui.components.BackHeader
import com.lumierexx.myoon.ui.components.SectionHeading
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.components.card
import com.lumierexx.myoon.ui.components.openLink
import com.lumierexx.myoon.ui.components.pressClickable
import com.lumierexx.myoon.ui.library.SettingRow
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Radius
import com.lumierexx.myoon.ui.theme.Space

/** Tentang Myōon: identity, app info, and rows to the privacy and open-source licences pages. */
@Composable
fun AboutScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val (versionName, versionCode) = remember {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        info.versionName.orEmpty() to PackageInfoCompat.getLongVersionCode(info).toInt()
    }
    var licensesOpen by rememberSaveable { mutableStateOf(false) }
    var privacyOpen by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = licensesOpen) { licensesOpen = false }
    BackHandler(enabled = privacyOpen) { privacyOpen = false }
    Box(modifier.fillMaxSize().background(MyoonColors.Surface)) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = Space.xl),
        ) {
            BackHeader(stringResource(R.string.about_title), onBack)
            Column(Modifier.padding(horizontal = Space.page), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = Space.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.lg),
                ) {
                    // The launcher icon itself (adaptive background + foreground).
                    Box(Modifier.size(72.dp).clip(RoundedCornerShape(Radius.card))) {
                        Image(painterResource(R.drawable.ic_launcher_background), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                        Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                        Text(
                            stringResource(R.string.about_version, versionName, versionCode),
                            style = MyoonType.SongTitle.copy(fontFeatureSettings = "tnum"),
                            color = MyoonColors.TextPrimary,
                        )
                        Text(stringResource(R.string.about_tagline), style = MyoonType.ArtistName, color = MyoonColors.TextSecondary)
                    }
                }
                Column(Modifier.fillMaxWidth().card().padding(vertical = Space.sm)) {
                    InfoRow(stringResource(R.string.about_architecture), stringResource(R.string.about_architecture_value))
                    InfoRow(stringResource(R.string.about_audio_engine), stringResource(R.string.about_audio_engine_value))
                    InfoRow(stringResource(R.string.about_typography), "Figtree")
                    InfoRow(stringResource(R.string.about_catalog), stringResource(R.string.about_catalog_value))
                    InfoRow(stringResource(R.string.about_license), "GPL-3.0-or-later")
                    // Shown only once the public repository exists (res/values/config.xml).
                    val sourceUrl = stringResource(R.string.source_url)
                    if (sourceUrl.isNotBlank()) {
                        Box(Modifier.pressClickable(role = Role.Button, onClickLabel = stringResource(R.string.about_source_open)) { openLink(context, sourceUrl) }) {
                            InfoRow(stringResource(R.string.about_source), sourceUrl.removePrefix("https://"))
                        }
                    }
                }
                Column(Modifier.fillMaxWidth().card()) {
                    SettingRow(Symbols.Shield, stringResource(R.string.privacy_title), stringResource(R.string.privacy_row), { privacyOpen = true })
                    SettingRow(Symbols.Info, stringResource(R.string.about_licenses), stringResource(R.string.about_licenses_sub), { licensesOpen = true })
                }
                // Same short note as the README's "Catatan".
                SectionHeading(stringResource(R.string.about_note), Modifier.padding(top = Space.page))
                Text(stringResource(R.string.about_note_body), style = MyoonType.BodyMd, color = MyoonColors.TextSecondary)
            }
        }
        AnimatedVisibility(
            visible = licensesOpen,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
        ) {
            LicensesScreen(onBack = { licensesOpen = false })
        }
        AnimatedVisibility(
            visible = privacyOpen,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
        ) {
            PrivacyScreen(onBack = { privacyOpen = false })
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = Space.lg, vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Text(label, style = MyoonType.BodyMd, color = MyoonColors.TextPrimary, modifier = Modifier.weight(1f))
        Text(value, style = MyoonType.ArtistName, color = MyoonColors.TextSecondary, textAlign = TextAlign.End)
    }
}
