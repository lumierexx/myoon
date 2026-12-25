// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.provider.youtube

import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SongPageTest {
    @Test
    fun onlyClearlyOtherCategoriesAreNotMusicAndEveryKnownCategoryGetsAnAnswer() {
        assertEquals(true, YouTubeMusicProvider.musicFrom("Music", false))
        // An answer, not null: a null would make the song be looked up again and again.
        assertEquals(true, YouTubeMusicProvider.musicFrom("Entertainment", false))
        assertEquals(true, YouTubeMusicProvider.musicFrom("People & Blogs", false))
        assertEquals(false, YouTubeMusicProvider.musicFrom("Gaming", false))
        assertEquals(true, YouTubeMusicProvider.musicFrom("Education", true))
        assertNull(YouTubeMusicProvider.musicFrom("", false))
    }

    @Test
    fun nextIsAnsweredLocallyOnlyInsideWithoutNext() {
        val sent = mutableListOf<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            sent += chain.request().url.encodedPath
            okhttp3.Response.Builder().request(chain.request()).protocol(Protocol.HTTP_2)
                .code(200).message("OK").body("network".toResponseBody()).build()
        }.build()
        val downloader = OkHttpDownloader(client)
        val next = "https://www.youtube.com/youtubei/v1/next?prettyPrint=false"
        val player = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false"

        downloader.withoutNext {
            assertTrue(downloader.get(next).responseBody().length >= 50)
            assertEquals("network", downloader.get(player).responseBody())
        }
        // Related lists and playlists still get the real answer.
        assertEquals("network", downloader.get(next).responseBody())
        assertEquals(listOf("/youtubei/v1/player", "/youtubei/v1/next"), sent)
    }
}
