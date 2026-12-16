// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.Modifier
import com.lumierexx.myoon.ui.pending.AutoDjPreviewScreen
import com.lumierexx.myoon.ui.pending.CollectionPreviewScreen
import com.lumierexx.myoon.ui.pending.LyricsPreviewScreen
import com.lumierexx.myoon.ui.pending.LyricsPreviewState
import com.lumierexx.myoon.ui.pending.ProfilePreviewScreen
import com.lumierexx.myoon.ui.theme.MyoonTheme

/**
 * Debug only: renders a preview-only screen on the device for screenshot
 * comparison. `adb shell am start -n com.lumierexx.myoon.debug/com.lumierexx.myoon.DesignGalleryActivity --es screen koleksi`
 * (koleksi, autodj, profil, lirik, lirik-biasa, lirik-memuat, lirik-kosong, lirik-gagal).
 */
class DesignGalleryActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        val screen = intent.getStringExtra("screen") ?: "koleksi"
        setContent {
            MyoonTheme {
                val m = Modifier.statusBarsPadding()
                when (screen) {
                    "autodj" -> AutoDjPreviewScreen(m)
                    "profil" -> ProfilePreviewScreen(m)
                    "lirik" -> LyricsPreviewScreen(LyricsPreviewState.Synced, m)
                    "lirik-biasa" -> LyricsPreviewScreen(LyricsPreviewState.Plain, m)
                    "lirik-memuat" -> LyricsPreviewScreen(LyricsPreviewState.Loading, m)
                    "lirik-kosong" -> LyricsPreviewScreen(LyricsPreviewState.Empty, m)
                    "lirik-gagal" -> LyricsPreviewScreen(LyricsPreviewState.Failed, m)
                    else -> CollectionPreviewScreen(m)
                }
            }
        }
    }
}
