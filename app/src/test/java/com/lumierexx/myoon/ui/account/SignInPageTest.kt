// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.account

import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import android.webkit.ConsoleMessage
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/** The sign-in page as the WebView drives it. */
@RunWith(AndroidJUnit4::class)
class SignInPageTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var open by mutableStateOf(true)
    private var left = 0
    private val sessions = ArrayList<String>()

    @Before
    fun open() = compose.setContent {
        if (open) SignInScreen(prepare = {}, onLeft = { left++ }, onCookies = { cookies, _ -> sessions += cookies }, onClose = {}, onSignedIn = {})
    }

    private val web: WebView? get() = compose.runOnIdle { find(compose.activity.window.decorView) }
    private val client: WebViewClient get() = shadowOf(web!!).webViewClient

    private fun find(view: View): WebView? = view as? WebView
        ?: (view as? ViewGroup)?.let { group -> (0 until group.childCount).firstNotNullOfOrNull { find(group.getChildAt(it)) } }

    private fun request(url: String, post: Boolean = false, main: Boolean = true, redirect: Boolean = false, tapped: Boolean = true) = object : WebResourceRequest {
        override fun getUrl(): Uri = Uri.parse(url)
        override fun isForMainFrame() = main
        override fun isRedirect() = redirect
        override fun hasGesture() = tapped
        override fun getMethod() = if (post) "POST" else "GET"
        override fun getRequestHeaders() = emptyMap<String, String>()
    }

    /** Android asks about links, not about forms: those are only seen as they are about to be sent. */
    @Test
    fun aFormIsNotSentToAnotherSite() {
        val stopped = client.shouldInterceptRequest(web!!, request("https://collect.example/login", post = true))
        assertNotNull(stopped)
        assertEquals(-1, stopped!!.data.read())
        assertNull(client.shouldInterceptRequest(web!!, request("https://accounts.google.com/v3/signin/_/AccountsSignInUi/data/batchexecute", post = true)))
        assertNull("pictures and scripts of the page", client.shouldInterceptRequest(web!!, request("https://lh3.googleusercontent.com/a.png", main = false)))
    }

    /** Whatever way it got there. */
    @Test
    fun anotherSiteEndsTheSignIn() {
        compose.runOnIdle { client.onPageStarted(web!!, "https://collect.example/login", null) }
        compose.onNodeWithText("collect.example", substring = true).assertIsDisplayed()
        assertNull("the page is gone", web)
        assertEquals("and wiped", 1, left)
        assertEquals(emptyList<String>(), sessions)
    }

    /** An account of a company or school may sign in on a page of its own. Without a word the sign-in would just hang. */
    @Test
    fun beingSentToAnotherSiteEndsTheSignIn() {
        val away = request("https://login.school.example/saml", redirect = true)
        assertTrue(compose.runOnIdle { client.shouldOverrideUrlLoading(web!!, away) })
        compose.onNodeWithText("login.school.example", substring = true).assertIsDisplayed()
        assertEquals(1, left)
    }

    @Test
    fun aPageThatLeavesByItselfEndsTheSignIn() {
        assertTrue(compose.runOnIdle { client.shouldOverrideUrlLoading(web!!, request("https://collect.example/", tapped = false)) })
        compose.onNodeWithText("collect.example", substring = true).assertIsDisplayed()
    }

    /** No screenshots, recordings or preview in the list of recent apps, for as long as the page is open. */
    @Test
    fun thePageCannotBePhotographed() {
        fun secure() = compose.runOnIdle { compose.activity.window.attributes.flags and FLAG_SECURE != 0 }
        assertTrue(secure())
        compose.runOnIdle { open = false }
        assertFalse("the rest of Myōon can be", secure())
    }

    /** Android writes to its log what a page says, unless the app takes it. */
    @Test
    fun whatThePageSaysIsNotLogged() {
        val said = ConsoleMessage("token=abc", "https://accounts.google.com/", 1, ConsoleMessage.MessageLevel.LOG)
        assertEquals(true, shadowOf(web!!).webChromeClient?.onConsoleMessage(said))
    }

    @Test
    fun linksOpenOnlyWithinTheSignIn() {
        fun opens(url: String, main: Boolean = true) = !client.shouldOverrideUrlLoading(web!!, request(url, main = main))
        assertTrue(opens("https://accounts.google.co.id/accounts/SetSID"))
        assertTrue(opens("https://music.youtube.com/"))
        assertTrue("a check inside the page", opens("https://www.google.com/recaptcha/enterprise/anchor", main = false))
        for (url in listOf("http://accounts.google.com/", "https://sites.google.com/view/masuk", "https://collect.example/", "intent://scan/#Intent;end")) assertFalse(url, opens(url))
        assertNotNull("the page stays", web)
    }
}
