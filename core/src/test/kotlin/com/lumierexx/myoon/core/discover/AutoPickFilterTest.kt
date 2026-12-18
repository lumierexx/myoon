// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.discover

import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.model.TrackKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoPickFilterTest {
    private fun t(id: String, ms: Long?, kind: TrackKind?, title: String = "Song $id") =
        Track(TrackId(id), title, "Artist", durationMs = ms, kind = kind)

    private val base = t("base", 240_000, TrackKind.Song)

    @Test
    fun mixedCandidatesKeepOnlyMusic() {
        val candidates = listOf(
            t("song", 215_000, TrackKind.Song),
            t("mv", 250_000, TrackKind.MusicVideo),
            t("short", 45_000, TrackKind.Short, "Lagu ini viral #shorts"),
            t("vlog", 12 * 60_000L, TrackKind.Video, "Sehari di Tokyo"),
            t("live", null, TrackKind.Live, "Radio 24/7"),
            t("episode", 24 * 60_000L, TrackKind.MusicVideo, "Episode 4"),
            t("noLength", null, TrackKind.Song),
            t("tiny", 40_000, TrackKind.Song),
            t("vlogTitle", 9 * 60_000L, null, "Studio VLOG #12"),
        )
        assertEquals(listOf("song", "mv"), AutoPickFilter.keep(candidates, base).map { it.id.value })
    }

    @Test
    fun shortsAndLiveAreRejectedEvenWithMusicLength() {
        assertFalse(AutoPickFilter.accepts(t("s", 180_000, TrackKind.Short), base))
        assertFalse(AutoPickFilter.accepts(t("l", 180_000, TrackKind.Live), base))
        assertTrue(AutoPickFilter.accepts(t("u", 180_000, null), base))
    }

    @Test
    fun longBaseSongAllowsLongCandidates() {
        val longBase = t("suite", 20 * 60_000L, TrackKind.Song)
        val long = t("long", 22 * 60_000L, TrackKind.Song)
        assertFalse(AutoPickFilter.accepts(long, base))
        assertTrue(AutoPickFilter.accepts(long, longBase))
        assertFalse(AutoPickFilter.accepts(t("huge", 60 * 60_000L, TrackKind.Song), longBase))
    }
}
