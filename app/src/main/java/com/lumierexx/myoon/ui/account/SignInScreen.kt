// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.account

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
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
import com.lumierexx.myoon.ui.theme.IconSize
import com.lumierexx.myoon.ui.theme.MyoonColors
import com.lumierexx.myoon.ui.theme.MyoonType
import com.lumierexx.myoon.ui.theme.Space
import java.io.ByteArrayInputStream

/** Google's own sign-in page, continuing to YouTube Music. */
private const val SIGN_IN_URL =
    "https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fmusic.youtube.com%2F"

private enum class Stage { Preparing, Page, Checking, Rejected, Elsewhere, Failed }

/**
 * Sign-in in a WebView showing Google's real page. Myōon does not read, fill or keep the
 * password: there is no JavaScript bridge and nothing is injected. When the page reaches
 * music.youtube.com signed in, only its cookies are taken (then wiped from the WebView).
 * If Google refuses this browser, or the page leaves the sites of the sign-in, the screen
 * says so and stops; nothing else is tried.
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
            IconButton48(Symbols.Close, stringResource(R.string.account_sign_in_close), onClose, iconSize = IconSize.button)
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
                    onElsewhere = {
                        host = it
                        stage = Stage.Elsewhere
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
                Stage.Rejected -> Message(R.string.account_rejected_title, stringResource(R.string.account_rejected_body), onClose)
                Stage.Elsewhere -> Message(R.string.account_failed_title, stringResource(R.string.account_failed_elsewhere, host.orEmpty().take(60)), onClose)
                Stage.Failed -> Message(
                    R.string.account_failed_title,
                    stringResource(if (problem == AccountProblem.Network) R.string.account_failed_network else R.string.account_failed_body),
                    onClose,
                )
                Stage.Page -> Unit
            }
        }
    }
}

@Composable
private fun Message(title: Int, body: String, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(MyoonColors.Surface).padding(Space.page).semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(Space.md, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(title), style = MyoonType.SectionHeading, color = MyoonColors.TextPrimary, textAlign = TextAlign.Center)
        Text(body, style = MyoonType.BodyMd, color = MyoonColors.TextSecondary, textAlign = TextAlign.Center)
        PillButton(stringResource(R.string.account_sign_in_close), onClose, style = PillStyle.Primary, horizontalPadding = Space.lg)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SignInPage(onSession: (String) -> Unit, onRejected: () -> Unit, onElsewhere: (String?) -> Unit, onHost: (String?) -> Unit) {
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
                webChromeClient = object : WebChromeClient() {
                    /** Taken, or Android would write what the page says to its log. */
                    override fun onConsoleMessage(consoleMessage: ConsoleMessage) = true
                }
                webViewClient = object : WebViewClient() {
                    /**
                     * Links and redirects: only within the sign-in. A link that was tapped just stays closed; a page that
                     * goes elsewhere by itself is the end. Checks inside the page, like "not a robot", may be elsewhere.
                     */
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        if (!request.isForMainFrame) return request.url.scheme != "https"
                        if (isAllowed(request.url)) return false
                        if (request.isRedirect || !request.hasGesture()) elsewhere(request.url)
                        return true
                    }

                    /** Forms are not asked about above; here they are stopped before anything is sent. Not on the main thread. */
                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                        if (!request.isForMainFrame || isAllowed(request.url)) null
                        else WebResourceResponse("text/plain", "utf-8", 403, "Blocked", emptyMap(), ByteArrayInputStream(ByteArray(0)))

                    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) = check(url)

                    override fun onPageFinished(view: WebView, url: String) = check(url)

                    private fun elsewhere(uri: Uri) {
                        if (done) return
                        done = true
                        onElsewhere(uri.host)
                    }

                    private fun check(url: String) {
                        if (done) return
                        val uri = Uri.parse(url)
                        onHost(uri.host)
                        if (isRejection(uri)) {
                            done = true
                            onRejected()
                            return
                        }
                        if (!isAllowed(uri) && uri.scheme != "about") {
                            elsewhere(uri)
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

/** What the sign-in moves through, and the help and terms it links to. Not all of google.com: anyone can make pages on some of it. */
private val SIGN_IN_HOSTS = setOf(
    "accounts.google.com", "myaccount.google.com", "gds.google.com", "consent.google.com", "families.google.com", "support.google.com", "policies.google.com",
    "accounts.youtube.com", "consent.youtube.com", "www.youtube.com", "m.youtube.com", YouTubeMusicAccount.HOST,
)

/** The sign-in passes by Google's site of the person's country. These are Google's: www.google.com/supported_domains. */
private val COUNTRIES = (
    "ad ae com.af com.ag al am co.ao com.ar as at com.au az ba com.bd be bf bg com.bh bi bj com.bn com.bo com.br bs bt co.bw by com.bz ca cd cf cg ch ci " +
        "co.ck cl cm cn com.co co.cr com.cu cv com.cy cz de dj dk dm com.do dz com.ec ee com.eg es com.et fi com.fj fm fr ga ge gg com.gh com.gi gl gm gr " +
        "com.gt gy com.hk hn hr ht hu co.id ie co.il im co.in iq is it je com.jm jo co.jp co.ke com.kh ki kg co.kr com.kw kz la com.lb li lk co.ls lt lu lv " +
        "com.ly co.ma md me mg mk ml com.mm mn com.mt mu mv mw com.mx com.my co.mz com.na com.ng com.ni ne nl no com.np nr nu co.nz com.om com.pa com.pe " +
        "com.pg com.ph com.pk pl pn com.pr ps pt com.py com.qa ro ru rw com.sa com.sb sc se com.sg sh si sk com.sl sn so sm sr st com.sv td tg co.th com.tj " +
        "tl tm tn to com.tr tt com.tw co.tz com.ua co.ug co.uk com.uy co.uz com.vc co.ve co.vi com.vn vu ws rs co.za co.zm co.zw cat"
    ).split(' ').toSet()

internal fun isGoogleHost(host: String): Boolean =
    host in SIGN_IN_HOSTS || host.startsWith("accounts.google.") && host.removePrefix("accounts.google.") in COUNTRIES

/** Google's "this browser or app may not be secure" page. */
private fun isRejection(uri: Uri): Boolean {
    val path = uri.path.orEmpty()
    return uri.host.orEmpty().startsWith("accounts.google.") && ("/signin/rejected" in path || "disallowed" in path)
}
