// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon

import android.content.Context
import com.lumierexx.myoon.core.playback.StreamUrlCache
import com.lumierexx.myoon.core.provider.CatalogProvider
import com.lumierexx.myoon.core.provider.StreamResolver
import com.lumierexx.myoon.data.LocalPrefs
import com.lumierexx.myoon.playback.MediaCache
import com.lumierexx.myoon.provider.RoutingProvider
import com.lumierexx.myoon.provider.testaudio.TestAudioProvider
import com.lumierexx.myoon.provider.youtube.YouTubeMusicProvider

/** Manual dependency graph. */
class AppGraph(private val app: Context) {
    /** Bundled test tones: debug builds only (null in release). */
    val testAudio: TestAudioProvider? = DevFeatures.testAudio()
    val youTubeMusic by lazy { YouTubeMusicProvider() }
    private val router by lazy { RoutingProvider(testAudio, youTubeMusic, youTubeMusic) }
    val catalog: CatalogProvider get() = router
    val streamResolver: StreamResolver get() = router
    val streamUrlCache by lazy { StreamUrlCache(router) }
    val prefs by lazy { LocalPrefs(app) }

    /** Media cache: one instance per folder for the whole process (SimpleCache requirement). */
    val mediaCache by lazy { MediaCache.create(app) }
}
