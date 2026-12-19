// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data.account

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Encrypts the session at rest. [destroy] removes the key itself. */
interface SessionCipher {
    fun encrypt(plain: ByteArray): ByteArray
    fun decrypt(sealed: ByteArray): ByteArray
    fun destroy()
}

/**
 * AES-256-GCM with a key that lives in the Android Keystore and never leaves it.
 * Output: 12-byte IV followed by ciphertext and tag.
 */
class KeystoreCipher(private val alias: String = ALIAS) : SessionCipher {
    private val keyStore: KeyStore get() = KeyStore.getInstance(PROVIDER).apply { load(null) }

    private fun key(): SecretKey {
        (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    override fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        return cipher.iv + cipher.doFinal(plain)
    }

    override fun decrypt(sealed: ByteArray): ByteArray {
        val key = keyStore.getKey(alias, null) as? SecretKey ?: throw IllegalStateException("No session key")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, sealed, 0, IV_BYTES))
        return cipher.doFinal(sealed, IV_BYTES, sealed.size - IV_BYTES)
    }

    override fun destroy() {
        runCatching { keyStore.deleteEntry(alias) }
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "myoon_session"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
    }
}

/** A signed-in session: the account's display name and its cookies (never logged). */
class Session(val name: String?, val cookies: String) {
    override fun toString() = "Session(name=$name, cookies=<hidden>)"
}

/**
 * The session, encrypted, in one file under `no_backup` (excluded from Android backup and
 * from "Cadangkan data", which only exports the library database).
 */
class SessionStore(private val file: File, private val cipher: SessionCipher) {
    @Synchronized
    fun save(session: Session) {
        val plain = ((session.name ?: "") + "\n" + session.cookies).toByteArray(Charsets.UTF_8)
        val tmp = File(file.path + ".tmp")
        tmp.writeBytes(cipher.encrypt(plain))
        if (!tmp.renameTo(file)) {
            tmp.delete()
            throw java.io.IOException("Cannot store session")
        }
    }

    /** The stored session, or null; a file that cannot be decrypted is wiped. */
    @Synchronized
    fun load(): Session? {
        if (!file.isFile) return null
        return try {
            val text = cipher.decrypt(file.readBytes()).toString(Charsets.UTF_8)
            val name = text.substringBefore('\n').ifEmpty { null }
            val cookies = text.substringAfter('\n', "")
            if (cookies.isBlank()) null else Session(name, cookies)
        } catch (e: Exception) {
            clear()
            null
        }
    }

    /** Deletes the file and the key. */
    @Synchronized
    fun clear() {
        file.delete()
        File(file.path + ".tmp").delete()
        cipher.destroy()
    }
}
