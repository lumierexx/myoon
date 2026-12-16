// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon

import com.lumierexx.myoon.core.playback.StreamUrlCache
import com.lumierexx.myoon.core.provider.CatalogProvider
import com.lumierexx.myoon.core.provider.StreamResolver
import com.lumierexx.myoon.provider.testaudio.TestAudioProvider

/** Manual dependency graph. Stage 3 swaps the test provider for YouTube. */
class AppGraph {
    val testAudio = TestAudioProvider()
    val catalog: CatalogProvider = testAudio
    val streamResolver: StreamResolver = testAudio
    val streamUrlCache = StreamUrlCache(streamResolver)
}
