// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.about

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.ui.components.IconButton48
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.components.androidxHeading
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Space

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
                Text(
                    stringResource(R.string.app_name),
                    style = MyoonType.LabelMd,
                    color = MyoonColors.TextSecondary,
                    modifier = Modifier.androidxHeading(),
                )
                Text("GPL-3.0-or-later", style = MyoonType.BodyMd, color = MyoonColors.TextPrimary)
                Text(stringResource(R.string.licenses_myoon), style = MyoonType.ArtistName, color = MyoonColors.TextSecondary)
            }

            Text(
                stringResource(R.string.licenses_free_distribution),
                style = MyoonType.ArtistName,
                color = MyoonColors.TextPrimary,
            )
        }
    }
}
