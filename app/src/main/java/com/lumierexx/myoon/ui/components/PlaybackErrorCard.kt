// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lumierexx.myoon.R
import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Radius
import com.lumierexx.myoon.ui.theme.Space

/** What is wrong with a song from the phone's own files. */
sealed interface DeviceSongProblem {
    /** No access to audio files; [action] asks for it or opens the settings. */
    data class NoAccess(@param:StringRes val label: Int, val action: () -> Unit) : DeviceSongProblem
    data object Missing : DeviceSongProblem
}

/** Playback failure, shown above the dock and in Pemutar: reason, "Coba lagi", close. */
@Composable
fun PlaybackErrorCard(
    reason: Reason,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    autoResume: Boolean = false,
    device: DeviceSongProblem? = null,
) {
    val text = when (device) {
        is DeviceSongProblem.NoAccess -> FailureText(Symbols.Lock, R.string.fail_device_access_title, R.string.fail_device_access_body)
        DeviceSongProblem.Missing -> FailureText(Symbols.Block, R.string.fail_device_missing_title, R.string.fail_device_missing_body)
        null -> failureText(reason, forSearch = false)
    }
    val shape = RoundedCornerShape(Radius.lg)
    Row(
        modifier
            .fillMaxWidth()
            .background(MyoonColors.SurfaceSecondary, shape)
            .border(1.dp, MyoonColors.Outline, shape)
            .padding(start = Space.lg, top = Space.md, bottom = Space.md, end = Space.xs)
            .semantics(mergeDescendants = false) { liveRegion = LiveRegionMode.Assertive },
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Icon(text.icon, null, tint = MyoonColors.Error, modifier = Modifier.padding(top = 2.dp).size(20.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Text(stringResource(text.title), style = MyoonType.SongTitle, color = MyoonColors.TextPrimary)
            Text(stringResource(if (autoResume && reason == Reason.NETWORK) R.string.fail_network_auto else text.body), style = MyoonType.ArtistName, color = MyoonColors.TextSecondary)
            PillButton(
                stringResource((device as? DeviceSongProblem.NoAccess)?.label ?: R.string.action_retry),
                (device as? DeviceSongProblem.NoAccess)?.action ?: onRetry,
                modifier = Modifier.padding(top = Space.xs),
                horizontalPadding = Space.lg,
            )
        }
        IconButton48(Symbols.Close, stringResource(R.string.action_dismiss), onDismiss, iconSize = 18.dp)
    }
}
