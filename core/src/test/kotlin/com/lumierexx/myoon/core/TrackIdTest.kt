// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core

import com.lumierexx.myoon.core.model.TrackId
import org.junit.Assert.assertEquals
import org.junit.Test

class TrackIdTest {
    @Test
    fun keepsValue() = assertEquals("abc123", TrackId("abc123").value)

    @Test(expected = IllegalArgumentException::class)
    fun rejectsBlank() {
        TrackId("  ")
    }
}
