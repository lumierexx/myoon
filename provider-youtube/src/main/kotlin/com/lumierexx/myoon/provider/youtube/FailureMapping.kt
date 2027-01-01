// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.provider.youtube

import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import java.io.IOException
import org.schabi.newpipe.extractor.exceptions.AccountTerminatedException
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.GeographicRestrictionException
import org.schabi.newpipe.extractor.exceptions.PaidContentException
import org.schabi.newpipe.extractor.exceptions.PrivateContentException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException
import org.schabi.newpipe.extractor.exceptions.YoutubeMusicPremiumContentException

/** YouTube answered HTTP 403: no, without a reason. It does so to an internet connection that asked for too much. */
internal class RefusedException : IOException("YouTube refused the request (HTTP 403)")

private val BOT = Regex("\\bbot\\b", RegexOption.IGNORE_CASE)
private val LOGIN = Regex("LOGIN_REQUIRED|AGE_\\w+_REQUIRED|\\bsign in\\b|\\blog ?in\\b", RegexOption.IGNORE_CASE)
private val TOO_MUCH = Regex("try again later|lagi nanti|reloaded|muat ulang", RegexOption.IGNORE_CASE)

/** An answer about the song itself, as the extractor hands it on. */
private val ABOUT_THE_SONG = Regex("Got error (?:ERROR|UNPLAYABLE): \"(.*)\"", RegexOption.IGNORE_CASE)

/**
 * What YouTube says when a song is gone: one sentence that names the cause. "Not available" alone names none. It is
 * also said of songs that are there, to an app YouTube does not want or a connection it does not trust.
 */
private val GONE = listOf(
    "this video has been removed (?:by the uploader|for violating [^.]+)",
    "this video is no longer available (?:because the youtube account|due to a copyright claim) [^.]+",
    "this video is private|this is a private video",
    "the uploader has not made this video available in your country",
    "video ini telah dihapus (?:oleh pengupload|karena melanggar [^.]+)",
    "video ini tidak tersedia lagi karena (?:akun youtube|klaim hak cipta) [^.]+",
    "video ini bersifat pribadi|ini adalah video pribadi",
    "pengupload (?:belum|tidak) menyediakan video ini di negara (?:anda|kamu)",
    "video ini hanya tersedia untuk pelanggan (?:youtube )?music premium",
).joinToString("|", prefix = "(?:", postfix = ")\\.?").toRegex(RegexOption.IGNORE_CASE)

/**
 * What YouTube said about a song it does not give out: `Got error <status>: "<its words>"`. The words come in the
 * language of the app, and the extractor knows only the English ones. A song that is gone is passed over, and a login,
 * a bot check or a refusal never is. So only what is known for sure counts as gone, and the rest stays unknown.
 */
private fun saidReason(said: String): Reason = when {
    BOT in said -> Reason.BOT_CHECK
    LOGIN in said -> Reason.LOGIN_REQUIRED
    TOO_MUCH in said -> Reason.REFUSED
    ABOUT_THE_SONG.matchEntire(said)?.let { GONE.matches(it.groupValues[1].trim()) } == true -> Reason.UNAVAILABLE
    else -> Reason.UNKNOWN
}

/**
 * Maps extractor failures to the reasons Myōon shows to the user. Login, bot
 * checks and refusals are reported as-is: Myōon never tries to get around them.
 */
internal fun failureReason(e: Throwable): Reason = when (e) {
    is RefusedException -> Reason.REFUSED
    is SignInConfirmNotBotException, is ReCaptchaException -> Reason.BOT_CHECK
    is AgeRestrictedContentException -> Reason.LOGIN_REQUIRED
    // The extractor recognized what became of the song.
    is PrivateContentException, is PaidContentException, is YoutubeMusicPremiumContentException, is GeographicRestrictionException -> Reason.UNAVAILABLE
    // By one word, "closed" or "terminated". A login or a refusal in the same sentence counts for more.
    is AccountTerminatedException -> saidReason(e.message.orEmpty()).let { if (it == Reason.UNKNOWN) Reason.UNAVAILABLE else it }
    is ContentNotAvailableException -> saidReason(e.message.orEmpty())
    is IOException -> Reason.NETWORK
    else -> e.cause?.let(::failureReason) ?: Reason.UNKNOWN
}
