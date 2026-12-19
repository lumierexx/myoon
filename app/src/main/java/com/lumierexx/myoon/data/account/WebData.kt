// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.data.account

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebViewDatabase
import java.io.File
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** Removes everything the sign-in WebView kept: cookies, web storage, saved form/auth data and its cache. */
suspend fun clearWebViewData(context: Context) {
    withContext(Dispatchers.Main) {
        runCatching {
            val cookies = CookieManager.getInstance()
            suspendCancellableCoroutine { cont -> cookies.removeAllCookies { cont.resume(Unit) } }
            cookies.flush()
            WebStorage.getInstance().deleteAllData()
            WebViewDatabase.getInstance(context).clearHttpAuthUsernamePassword()
        }
    }
    withContext(Dispatchers.IO) {
        File(context.cacheDir, "WebView").deleteRecursively()
        // Chromium's HTTP and code caches inside the WebView data folder.
        listOf("Cache", "Code Cache", "GPUCache", "Service Worker").forEach {
            File(context.dataDir, "app_webview/Default/$it").deleteRecursively()
        }
    }
}
