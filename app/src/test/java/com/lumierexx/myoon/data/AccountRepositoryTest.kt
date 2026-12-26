// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data

import com.lumierexx.myoon.core.model.Track
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.AccountCatalog
import com.lumierexx.myoon.core.provider.AccountException
import com.lumierexx.myoon.core.provider.AccountPlaylist
import com.lumierexx.myoon.core.provider.AccountProblem
import com.lumierexx.myoon.core.provider.AccountHome
import com.lumierexx.myoon.core.provider.AccountShelf
import com.lumierexx.myoon.core.provider.AccountState
import com.lumierexx.myoon.data.account.AccountRepository
import com.lumierexx.myoon.data.account.SessionCipher
import com.lumierexx.myoon.data.account.SessionStore
import java.io.File
import java.nio.file.Files
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Sign-in storage and sign-out: encrypted at rest, wiped completely, never kept when it does not work. */
class AccountRepositoryTest {
    private val dir: File = Files.createTempDirectory("session").toFile()
    private val file = File(dir, "session.bin")
    private val cookies = "HSID=abc; SAPISID=sapi123; __Secure-3PAPISID=sapi123; SID=secret-sid"

    /** AES-GCM like the Keystore one, with a software key (no Keystore on the laptop). */
    private class SoftCipher : SessionCipher {
        var key: SecretKey? = null
        var destroyed = 0
        private fun key() = key ?: KeyGenerator.getInstance("AES").apply { init(256) }.generateKey().also { key = it }
        override fun encrypt(plain: ByteArray): ByteArray {
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
            return c.iv + c.doFinal(plain)
        }
        override fun decrypt(sealed: ByteArray): ByteArray {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key ?: error("no key"), GCMParameterSpec(128, sealed, 0, 12))
            return c.doFinal(sealed, 12, sealed.size - 12)
        }
        override fun destroy() {
            key = null
            destroyed++
        }
    }

    private class Catalog : AccountCatalog {
        var nameAnswer: () -> String? = { "Akun Uji" }
        var likeAnswer: () -> Unit = {}
        val seenCookies = mutableListOf<String>()
        override suspend fun accountName(cookies: String): String? {
            seenCookies += cookies
            return nameAnswer()
        }
        override suspend fun playlists(cookies: String) = listOf(AccountPlaylist("PL1", "Playlist Akun"))
        override suspend fun playlistTracks(cookies: String, id: String) = emptyList<Track>()
        override suspend fun home(cookies: String) = AccountHome(emptyList())
        override suspend fun setLiked(cookies: String, id: TrackId, liked: Boolean) = likeAnswer()
    }

    private var webWipes = 0

    private fun repo(cipher: SessionCipher, catalog: Catalog) =
        AccountRepository(SessionStore(file, cipher), catalog) { webWipes++ }

    @After
    fun clean() {
        dir.deleteRecursively()
    }

    @Test
    fun signInStoresOnlyEncryptedCookiesAndSurvivesRestart() = runTest {
        val cipher = SoftCipher()
        val catalog = Catalog()
        val first = repo(cipher, catalog)
        assertNull(first.completeLogin(cookies))
        assertEquals(AccountState.SignedIn("Akun Uji"), first.state.value)
        assertEquals("the WebView's own copy is wiped right after sign-in", 1, webWipes)

        val raw = file.readBytes().toString(Charsets.ISO_8859_1)
        listOf("SAPISID", "sapi123", "secret-sid", "Akun Uji").forEach { assertFalse("$it stored in clear", it in raw) }

        // A new process with the same key reads it back.
        val again = repo(cipher, catalog)
        again.load()
        assertEquals(AccountState.SignedIn("Akun Uji"), again.state.value)
        assertEquals(listOf("PL1"), again.playlists().map { it.id })
        assertEquals("cookies reach only the account catalog", cookies, catalog.seenCookies.single())
    }

    @Test
    fun signOutWipesFileKeyAndWebData() = runTest {
        val cipher = SoftCipher()
        val repo = repo(cipher, Catalog())
        repo.completeLogin(cookies)
        webWipes = 0

        repo.signOut()
        assertEquals(AccountState.SignedOut, repo.state.value)
        assertFalse(file.exists())
        assertNull(cipher.key)
        assertEquals(1, cipher.destroyed)
        assertEquals(1, webWipes)
        try {
            repo.playlists()
            fail("reads need a session")
        } catch (e: AccountException) {
            assertEquals(AccountProblem.SignedOut, e.problem)
        }
        val fresh = repo(SoftCipher(), Catalog())
        fresh.load()
        assertEquals(AccountState.SignedOut, fresh.state.value)
    }

    @Test
    fun failedSignInKeepsNothing() = runTest {
        val catalog = Catalog().apply { nameAnswer = { throw AccountException(AccountProblem.Expired, "no account") } }
        val repo = repo(SoftCipher(), catalog)
        assertEquals(AccountProblem.Expired, repo.completeLogin(cookies))
        assertEquals(AccountState.SignedOut, repo.state.value)
        assertFalse(file.exists())
        assertEquals(1, webWipes)
    }

    @Test
    fun unexpectedErrorDuringSignInStillWipesTheWebView() = runTest {
        val repo = repo(SoftCipher(), Catalog().apply { nameAnswer = { error("unexpected answer") } })
        assertEquals(AccountProblem.Unknown, repo.completeLogin(cookies))
        assertEquals(AccountState.SignedOut, repo.state.value)
        assertFalse(file.exists())
        assertEquals(1, webWipes)
    }

    /** YouTube may refuse a whole internet connection for a while (HTTP 403): nobody has to sign in again for that. */
    @Test
    fun aRefusalKeepsTheSession() = runTest {
        val catalog = Catalog()
        val repo = repo(SoftCipher(), catalog)
        repo.completeLogin(cookies)
        catalog.likeAnswer = { throw AccountException(AccountProblem.Refused, "HTTP 403") }
        try {
            repo.setLiked(Track(TrackId("v1"), "t", "a"), true)
            fail("expected failure")
        } catch (e: AccountException) {
            assertEquals(AccountProblem.Refused, e.problem)
        }
        assertEquals(AccountState.SignedIn("Akun Uji"), repo.state.value)
        assertTrue(file.exists())
    }

    @Test
    fun unreadableFileIsWipedAndExpiredSessionSignsOut() = runTest {
        file.writeBytes(ByteArray(40) { 7 })
        val cipher = SoftCipher()
        val broken = repo(cipher, Catalog())
        broken.load()
        assertEquals(AccountState.SignedOut, broken.state.value)
        assertFalse(file.exists())

        val catalog = Catalog()
        val repo = repo(SoftCipher(), catalog)
        repo.completeLogin(cookies)
        catalog.likeAnswer = { throw AccountException(AccountProblem.Expired, "signed out elsewhere") }
        try {
            repo.setLiked(Track(TrackId("v1"), "t", "a"), true)
            fail("expected failure")
        } catch (e: AccountException) {
            assertEquals(AccountProblem.Expired, e.problem)
        }
        assertEquals(AccountState.SignedOut, repo.state.value)
        assertFalse(file.exists())
        assertTrue(webWipes >= 2)
    }
}
