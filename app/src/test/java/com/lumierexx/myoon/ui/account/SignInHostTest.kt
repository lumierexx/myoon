// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.account

import org.junit.Assert.assertEquals
import org.junit.Test

class SignInHostTest {
    @Test
    fun onlyGooglesOwnSitesOpen() {
        val good = listOf("accounts.google.com", "accounts.google.co.id", "www.google.com.sg", "google.de", "accounts.youtube.com", "music.youtube.com", "ssl.gstatic.com")
        val bad = listOf("accounts.google.x.com", "google.abc.me", "accounts.google.zip", "google.com.evil.com", "evilgoogle.com", "notyoutube.com", "accounts-google.com")
        assertEquals(good, (good + bad).filter(::isGoogleHost))
    }
}
