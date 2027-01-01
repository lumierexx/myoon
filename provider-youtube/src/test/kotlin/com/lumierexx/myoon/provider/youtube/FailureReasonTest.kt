// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.provider.youtube

import com.grack.nanojson.JsonWriter
import com.lumierexx.myoon.core.model.TrackId
import com.lumierexx.myoon.core.provider.CatalogException
import com.lumierexx.myoon.core.provider.StreamResolveException
import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import java.io.IOException
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.exceptions.AccountTerminatedException
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.ContentNotSupportedException
import org.schabi.newpipe.extractor.exceptions.GeographicRestrictionException
import org.schabi.newpipe.extractor.exceptions.PaidContentException
import org.schabi.newpipe.extractor.exceptions.PrivateContentException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.exceptions.YoutubeMusicPremiumContentException

/**
 * A song is passed over only when YouTube names what became of it. Everything else stops the queue, also what nobody
 * has seen before: YouTube calls a song "not available" too when it holds it back from an app it does not want.
 *
 * Its answers go through the extractor itself here, which knows the English words only and hands the others on.
 */
class FailureReasonTest {
    /** YouTube's answer about a song: what it says, or that all is well. */
    private var answer = ""

    /** What is on any other page. */
    private var page = ""

    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        val path = chain.request().url.encodedPath
        val body = when {
            path.endsWith("/player") -> answer
            // The extractor reads the site's version from here.
            path == "/results" -> """var ytInitialData = {"responseContext":{"serviceTrackingParams":[{"service":"CSI","params":[{"key":"cver","value":"2.20260101.00.00"}]}]}};</script>"""
            else -> """{"responseContext":{"visitorData":"a visitor"},"contents":{},"filler":"the extractor wants 50 characters"$page}"""
        }
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("")
            .header("Content-Type", "application/json").body(body.toResponseBody()).build()
    }.build()

    private fun resolved(): StreamResolveException =
        runBlocking { runCatching { YouTubeMusicProvider(client).resolve(TrackId("jNQXAC9IVRw")) } }.exceptionOrNull() as StreamResolveException

    private fun said(status: String, words: String?): Reason {
        answer = JsonWriter.string(mapOf("playabilityStatus" to mapOf("status" to status, "reason" to words), "videoDetails" to mapOf("videoId" to "jNQXAC9IVRw")))
        val e = resolved()
        assertTrue("the extractor's own words: ${e.message}", status in e.message.orEmpty() || e.cause!!.javaClass != ContentNotAvailableException::class.java)
        return e.reason
    }

    @Test
    fun aLoginOrABotCheckIsNotASongThatIsNotThere() {
        assertEquals(Reason.BOT_CHECK, said("LOGIN_REQUIRED", "Login untuk mengonfirmasi bahwa Anda bukan bot"))
        assertEquals(Reason.BOT_CHECK, said("LOGIN_REQUIRED", "Sign in to confirm you’re not a bot"))
        assertEquals(Reason.BOT_CHECK, said("UNPLAYABLE", "Konfirmasi bahwa kamu bukan Bot."))
        assertEquals(Reason.LOGIN_REQUIRED, said("LOGIN_REQUIRED", "Login untuk mengonfirmasi usia Anda"))
        assertEquals("whatever it says", Reason.LOGIN_REQUIRED, said("LOGIN_REQUIRED", "null"))
        assertEquals(Reason.LOGIN_REQUIRED, said("login_required", ""))
        assertEquals(Reason.LOGIN_REQUIRED, said("AGE_VERIFICATION_REQUIRED", "Video ini dibatasi"))
        assertEquals(Reason.LOGIN_REQUIRED, said("ERROR", "Please sign in"))
    }

    @Test
    fun askedForTooMuchIsARefusal() {
        for (words in listOf(
            "This content isn't available, try again later.", "Konten ini tidak tersedia, coba lagi nanti.", "Cobalah lagi nanti",
            "The page needs to be reloaded.", "Halaman perlu dimuat ulang.",
        )) assertEquals(words, Reason.REFUSED, said("UNPLAYABLE", words))
    }

    /** Each names what became of the song. */
    @Test
    fun aSongThatIsGoneIsUnavailable() {
        for (words in listOf(
            "This video has been removed by the uploader", "This video has been removed for violating YouTube's Terms of Service.",
            "This video is no longer available because the YouTube account associated with this video has been terminated.",
            "This video is no longer available due to a copyright claim by Someone", "This video is private",
            "The uploader has not made this video available in your country", "This video is only available to Music Premium members",
            "This video requires payment to watch", "Join this channel to get access to members-only content",
            "Video ini telah dihapus oleh pengupload", "Video ini telah dihapus karena melanggar Persyaratan Layanan YouTube.",
            "Video ini tidak tersedia lagi karena akun YouTube yang terkait dengan video ini telah dihentikan.",
            "Video ini tidak tersedia lagi karena klaim hak cipta oleh Seseorang", "Video ini bersifat pribadi",
            "Pengupload belum menyediakan video ini di negara Anda", "Video ini hanya tersedia untuk pelanggan Music Premium",
        )) for (status in listOf("ERROR", "UNPLAYABLE")) assertEquals("$status $words", Reason.UNAVAILABLE, said(status, words))
    }

    @Test
    fun notAvailableAloneDoesNotSayThatItIsGone() {
        for (words in listOf(
            "Video unavailable", "This video is unavailable", "This video is not available", "This content isn't available",
            "Video tidak tersedia", "Video ini tidak tersedia", "Konten ini tidak tersedia", "Lagu Robot tidak tersedia",
            // An app YouTube does not want.
            "The following content is not available on this app. Watch on the latest version of YouTube.",
            "Konten berikut tidak tersedia di aplikasi ini. Tonton di YouTube versi terbaru.",
        )) for (status in listOf("ERROR", "UNPLAYABLE")) assertEquals("$status $words", Reason.UNKNOWN, said(status, words))
    }

    @Test
    fun whatIsNotKnownIsNeverTakenForASongThatIsGone() {
        for (words in listOf(null, "", "null", "Kalimat baru dari YouTube", "Something nobody has seen before")) {
            for (status in listOf("ERROR", "UNPLAYABLE", "LIVE_STREAM_OFFLINE", "SOMETHING_NEW")) {
                assertEquals("$status $words", Reason.UNKNOWN, said(status, words))
            }
        }
        // Known words with a status that is not, and with more after them.
        val removed = "Video ini telah dihapus oleh pengupload"
        assertEquals(Reason.UNKNOWN, said("SOMETHING_NEW", removed))
        for (more in listOf("Coba lagi.", "Tonton di YouTube versi terbaru.", "Ada hal lain.")) assertEquals(more, Reason.UNKNOWN, said("ERROR", "$removed. $more"))
        assertEquals(Reason.LOGIN_REQUIRED, said("ERROR", "$removed. Login untuk melanjutkan."))
        assertEquals(Reason.BOT_CHECK, said("ERROR", "$removed karena kamu mungkin bot"))
        assertEquals(Reason.REFUSED, said("ERROR", "$removed, coba lagi nanti"))
        assertEquals(Reason.LOGIN_REQUIRED, said("ERROR", "Your session was terminated. Sign in again."))
        assertEquals(Reason.REFUSED, said("ERROR", "This connection was closed, try again later"))
        // Not about the song at all.
        for (words in listOf("Not found (\"404 \")", "Content unavailable", "Consent is required in some countries to view Mix playlists", null)) {
            assertEquals("$words", Reason.UNKNOWN, failureReason(ContentNotAvailableException(words)))
        }
        assertEquals(Reason.UNKNOWN, failureReason(ContentNotSupportedException("new")))
        assertEquals(Reason.UNKNOWN, failureReason(object : ContentNotAvailableException("new") {}))
    }

    /** YouTube says all is well, and keeps the addresses to itself. */
    @Test
    fun aSongWithoutAnAddressIsHeldBackAndNotGone() {
        for (formats in listOf("[]", """[{"itag":140,"mimeType":"audio/mp4; codecs=\"mp4a.40.2\"","bitrate":130000,"contentLength":"9"}]""")) {
            answer = """{"playabilityStatus":{"status":"OK"},"videoDetails":{"videoId":"jNQXAC9IVRw","title":"Judul","lengthSeconds":"60","author":"Artis"},
                "streamingData":{"expiresInSeconds":"21540","formats":[],"adaptiveFormats":$formats}}"""
            val e = resolved()
            assertTrue("$e", "No direct audio stream" in e.message.orEmpty())
            assertEquals(formats, Reason.UNKNOWN, e.reason)
        }
    }

    /** Nothing is passed over there: a playlist that is not there, or private, is said to be so. */
    @Test
    fun aPlaylistIsNotFoundWhateverYouTubeCallsIt() {
        page = ""","alerts":[{"alertRenderer":{"type":"ERROR","text":{"simpleText":"Playlist ini tidak ada."}}}]"""
        val e = runBlocking { runCatching { YouTubeMusicProvider(client).playlist("PLrAXtmErZgOeiKm4sgNOknGvNjby9efdf") } }.exceptionOrNull()
        assertTrue("$e", "Playlist ini tidak ada." in e!!.message.orEmpty())
        assertEquals(Reason.NOT_FOUND, (e as CatalogException).reason)
    }

    @Test
    fun whatTheExtractorKnowsStaysAsItIs() {
        for (gone in listOf(
            GeographicRestrictionException("This video is not available in client's country."), PrivateContentException("This video is private"),
            PaidContentException("This video is a paid video"), YoutubeMusicPremiumContentException(), AccountTerminatedException("terminated"),
        )) assertEquals("$gone", Reason.UNAVAILABLE, failureReason(gone))
        assertEquals(Reason.LOGIN_REQUIRED, failureReason(AgeRestrictedContentException("This age-restricted video cannot be watched anonymously")))
        assertEquals(Reason.BOT_CHECK, failureReason(ReCaptchaException("reCaptcha Challenge requested", "")))
        assertEquals(Reason.REFUSED, failureReason(RefusedException()))
        assertEquals(Reason.NETWORK, failureReason(IOException("offline")))
        assertEquals(Reason.UNKNOWN, failureReason(IllegalStateException("?")))
    }
}
