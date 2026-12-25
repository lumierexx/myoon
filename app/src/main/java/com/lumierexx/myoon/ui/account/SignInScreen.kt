// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.account

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.lumierexx.myoon.R
import com.lumierexx.myoon.core.provider.AccountProblem
import com.lumierexx.myoon.provider.youtube.YouTubeMusicAccount
import com.lumierexx.myoon.ui.components.IconButton48
import com.lumierexx.myoon.ui.components.PillButton
import com.lumierexx.myoon.ui.components.PillStyle
import com.lumierexx.myoon.ui.components.Symbols
import com.lumierexx.myoon.ui.components.androidxHeading
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Space

/** Google's own sign-in page, continuing to YouTube Music. */
private const val SIGN_IN_URL =
    "https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fmusic.youtube.com%2F"

private enum class Stage { Preparing, Page, Checking, Rejected, Failed }

/**
 * Sign-in in a WebView showing Google's real page. Myōon does not read, fill or keep the
 * password: there is no JavaScript bridge and nothing is injected. When the page reaches
 * music.youtube.com signed in, only its cookies are taken (then wiped from the WebView).
 * If Google refuses this browser, the screen says so and stops; nothing else is tried.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SignInScreen(
    /** Wipes the WebView before the page opens. */
    prepare: suspend () -> Unit,
    /** The page is gone, whatever the outcome: what it stored must be wiped. */
    onLeft: () -> Unit,
    onCookies: (String, (AccountProblem?) -> Unit) -> Unit,
    onClose: () -> Unit,
    onSignedIn: () -> Unit,
) {
    var stage by remember { mutableStateOf(Stage.Preparing) }
    var host by remember { mutableStateOf<String?>(null) }
    val left by rememberUpdatedState(onLeft)
    val activity = LocalActivity.current
    // No screenshots, recordings or recent-apps preview of the account being signed in to.
    DisposableEffect(activity) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
    DisposableEffect(Unit) { onDispose { left() } }
    LaunchedEffect(Unit) {
        prepare()
        stage = Stage.Page
    }
    var problem by remember { mutableStateOf<AccountProblem?>(null) }
    Column(Modifier.fillMaxSize().background(MyoonColors.Surface).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Space.page, vertical = Space.md), verticalAlignment = Alignment.CenterVertically) {
            IconButton48(Symbols.Close, stringResource(R.string.account_sign_in_close), onClose, iconSize = 24.dp)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    stringResource(R.string.account_sign_in),
                    style = MyoonType.LabelMd,
                    color = MyoonColors.TextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.androidxHeading(),
                )
                // The site really shown, like a browser's address bar.
                host?.takeIf { stage == Stage.Page }?.let {
                    Text("https://$it", style = MyoonType.ArtistName, color = MyoonColors.TextPrimary, textAlign = TextAlign.Center)
                }
            }
            Spacer(Modifier.width(48.dp))
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (stage) {
                Stage.Page, Stage.Checking -> SignInPage(
                    onSession = { cookies ->
                        stage = Stage.Checking
                        onCookies(cookies) { p ->
                            if (p == null) onSignedIn() else {
                                problem = p
                                stage = Stage.Failed
                            }
                        }
                    },
                    onRejected = {
                        stage = Stage.Rejected
                        left()
                    },
                    onHost = { host = it },
                )
                else -> Unit
            }
            when (stage) {
                Stage.Preparing, Stage.Checking -> Box(Modifier.fillMaxSize().background(MyoonColors.Surface), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MyoonColors.Primary)
                }
                Stage.Rejected -> Message(R.string.account_rejected_title, R.string.account_rejected_body, onClose)
                Stage.Failed -> Message(
                    R.string.account_failed_title,
                    if (problem == AccountProblem.Network) R.string.account_failed_network else R.string.account_failed_body,
                    onClose,
                )
                Stage.Page -> Unit
            }
        }
    }
}

@Composable
private fun Message(title: Int, body: Int, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(MyoonColors.Surface).padding(Space.page).semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(Space.md, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(title), style = MyoonType.SectionHeading, color = MyoonColors.TextPrimary, textAlign = TextAlign.Center)
        Text(stringResource(body), style = MyoonType.BodyMd, color = MyoonColors.TextSecondary, textAlign = TextAlign.Center)
        PillButton(stringResource(R.string.account_sign_in_close), onClose, style = PillStyle.Primary, horizontalPadding = Space.lg)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SignInPage(onSession: (String) -> Unit, onRejected: () -> Unit, onHost: (String?) -> Unit) {
    var done by remember { mutableStateOf(false) }
    var web by remember { mutableStateOf<WebView?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            web?.apply {
                stopLoading()
                // The sign-in page's cache is not kept (the session itself is stored encrypted).
                clearCache(true)
                clearHistory()
                clearFormData()
                destroy()
            }
        }
    }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            WebView(context).apply {
                web = this
                settings.javaScriptEnabled = true // Google's sign-in page needs it.
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.setSupportMultipleWindows(false)
                CookieManager.getInstance().setAcceptCookie(true)
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                        // Only secure Google and YouTube pages; anything else is not opened.
                        !isAllowed(request.url)

                    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) = check(url)

                    override fun onPageFinished(view: WebView, url: String) = check(url)

                    private fun check(url: String) {
                        if (done) return
                        val uri = Uri.parse(url)
                        onHost(uri.host)
                        if (isRejection(uri)) {
                            done = true
                            onRejected()
                            return
                        }
                        if (uri.host == YouTubeMusicAccount.HOST) {
                            val cookies = CookieManager.getInstance().getCookie("https://${YouTubeMusicAccount.HOST}")
                            if (YouTubeMusicAccount.isSession(cookies)) {
                                done = true
                                onSession(cookies!!)
                            }
                        }
                    }
                }
                loadUrl(SIGN_IN_URL)
            }
        },
    )
}

private fun isAllowed(uri: Uri): Boolean {
    if (uri.scheme != "https") return false
    return isGoogleHost(uri.host ?: return false)
}

/** Google's country sites: google.co.id, google.com.sg, google.de. Never google.<name>.<tld>. */
private val COUNTRY_GOOGLE = Regex("""([a-z0-9-]+\.)*google\.((co|com)\.)?[a-z]{2}""")

/** Sites the sign-in may move through; everything else is not opened. */
internal fun isGoogleHost(host: String): Boolean =
    listOf("google.com", "youtube.com", "gstatic.com").any { host == it || host.endsWith(".$it") } || COUNTRY_GOOGLE.matches(host)

/** Google's "this browser or app may not be secure" page. */
private fun isRejection(uri: Uri): Boolean {
    val path = uri.path.orEmpty()
    return uri.host.orEmpty().startsWith("accounts.google.") && ("/signin/rejected" in path || "disallowed" in path)
}
