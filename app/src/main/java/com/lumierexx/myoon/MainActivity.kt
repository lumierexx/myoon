// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import com.lumierexx.myoon.ui.player.PlayerScreen
import com.lumierexx.myoon.ui.player.PlayerViewModel
import com.lumierexx.myoon.ui.theme.MyoonTheme

@UnstableApi
class MainActivity : ComponentActivity() {

    private val player: PlayerViewModel by viewModels()

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* optional; playback works either way */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()
        setContent {
            MyoonTheme {
                val state by player.state.collectAsStateWithLifecycle()
                PlayerScreen(
                    state = state,
                    onPlayFrom = player::playFrom,
                    onEnqueue = { player.enqueue(state.library[it]) },
                    onTogglePlay = player::togglePlay,
                    onNext = player::next,
                    onPrevious = player::previous,
                    onSeek = player::seekTo,
                    onToggleShuffle = player::toggleShuffle,
                    onCycleRepeat = player::cycleRepeat,
                    onPlayQueueItem = player::playQueueItem,
                    onRemoveQueueItem = player::removeQueueItem,
                    onDismissError = player::dismissError,
                )
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
