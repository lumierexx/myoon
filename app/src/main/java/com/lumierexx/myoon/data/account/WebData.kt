// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data.account

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebViewDatabase
import java.io.File
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * What the sign-in WebView leaves on disk. Its cookies are not encrypted, so they are wiped
 * before a sign-in, however it ends, and at the next start if the app was killed meanwhile.
 * A marker file says "nothing left"; it is missing while a sign-in page may have stored something.
 */
class WebLoginData(private val context: Context) {
    private val lock = Mutex()
    private val clean get() = File(context.noBackupFilesDir, "web_clean")

    suspend fun clear() = withContext(NonCancellable) { lock.withLock { wipe() } }

    /** Call before showing the sign-in page: starts it without anyone's old session. */
    suspend fun begin() = withContext(NonCancellable) {
        lock.withLock {
            wipe()
            withContext(Dispatchers.IO) { clean.delete() }
        }
        Unit
    }

    /** At start: an interrupted sign-in, or one left behind by a version before 1.1.1. */
    suspend fun clearLeftovers() = withContext(NonCancellable) {
        lock.withLock {
            val left = withContext(Dispatchers.IO) { !clean.exists() && File(context.dataDir, "app_webview").exists() }
            if (left) wipe()
        }
    }

    private suspend fun wipe() {
        if (clearWebViewData(context)) withContext(Dispatchers.IO) { runCatching { clean.createNewFile() } }
    }
}

/** Removes the WebView's cookies, web storage, saved form/auth data and cache. False when the WebView refused. */
private suspend fun clearWebViewData(context: Context): Boolean {
    val cleared = withContext(Dispatchers.Main) {
        runCatching {
            val cookies = CookieManager.getInstance()
            suspendCancellableCoroutine { cont -> cookies.removeAllCookies { cont.resume(Unit) } }
            cookies.flush()
            WebStorage.getInstance().deleteAllData()
            WebViewDatabase.getInstance(context).clearHttpAuthUsernamePassword()
        }.isSuccess
    }
    withContext(Dispatchers.IO) {
        File(context.cacheDir, "WebView").deleteRecursively()
        // Chromium's HTTP and code caches inside the WebView data folder.
        listOf("Cache", "Code Cache", "GPUCache", "Service Worker").forEach {
            File(context.dataDir, "app_webview/Default/$it").deleteRecursively()
        }
    }
    return cleared
}
