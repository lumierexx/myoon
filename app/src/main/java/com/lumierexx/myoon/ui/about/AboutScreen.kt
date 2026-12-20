// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.about

import com.lumierexx.myoon.ui.components.pressClickable
import com.lumierexx.myoon.ui.components.pressToggleable
import com.lumierexx.myoon.ui.components.PressScale

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.material3.Icon
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.PackageInfoCompat
import com.lumierexx.myoon.R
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

/** Tentang Myōon: identity, app info, "Mode ringan" and a row to the open-source licences page. */
@Composable
fun AboutScreen(lightMode: Boolean, onLightModeChange: (Boolean) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val (versionName, versionCode) = remember {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        info.versionName.orEmpty() to PackageInfoCompat.getLongVersionCode(info).toInt()
    }
    var licensesOpen by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = licensesOpen) { licensesOpen = false }
    Box(modifier.fillMaxSize().background(MyoonColors.Surface)) {
        BackgroundWaves(WaveSets.Two220, areaHeight = 320.dp, svgHeight = 220.dp, opacity = 0.16f, modifier = Modifier.statusBarsPadding())
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = Space.page, vertical = Space.lg),
            verticalArrangement = Arrangement.spacedBy(Space.xl),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                IconButton48(Symbols.ArrowBack, stringResource(R.string.action_back), onBack, iconSize = 24.dp)
                Text(
                    stringResource(R.string.about_title),
                    style = MyoonType.SectionHeading,
                    color = MyoonColors.TextPrimary,
                    modifier = Modifier.androidxHeading(),
                )
            }

            Column(
                Modifier.fillMaxWidth().padding(vertical = Space.lg),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                Box(
                    Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(Radius.xl))
                        .background(MyoonColors.SurfaceSecondary),
                    contentAlignment = Alignment.Center,
                ) {
                    // The silver launcher icon itself (adaptive background + foreground), outline on top.
                    Image(painterResource(R.drawable.ic_launcher_background), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                    Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                    Box(Modifier.matchParentSize().border(1.dp, MyoonColors.Outline, RoundedCornerShape(Radius.xl)))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Text(stringResource(R.string.app_name), style = MyoonType.PageHeading, color = MyoonColors.TextPrimary)
                    Text(
                        stringResource(R.string.about_version, versionName, versionCode),
                        style = MyoonType.ArtistName.copy(fontFeatureSettings = "tnum"),
                        color = MyoonColors.TextSecondary,
                    )
                }
                Text(
                    stringResource(R.string.about_tagline),
                    style = MyoonType.BodyMd,
                    color = MyoonColors.TextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 300.dp),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                SectionLabel(stringResource(R.string.about_info), Modifier.padding(bottom = Space.xs))
                Bordered {
                    InfoRow(stringResource(R.string.about_architecture), stringResource(R.string.about_architecture_value))
                    RowDivider()
                    InfoRow(stringResource(R.string.about_audio_engine), stringResource(R.string.about_audio_engine_value))
                    RowDivider()
                    InfoRow(stringResource(R.string.about_typography), "Figtree")
                    RowDivider()
                    InfoRow(stringResource(R.string.about_catalog), stringResource(R.string.about_catalog_value))
                    RowDivider()
                    InfoRow(stringResource(R.string.about_license), "GPL-3.0-or-later")
                    RowDivider()
                    // Shown only once the public repository exists (res/values/config.xml).
                    val sourceUrl = stringResource(R.string.source_url)
                    if (sourceUrl.isNotBlank()) {
                        val uri = LocalUriHandler.current
                        Box(Modifier.pressClickable(role = Role.Button, onClickLabel = stringResource(R.string.about_source_open)) { uri.openUri(sourceUrl) }) {
                            InfoRow(stringResource(R.string.about_source), sourceUrl.removePrefix("https://"))
                        }
                        RowDivider()
                    }
                    LightModeRow(lightMode, onLightModeChange)
                }
            }

            Column(Modifier.padding(bottom = Space.xl)) {
                RowDivider()
                LicensesRow { licensesOpen = true }
                RowDivider()
                // Same short note as the README's "Catatan".
                SectionLabel(stringResource(R.string.about_note), Modifier.padding(top = Space.lg, bottom = Space.sm))
                Text(stringResource(R.string.about_note_body), style = MyoonType.ArtistName, color = MyoonColors.TextSecondary)
            }
        }
        AnimatedVisibility(
            visible = licensesOpen,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
        ) {
            LicensesScreen(onBack = { licensesOpen = false })
        }
    }
}

/** "Lisensi sumber terbuka": same row style as Profil's settings rows (icon, title, chevron). */
@Composable
private fun LicensesRow(onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .pressClickable(pressedScale = PressScale.Wide, role = Role.Button, onClick = onClick)
            .padding(vertical = Space.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Icon(Symbols.Info, null, tint = MyoonColors.TextSecondary, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.about_licenses), style = MyoonType.SongTitle, color = MyoonColors.TextPrimary)
            Text(stringResource(R.string.about_licenses_sub), style = MyoonType.ArtistName, color = MyoonColors.TextSecondary)
        }
        Icon(Symbols.ChevronRight, null, tint = MyoonColors.TextSecondary, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun SectionLabel(text: String, modifier: Modifier = Modifier) =
    Text(text, style = MyoonType.LabelMd, color = MyoonColors.TextSecondary, modifier = modifier.androidxHeading())

/** `divide-y border-y border-outline` list. */
@Composable
private fun Bordered(content: @Composable () -> Unit) {
    Column {
        RowDivider()
        content()
        RowDivider()
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = Space.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Text(label, style = MyoonType.BodyMd, color = MyoonColors.TextPrimary, modifier = Modifier.weight(1f))
        Text(value, style = MyoonType.ArtistName, color = MyoonColors.TextSecondary, textAlign = TextAlign.End)
    }
}

/** "Mode Ringan": solid surfaces instead of blurred glass. 48 × 28 switch. */
@Composable
private fun LightModeRow(on: Boolean, onChange: (Boolean) -> Unit) {
    val a11y = stringResource(R.string.about_light_mode_a11y)
    val track by animateColorAsState(if (on) MyoonColors.Primary else MyoonColors.SurfaceElevated, label = "track")
    val knob by animateColorAsState(if (on) MyoonColors.OnPrimary else MyoonColors.Primary, label = "knob")
    val shift by animateDpAsState(if (on) 20.dp else 0.dp, label = "shift")
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .pressToggleable(pressedScale = PressScale.Wide, value = on, role = Role.Switch, onValueChange = onChange)
            .semantics { contentDescription = a11y }
            .padding(vertical = Space.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.about_light_mode), style = MyoonType.BodyMd, color = MyoonColors.TextPrimary)
            Text(
                stringResource(if (on) R.string.about_light_mode_on else R.string.about_light_mode_off),
                style = MyoonType.ArtistName,
                color = MyoonColors.TextSecondary,
            )
        }
        Box(
            Modifier
                .size(48.dp, 28.dp)
                .background(track, CircleShape)
                .border(1.dp, MyoonColors.Outline, CircleShape)
                .padding(Space.xs),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(Modifier.offset(x = shift).size(20.dp).background(knob, CircleShape))
        }
    }
}
