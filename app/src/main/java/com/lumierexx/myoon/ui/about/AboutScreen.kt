// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.about

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.ui.components.MyoonIconButton
import com.lumierexx.myoon.ui.components.MyoonIcons
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType

/** Tentang: opened from the account button; holds the unofficial-app disclaimer. */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val version = remember(context) {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(MyoonColors.Background)
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        MyoonIconButton(
            icon = MyoonIcons.ChevronLeft,
            contentDescription = stringResource(R.string.action_back),
            onClick = onBack,
            visualSize = 44.dp,
            background = MyoonColors.SurfaceHighest,
            modifier = Modifier.padding(top = 16.dp),
        )
        Text(
            stringResource(R.string.about_title),
            style = MyoonType.ScreenTitle,
            color = MyoonColors.OnBackground,
            modifier = Modifier
                .padding(top = 20.dp)
                .semantics { heading() },
        )
        Image(
            painterResource(R.drawable.myoon_logo),
            contentDescription = stringResource(R.string.app_name),
            modifier = Modifier
                .padding(top = 24.dp)
                .width(160.dp),
        )
        Text(
            stringResource(R.string.about_version, version),
            style = MyoonType.ListArtist,
            color = MyoonColors.OnBackgroundMuted,
            modifier = Modifier.padding(top = 8.dp),
        )
        Heading(stringResource(R.string.about_disclaimer_title))
        Paragraph(stringResource(R.string.about_disclaimer))
        Paragraph(stringResource(R.string.about_trademark))
        Heading(stringResource(R.string.about_license_title))
        Paragraph(stringResource(R.string.about_license))
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun Heading(text: String) {
    Text(
        text,
        style = MyoonType.SectionTitle,
        color = MyoonColors.OnBackground,
        modifier = Modifier
            .padding(top = 28.dp, bottom = 8.dp)
            .semantics { heading() },
    )
}

@Composable
private fun Paragraph(text: String) {
    Text(text, style = MyoonType.Body, color = MyoonColors.OnBackgroundMuted, modifier = Modifier.padding(bottom = 12.dp))
}
