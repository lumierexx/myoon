// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.account

import org.junit.Assert.assertEquals
import org.junit.Test

class SignInHostTest {
    @Test
    fun onlyTheSitesOfTheSignInOpen() {
        val good = listOf("accounts.google.com", "accounts.google.co.id", "accounts.google.com.sg", "accounts.google.de", "accounts.youtube.com", "consent.youtube.com", "music.youtube.com")
        // Pages anyone can make on a Google address, countries where the name is not Google's, and lookalikes.
        val bad = listOf(
            "sites.google.com", "docs.google.com", "script.google.com", "www.google.com", "google.com", "accounts.google.tk", "accounts.google.xx", "www.google.co.id",
            "accounts.google.x.com", "google.abc.me", "accounts.google.zip", "google.com.evil.com", "evilgoogle.com", "notyoutube.com", "accounts-google.com",
            "accounts.google.", "accounts.google.co.id.evil.com", "",
        )
        assertEquals(good, (good + bad).filter(::isGoogleHost))
    }
}
