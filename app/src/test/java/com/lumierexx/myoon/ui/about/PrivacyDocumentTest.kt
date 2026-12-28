// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.ui.about

import android.Manifest.permission.ACCESS_NETWORK_STATE
import android.Manifest.permission.FOREGROUND_SERVICE
import android.Manifest.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK
import android.Manifest.permission.INTERNET
import android.Manifest.permission.POST_NOTIFICATIONS
import android.Manifest.permission.READ_EXTERNAL_STORAGE
import android.Manifest.permission.READ_MEDIA_AUDIO
import android.Manifest.permission.WAKE_LOCK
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What PRIVACY.md says is what the code does. A new address or permission fails here until it is told. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w436dp-h966dp-xhdpi")
class PrivacyDocumentTest {
    @get:Rule val rule = createComposeRule()
    private val app = ApplicationProvider.getApplicationContext<Application>()

    private val document = File("../PRIVACY.md").readText()

    /** The first cell of every row of the table under [heading]. */
    private fun rows(heading: String): List<String> = document.substringAfter("\n## $heading\n", "").substringBefore("\n## ").lines()
        .filter { it.startsWith("| ") }.drop(2).map { it.removePrefix("| ").substringBefore(" |") }

    /** The row that tells of each address in the code. */
    private val told = mapOf(
        "www.youtube.com" to "YouTube dan YouTube Music",
        "music.youtube.com" to "YouTube dan YouTube Music",
        "i.ytimg.com" to "Server gambar Google",
        "lrclib.net" to "LRCLIB (lrclib.net)",
        "api.github.com" to "GitHub",
        // The release page and the source code, opened in the browser.
        "github.com" to "GitHub",
        "accounts.google.com" to "Akun Google, hanya kalau kamu login",
    )

    /** The row that tells of each permission. */
    private val asked = mapOf(
        INTERNET to "Internet",
        ACCESS_NETWORK_STATE to "Keadaan jaringan",
        WAKE_LOCK to "Tetap berjalan di latar",
        FOREGROUND_SERVICE to "Tetap berjalan di latar",
        FOREGROUND_SERVICE_MEDIA_PLAYBACK to "Tetap berjalan di latar",
        POST_NOTIFICATIONS to "Notifikasi",
        READ_MEDIA_AUDIO to "Musik dan audio",
        READ_EXTERNAL_STORAGE to "Musik dan audio",
    )

    @Test
    fun everyAddressInTheCodeIsTold() {
        val sources = listOf("src/main/java", "src/main/res/values", "../core/src/main", "../provider-youtube/src/main").map(::File)
        assertTrue("$sources", sources.all { it.isDirectory })
        val hosts = sources.flatMap { it.walkTopDown().filter(File::isFile) }
            .flatMap { file -> Regex("https?://([A-Za-z0-9.-]+)").findAll(file.readLines().filterNot { it.trimStart().startsWith("// ") }.joinToString("\n")).map { it.groupValues[1] } }
            .toSet()
        assertEquals(told.keys, hosts)
        assertEquals("nothing told that is gone", told.values.toSet(), rows("Yang dikirim").toSet())
    }

    /** Read from the finished manifest: libraries add to it, and some are only for older Androids. */
    @Test
    fun thePermissionsAreTheOnesAskedFor() {
        val build = Properties().apply { PrivacyDocumentTest::class.java.classLoader!!.getResourceAsStream("com/android/tools/test_config.properties").use(::load) }
        val manifest = File(build.getProperty("android_merged_manifest")).readText()
        val inManifest = Regex("<uses-permission(?:-sdk-23)?\\s[^>]*?android:name=\"([^\"]+)\"").findAll(manifest).map { it.groupValues[1] }
            // One that androidx makes for this app alone, and one of the library that runs these tests.
            .filterNot { it.startsWith(app.packageName) || it == android.Manifest.permission.REORDER_TASKS }.toSet()
        assertEquals(asked.keys, inManifest)
        assertEquals("nothing told that is gone", asked.values.toSet(), rows("Izin dan alasannya").toSet())
    }

    /** What it says about LRCLIB: song, artist and length, and which app asks. The app's name is checked where it is made. */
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
    fun theLimitsAreTheRealOnes() {
        val kept = "${LibraryRepository.MAX_HISTORY} lagu terakhir di riwayat putar, ${LocalPrefs.MAX_HISTORY} pencarian terakhir"
        assertTrue(kept, kept in document)
    }

    /** "Profil → Lanjutan → …": every step is the name of something in the app, in the order it is opened. */
    @Test
    fun theWaysItNamesExist() {
        val names = R.string::class.java.fields.map { app.getString(it.getInt(null)) }.toSet()
        val ways = Regex("Profil →[^.]+").findAll(document).map { way -> way.value.split("→").map(String::trim) }.toList()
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

    /** The listener wanted Tentang short: the document is on GitHub, not in the app. */
    @Test
    fun tentangShowsNeitherPrivasiNorCatatan() {
        val myoon = RealApp(rule)
        myoon.open()
        try {
            myoon.press("Profil Myōon")
            myoon.press("Tentang Myōon")
            myoon.waitFor("the page") { myoon.shows("Lisensi sumber terbuka") }
            for (gone in listOf("Privasi", "Catatan")) assertFalse(gone, myoon.shows(gone))
        } finally {
            myoon.close()
        }
    }
}
