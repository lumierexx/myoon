// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.about

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lumierexx.myoon.R
import com.lumierexx.myoon.data.LibraryRepository
import com.lumierexx.myoon.data.LocalPrefs
import com.lumierexx.myoon.data.lyrics.LrclibSource
import com.lumierexx.myoon.ui.RealApp
import java.io.File
import java.util.Properties
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What the privacy page says is what the code does. A new address or permission fails here until it is told. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w436dp-h966dp-xhdpi")
class PrivacyPageTest {
    @get:Rule val rule = createComposeRule()
    private val app = ApplicationProvider.getApplicationContext<Application>()

    /** Where each address in the code is told of on the page. */
    private val told = mapOf(
        "www.youtube.com" to Contacted.YouTube,
        "music.youtube.com" to Contacted.YouTube,
        "i.ytimg.com" to Contacted.Covers,
        "lrclib.net" to Contacted.Lyrics,
        "api.github.com" to Contacted.GitHub,
        // The release page and the source code, opened in the browser.
        "github.com" to Contacted.GitHub,
        "accounts.google.com" to Contacted.Login,
    )

    @Test
    fun everyAddressInTheCodeIsTold() {
        val sources = listOf("src/main/java", "src/main/res/values", "../core/src/main", "../provider-youtube/src/main").map(::File)
        assertTrue("$sources", sources.all { it.isDirectory })
        val hosts = sources.flatMap { it.walkTopDown().filter(File::isFile) }
            .flatMap { file -> Regex("https?://([A-Za-z0-9.-]+)").findAll(file.readLines().filterNot { it.trimStart().startsWith("// ") }.joinToString("\n")).map { it.groupValues[1] } }
            .toSet()
        assertEquals(told.keys, hosts)
        assertEquals("nothing told that is gone", Contacted.entries.toSet(), told.values.toSet())
    }

    /** Read from the finished manifest: libraries add to it, and some are only for older Androids. */
    @Test
    fun thePermissionsAreTheOnesAskedFor() {
        val build = Properties().apply { PrivacyPageTest::class.java.classLoader!!.getResourceAsStream("com/android/tools/test_config.properties").use(::load) }
        val manifest = File(build.getProperty("android_merged_manifest")).readText()
        val asked = Regex("<uses-permission(?:-sdk-23)?\\s[^>]*?android:name=\"([^\"]+)\"").findAll(manifest).map { it.groupValues[1] }
            // One that androidx makes for this app alone, and one of the library that runs these tests.
            .filterNot { it.startsWith(app.packageName) || it == android.Manifest.permission.REORDER_TASKS }.toSet()
        assertEquals(asked, Asked.entries.flatMap { it.permissions.toList() }.toSet())
    }

    /** What the page says about LRCLIB: song, artist and length, and which app asks. The app's name is checked where it is made. */
    @Test
    fun theLyricsServiceGetsNoMoreThanTold() = runBlocking {
        val sent = mutableListOf<Request>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            sent += chain.request()
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(404).message("x").body("".toResponseBody()).build()
        }.build()
        val source = LrclibSource(client, "Myoon/1.2.0 (Android)")
        source.get("Terikat", "Nadin Amizah", 316)
        source.search("Terikat", "Nadin Amizah")
        assertEquals(setOf("track_name", "artist_name", "duration"), sent[0].url.queryParameterNames)
        assertEquals(setOf("track_name", "artist_name"), sent[1].url.queryParameterNames)
        for (request in sent) assertEquals(mapOf("User-Agent" to "Myoon/1.2.0 (Android)"), request.headers.toMap())
    }

    @Test
    fun theDocumentSaysTheSame() {
        val document = File("../PRIVACY.md").readText()
        val texts = R.string::class.java.fields.filter { it.name.startsWith("privacy_") && it.name != "privacy_row" }.associate { it.name to it.getInt(null) }
        assertTrue("${texts.size}", texts.size > 40)
        for ((name, id) in texts) {
            val text = app.getString(id, LibraryRepository.MAX_HISTORY, LocalPrefs.MAX_HISTORY)
            assertTrue("$name: $text", text in document)
        }
        for (service in Contacted.entries) {
            val row = listOf(service.title, service.what, service.whenSent, service.off).joinToString(" | ", "| ", " |") { app.getString(it) }
            assertTrue(row, row in document)
        }
        for (permission in Asked.entries) {
            val row = listOf(permission.title, permission.why).joinToString(" | ", "| ", " |") { app.getString(it) }
            assertTrue(row, row in document)
        }
    }

    /** "Profil → Lanjutan → …": every step is the name of something in the app, in the order it is opened. */
    @Test
    fun theWaysItNamesExist() {
        val names = R.string::class.java.fields.filterNot { it.name.startsWith("privacy_") }.map { app.getString(it.getInt(null)) }.toSet()
        val ways = R.string::class.java.fields.filter { it.name.startsWith("privacy_") }.map { app.getString(it.getInt(null)) }
            .flatMap { Regex("Profil →[^.]+").findAll(it).map { way -> way.value.split("→").map(String::trim) } }
        assertTrue("$ways", ways.size >= 5)
        for (way in ways) for (step in way) assertTrue("$step in $way", step in names)

        val myoon = RealApp(rule)
        myoon.open()
        try {
            myoon.press("Profil Myōon")
            myoon.press("Lanjutan")
            for (way in ways.filter { it[1] == "Lanjutan" && it[2] != "Tidak disarankan" }) myoon.waitFor("$way") { myoon.shows(way[2]) }
        } finally {
            myoon.close()
        }
    }

    @Test
    fun itOpensFromTentang() {
        val myoon = RealApp(rule)
        myoon.open()
        try {
            myoon.press("Profil Myōon")
            myoon.press("Tentang Myōon")
            myoon.press("Privasi")
            myoon.waitFor("the page") { myoon.shows("Yang dikirim") && myoon.shows("Izin dan alasannya") }
        } finally {
            myoon.close()
        }
    }
}
