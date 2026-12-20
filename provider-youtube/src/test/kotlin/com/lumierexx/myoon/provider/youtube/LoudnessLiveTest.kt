// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.provider.youtube

import com.grack.nanojson.JsonObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.schabi.newpipe.extractor.ServiceList

/** Where the extractor keeps the player response, and whether it holds loudness. MYOON_NETWORK_TESTS=1 and MYOON_VIDEO_ID. */
class LoudnessLiveTest {
    @Test
    fun showLoudness() {
        assumeTrue(System.getenv("MYOON_NETWORK_TESTS") == "1")
        val id = System.getenv("MYOON_VIDEO_ID") ?: return
        YouTubeMusicProvider()
        val ex = ServiceList.YouTube.getStreamExtractor(YouTubeMusicProvider.watchUrl(com.lumierexx.myoon.core.model.TrackId(id)))
        ex.fetchPage()
        ex.javaClass.declaredFields.filter { it.type == JsonObject::class.java }.forEach { f ->
            f.isAccessible = true
            val o = f.get(ex) as? JsonObject
            println("${f.name}: keys=${o?.keys?.take(12)} audioConfig=${o?.getObject("playerConfig")?.getObject("audioConfig")}")
        }
    }
}
