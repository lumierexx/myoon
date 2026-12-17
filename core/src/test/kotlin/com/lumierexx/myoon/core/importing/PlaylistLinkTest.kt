// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.importing

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistLinkTest {
    private val id = "PLx0sYbCqOb8TBPRdmBHs5Iftvv9TPboYG"

    @Test
    fun acceptsTheUsualLinkShapes() {
        listOf(
            "https://music.youtube.com/playlist?list=$id",
            "https://music.youtube.com/playlist?list=$id&si=abc123",
            "  https://www.youtube.com/playlist?list=$id  ",
            "https://m.youtube.com/watch?v=dQw4w9WgXcQ&list=$id&index=3",
            "https://youtu.be/dQw4w9WgXcQ?list=$id",
            "youtube.com/playlist?list=$id",
            "https://music.youtube.com/browse/VL$id?list=VL$id",
            id,
        ).forEach { assertEquals(it, LinkResult.Ok(id), PlaylistLink.parse(it)) }
        assertEquals(LinkResult.Ok("OLAK5uy_kVb1GS5Bg1N9i7TfXc1ycfzW4ugz8HpNc"), PlaylistLink.parse("https://music.youtube.com/playlist?list=OLAK5uy_kVb1GS5Bg1N9i7TfXc1ycfzW4ugz8HpNc"))
    }

    @Test
    fun rejectsWhatCannotBeImportedWithoutLogin() {
        assertEquals(LinkResult.Rejected(LinkProblem.NeedsLogin), PlaylistLink.parse("https://music.youtube.com/playlist?list=LM"))
        assertEquals(LinkResult.Rejected(LinkProblem.NeedsLogin), PlaylistLink.parse("https://www.youtube.com/playlist?list=WL"))
        assertEquals(LinkResult.Rejected(LinkProblem.Mix), PlaylistLink.parse("https://music.youtube.com/watch?v=abc&list=RDAMVMabcdefghijk"))
        listOf(
            "",
            "lagu enak",
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://example.com/playlist?list=$id",
            "https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M",
        ).forEach { assertEquals(it, LinkResult.Rejected(LinkProblem.NotAPlaylist), PlaylistLink.parse(it)) }
    }
}
