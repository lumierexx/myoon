// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.lumierexx.myoon.R
import com.lumierexx.myoon.ui.theme.Motion
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Radius
import com.lumierexx.myoon.ui.theme.Space

/** Something just taken out of a list: what is said about it, and how it comes back. */
@Immutable
data class UndoOffer(val text: String, val putBack: () -> Unit)

/** "Urungkan". It comes and goes with [offer]; whoever offers decides for how long. */
@Composable
fun UndoCapsule(offer: UndoOffer?, modifier: Modifier = Modifier) {
    // Still readable while it fades away.
    var last by remember { mutableStateOf(offer) }
    if (offer != null && offer != last) last = offer
    AnimatedVisibility(
        visible = offer != null,
        modifier = modifier,
        enter = fadeIn(Motion.small()) + slideInVertically(Motion.small()) { it / 2 },
        exit = fadeOut(Motion.small()) + slideOutVertically(Motion.small()) { it / 2 },
    ) {
        val said = last ?: return@AnimatedVisibility
        Row(
            Modifier
                .background(MyoonColors.SurfaceElevated, RoundedCornerShape(Radius.capsule))
                .padding(start = Space.page, end = Space.xs, top = Space.xs, bottom = Space.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Text(
                said.text,
                Modifier.weight(1f, fill = false).semantics { liveRegion = LiveRegionMode.Polite },
                style = MyoonType.BodyMd,
                color = MyoonColors.TextPrimary,
            )
            PillButton(stringResource(R.string.undo), { if (offer != null) said.putBack() }, horizontalPadding = Space.lg)
        }
    }
}
