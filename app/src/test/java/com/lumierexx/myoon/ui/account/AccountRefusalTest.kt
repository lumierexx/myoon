// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.account

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.appGraph
import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.AccountCatalog
import com.lumierexx.myoon.core.provider.AccountException
import com.lumierexx.myoon.core.provider.AccountHome
import com.lumierexx.myoon.core.provider.AccountPlaylist
import com.lumierexx.myoon.core.provider.AccountProblem
import com.lumierexx.myoon.data.account.AccountRepository
import com.lumierexx.myoon.data.account.SessionCipher
import com.lumierexx.myoon.data.account.SessionStore
import com.lumierexx.myoon.replace
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowToast

/** YouTube refuses the signed-in account's lists (HTTP 403). */
@RunWith(AndroidJUnit4::class)
class AccountRefusalTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val asked = mutableListOf<String>()
    private var refuses = true

    private val catalog = object : AccountCatalog {
        private fun <T> answer(what: String, value: T): T {
            asked += what
            if (refuses) throw AccountException(AccountProblem.Refused, "HTTP 403")
            return value
        }
        override suspend fun accountName(cookies: String) = "Akun Uji"
        override suspend fun accountPhoto(cookies: String) = answer("photo", null)
        override suspend fun playlists(cookies: String) = answer("playlists", listOf(AccountPlaylist("PL1", "Playlist Akun")))
        override suspend fun playlistTracks(cookies: String, id: String) = answer("tracks", emptyList<Track>())
        override suspend fun home(cookies: String) = answer("home", AccountHome(emptyList()))
        override suspend fun setLiked(cookies: String, id: TrackId, liked: Boolean) = answer("like", Unit)
    }

    private object Plain : SessionCipher {
        override fun encrypt(plain: ByteArray) = plain
        override fun decrypt(sealed: ByteArray) = sealed
        override fun destroy() = Unit
    }

    private fun waitFor(done: () -> Boolean) {
        repeat(250) { shadowOf(Looper.getMainLooper()).idle(); if (done()) return; Thread.sleep(20) }
        throw AssertionError("nothing came")
    }

    @Test
    fun theFirstRefusalEndsTheReadingButNotTheSession() {
        val account = AccountRepository(SessionStore(File(app.cacheDir, "session.bin"), Plain), catalog) {}
        app.appGraph.replace("account", account)
        runBlocking { account.completeLogin("SID=x") }
        val screen = AccountViewModel(app)
        waitFor { screen.ui.value.playlists is Load.Failed }
        assertEquals(Load.Failed(AccountProblem.Refused), screen.ui.value.playlists)
        assertEquals("one question", listOf("playlists"), asked)
        assertTrue(screen.ui.value.signedIn)
        assertNull("no word of an ended session", ShadowToast.getLatestToast())

        // "Coba lagi", when YouTube is willing again.
        asked.clear()
        refuses = false
        screen.refresh()
        waitFor { "photo" in asked }
        assertEquals(listOf("playlists", "home", "photo"), asked)
        assertTrue(screen.ui.value.playlists is Load.Ready)
    }
}
