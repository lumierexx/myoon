// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import com.lumierexx.myoon.ui.library.LibraryViewModel
import com.lumierexx.myoon.ui.nav.MyoonAppUi
import com.lumierexx.myoon.ui.player.PlayerViewModel
import com.lumierexx.myoon.ui.search.SearchViewModel
import com.lumierexx.myoon.ui.theme.MyoonTheme

@UnstableApi
class MainActivity : ComponentActivity() {

    private val player: PlayerViewModel by viewModels()
    private val search: SearchViewModel by viewModels()
    private val library: LibraryViewModel by viewModels()

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* optional; playback works either way */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        // First of all: ViewModels are handed everything in the intent, and any app can start this screen.
        intent = OutsideIntent.cleaned(intent)
        super.onCreate(savedInstanceState)
        // Always dark: light system-bar icons on a transparent bar.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        requestNotificationPermissionIfNeeded()
        setContent {
            MyoonTheme { MyoonAppUi(player, search, library, appGraph.prefs) }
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
