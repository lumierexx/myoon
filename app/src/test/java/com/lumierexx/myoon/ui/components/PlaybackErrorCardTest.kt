// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.R
import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlaybackErrorCardTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun aDeviceSongWithoutAccessOffersThePermissionInsteadOfRetry() {
        var retries = 0
        var asked = 0
        var problem by mutableStateOf<DeviceSongProblem?>(DeviceSongProblem.NoAccess(R.string.device_permission_allow) { asked++ })
        rule.setContent { PlaybackErrorCard(Reason.UNKNOWN, { retries++ }, {}, device = problem) }
        rule.onNodeWithText("Izin musik belum diberikan").assertExists()
        rule.onNodeWithText("Coba lagi").assertDoesNotExist()
        rule.onNodeWithText("Izinkan").performClick()
        assertEquals(1, asked)
        assertEquals(0, retries)

        problem = DeviceSongProblem.Missing
        rule.onNodeWithText("File tidak ditemukan").assertExists()
        rule.onNodeWithText("Coba lagi").performClick()
        assertEquals(1, retries)
    }
}
