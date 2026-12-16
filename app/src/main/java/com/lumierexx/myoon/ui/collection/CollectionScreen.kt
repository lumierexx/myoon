// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.collection

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType

/**
 * Koleksi. Until stage 4 (Room) there is nothing to collect, so this is the
 * design's empty state: one sentence and one button to Cari.
 */
@Composable
fun CollectionScreen(contentPadding: PaddingValues, onGoToSearch: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding)
            .statusBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        Text(
            stringResource(R.string.collection_title),
            style = MyoonType.ScreenTitle,
            color = MyoonColors.OnBackground,
            modifier = Modifier.padding(top = 24.dp, bottom = 24.dp),
        )
        Text(
            stringResource(R.string.collection_empty),
            style = MyoonType.Body,
            color = MyoonColors.OnBackgroundMuted,
        )
        Box(
            Modifier
                .padding(top = 20.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MyoonColors.Accent)
                .clickable(role = Role.Button, onClick = onGoToSearch)
                .heightIn(min = 48.dp)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(R.string.collection_empty_action), style = MyoonType.Button, color = MyoonColors.OnAccent)
        }
    }
}
