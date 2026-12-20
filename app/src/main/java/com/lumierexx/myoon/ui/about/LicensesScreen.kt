// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.about

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.ui.components.IconButton48
import com.lumierexx.myoon.ui.components.PressScale
import com.lumierexx.myoon.ui.components.RowDivider
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.components.androidxHeading
import com.lumierexx.myoon.ui.components.pressClickable
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Space

/** Components Myōon ships, with their licences; kept in step with NOTICE. */
internal val Credits = listOf(
    "Jetpack Compose, Material 3, Media3, Room & AndroidX" to "Apache 2.0",
    "Guava (via Media3)" to "Apache 2.0",
    "Kotlin & kotlinx.coroutines" to "Apache 2.0",
    "kotlinx.serialization" to "Apache 2.0",
    "NewPipe Extractor" to "GPL-3.0-or-later",
    "nanojson" to "MIT / Apache 2.0",
    "jsoup" to "MIT",
    "Mozilla Rhino" to "MPL 2.0",
    "jsr305 & protobuf-javalite" to "BSD 3-Clause",
    "OkHttp & Okio" to "Apache 2.0",
    "Coil & Accompanist drawablepainter" to "Apache 2.0",
    "Haze" to "Apache 2.0",
    "Backdrop & Shapes (Kyant)" to "Apache 2.0",
    "desugar_jdk_libs" to "GPL-2.0 + Classpath Exception",
    "Anotasi (Error Prone, J2ObjC, JSpecify, JetBrains)" to "Apache 2.0",
    "Checker Qual" to "MIT",
    "Material Symbols" to "Apache 2.0",
    "Figtree Typeface" to "SIL OFL 1.1",
)

/** Full texts bundled in the APK (assets/licenses). */
internal val LicenseTexts = listOf(
    "GNU GPL 3.0" to "licenses/GPL-3.0.txt",
    "Apache License 2.0" to "licenses/Apache-2.0.txt",
    "Mozilla Public License 2.0" to "licenses/MPL-2.0.txt",
    "MIT (jsoup)" to "licenses/jsoup-MIT.txt",
    "SIL Open Font License 1.1 (Figtree)" to "licenses/Figtree-OFL.txt",
    "NOTICE" to "licenses/NOTICE.txt",
)

/** "Lisensi sumber terbuka": Myōon's own licence, every component, LRCLIB, and the full texts. */
@Composable
fun LicensesScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(MyoonColors.Surface)) {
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
                    stringResource(R.string.licenses_title),
                    style = MyoonType.SectionHeading,
                    color = MyoonColors.TextPrimary,
                    modifier = Modifier.androidxHeading(),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Label(stringResource(R.string.app_name))
                Text("GPL-3.0-or-later", style = MyoonType.BodyMd, color = MyoonColors.TextPrimary)
                Text(stringResource(R.string.licenses_myoon), style = MyoonType.ArtistName, color = MyoonColors.TextSecondary)
            }

            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Label(stringResource(R.string.licenses_components), Modifier.padding(bottom = Space.xs))
                RowDivider()
                Credits.forEachIndexed { i, (name, license) ->
                    if (i > 0) RowDivider()
                    NameValue(name, license)
                }
                RowDivider()
            }

            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Label(stringResource(R.string.licenses_services), Modifier.padding(bottom = Space.xs))
                RowDivider()
                NameValue(stringResource(R.string.licenses_lrclib), "lrclib.net")
                RowDivider()
            }

            Column(verticalArrangement = Arrangement.spacedBy(Space.xs), modifier = Modifier.padding(bottom = Space.xl)) {
                Label(stringResource(R.string.licenses_full_texts), Modifier.padding(bottom = Space.xs))
                RowDivider()
                LicenseTexts.forEachIndexed { i, (name, asset) ->
                    if (i > 0) RowDivider()
                    LicenseText(name, asset)
                }
                RowDivider()
            }
        }
    }
}

@Composable
private fun Label(text: String, modifier: Modifier = Modifier) =
    Text(text, style = MyoonType.LabelMd, color = MyoonColors.TextSecondary, modifier = modifier.androidxHeading())

@Composable
private fun NameValue(name: String, value: String) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = Space.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Text(name, style = MyoonType.BodyMd, color = MyoonColors.TextPrimary, modifier = Modifier.weight(1f))
        Text(value, style = MyoonType.MetaSm, color = MyoonColors.TextSecondary)
    }
}

/** A row that unfolds the bundled text of one licence. */
@Composable
private fun LicenseText(name: String, asset: String) {
    val context = LocalContext.current
    var open by rememberSaveable(asset) { mutableStateOf(false) }
    val text = remember(asset, open) {
        if (!open) "" else runCatching { context.assets.open(asset).bufferedReader().use { it.readText() } }.getOrDefault("")
    }
    val turn by animateFloatAsState(if (open) 90f else 0f, label = "chevron")
    val shown = stringResource(if (open) R.string.licenses_text_open else R.string.licenses_text_closed)
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .pressClickable(pressedScale = PressScale.Wide, role = Role.Button) { open = !open }
                .semantics { stateDescription = shown }
                .padding(vertical = Space.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Text(name, style = MyoonType.BodyMd, color = MyoonColors.TextPrimary, modifier = Modifier.weight(1f))
            Icon(Symbols.ChevronRight, null, tint = MyoonColors.TextSecondary, modifier = Modifier.size(20.dp).rotate(turn))
        }
        AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Text(
                text,
                style = MyoonType.MetaSm.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp),
                color = MyoonColors.TextSecondary,
                modifier = Modifier.padding(bottom = Space.md),
            )
        }
    }
}
