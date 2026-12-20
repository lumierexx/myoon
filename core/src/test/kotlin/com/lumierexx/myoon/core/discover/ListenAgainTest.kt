// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.discover

import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.model.TrackKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ListenAgainTest {
    private fun t(id: String, kind: TrackKind? = TrackKind.Song) = Track(TrackId(id), "Song $id", "A", durationMs = 200_000, kind = kind)

    @Test
    fun returnsToOftenPlayedMusicNotJustPlayed() {
        val history = buildList {
            // The ten newest plays are already in "Baru Diputar".
            for (i in 1..10) add(Played(t("new$i"), playCount = 5, playedAt = 1_000L + i))
            add(Played(t("a"), playCount = 7, playedAt = 50))
            add(Played(t("b"), playCount = 3, playedAt = 10))
            add(Played(t("c"), playCount = 3, playedAt = 40))
            add(Played(t("d"), playCount = 2, playedAt = 30))
            add(Played(t("once"), playCount = 1, playedAt = 20))
            add(Played(t("vlog", TrackKind.Video), playCount = 9, playedAt = 5))
            add(Played(t("short", TrackKind.Short), playCount = 9, playedAt = 6))
        }
        // Most played first; same count: the one heard longer ago first.
        assertEquals(listOf("a", "b", "c", "d"), Mixer.listenAgain(history).map { it.id.value })
    }

    @Test
    fun tooFewMeansNoShelf() {
        val history = listOf(Played(t("a"), 3, 1), Played(t("b"), 2, 2))
        assertTrue(Mixer.listenAgain(history, skipRecent = 0).isEmpty())
        assertEquals(2, Mixer.listenAgain(history, skipRecent = 0, minimum = 2).size)
    }
}
