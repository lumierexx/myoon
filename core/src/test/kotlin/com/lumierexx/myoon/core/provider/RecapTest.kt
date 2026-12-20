// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.provider

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecapTest {
    private fun p(id: String, name: String) = AccountPlaylist(id, name)

    @Test
    fun findsTheNewestRecapFromHomeOrLibrary() {
        val home = listOf(p("a", "Mix Harian"), p("r24", "Your 2024 Recap"))
        val library = listOf(p("r25", "Rekap 2025 Kamu"), p("b", "Santai"))
        assertEquals("r25", Recap.find(home, library)?.id)
    }

    @Test
    fun nothingWithoutAWholeWordRecap() {
        assertNull(Recap.find(listOf(p("x", "Recapture the Night"), p("y", "Lagu Favorit")), emptyList()))
    }
}
