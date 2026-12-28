// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.provider.youtube

import com.grack.nanojson.JsonParser
import com.lumierexx.myoon.core.model.TrackKind
import com.lumierexx.myoon.core.provider.AccountException
import com.lumierexx.myoon.core.provider.AccountProblem
import java.io.IOException
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeMusicAccountTest {
    private val cookies = "SID=s; SAPISID=abc123; HSID=h"

    @Test
    fun sapisidHashMatchesTheWebFormat() {
        // sha1("1700000000 abc123 https://music.youtube.com")
        val expected = java.security.MessageDigest.getInstance("SHA-1")
            .digest("1700000000 abc123 https://music.youtube.com".toByteArray()).joinToString("") { "%02x".format(it) }
        assertEquals("SAPISIDHASH 1700000000_$expected", YouTubeMusicAccount.sapisidHash("abc123", 1_700_000_000))
        assertEquals("abc123", YouTubeMusicAccount.cookieValue(cookies, "SAPISID"))
        assertTrue(YouTubeMusicAccount.isSession(cookies))
        assertTrue(!YouTubeMusicAccount.isSession("PREF=x; VISITOR_INFO1_LIVE=y"))
        assertTrue(!YouTubeMusicAccount.isSession(null))
    }

    /** Captures every request; answers [body]. */
    private class Capture(val body: String, val code: Int = 200) : Interceptor {
        val hosts = mutableListOf<String>()
        val cookieHeaders = mutableListOf<String?>()
        override fun intercept(chain: Interceptor.Chain): Response {
            val r = chain.request()
            hosts += r.url.host
            cookieHeaders += r.header("Cookie")
            return Response.Builder().request(r).protocol(Protocol.HTTP_1_1).code(code).message("x")
                .body(body.toResponseBody()).build()
        }
    }

    @Test
    fun cookiesGoOnlyToMusicYoutubeAndExpiredSessionsAreReported() = runBlocking {
        val capture = Capture("""{"actions":[{"openPopupAction":{"popup":{"multiPageMenuRenderer":{"header":{"activeAccountHeaderRenderer":{"accountName":{"runs":[{"text":"Akun Uji"}]}}}}}}}]}""")
        val account = YouTubeMusicAccount(OkHttpClient.Builder().addInterceptor(capture).build(), clientVersion = { "1.0" })
        assertEquals("Akun Uji", account.accountName(cookies))
        assertEquals(listOf("music.youtube.com"), capture.hosts)
        assertEquals(cookies, capture.cookieHeaders.single())

        val expired = YouTubeMusicAccount(OkHttpClient.Builder().addInterceptor(Capture("{}", code = 401)).build(), clientVersion = { "1.0" })
        val problem = runCatching { expired.playlists(cookies) }.exceptionOrNull() as AccountException
        assertEquals(AccountProblem.Expired, problem.problem)
        assertTrue("no cookie in messages", "abc123" !in problem.message.orEmpty())

        val signedOutPage = YouTubeMusicAccount(OkHttpClient.Builder().addInterceptor(Capture("{}")).build(), clientVersion = { "1.0" })
        assertEquals(AccountProblem.Expired, (runCatching { signedOutPage.accountName(cookies) }.exceptionOrNull() as AccountException).problem)

        val none = runCatching { account.playlists("PREF=x") }.exceptionOrNull() as AccountException
        assertEquals(AccountProblem.SignedOut, none.problem)
    }

    @Test
    fun networkFailureIsReportedAsNetwork() = runBlocking {
        val failing = OkHttpClient.Builder().addInterceptor { throw IOException("offline") }.build()
        val account = YouTubeMusicAccount(failing, clientVersion = { "1.0" })
        assertEquals(AccountProblem.Network, (runCatching { account.home(cookies) }.exceptionOrNull() as AccountException).problem)
    }

    private fun listItem(id: String, title: String, artist: String, duration: String, type: String) = """
        {"musicResponsiveListItemRenderer":{
          "playlistItemData":{"videoId":"$id"},
          "overlay":{"musicItemThumbnailOverlayRenderer":{"content":{"musicPlayButtonRenderer":{"playNavigationEndpoint":{"watchEndpoint":{"videoId":"$id",
            "watchEndpointMusicSupportedConfigs":{"watchEndpointMusicConfig":{"musicVideoType":"$type"}}}}}}}},
          "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[{"url":"small"},{"url":"big-$id"}]}}},
          "flexColumns":[
            {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"$title"}]}}},
            {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"$artist","navigationEndpoint":{"browseEndpoint":{"browseId":"UC1",
              "browseEndpointContextSupportedConfigs":{"browseEndpointContextMusicConfig":{"pageType":"MUSIC_PAGE_TYPE_ARTIST"}}}}},{"text":" • "},{"text":"Album"}]}}}
          ],
          "fixedColumns":[{"musicResponsiveListItemFixedColumnRenderer":{"text":{"runs":[{"text":"$duration"}]}}}]
        }}"""

    @Test
    fun parsesPlaylistsTracksHomeAndContinuation() {
        val playlists = JsonParser.`object`().from(
            """{"contents":{"gridRenderer":{"items":[
              {"musicTwoRowItemRenderer":{"title":{"runs":[{"text":"Playlist baru"}]},"navigationEndpoint":{"createPlaylistEndpoint":{}}}},
              {"musicTwoRowItemRenderer":{"title":{"runs":[{"text":"Lagu yang disukai"}]},"subtitle":{"runs":[{"text":"Playlist otomatis"}]},
                "navigationEndpoint":{"browseEndpoint":{"browseId":"VLLM"}}}},
              {"musicTwoRowItemRenderer":{"title":{"runs":[{"text":"Santai"}]},"subtitle":{"runs":[{"text":"12 lagu"}]},
                "thumbnailRenderer":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[{"url":"p1"}]}}},
                "navigationEndpoint":{"browseEndpoint":{"browseId":"VLPLabc"}}}}
            ]}}}""",
        )
        assertEquals(listOf("LM", "PLabc"), YouTubeMusicAccount.parsePlaylists(playlists).map { it.id })
        assertEquals("p1", YouTubeMusicAccount.parsePlaylists(playlists)[1].artworkUrl)

        val page = JsonParser.`object`().from(
            """{"contents":[${listItem("v1", "Pelukan", "Nadin Amizah", "4:20", "MUSIC_VIDEO_TYPE_ATV")},
               ${listItem("v2", "Vlog", "Kreator", "1:02:03", "MUSIC_VIDEO_TYPE_UGC")}],
               "continuations":[{"nextContinuationData":{"continuation":"TOKEN1"}}]}""",
        )
        val tracks = YouTubeMusicAccount.parseTracks(page)
        assertEquals(listOf("v1", "v2"), tracks.map { it.id.value })
        assertEquals("Nadin Amizah", tracks[0].artist)
        assertEquals(260_000L, tracks[0].durationMs)
        assertEquals("big-v1", tracks[0].artworkUrl)
        assertEquals(TrackKind.Song, tracks[0].kind)
        assertEquals(TrackKind.Video, tracks[1].kind)
        assertEquals(3_723_000L, tracks[1].durationMs)
        assertEquals("TOKEN1", YouTubeMusicAccount.continuation(page))
        assertNull(YouTubeMusicAccount.continuation(JsonParser.`object`().from("{}")))
        // The suggestions under a finished playlist are not its next page.
        val suggestions = """"continuations":[{"nextContinuationData":{"continuation":"SUGGESTIONS"}}]"""
        fun playlist(own: String) = JsonParser.`object`().from(
            """{"sectionListRenderer":{$suggestions,"contents":[{"musicPlaylistShelfRenderer":{"contents":[$own]}}]}}""",
        )
        assertNull(YouTubeMusicAccount.continuation(playlist("")))
        val more = """{"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"NEXT"}}}}"""
        assertEquals("NEXT", YouTubeMusicAccount.continuation(playlist(more)))

        val home = JsonParser.`object`().from(
            """{"contents":[
              {"musicCarouselShelfRenderer":{"header":{"musicCarouselShelfBasicHeaderRenderer":{"title":{"runs":[{"text":"Pilihan cepat"}]}}},
                "contents":[${listItem("a", "A", "X", "3:00", "MUSIC_VIDEO_TYPE_ATV")},${listItem("b", "B", "Y", "3:10", "MUSIC_VIDEO_TYPE_OMV")},
                  {"musicTwoRowItemRenderer":{"title":{"runs":[{"text":"C"}]},"subtitle":{"runs":[{"text":"Lagu"}]},
                   "navigationEndpoint":{"watchEndpoint":{"videoId":"c"}}}}]}},
              {"musicCarouselShelfRenderer":{"header":{"musicCarouselShelfBasicHeaderRenderer":{"title":{"runs":[{"text":"Album"}]}}},
                "contents":[{"musicTwoRowItemRenderer":{"title":{"runs":[{"text":"Album"}]},"navigationEndpoint":{"browseEndpoint":{"browseId":"MPRE1"}}}}]}}
            ]}""",
        )
        val shelves = YouTubeMusicAccount.parseHome(home)
        assertEquals(listOf("Pilihan cepat"), shelves.map { it.title })
        assertEquals(listOf("a", "b", "c"), shelves[0].tracks.map { it.id.value })
    }
}
