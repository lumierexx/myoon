// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.provider.youtube

import org.junit.Assert.assertEquals
import org.junit.Test

class TitleTest {
    @Test
    fun artistPrefixIsRemovedOnlyWhenItIsTheUploader() {
        assertEquals("Gala bunga matahari", YouTubeMusicProvider.cleanTitle("Sal Priadi - Gala bunga matahari", "Sal Priadi"))
        assertEquals("Bertaut", YouTubeMusicProvider.cleanTitle("Bertaut", "Nadin Amizah"))
        assertEquals("Hindia - Secukupnya", YouTubeMusicProvider.cleanTitle("Hindia - Secukupnya", "Sal Priadi"))
        assertEquals("Sal Priadi -", YouTubeMusicProvider.cleanTitle("Sal Priadi -", "Sal Priadi"))
    }

    @Test
    fun loudnessFromOldAndCurrentAudioConfig() {
        val old = com.grack.nanojson.JsonObject().apply { put("loudnessDb", 4.5) }
        org.junit.Assert.assertEquals(4.5f, YouTubeMusicProvider.loudnessFrom(old)!!, 0.001f)
        val now = com.grack.nanojson.JsonObject().apply {
            put("perceptualLoudnessDb", -8.29)
            put("trackAbsoluteLoudnessLkfs", -8.29)
            put("loudnessTargetLkfs", -14)
        }
        org.junit.Assert.assertEquals(5.71f, YouTubeMusicProvider.loudnessFrom(now)!!, 0.001f)
        org.junit.Assert.assertNull(YouTubeMusicProvider.loudnessFrom(com.grack.nanojson.JsonObject()))
    }
}
