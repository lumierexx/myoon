// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon

import com.lumierexx.myoon.core.playback.StreamUrlCache
import com.lumierexx.myoon.core.provider.CatalogProvider
import com.lumierexx.myoon.core.provider.StreamResolver
import com.lumierexx.myoon.provider.RoutingProvider
import com.lumierexx.myoon.provider.testaudio.TestAudioProvider
import com.lumierexx.myoon.provider.youtube.YouTubeMusicProvider

/** Manual dependency graph. */
class AppGraph {
    val testAudio = TestAudioProvider()
    val youTubeMusic by lazy { YouTubeMusicProvider() }
    private val router by lazy { RoutingProvider(testAudio, youTubeMusic, youTubeMusic) }
    val catalog: CatalogProvider get() = router
    val streamResolver: StreamResolver get() = router
    val streamUrlCache by lazy { StreamUrlCache(router) }
}
