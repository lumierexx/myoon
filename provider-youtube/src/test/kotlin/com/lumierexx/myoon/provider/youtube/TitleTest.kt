// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.provider.youtube

import org.junit.Assert.assertEquals
import org.junit.Test

class TitleTest {
    @Test
    fun artistPrefixIsRemovedOnlyWhenItIsTheUploader() {
        assertEquals("Pesta bunga melati", YouTubeMusicProvider.cleanTitle("Bayu Selatan - Pesta bunga melati", "Bayu Selatan"))
        assertEquals("Terikat", YouTubeMusicProvider.cleanTitle("Terikat", "Nadin Amizah"))
        assertEquals("Hindia - Seadanya", YouTubeMusicProvider.cleanTitle("Hindia - Seadanya", "Bayu Selatan"))
        assertEquals("Bayu Selatan -", YouTubeMusicProvider.cleanTitle("Bayu Selatan -", "Bayu Selatan"))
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
