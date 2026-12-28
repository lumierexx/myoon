// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.util.UnstableApi
import com.lumierexx.myoon.ui.Movement
import com.lumierexx.myoon.ui.batterySaver
import com.lumierexx.myoon.ui.followMovement
import com.lumierexx.myoon.ui.library.LibraryViewModel
import com.lumierexx.myoon.ui.nav.MyoonAppUi
import com.lumierexx.myoon.ui.player.PlayerViewModel
import com.lumierexx.myoon.ui.search.SearchViewModel
import com.lumierexx.myoon.ui.theme.MyoonTheme
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

@UnstableApi
class MainActivity : ComponentActivity() {

    private val player: PlayerViewModel by viewModels()
    private val search: SearchViewModel by viewModels()
    private val library: LibraryViewModel by viewModels()

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* optional; playback works either way */ }

    /** Shortcuts, widget taps and links, handled one by one by the shell. */
    private val requests = Channel<AppRequest>(Channel.UNLIMITED)

    /** Smoother pictures while something follows the finger. */
    private val movement = Movement(lifecycleScope)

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
        // Not again when Android rebuilds the screen.
        if (savedInstanceState == null) AppRequest.from(intent)?.let(requests::trySend)
        val incoming = requests.receiveAsFlow()
        setContent {
            MyoonTheme {
                Box(Modifier.nestedScroll(movement)) { MyoonAppUi(player, search, library, appGraph.prefs, incoming) }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { followMovement(movement.going, appGraph.prefs.lightMode, batterySaver(this@MainActivity)) }
        }
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        movement.onTouch(event.actionMasked)
        return super.dispatchTouchEvent(event)
    }

    override fun onNewIntent(intent: Intent) {
        val clean = OutsideIntent.cleaned(intent)
        super.onNewIntent(clean)
        AppRequest.from(clean)?.let(requests::trySend)
    }

    override fun onStart() {
        super.onStart()
        // The first song after opening the app starts sooner with the connections already open.
        appGraph.appScope.launch { appGraph.youTubeMusic.warmUp() }
        appGraph.appScope.launch { appGraph.versionNews.check() }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
