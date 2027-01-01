// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.provider.youtube

import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.GeographicRestrictionException
import org.schabi.newpipe.extractor.exceptions.PrivateContentException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException

/**
 * A song that is not there is passed over, a refusal never is. YouTube says both in the same way, in Indonesian,
 * which the extractor does not understand: it hands the words on as they are.
 */
class FailureReasonTest {
    /** As the extractor words it. */
    private fun said(status: String, words: String) = failureReason(ContentNotAvailableException("Got error $status: \"$words\""))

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

    @Test
    fun aSongThatIsNotThereIsUnavailable() {
        for (words in listOf(
            "Video tidak tersedia", "Video ini tidak tersedia lagi karena akun YouTube yang terkait telah dihentikan.", "This video is unavailable",
            "Pengupload belum menyediakan video ini di negara Anda", "Video ini telah dihapus oleh pengupload", "null", "", "Lagu Robot tidak tersedia",
        )) for (status in listOf("ERROR", "UNPLAYABLE")) assertEquals(words, Reason.UNAVAILABLE, said(status, words))
        assertEquals(Reason.UNAVAILABLE, failureReason(GeographicRestrictionException("This video is not available in client's country.")))
        assertEquals(Reason.UNAVAILABLE, failureReason(PrivateContentException("This video is private")))
        assertEquals(Reason.UNAVAILABLE, failureReason(ContentNotAvailableException(null as String?)))
    }

    @Test
    fun whatTheExtractorKnowsStaysAsItIs() {
        assertEquals(Reason.LOGIN_REQUIRED, failureReason(AgeRestrictedContentException("This age-restricted video cannot be watched anonymously")))
        assertEquals(Reason.BOT_CHECK, failureReason(ReCaptchaException("reCaptcha Challenge requested", "")))
        assertEquals(Reason.REFUSED, failureReason(RefusedException()))
        assertEquals(Reason.NETWORK, failureReason(IOException("offline")))
        assertEquals(Reason.UNKNOWN, failureReason(IllegalStateException("?")))
    }
}
